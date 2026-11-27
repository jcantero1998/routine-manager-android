package com.forge.workout

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.ThemeColor
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PolishParityUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var app: ForgeApplication
    private lateinit var enCtx: Context

    private fun str(resId: Int, vararg args: Any): String = enCtx.getString(resId, *args)

    @Before
    fun setUp() {
        runBlocking {
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            app = ctx.applicationContext as ForgeApplication
            val c = app.container
            c.syncBootstrap.setPausedForTest(true)
            c.maintenanceScheduler.setPausedForTest(true)
            c.authManager.setSessionForTest(null)
            c.backupManager.resetAllLocalData()
            c.settingsRepository.updateSettings { it.copy(language = AppLanguage.EN) }
            enCtx = c.localizedContext(AppLanguage.EN)
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.nav_home), ignoreCase = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    @After
    fun tearDown() {
        runBlocking {
            app.container.maintenanceScheduler.setPausedForTest(false)
            app.container.syncBootstrap.setPausedForTest(false)
        }
    }

    @Test
    fun settings_searchPalettePresetsAndHelpNavigationWork() {
        composeRule.onNode(hasContentDescription(str(R.string.home_settings_desc))).performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.settings_title)).fetchSemanticsNodes().isNotEmpty()
        }

        // Select Cyan palette (away from default Vibrant)
        composeRule.onNodeWithText(str(R.string.theme_color_cyan)).performScrollTo().performClick()
        composeRule.waitUntil(3_000) {
            runBlocking { app.container.settingsRepository.getSettings().themeColor == ThemeColor.CYAN }
        }
        assertEquals(ThemeColor.CYAN, runBlocking { app.container.settingsRepository.getSettings().themeColor })

        // Filter Settings to Help & Setup and open Help screen
        composeRule.onNodeWithText(str(R.string.settings_search_hint)).performScrollTo()
            .performTextReplacement("guide")
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(str(R.string.settings_open_help)).performScrollTo().performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.help_title)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.help_title)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.help_routines_title)).assertIsDisplayed()
    }

    @Test
    fun onboardingWizard_createsStarterExercisesAndRoutine_andRoutineBulkArchiveUndoWorks() {
        // From empty Today card, open Onboarding wizard
        composeRule.onNodeWithText(str(R.string.onboarding_open_from_home)).performScrollTo().performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.onboarding_welcome_title)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.onboarding_start_wizard)).performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.onboarding_step1_title)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.common_continue)).performScrollTo().performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.onboarding_step2_title)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.common_continue)).performScrollTo().performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.onboarding_finish_cta)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.onboarding_finish_cta)).performClick()

        // Wait for Routine Detail ("Full Body") and onboardingCompleted == true
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Full Body").fetchSemanticsNodes().isNotEmpty() &&
                runBlocking { app.container.settingsRepository.getSettings().onboardingCompleted }
        }
        assertTrue(runBlocking { app.container.routineRepository.getAllWithExercises().isNotEmpty() })

        // Back to Home -> go to Routines tab -> single-routine Archive + UNDO
        composeRule.onNode(hasContentDescription(str(R.string.common_back))).performClick()
        composeRule.onNode(hasText(str(R.string.nav_routines), ignoreCase = true) and hasClickAction()).performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText("Full Body").fetchSemanticsNodes().isNotEmpty()
        }

        // Trigger routine overflow menu -> Archive -> tap UNDO in Snackbar
        composeRule.onNode(hasContentDescription(str(R.string.routines_actions_desc))).performClick()
        composeRule.onNodeWithText(str(R.string.common_archive)).performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.common_undo)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.common_undo)).performClick()
        composeRule.waitUntil(3_000) {
            runBlocking {
                app.container.routineRepository.getAllWithExercises().any { !it.routine.isArchived }
            }
        }
    }

    @Test
    fun onboardingTemplates_appliesProgramAndExitsWizardToRoutines() {
        composeRule.onNodeWithText(str(R.string.onboarding_open_from_home)).performScrollTo().performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.onboarding_welcome_title)).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(str(R.string.routines_browse_templates)).performScrollTo().performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.tpl_ppl_6_name)).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(str(R.string.tpl_ppl_6_name)).performScrollTo().performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.tpl_add_program)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.tpl_add_program)).performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Push").fetchSemanticsNodes().isNotEmpty() &&
                runBlocking { app.container.settingsRepository.getSettings().onboardingCompleted }
        }
        assertTrue(composeRule.onAllNodesWithText(str(R.string.onboarding_welcome_title)).fetchSemanticsNodes().isEmpty())
    }
}
