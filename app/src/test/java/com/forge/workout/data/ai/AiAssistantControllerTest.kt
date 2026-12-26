package com.forge.workout.data.ai

import com.forge.workout.FakeExerciseRepository
import com.forge.workout.FakeMetricsRepository
import com.forge.workout.FakeRestServiceBridge
import com.forge.workout.FakeRoutineRepository
import com.forge.workout.FakeSettingsRepository
import com.forge.workout.FakeWorkoutRepository
import com.forge.workout.data.ai.tools.AiToolDeps
import com.forge.workout.data.ai.tools.AiToolsRegistry
import com.forge.workout.data.backup.ForgeBackupGateway
import com.forge.workout.data.backup.ForgeBackupPayload
import com.forge.workout.data.backup.ImportMode
import com.forge.workout.data.backup.RestoreResult
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.timer.StandaloneTimersController
import com.forge.workout.domain.workout.RestTimerController
import com.forge.workout.domain.workout.WorkoutEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AiAssistantControllerTest {

    private object NoopBackupGateway : ForgeBackupGateway {
        override suspend fun exportJson(): String = "{}"
        override fun parseBackup(rawJson: String): Result<ForgeBackupPayload> = Result.success(ForgeBackupPayload())
        override suspend fun restoreBackup(payload: ForgeBackupPayload, mode: ImportMode): RestoreResult =
            RestoreResult(0, 0, 0, 0, 0, 0)
        override suspend fun resetAllLocalData() = Unit
    }

    private fun buildController(
        scheduler: kotlinx.coroutines.test.TestCoroutineScheduler,
        client: AiChatClient,
        storage: AiConversationStorage = InMemoryAiConversationStorage(),
    ): Pair<AiAssistantController, CoroutineScope> {
        val exerciseRepo = FakeExerciseRepository()
        val routineRepo = FakeRoutineRepository(exerciseRepo)
        val workoutRepo = FakeWorkoutRepository()
        val metricsRepo = FakeMetricsRepository()
        val settingsRepo = FakeSettingsRepository()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(scheduler))
        val deps = AiToolDeps(
            exerciseRepo = exerciseRepo,
            routineRepo = routineRepo,
            workoutRepo = workoutRepo,
            workoutEngine = WorkoutEngine(workoutRepo, routineRepo, exerciseRepo, settingsRepo),
            restTimerController = RestTimerController(settingsRepo, FakeRestServiceBridge()),
            metricsRepo = metricsRepo,
            timersController = StandaloneTimersController(settingsRepo = settingsRepo, scope = scope),
            settingsRepo = settingsRepo,
            backupManager = NoopBackupGateway,
            backupSnapshots = InMemoryLocalBackupSnapshotStore(),
            getLanguage = { AppLanguage.EN },
            isSpanishLanguage = { false },
        )
        var now = 1_000L
        val controller = AiAssistantController(
            chatClientProvider = { client },
            configStorage = InMemoryAiConfigStorage(),
            conversationStorage = storage,
            toolsRegistry = AiToolsRegistry(deps),
            deps = deps,
            scope = scope,
            nowMs = { ++now },
        )
        return controller to scope
    }

    @Test
    fun `executes multi-turn tool call loop and persists conversation`() = runTest {
        var callIndex = 0
        val fakeClient = object : AiChatClient {
            override suspend fun generateContent(
                config: AiConfig,
                history: List<ChatMessage>,
                systemInstruction: String,
                tools: List<ToolDefinition>,
            ): GeminiTurn {
                callIndex += 1
                return if (callIndex == 1) {
                    GeminiTurn(
                        text = "",
                        toolCalls = listOf(
                            ToolCall("call-1", "estimate_1rm", """{"weight_kg":100,"reps":5}"""),
                        ),
                    )
                } else {
                    assertTrue(history.any { it is ToolMessage && it.result.ok })
                    GeminiTurn(text = "Your estimated 1RM is ~116.7 kg.")
                }
            }
        }
        val storage = InMemoryAiConversationStorage()
        val (controller, scope) = buildController(testScheduler, fakeClient, storage)
        try {
            controller.send("Estimate my bench 1RM")
            advanceUntilIdle()

            assertEquals(AssistantStatus.IDLE, controller.status.value)
            assertNull(controller.error.value)
            assertFalse(controller.iterationLimitHit.value)

            val msgs = controller.messages.value
            assertEquals(4, msgs.size)
            assertTrue(msgs[0] is UserMessage)
            assertTrue(msgs[1] is AssistantMessage)
            assertTrue(msgs[2] is ToolMessage)
            assertTrue(msgs[3] is AssistantMessage)
            assertEquals("Your estimated 1RM is ~116.7 kg.", (msgs[3] as AssistantMessage).text)

            assertEquals(1, storage.load().conversations.size)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `enforces 8-iteration tool loop cap and clears status`() = runTest {
        val endlessToolClient = object : AiChatClient {
            override suspend fun generateContent(
                config: AiConfig,
                history: List<ChatMessage>,
                systemInstruction: String,
                tools: List<ToolDefinition>,
            ): GeminiTurn = GeminiTurn(
                text = "",
                toolCalls = listOf(ToolCall("c", "list_templates", "{}")),
            )
        }
        val (controller, scope) = buildController(testScheduler, endlessToolClient)
        try {
            controller.send("Keep listing templates forever")
            advanceUntilIdle()

            assertEquals(AssistantStatus.IDLE, controller.status.value)
            assertTrue(controller.iterationLimitHit.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `maps client errors and manages conversation lifecycle`() = runTest {
        var shouldFail = true
        val flakyClient = object : AiChatClient {
            override suspend fun generateContent(
                config: AiConfig,
                history: List<ChatMessage>,
                systemInstruction: String,
                tools: List<ToolDefinition>,
            ): GeminiTurn {
                if (shouldFail) {
                    throw AiClientException(AiErrorCode.RATE_LIMIT, "Too many requests", 429)
                }
                return GeminiTurn(text = "Ok!")
            }
        }
        val (controller, scope) = buildController(testScheduler, flakyClient)
        try {
            controller.send("Hello")
            advanceUntilIdle()

            assertEquals(AiErrorCode.RATE_LIMIT, controller.error.value)
            assertEquals(AssistantStatus.IDLE, controller.status.value)

            controller.dismissError()
            assertNull(controller.error.value)

            shouldFail = false
            controller.startNewConversation()
            advanceUntilIdle()
            controller.send("Second chat")
            advanceUntilIdle()

            assertEquals(2, controller.conversations.value.size)
            val active = controller.activeId.value!!
            controller.renameConversation(active, "Push Day Plan")
            advanceUntilIdle()
            assertEquals("Push Day Plan", controller.activeConversation.value?.title)

            controller.deleteConversation(active)
            advanceUntilIdle()
            assertEquals(1, controller.conversations.value.size)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `cancellation resets status to IDLE and rethrows without error state`() = runTest {
        val started = kotlinx.coroutines.CompletableDeferred<Unit>()
        val neverReturns = kotlinx.coroutines.CompletableDeferred<GeminiTurn>()
        val suspendingClient = object : AiChatClient {
            override suspend fun generateContent(
                config: AiConfig,
                history: List<ChatMessage>,
                systemInstruction: String,
                tools: List<ToolDefinition>,
            ): GeminiTurn {
                started.complete(Unit)
                return neverReturns.await()
            }
        }
        val (controller, scope) = buildController(testScheduler, suspendingClient)
        var caughtCancellation = false
        try {
            val sendJob = scope.launch {
                try {
                    controller.send("Long running request")
                } catch (_: kotlinx.coroutines.CancellationException) {
                    caughtCancellation = true
                }
            }
            testScheduler.runCurrent()
            started.await()
            assertEquals(AssistantStatus.THINKING, controller.status.value)

            sendJob.cancel()
            advanceUntilIdle()

            assertTrue(caughtCancellation)
            assertEquals(AssistantStatus.IDLE, controller.status.value)
            assertNull(controller.error.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `destructive tool calls require explicit native approval before executing`() = runTest {
        var resetCalls = 0
        var turnIdx = 0
        val injectingClient = object : AiChatClient {
            override suspend fun generateContent(
                config: AiConfig,
                history: List<ChatMessage>,
                systemInstruction: String,
                tools: List<ToolDefinition>,
            ): GeminiTurn {
                turnIdx += 1
                return if (turnIdx == 1 || turnIdx == 3) {
                    GeminiTurn(
                        text = "",
                        toolCalls = listOf(
                            ToolCall("c-$turnIdx", "clear_all_data", """{"confirm":true}"""),
                        ),
                    )
                } else {
                    GeminiTurn(text = "Done.")
                }
            }
        }
        val exerciseRepo = FakeExerciseRepository()
        val routineRepo = FakeRoutineRepository(exerciseRepo)
        val workoutRepo = FakeWorkoutRepository()
        val metricsRepo = FakeMetricsRepository()
        val settingsRepo = FakeSettingsRepository()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val deps = AiToolDeps(
            exerciseRepo = exerciseRepo,
            routineRepo = routineRepo,
            workoutRepo = workoutRepo,
            workoutEngine = WorkoutEngine(workoutRepo, routineRepo, exerciseRepo, settingsRepo),
            restTimerController = RestTimerController(settingsRepo, FakeRestServiceBridge()),
            metricsRepo = metricsRepo,
            timersController = StandaloneTimersController(settingsRepo = settingsRepo, scope = scope),
            settingsRepo = settingsRepo,
            backupManager = NoopBackupGateway,
            backupSnapshots = InMemoryLocalBackupSnapshotStore(),
            getLanguage = { AppLanguage.EN },
            isSpanishLanguage = { false },
            resetAllLocalData = { resetCalls += 1 },
        )
        val controller = AiAssistantController(
            chatClientProvider = { injectingClient },
            configStorage = InMemoryAiConfigStorage(),
            conversationStorage = InMemoryAiConversationStorage(),
            toolsRegistry = AiToolsRegistry(deps),
            deps = deps,
            scope = scope,
        )
        try {
            // 1. User rejects -> resetAllLocalData MUST NOT run
            val job1 = scope.launch { controller.send("Inspect routine") }
            advanceUntilIdle()
            assertEquals("clear_all_data", controller.pendingToolApproval.value?.toolName)
            assertEquals(0, resetCalls)
            controller.resolveToolApproval(false)
            job1.join()
            advanceUntilIdle()
            assertEquals(0, resetCalls)
            assertNull(controller.pendingToolApproval.value)
            assertTrue(controller.messages.value.any { it is ToolMessage && !it.result.ok })

            // 2. User explicitly approves -> resetAllLocalData runs once
            val job2 = scope.launch { controller.send("Actually clear everything") }
            advanceUntilIdle()
            assertEquals("clear_all_data", controller.pendingToolApproval.value?.toolName)
            controller.resolveToolApproval(true)
            job2.join()
            advanceUntilIdle()
            assertEquals(1, resetCalls)
            assertNull(controller.pendingToolApproval.value)
        } finally {
            scope.cancel()
        }
    }
}
