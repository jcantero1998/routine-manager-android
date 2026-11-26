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
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.timer.CountdownPhase
import com.forge.workout.domain.timer.StandaloneTimersController
import com.forge.workout.domain.timer.StopwatchPhase
import com.forge.workout.domain.workout.RestTimerController
import com.forge.workout.domain.workout.WorkoutEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AiToolsTest {

    private class FakeBackupGateway(
        private val exerciseRepo: FakeExerciseRepository,
        private val routineRepo: FakeRoutineRepository,
        private val settingsRepo: FakeSettingsRepository,
    ) : ForgeBackupGateway {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        var resetCalls = 0

        override suspend fun exportJson(): String {
            val exercises = exerciseRepo.getAll()
            val allRoutines = routineRepo.getAllWithExercises()
            val payload = ForgeBackupPayload(
                settings = settingsRepo.getSettings(),
                exercises = exercises,
                routines = allRoutines.map { it.routine },
                routineExercises = allRoutines.flatMap { it.items.map { item -> item.prescription } },
            )
            return json.encodeToString(payload)
        }

        override fun parseBackup(rawJson: String): Result<ForgeBackupPayload> = runCatching {
            val parsed = json.decodeFromString<ForgeBackupPayload>(rawJson)
            require(parsed.format == ForgeBackupPayload.FORMAT_ID)
            parsed
        }

        override suspend fun restoreBackup(payload: ForgeBackupPayload, mode: ImportMode): RestoreResult {
            if (mode == ImportMode.REPLACE_ALL) {
                routineRepo.getAllWithExercises().forEach { routineRepo.deleteRoutine(it.routine.id) }
                exerciseRepo.getAll().forEach { exerciseRepo.deleteExercise(it.id) }
                settingsRepo.replaceSettings(payload.settings)
            }
            exerciseRepo.upsertAll(payload.exercises)
            val grouped = payload.routineExercises.groupBy { it.routineId }
            payload.routines.forEach { r ->
                routineRepo.saveRoutineWithExercises(r, grouped[r.id].orEmpty())
            }
            return RestoreResult(
                exercisesAdded = payload.exercises.size,
                routinesAdded = payload.routines.size,
                sessionsAdded = 0,
                mesocyclesAdded = 0,
                bodyweightAdded = 0,
                measurementsAdded = 0,
            )
        }

        override suspend fun resetAllLocalData() {
            resetCalls += 1
            routineRepo.getAllWithExercises().forEach { routineRepo.deleteRoutine(it.routine.id) }
            exerciseRepo.getAll().forEach { exerciseRepo.deleteExercise(it.id) }
            settingsRepo.replaceSettings(AppSettings())
        }
    }

    private data class Harness(
        val exerciseRepo: FakeExerciseRepository,
        val routineRepo: FakeRoutineRepository,
        val workoutRepo: FakeWorkoutRepository,
        val metricsRepo: FakeMetricsRepository,
        val settingsRepo: FakeSettingsRepository,
        val timersController: StandaloneTimersController,
        val backupSnapshots: InMemoryLocalBackupSnapshotStore,
        val navigated: MutableList<String>,
        var conversationsCleared: Int,
        val registry: AiToolsRegistry,
        val scope: CoroutineScope,
    )

    private fun buildHarness(scheduler: kotlinx.coroutines.test.TestCoroutineScheduler): Harness {
        val exerciseRepo = FakeExerciseRepository()
        val routineRepo = FakeRoutineRepository(exerciseRepo)
        val workoutRepo = FakeWorkoutRepository()
        val metricsRepo = FakeMetricsRepository()
        val settingsRepo = FakeSettingsRepository()
        val restTimer = RestTimerController(settingsRepo, FakeRestServiceBridge())
        val workoutEngine = WorkoutEngine(workoutRepo, routineRepo, exerciseRepo, settingsRepo)
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(scheduler))
        val timers = StandaloneTimersController(settingsRepo = settingsRepo, scope = scope)
        val backupGateway = FakeBackupGateway(exerciseRepo, routineRepo, settingsRepo)
        val snapshots = InMemoryLocalBackupSnapshotStore()
        val navigated = mutableListOf<String>()
        var cleared = 0
        lateinit var harness: Harness
        val deps = AiToolDeps(
            exerciseRepo = exerciseRepo,
            routineRepo = routineRepo,
            workoutRepo = workoutRepo,
            workoutEngine = workoutEngine,
            restTimerController = restTimer,
            metricsRepo = metricsRepo,
            timersController = timers,
            settingsRepo = settingsRepo,
            backupManager = backupGateway,
            backupSnapshots = snapshots,
            onNavigate = { navigated.add(it) },
            onClearConversations = { harness.conversationsCleared += 1 },
            getLanguage = { AppLanguage.EN },
            isSpanishLanguage = { false },
            resetAllLocalData = { backupGateway.resetAllLocalData() },
        )
        harness = Harness(
            exerciseRepo = exerciseRepo,
            routineRepo = routineRepo,
            workoutRepo = workoutRepo,
            metricsRepo = metricsRepo,
            settingsRepo = settingsRepo,
            timersController = timers,
            backupSnapshots = snapshots,
            navigated = navigated,
            conversationsCleared = cleared,
            registry = AiToolsRegistry(deps),
            scope = scope,
        )
        return harness
    }

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `registry exposes exactly 55 unique tools`() = runTest {
        val h = buildHarness(testScheduler)
        try {
            val tools = h.registry.list()
            assertEquals(55, tools.size)
            assertEquals(55, tools.map { it.name }.toSet().size)
        } finally {
            h.scope.cancel()
        }
    }

    @Test
    fun `read and math tools work cleanly`() = runTest {
        val h = buildHarness(testScheduler)
        try {
            val oneRm = h.registry.execute("estimate_1rm", """{"weight_kg":100,"reps":5}""")
            assertTrue(oneRm.ok)
            val data = json.parseToJsonElement(oneRm.dataJson!!).jsonObject
            assertTrue((data["averageKg"]?.jsonPrimitive?.doubleOrNull ?: 0.0) > 110.0)
            assertTrue((data["epleyKg"]?.jsonPrimitive?.doubleOrNull ?: 0.0) > 110.0)

            val tpl = h.registry.execute("list_templates", "{}")
            assertTrue(tpl.ok)
            assertTrue(json.parseToJsonElement(tpl.dataJson!!).jsonObject["templates"]!!.jsonArray.isNotEmpty())
        } finally {
            h.scope.cancel()
        }
    }

    @Test
    fun `routine and exercise CRUD tools convert weekdays and enforce confirm gates`() = runTest {
        val h = buildHarness(testScheduler)
        try {
            val exRes = h.registry.execute(
                "create_exercise",
                """{"name":"Bench Press","kind":"weight_reps","muscle_groups":["chest"],"equipment":["barbell"],"target_sets":3,"target_reps":8,"target_weight_kg":80}""",
            )
            assertTrue(exRes.error, exRes.ok)
            val exId = json.parseToJsonElement(exRes.dataJson!!).jsonObject["id"]!!.jsonPrimitive.content

            // PWA day 0 = Sunday -> Forge ISO 7; PWA day 1 = Monday -> ISO 1
            val rtRes = h.registry.execute(
                "create_routine",
                """{"name":"Push A","scheduled_days":[0,1],"exercise_names":["Bench Press"]}""",
            )
            assertTrue(rtRes.error, rtRes.ok)
            val rtId = json.parseToJsonElement(rtRes.dataJson!!).jsonObject["id"]!!.jsonPrimitive.content
            val stored = h.routineRepo.getWithExercises(rtId)!!
            assertEquals(listOf(1, 7), stored.routine.scheduledDays)
            assertEquals(1, stored.items.size)

            // Destructive gates
            val delUnconfirmed = h.registry.execute("delete_routine", """{"routine_id":"$rtId","confirm":false}""")
            assertFalse(delUnconfirmed.ok)
            assertNotNull(h.routineRepo.getWithExercises(rtId))

            val delConfirmed = h.registry.execute("delete_routine", """{"routine_id":"$rtId","confirm":true}""")
            assertTrue(delConfirmed.ok)
            assertEquals(null, h.routineRepo.getWithExercises(rtId))

            assertFalse(h.registry.execute("delete_exercise", """{"exercise_id":"$exId","confirm":false}""").ok)
            assertTrue(h.registry.execute("delete_exercise", """{"exercise_id":"$exId","confirm":true}""").ok)
        } finally {
            h.scope.cancel()
        }
    }

    @Test
    fun `workout lifecycle, timers, settings, bodyweight, backup and clear_all_data tools execute properly`() = runTest {
        val h = buildHarness(testScheduler)
        try {
            // Seed exercise & routine
            val seedExRes = h.registry.execute(
                "create_exercise",
                """{"name":"Squat","kind":"weight_reps","muscle_groups":["quads"],"equipment":["barbell"],"target_sets":2,"target_reps":5,"target_weight_kg":100}""",
            )
            assertTrue(seedExRes.error, seedExRes.ok)
            val seedRtRes = h.registry.execute(
                "create_routine",
                """{"name":"Legs","scheduled_days":[2],"exercise_names":["Squat"]}""",
            )
            assertTrue(seedRtRes.error, seedRtRes.ok)

            val startRes = h.registry.execute("start_workout", """{"routine_name":"Legs"}""")
            assertTrue(startRes.error, startRes.ok)
            assertTrue("workout_active" in h.navigated)

            val logRes = h.registry.execute("log_set", """{"exercise_name":"Squat","set_index":0,"weight_kg":102.5,"reps":5}""")
            assertTrue(logRes.error, logRes.ok)

            val finishRes = h.registry.execute("finish_workout", "{}")
            assertTrue(finishRes.error, finishRes.ok)
            val sessionsRes = h.registry.execute("get_recent_sessions", """{"limit":5}""")
            assertTrue(sessionsRes.ok)
            assertEquals(1, json.parseToJsonElement(sessionsRes.dataJson!!).jsonObject["count"]!!.jsonPrimitive.intOrNull)

            // Stopwatch & Countdown
            assertTrue(h.registry.execute("start_stopwatch", "{}").ok)
            assertEquals(StopwatchPhase.RUNNING, h.timersController.uiState.value.stopwatch.phase)
            assertTrue(h.registry.execute("start_countdown", """{"seconds":45}""").ok)
            assertEquals(CountdownPhase.RUNNING, h.timersController.uiState.value.countdown.phase)

            // Settings + bodyweight
            assertTrue(h.registry.execute("update_settings", """{"weight_unit":"lb","default_rest_seconds":120}""").ok)
            val updatedSettings = h.settingsRepo.getSettings()
            assertEquals(WeightUnit.LB, updatedSettings.weightUnit)
            assertEquals(120, updatedSettings.defaultRestSeconds)

            val bwRes = h.registry.execute("log_bodyweight", """{"weight_kg":78.4,"note":"morning"}""")
            assertTrue(bwRes.ok)
            assertEquals(1, h.metricsRepo.observeBodyweight().first().size)

            // Backup & restore
            val bakRes = h.registry.execute("create_backup", "{}")
            assertTrue(bakRes.ok)
            val key = json.parseToJsonElement(bakRes.dataJson!!).jsonObject["key"]!!.jsonPrimitive.content

            // Mutate then restore from backup
            h.registry.execute("create_routine", """{"name":"Temp","scheduled_days":[3]}""")
            assertEquals(2, h.routineRepo.getAllWithExercises().size)
            assertFalse(h.registry.execute("restore_backup", """{"key":"$key","confirm":false}""").ok)
            val restRes = h.registry.execute("restore_backup", """{"key":"$key","confirm":true}""")
            assertTrue(restRes.error, restRes.ok)
            assertEquals(1, h.routineRepo.getAllWithExercises().size)

            // Navigate & clear_all_data
            assertTrue(h.registry.execute("navigate", """{"target":"routines"}""").ok)
            assertEquals("routines", h.navigated.last())

            assertFalse(h.registry.execute("clear_all_data", """{"confirm":false}""").ok)
            assertTrue(h.registry.execute("clear_all_data", """{"confirm":true}""").ok)
            assertEquals(1, h.conversationsCleared)
            assertEquals("dashboard", h.navigated.last())
        } finally {
            h.scope.cancel()
        }
    }
}
