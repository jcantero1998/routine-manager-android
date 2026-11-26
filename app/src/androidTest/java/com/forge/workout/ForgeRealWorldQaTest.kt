package com.forge.workout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.withTransaction
import androidx.test.espresso.Espresso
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
import com.forge.workout.domain.model.WeightUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ForgeRealWorldQaTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var app: ForgeApplication

    @Before
    fun cleanState() {
        runBlocking {
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            app = ctx.applicationContext as ForgeApplication
            val c = app.container
            c.autoWorkoutRunner.stop(clearRest = true)
            c.restTimerController.skip()
            c.standaloneTimersController.stopAll()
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
                ),
            )
        }
        composeRule.waitForIdle()
    }

    @Test
    fun scenarioA_createAndDuplicateUnilateralExerciseViaUiPersistsToRoom() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Exercises").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Exercises").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("New Exercise").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("New Exercise").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Exercise Name *").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Exercise Name *").performTextInput("Single-Arm Cable Fly")
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Advanced Options").performScrollTo().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Unilateral Exercise").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Unilateral Exercise").performScrollTo()
        composeRule.onAllNodes(isToggleable()).onFirst().performClick()

        composeRule.onNodeWithText("Create Exercise").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Single-Arm Cable Fly").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Single-Arm Cable Fly").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("More options").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("More options").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Duplicate").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Duplicate").performClick()

        composeRule.waitUntil(5_000) {
            runBlocking { app.container.exerciseRepository.getAll().size >= 2 }
        }
        runBlocking {
            val all = app.container.exerciseRepository.getAll()
            assertEquals(2, all.size)
            assertTrue(all.any { it.name == "Single-Arm Cable Fly" && it.unilateral })
            assertTrue(all.any { it.name.contains("Copy") && it.unilateral })
        }
    }

    @Test
    fun scenarioB_createTwoRoutinesReusingExerciseWithIndependentTargetsViaUi() {
        runBlocking {
            app.container.exerciseRepository.upsert(
                Exercise(
                    id = "ex-bench",
                    name = "Bench Press",
                    kind = ExerciseKind.WEIGHT_REPS,
                    muscleGroups = listOf(MuscleGroup.CHEST),
                    equipment = listOf(Equipment.BARBELL),
                    defaultSets = 3,
                    defaultWeightKg = 60.0,
                    defaultReps = 8,
                ),
            )
        }

        fun createRoutineViaUi(name: String, weightText: String) {
            composeRule.onNodeWithContentDescription("Routines").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithContentDescription("New Routine").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithContentDescription("New Routine").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("Routine Name *").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Routine Name *").performTextInput(name)
            Espresso.closeSoftKeyboard()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Add Exercises").performScrollTo().performClick()

            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("Bench Press").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onAllNodesWithText("Bench Press").onLast().performClick()
            composeRule.onNodeWithText("Add 1 Selected").performClick()

            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithContentDescription("Configure targets").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithContentDescription("Configure targets").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("Weight (kg)").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Weight (kg)").performTextReplacement(weightText)
            Espresso.closeSoftKeyboard()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Save Prescription").performScrollTo().performClick()

            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("Create Routine").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Create Routine").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty()
            }
            // New Routine navigates to RoutineDetailScreen; navigate Back to Routines tab
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithContentDescription("Back").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithContentDescription("Back").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithContentDescription("Routines").fetchSemanticsNodes().isNotEmpty()
            }
        }

        createRoutineViaUi("Strength Day", "105")
        createRoutineViaUi("Hypertrophy Day", "75")

        // Edit Strength Day -> 110 and ensure Hypertrophy Day stays 75
        composeRule.onAllNodesWithContentDescription("Routine actions").onFirst().performClick()
        composeRule.onNodeWithText("Edit").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Configure targets").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Configure targets").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Weight (kg)").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Weight (kg)").performTextReplacement("110")
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Save Prescription").performScrollTo().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Save Routine").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Save Routine").performClick()

        composeRule.waitUntil(5_000) {
            runBlocking {
                val rts = app.container.routineRepository.getAllWithExercises()
                val s = rts.firstOrNull { it.routine.name == "Strength Day" }
                s?.items?.firstOrNull()?.prescription?.targetWeightKg == 110.0
            }
        }
        runBlocking {
            val rts = app.container.routineRepository.getAllWithExercises()
            val strength = rts.first { it.routine.name == "Strength Day" }
            val hyper = rts.first { it.routine.name == "Hypertrophy Day" }
            assertEquals(110.0, strength.items.single().prescription.targetWeightKg!!, 0.01)
            assertEquals(75.0, hyper.items.single().prescription.targetWeightKg!!, 0.01)
        }
    }

    @Test
    fun scenarioC_typeFocusedWeightRepsAndTapCompleteSetDirectlyPersistsWithoutLoss() {
        runBlocking {
            val c = app.container
            val bench = Exercise(
                id = "ex-bench-live",
                name = "Bench Press",
                kind = ExerciseKind.WEIGHT_REPS,
                muscleGroups = listOf(MuscleGroup.CHEST),
                equipment = listOf(Equipment.BARBELL),
            )
            c.exerciseRepository.upsert(bench)
            val rt = Routine(id = "rt-live", name = "Quick Push", scheduledDays = listOf(1, 2, 3, 4, 5, 6, 7))
            c.routineRepository.saveRoutineWithExercises(
                rt,
                listOf(
                    RoutineExercise(
                        id = "rx-live",
                        routineId = rt.id,
                        exerciseId = bench.id,
                        position = 0,
                        targetSets = 1,
                        targetWeightKg = 80.0,
                        targetReps = 8,
                        restSeconds = 90,
                    ),
                ),
            )
        }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Start Workout").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Start Workout").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("WEIGHT (KG) input").fetchSemanticsNodes().isNotEmpty()
        }

        // Type weight and reps cleanly and tap Complete set immediately without dismissing focus/keyboard
        composeRule.onNodeWithContentDescription("WEIGHT (KG) input").performTextReplacement("92.5")
        composeRule.onNodeWithContentDescription("REPS input").performTextReplacement("6")
        composeRule.onNodeWithContentDescription("Complete set").performClick()

        composeRule.waitUntil(5_000) {
            runBlocking {
                val active = app.container.workoutRepository.getActiveSession()
                val s = active?.entries?.firstOrNull()?.sets?.firstOrNull()
                val rest = app.container.settingsRepository.getRestTimerState()
                s?.isCompleted == true && s.weightKg == 92.5 && s.reps == 6 && rest.isActive
            }
        }
        runBlocking {
            val rest = app.container.settingsRepository.getRestTimerState()
            assertTrue(rest.isActive)
        }

        // Finish and save workout
        composeRule.onNodeWithText("Finish").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Save Workout").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Save Workout").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Progress").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Progress").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Quick Push").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("Quick Push").onFirst().assertIsDisplayed()

        runBlocking {
            val completed = app.container.workoutRepository.getCompletedSessions()
            assertEquals(1, completed.size)
            val savedSet = completed.single().entries.single().sets.single()
            assertEquals(92.5, savedSet.weightKg!!, 0.001)
            assertEquals(6, savedSet.reps)
            assertNotNull(savedSet.completedAt)
        }
    }

    @Test
    fun scenarioEF_bodyMetricsLoggingSettingsSwitchAndEmptyIcsExportGuard() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Progress").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Progress").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Body").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Body").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Log Weight").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Log Weight").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Save Weight").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("81.4")
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Save Weight").performClick()

        composeRule.waitUntil(5_000) {
            runBlocking { app.container.metricsRepository.getAllBodyweight().isNotEmpty() }
        }
        runBlocking {
            val entries = app.container.metricsRepository.getAllBodyweight()
            assertEquals(81.4, entries.single().weightKg, 0.01)
        }

        // Open Home -> Settings
        composeRule.onNodeWithContentDescription("Home").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Settings").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Settings").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(WeightUnit.LB.displayName).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(WeightUnit.LB.displayName).performClick()
        composeRule.waitUntil(5_000) {
            runBlocking { app.container.settingsRepository.getSettings().weightUnit == WeightUnit.LB }
        }
        composeRule.onNodeWithText(WeightUnit.KG.displayName).performClick()
        composeRule.waitUntil(5_000) {
            runBlocking { app.container.settingsRepository.getSettings().weightUnit == WeightUnit.KG }
        }

        // Tap Export Schedule (.ics) with 0 scheduled routines -> friendly snackbar guard
        composeRule.onNodeWithText("Export Schedule (.ics)").performScrollTo().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("No active scheduled routines to export.").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("No active scheduled routines to export.").assertIsDisplayed()
    }
}
