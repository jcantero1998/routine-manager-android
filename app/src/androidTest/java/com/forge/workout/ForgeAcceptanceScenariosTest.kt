package com.forge.workout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.SessionStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ForgeAcceptanceScenariosTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var app: ForgeApplication

    @Before
    fun resetDatabase() {
        runBlocking {
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            app = ctx.applicationContext as ForgeApplication
            val c = app.container
            c.restTimerController.skip()
            c.database.withTransaction {
                c.database.workoutDao().deleteAllSessions()
                c.database.routineDao().deleteAllRoutines()
                c.database.exerciseDao().deleteAll()
                c.database.metricsDao().deleteAllBodyweight()
                c.database.metricsDao().deleteAllMeasurements()
                c.database.mesocycleDao().deleteAll()
            }
            c.settingsRepository.replaceSettings(
                AppSettings(
                    language = AppLanguage.EN,
                    autoRestTimer = true,
                    defaultRestSeconds = 90,
                    warmupScreenEnabled = false,
                    cooldownScreenEnabled = false,
                    soundEnabled = false,
                    vibrationEnabled = false,
                    notificationsEnabled = false,
                )
            )
        }
        composeRule.waitForIdle()
    }

    @Test
    fun scenarioA_exerciseReusedAcrossTwoRoutinesWithIndependentTargets() {
        runBlocking {
            val c = app.container

            val bench = Exercise(
                id = "ex-bench",
                name = "Bench Press",
                kind = ExerciseKind.WEIGHT_REPS,
                muscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS),
                equipment = listOf(Equipment.BARBELL),
                defaultSets = 3,
                defaultWeightKg = 80.0,
                defaultReps = 8,
                defaultRestSeconds = 120,
            )
            c.exerciseRepository.upsert(bench)

            val r1 = Routine(id = "rt-1", name = "Heavy Push", scheduledDays = listOf(1))
            val r2 = Routine(id = "rt-2", name = "Volume Push", scheduledDays = listOf(4))
            c.routineRepository.saveRoutineWithExercises(
                r1,
                listOf(
                    RoutineExercise(
                        id = "rx-1",
                        routineId = r1.id,
                        exerciseId = bench.id,
                        position = 0,
                        targetSets = 3,
                        targetWeightKg = 100.0,
                        targetReps = 6,
                        targetRepsMax = 8,
                        restSeconds = 180,
                    )
                ),
            )
            c.routineRepository.saveRoutineWithExercises(
                r2,
                listOf(
                    RoutineExercise(
                        id = "rx-2",
                        routineId = r2.id,
                        exerciseId = bench.id,
                        position = 0,
                        targetSets = 4,
                        targetWeightKg = 70.0,
                        targetReps = 10,
                        targetRepsMax = 12,
                        restSeconds = 90,
                    )
                ),
            )

            // Edit Routine 1 without affecting Routine 2
            val loadedR1 = c.routineRepository.getWithExercises(r1.id)!!
            c.routineRepository.saveRoutineWithExercises(
                r1,
                listOf(loadedR1.items[0].prescription.copy(targetSets = 5, targetWeightKg = 110.0)),
            )

            val r1After = c.routineRepository.getWithExercises(r1.id)!!
            val r2After = c.routineRepository.getWithExercises(r2.id)!!
            assertEquals(5, r1After.items[0].prescription.targetSets)
            assertEquals(110.0, r1After.items[0].prescription.targetWeightKg!!, 0.01)
            assertEquals(4, r2After.items[0].prescription.targetSets)
            assertEquals(70.0, r2After.items[0].prescription.targetWeightKg!!, 0.01)
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Routines").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Heavy Push").assertIsDisplayed()
        composeRule.onNodeWithText("Volume Push").assertIsDisplayed()
    }

    @Test
    fun scenarioB_completeWorkoutWithRestTimerControlsAndSave() {
        runBlocking {
            val c = app.container
            c.loadStarterCatalog(includeSampleRoutines = true)
            val upper = c.routineRepository.getWithExercises("starter-routine-upper")!!
            c.routineRepository.saveRoutineWithExercises(
                upper.routine.copy(scheduledDays = listOf(1, 2, 3, 4, 5, 6, 7)),
                upper.items.take(2).map { it.prescription.copy(targetSets = 1) },
            )
        }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Start Workout").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("Start Workout").onFirst().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Complete Set 1").fetchSemanticsNodes().isNotEmpty()
        }

        // Tapping the current exercise title opens Technique & info, with a link to the full detail screen
        composeRule.onNodeWithText("Barbell Bench Press").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("View exercise details").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("View exercise details").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Edit exercise").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Complete Set 1").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Complete Set 1").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Rest").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Barbell Row").fetchSemanticsNodes().isNotEmpty()
        }

        // Completing the final set of Exercise 1 automatically advances to Exercise 2 while resting
        composeRule.onNodeWithText("Barbell Row").assertIsDisplayed()
        composeRule.onNodeWithText("Rest").assertIsDisplayed()
        // Expand collapsed rest bar to access controls
        composeRule.onNodeWithText("Rest").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Pause").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Pause").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Rest paused").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Rest paused").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Resume").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Add 15 seconds").performClick()
        composeRule.onNodeWithContentDescription("Remove 15 seconds").performClick()
        composeRule.onNodeWithText("Skip").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Complete Set 1").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Rest").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Rest").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Skip").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Skip").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Finish Workout").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Workout Complete").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Workout Complete").assertIsDisplayed()
        composeRule.onNodeWithText("Save Workout").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Search log...").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Upper Body Strength").fetchSemanticsNodes().size >= 2
        }
        composeRule.onAllNodesWithText("Upper Body Strength").onLast().assertIsDisplayed()

        // Returning to Home after saving must not restore Workout Complete or stay stuck on Progress
        composeRule.onNodeWithContentDescription("Home").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Start Workout").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(composeRule.onAllNodesWithText("Workout Complete").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun scenarioC_interruptedWorkoutRecoversWithoutDataLoss() {
        runBlocking {
            val c = app.container
            c.loadStarterCatalog(includeSampleRoutines = true)
            val started = c.workoutEngine.startFromRoutine("starter-routine-upper")!!
            val firstEntry = started.entries[0]
            val modified = firstEntry.sets[0].copy(weightKg = 87.5, reps = 9)
            c.workoutEngine.updateSet(modified)
            c.workoutEngine.toggleSetCompletion(started.session.id, firstEntry.entry.id, modified.id)

            val recovered = c.workoutRepository.getActiveSession()
            assertNotNull(recovered)
            assertEquals(SessionStatus.IN_PROGRESS, recovered!!.session.status)
            val recoveredSet = recovered.entries[0].sets[0]
            assertTrue(recoveredSet.isCompleted)
            assertEquals(87.5, recoveredSet.weightKg!!, 0.001)
            assertEquals(9, recoveredSet.reps)
        }
    }

    @Test
    fun scenarioD_historyEditAndRepeatCreatesFreshUncompletedSession() {
        val savedSessionId: String = runBlocking {
            val c = app.container
            c.loadStarterCatalog(includeSampleRoutines = true)
            val active = c.workoutEngine.startFromRoutine("starter-routine-upper")!!
            val e0 = active.entries[0]
            val s0 = e0.sets[0].copy(weightKg = 90.0, reps = 8)
            c.workoutEngine.updateSet(s0)
            c.workoutEngine.toggleSetCompletion(active.session.id, e0.entry.id, s0.id)
            c.workoutEngine.finishWorkout(active.session.id)!!.session.id
        }

        runBlocking {
            val c = app.container
            val loaded = c.workoutRepository.getSessionById(savedSessionId)!!
            val s0 = loaded.entries[0].sets[0]
            c.workoutEngine.updateSet(s0.copy(weightKg = 102.5, reps = 7))
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Progress").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Upper Body Strength").fetchSemanticsNodes().size >= 2
        }
        composeRule.onAllNodesWithText("Upper Body Strength").onLast().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("102.5 kg × 7 reps").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("102.5 kg × 7 reps").assertIsDisplayed()
        composeRule.onNodeWithText("Repeat Workout").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Complete Set 1").fetchSemanticsNodes().isNotEmpty()
        }

        val activeAfterRepeat = runBlocking { app.container.workoutRepository.getActiveSession()!! }
        assertEquals(0, activeAfterRepeat.totalCompletedSets)
        assertEquals(102.5, activeAfterRepeat.entries[0].sets[0].weightKg!!, 0.001)
        assertEquals(7, activeAfterRepeat.entries[0].sets[0].reps)
    }

    @Test
    fun scenarioE_offlineCrudAndWorkoutPersistenceWorksLocally() {
        runBlocking {
            val c = app.container
            val ex = Exercise(
                id = "offline-ex",
                name = "Offline Deadlift",
                kind = ExerciseKind.WEIGHT_REPS,
                defaultSets = 2,
                defaultWeightKg = 140.0,
                defaultReps = 5,
            )
            c.exerciseRepository.upsert(ex)
            val rt = Routine(id = "offline-rt", name = "Offline Pull")
            c.routineRepository.saveRoutineWithExercises(
                rt,
                listOf(RoutineExercise("offline-rx", rt.id, ex.id, 0, targetSets = 2, targetWeightKg = 140.0, targetReps = 5)),
            )

            val ses = c.workoutEngine.startFromRoutine(rt.id)!!
            c.workoutEngine.toggleSetCompletion(ses.session.id, ses.entries[0].entry.id, ses.entries[0].sets[0].id)
            val finished = c.workoutEngine.finishWorkout(ses.session.id)!!

            val persisted = c.workoutRepository.getSessionById(finished.session.id)
            assertNotNull(persisted)
            assertEquals("Offline Pull", persisted!!.session.routineNameSnapshot)
            assertFalse(persisted.entries.isEmpty())
        }
    }

    @Test
    fun scenarioF_timersTemplatesGeneratorMesocyclesAndManualLogWorkOffline() {
        composeRule.waitForIdle()

        // 1. Standalone Timers Hub (Stopwatch / Countdown / Tabata)
        composeRule.onNodeWithContentDescription("Timers").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Start Stopwatch").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Countdown").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Start Countdown").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Tabata").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Start Tabata").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Home").fetchSemanticsNodes().isNotEmpty()
        }

        // 2. Apply curated Routine Template
        composeRule.onNodeWithText("Routines").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Routines menu").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Routines menu").performClick()
        composeRule.onAllNodesWithText("Browse Templates").onLast().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Full Body 3-Day").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Full Body 3-Day").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Add Program").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Add Program").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Full Body A").fetchSemanticsNodes().isNotEmpty()
        }

        // 3. Smart Routine Generator (steps 1 -> 6 -> Create Program)
        composeRule.onNodeWithContentDescription("Routines menu").performClick()
        composeRule.onNodeWithText("Smart Generator").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Smart Routine Generator").fetchSemanticsNodes().isNotEmpty()
        }
        repeat(5) {
            composeRule.onNodeWithText("Next").performClick()
            composeRule.waitForIdle()
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Create Program").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Create Program").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Routines menu").fetchSemanticsNodes().isNotEmpty()
        }
        runBlocking {
            val all = app.container.routineRepository.getAllWithExercises()
            assertEquals(4, all.size)
            assertTrue(all.any { it.routine.name == "Upper Body" })
        }

        // 4. Create Mesocycle (Training Block)
        composeRule.onNodeWithContentDescription("Routines menu").performClick()
        composeRule.onNodeWithText("Training Blocks (Mesocycles)").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Create Training Block").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Create Training Block").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Block Name").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Block Name").performTextInput("Strength Block")
        composeRule.onNodeWithText("Save Training Block").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("4 weeks", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Strength Block").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Progress").fetchSemanticsNodes().isNotEmpty()
        }

        // 5. Open Log Past Workout screen from History
        composeRule.onNodeWithText("Progress").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Log past workout").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Log past workout").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Log Past Workout").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Log Past Workout").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
    }
}
