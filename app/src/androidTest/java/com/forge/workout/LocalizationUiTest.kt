package com.forge.workout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalizationUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var app: ForgeApplication

    @Before
    fun resetToSpanish() {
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
                    language = AppLanguage.ES,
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
    fun spanishLanguage_rendersLocalizedChromeScreensAndActiveWorkout() {
        runBlocking {
            val c = app.container
            val bench = Exercise(
                id = "ex-es-bench",
                name = "Press de Banca",
                kind = ExerciseKind.WEIGHT_REPS,
                muscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS),
                equipment = listOf(Equipment.BARBELL),
                defaultSets = 3,
                defaultWeightKg = 80.0,
                defaultReps = 8,
                defaultRestSeconds = 90,
            )
            c.exerciseRepository.upsert(bench)
            val routine = Routine(id = "rt-es-push", name = "Empuje Pesado", scheduledDays = listOf(1, 2, 3, 4, 5, 6, 7))
            c.routineRepository.saveRoutineWithExercises(
                routine,
                listOf(
                    RoutineExercise(
                        id = "rx-es-1",
                        routineId = routine.id,
                        exerciseId = bench.id,
                        position = 0,
                        targetSets = 3,
                        targetWeightKg = 80.0,
                        targetReps = 8,
                        restSeconds = 90,
                    ),
                ),
            )
        }
        composeRule.waitForIdle()

        // Home & bottom navigation in Spanish
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Iniciar entreno").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("Inicio").onFirst().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Rutinas").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Ejercicios").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Progreso").assertIsDisplayed()

        // Timers hub in Spanish
        composeRule.onNodeWithContentDescription("Temporizadores").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Cronómetro").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Cronómetro").assertIsDisplayed()
        composeRule.onNodeWithText("Cuenta atrás").assertIsDisplayed()
        composeRule.onNodeWithText("Tabata").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Atrás").performClick()

        // Routines tab in Spanish
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Rutinas").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Rutinas").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Nueva rutina").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Nueva rutina").assertIsDisplayed()

        // Exercises tab in Spanish
        composeRule.onNodeWithContentDescription("Ejercicios").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Nuevo ejercicio").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Nuevo ejercicio").assertIsDisplayed()
        composeRule.onNodeWithText("Pecho, Tríceps · Barra").assertIsDisplayed()

        // Progress tab in Spanish
        composeRule.onNodeWithContentDescription("Progreso").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Tendencias").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Historial").assertIsDisplayed()
        composeRule.onNodeWithText("Tendencias").assertIsDisplayed()
        composeRule.onNodeWithText("Cuerpo").assertIsDisplayed()

        // Return to Home and start workout in Spanish
        composeRule.onNodeWithContentDescription("Inicio").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Iniciar entreno").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Iniciar entreno").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Finalizar").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Finalizar").assertIsDisplayed()
        composeRule.onNodeWithText("3 series · 8 reps · 80 kg").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Añadir serie").assertIsDisplayed()
        composeRule.onNodeWithText("Completar serie 1").assertIsDisplayed()

        // Verify ModalBottomSheet subcomposition also renders in Spanish
        composeRule.onAllNodesWithContentDescription("Calculadora de discos").onFirst().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Peso de barra").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Peso de barra").assertIsDisplayed()

        // Clean up active session before exiting test so next test boots without recovery dialog
        runBlocking {
            app.container.database.workoutDao().deleteAllSessions()
        }
    }

    @Test
    fun settingsLanguageSwitch_updatesUiLiveWithoutRestartAndPersists() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Ajustes").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Ajustes").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("APARIENCIA").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Ajustes").assertIsDisplayed()
        composeRule.onNodeWithText("Idioma").assertIsDisplayed()
        composeRule.onNodeWithText("Español").assertIsDisplayed()

        // Live switch to English
        composeRule.onNodeWithText("English").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("APPEARANCE").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Language").assertIsDisplayed()
        runBlocking {
            assertEquals(AppLanguage.EN, app.container.settingsRepository.getSettings().language)
        }

        // Live switch back to Español
        composeRule.onNodeWithText("Español").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("APARIENCIA").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Ajustes").assertIsDisplayed()
        composeRule.onNodeWithText("Idioma").assertIsDisplayed()
        runBlocking {
            assertEquals(AppLanguage.ES, app.container.settingsRepository.getSettings().language)
        }

        composeRule.onNodeWithContentDescription("Atrás").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Listo para entrenar").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Listo para entrenar").assertIsDisplayed()
    }
}
