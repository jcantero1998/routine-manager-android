package com.forge.workout

import android.Manifest
import android.graphics.Bitmap
import android.os.Build
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.MesoProgression
import com.forge.workout.domain.model.MesoProgressionMode
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.ThemeMode
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VisualAuditCaptureTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val app: ForgeApplication
        get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ForgeApplication

    private val shotPrefix: String?
        get() = InstrumentationRegistry.getArguments().getString("shotPrefix")?.takeIf { it.isNotBlank() }

    private val shotDir: File by lazy {
        val base = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir("shots")
            ?: File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "shots")
        base.apply { mkdirs() }
    }

    @Before
    fun seedRichAuditState() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(
                instrumentation.targetContext.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        runBlocking {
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
                    themeMode = ThemeMode.SYSTEM,
                    weightUnit = WeightUnit.KG,
                    autoRestTimer = true,
                    warmupScreenEnabled = false,
                    cooldownScreenEnabled = true,
                )
            )
            c.loadStarterCatalog(includeSampleRoutines = true)
            c.mesocycleRepository.upsert(
                Mesocycle(
                    id = "audit-meso-1",
                    name = "Strength Block I",
                    notes = "4-week progressive block with Week 4 deload",
                    startDate = System.currentTimeMillis(),
                    weekCount = 4,
                    baseWeek = List(7) { "starter-routine-upper" },
                    progression = MesoProgression(
                        mode = MesoProgressionMode.PERCENT,
                        perWeek = 2.5,
                        deloadWeeks = listOf(3),
                        deloadFactorPct = 60,
                    ),
                )
            )

            val now = System.currentTimeMillis()
            val dayMs = 24L * 60L * 60L * 1000L

            // 4 multi-week completed sessions with progressive bench/squat weights
            val specs = listOf(
                Triple(18L, "starter-routine-upper", 70.0),
                Triple(12L, "starter-routine-lower", 90.0),
                Triple(6L, "starter-routine-upper", 77.5),
                Triple(1L, "starter-routine-upper", 82.5),
            )
            specs.forEachIndexed { i, (daysAgo, routineId, weightKg) ->
                val sessionId = "audit-hist-${i + 1}"
                val startMs = now - daysAgo * dayMs - 55L * 60L * 1000L
                val endMs = now - daysAgo * dayMs
                val isUpper = routineId == "starter-routine-upper"
                val entryId = "audit-entry-${i + 1}"
                val exId = if (isUpper) "starter-bench-press" else "starter-back-squat"
                val exName = if (isUpper) "Barbell Bench Press" else "Barbell Back Squat"
                val rowEntryId = "audit-entry-${i + 1}-b"

                val primarySets = (0 until 3).map { s ->
                    LoggedSet(
                        id = "$entryId-s$s",
                        sessionEntryId = entryId,
                        position = s,
                        setType = SetType.WORKING,
                        weightKg = weightKg,
                        reps = if (isUpper) 8 else 6,
                        rir = 2,
                        targetWeightKg = weightKg - 2.5,
                        targetReps = if (isUpper) 6 else 5,
                        targetRepsMax = if (isUpper) 8 else 6,
                        completedAt = startMs + (s + 1) * 300_000L,
                    )
                }

                val secondaryId = if (isUpper) "starter-barbell-row" else "starter-rdl"
                val secondaryName = if (isUpper) "Barbell Row" else "Romanian Deadlift"
                val secondarySets = (0 until 3).map { s ->
                    LoggedSet(
                        id = "$rowEntryId-s$s",
                        sessionEntryId = rowEntryId,
                        position = s,
                        setType = SetType.WORKING,
                        weightKg = if (isUpper) 60.0 + i * 2.5 else 80.0,
                        reps = 10,
                        rir = 2,
                        completedAt = startMs + 1_200_000L + s * 240_000L,
                    )
                }

                val session = WorkoutSession(
                    id = sessionId,
                    routineId = routineId,
                    routineNameSnapshot = if (isUpper) "Upper Body Strength" else "Lower Body & Core",
                    status = SessionStatus.COMPLETED,
                    startedAt = startMs,
                    endedAt = endMs,
                    notes = if (i == 3) "Strong bar speed, paused final rep." else "",
                    createdAt = startMs,
                    updatedAt = endMs,
                )
                val entryA = SessionEntry(
                    id = entryId,
                    sessionId = sessionId,
                    exerciseId = exId,
                    position = 0,
                    exerciseNameSnapshot = exName,
                    exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                    weightCountModeSnapshot = WeightCountMode.TOTAL,
                    weightIncludesBarSnapshot = true,
                    barWeightKgSnapshot = 20.0,
                    defaultRestSecondsSnapshot = 120,
                    targetSummarySnapshot = if (isUpper) "3 sets · 6–8 reps" else "3 sets · 5–6 reps",
                )
                val entryB = SessionEntry(
                    id = rowEntryId,
                    sessionId = sessionId,
                    exerciseId = secondaryId,
                    position = 1,
                    exerciseNameSnapshot = secondaryName,
                    exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                    defaultRestSecondsSnapshot = 90,
                    targetSummarySnapshot = "3 sets · 8–10 reps",
                )
                c.workoutRepository.saveFullSession(
                    WorkoutSessionWithDetails(
                        session = session,
                        entries = listOf(
                            SessionEntryWithSets(entryA, primarySets),
                            SessionEntryWithSets(entryB, secondarySets),
                        ),
                    )
                )
            }

            // Bodyweight & Measurements for Body Metrics tab
            listOf(
                20L to 79.4,
                13L to 78.9,
                7L to 78.6,
                1L to 78.2,
            ).forEachIndexed { idx, (daysAgo, kg) ->
                c.metricsRepository.upsertBodyweight(
                    BodyweightEntry(
                        id = "audit-bw-$idx",
                        takenAt = now - daysAgo * dayMs,
                        weightKg = kg,
                        notes = if (idx == 3) "Morning fasted weigh-in" else "",
                    )
                )
            }
            c.metricsRepository.upsertMeasurement(
                BodyMeasurementEntry(
                    id = "audit-meas-1",
                    takenAt = now - 14L * dayMs,
                    chestCm = 103.5,
                    waistCm = 82.0,
                    leftArmCm = 36.2,
                    rightArmCm = 36.5,
                    leftThighCm = 57.0,
                    rightThighCm = 57.2,
                )
            )
            c.metricsRepository.upsertMeasurement(
                BodyMeasurementEntry(
                    id = "audit-meas-2",
                    takenAt = now - 1L * dayMs,
                    chestCm = 104.2,
                    waistCm = 81.2,
                    leftArmCm = 36.6,
                    rightArmCm = 36.9,
                    leftThighCm = 57.5,
                    rightThighCm = 57.7,
                    notes = "Leaner waist, arms up",
                )
            )
        }
    }

    @Test
    fun walkthroughAllScreensAndCaptureIfConfigured(): Unit {
        // Wait for Home screen to reflect starter routines and seeded history (and ensure no recovery dialog remains)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Home").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Start Workout").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Unfinished Workout Found").fetchSemanticsNodes().isEmpty()
        }
        capture("01_home")

        // 02 Settings
        composeRule.onNodeWithContentDescription("Settings").performClick()
        waitForText("UNITS & EQUIPMENT")
        capture("02_settings")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForText("Home")

        // 19 Timers Hub
        composeRule.onNodeWithContentDescription("Timers").performClick()
        waitForText("Start Stopwatch")
        composeRule.onNodeWithText("Countdown").performClick()
        waitForText("Start Countdown")
        capture("19_timers")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForText("Home")

        // 03 Routines Tab
        composeRule.onNodeWithText("Routines").performClick()
        waitForText("Upper Body Strength")
        capture("03_routines")

        // 04 Exercises Tab
        composeRule.onNodeWithText("Exercises").performClick()
        waitForText("Barbell Bench Press")
        capture("04_exercises")

        // 05 Exercise Detail
        composeRule.onAllNodesWithText("Barbell Bench Press").onFirst().performClick()
        waitForContentDescription("Edit exercise")
        capture("05_exercise_detail")

        // 06 Exercise Edit
        composeRule.onNodeWithContentDescription("Edit exercise").performClick()
        waitForText("Save Changes")
        capture("06_exercise_edit")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForContentDescription("Edit exercise")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForText("Barbell Bench Press")

        // 07 Routine Detail (capture Templates, Generator & Mesocycles first from Routines tab)
        composeRule.onNodeWithText("Routines").performClick()
        waitForText("Upper Body Strength")

        // 20 Routine Templates
        composeRule.onNodeWithContentDescription("Routines menu").performClick()
        composeRule.onNodeWithText("Browse Templates").performClick()
        waitForText("Full Body 3-Day")
        capture("20_templates")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForText("Upper Body Strength")

        // 21 Smart Generator
        composeRule.onNodeWithContentDescription("Routines menu").performClick()
        composeRule.onNodeWithText("Smart Generator").performClick()
        waitForText("Smart Routine Generator")
        capture("21_generator")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForText("Upper Body Strength")

        // 22 Mesocycles (Detail with Adherence & Week Grid)
        composeRule.onNodeWithContentDescription("Routines menu").performClick()
        composeRule.onNodeWithText("Training Blocks (Mesocycles)").performClick()
        waitForText("Strength Block I")
        composeRule.onNodeWithText("Strength Block I").performClick()
        waitForText("Adherence")
        capture("22_mesocycles")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForText("Strength Block I")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForText("Upper Body Strength")

        composeRule.onAllNodesWithText("Upper Body Strength").onFirst().performClick()
        waitForText("Start Workout")
        capture("07_routine_detail")

        // 08 Routine Builder
        composeRule.onNodeWithContentDescription("Edit routine").performClick()
        waitForText("Edit Routine")
        capture("08_routine_builder")

        // 09 Prescription Sheet
        composeRule.onAllNodesWithContentDescription("Configure targets").onFirst().performClick()
        waitForText("Save Prescription")
        capture("09_prescription_sheet")
        pressBackKey()
        waitUntilGone("Save Prescription")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForText("Start Workout")

        // 10 Active Workout
        composeRule.onNodeWithText("Start Workout").performClick()
        waitForText("Complete Set 1")
        capture("10_active_workout")

        // 11 Active Workout + Rest Timer
        composeRule.onNodeWithText("Complete Set 1").performClick()
        waitForText("Rest")
        capture("11_active_workout_rest")

        // 12 Set Details Sheet
        composeRule.onNodeWithText("Rest").performClick()
        waitForText("Skip")
        composeRule.onNodeWithText("Skip").performClick()
        waitUntilGone("Rest")
        composeRule.onAllNodesWithContentDescription("Set options").onFirst().performClick()
        waitForText("Set 1 Options")
        capture("12_set_details_sheet")
        pressBackKey()
        waitUntilGone("Set 1 Options")

        // 24 Plate Calculator Sheet
        composeRule.onAllNodesWithContentDescription("Plate calculator").onFirst().performClick()
        waitForText("Plate Calculator")
        capture("24_plate_calc")
        pressBackKey()
        waitUntilGone("Plate Calculator")

        // 25 Hands-Free Overlay
        composeRule.onNodeWithContentDescription("Workout menu").performClick()
        composeRule.onNodeWithText("Hands-Free Mode").performClick()
        waitForContentDescription("Exit hands-free")
        capture("25_hands_free")
        composeRule.onNodeWithContentDescription("Exit hands-free").performClick()
        waitForText("Finish")

        // 13 Workout Summary
        composeRule.onNodeWithText("Finish").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Finish Workout?").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText("Workout Complete").fetchSemanticsNodes().isNotEmpty()
        }
        if (composeRule.onAllNodesWithText("Finish Workout?").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("Finish Workout").performClick()
        }
        waitForText("Workout Complete")
        capture("13_workout_summary")

        // 14 Progress -> History Segment
        composeRule.onNodeWithText("Save Workout").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Search log...").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Upper Body Strength").fetchSemanticsNodes().size >= 2
        }
        capture("14_progress_history")

        // 15 Session Detail
        composeRule.onAllNodesWithText("Upper Body Strength").onLast().performClick()
        waitForText("Repeat Workout")
        capture("15_session_detail")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForText("Search log...")

        // 23 Log Past Workout
        composeRule.onNodeWithContentDescription("Log past workout").performClick()
        waitForText("Log Past Workout")
        capture("23_log_past")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForText("Search log...")

        // 16 Progress -> Trends Segment
        composeRule.onNodeWithText("Trends").performClick()
        waitForText("WORKOUTS")
        composeRule.waitForIdle()
        capture("16_progress_trends")

        // 17 Exercise Progress Chart
        repeat(6) {
            if (composeRule.onAllNodesWithText("Barbell Bench Press").fetchSemanticsNodes().isEmpty()) {
                composeRule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
                composeRule.waitForIdle()
            }
        }
        composeRule.onAllNodesWithText("Barbell Bench Press").onFirst().performClick()
        waitForText("All-Time Best (", substring = true)
        capture("17_progress_exercise_chart")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForText("Body")

        // 18 Progress -> Body Segment
        composeRule.onNodeWithText("Body").performClick()
        waitForText("Latest Weigh-in")
        capture("18_progress_body")
        composeRule.onNodeWithText("Latest Weigh-in").assertIsDisplayed()
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitUntilGone(text: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun waitForContentDescription(desc: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun pressBackKey() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
    }

    private fun capture(name: String) {
        composeRule.waitForIdle()
        val prefix = shotPrefix ?: return
        Thread.sleep(300)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val file = File(shotDir, "${prefix}_${name}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
    }
}
