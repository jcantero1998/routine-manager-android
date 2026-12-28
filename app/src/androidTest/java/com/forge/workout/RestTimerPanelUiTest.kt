package com.forge.workout

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.ui.theme.ForgeTheme
import com.forge.workout.ui.workout.DockedRestTimerPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RestTimerPanelUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val ctx: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun runningRest_dismissButtonSkipsWithoutExpanding_andCardTapExpandsWithoutSkipButton() {
        var skipCount = 0
        var collapsedState = true
        val now = System.currentTimeMillis()
        val state = ActiveRestTimerState(
            isActive = true,
            startedAtEpochMs = now - 5_000L,
            targetEndsAtEpochMs = now + 60_000L,
            totalDurationSeconds = 60,
        )

        composeRule.setContent {
            var isCollapsed by remember { mutableStateOf(true) }
            var skips by remember { mutableIntStateOf(0) }
            collapsedState = isCollapsed
            skipCount = skips
            ForgeTheme {
                DockedRestTimerPanel(
                    restState = state,
                    isCollapsed = isCollapsed,
                    onToggleCollapsed = { isCollapsed = it },
                    onPause = {},
                    onResume = {},
                    onAdjustSeconds = {},
                    onSetRemainingSeconds = {},
                    onSkip = { skips += 1 },
                )
            }
        }

        // Bottom Material 3 drag handle pill is visible when collapsed.
        composeRule.onNodeWithTag("rest_timer_drag_handle", useUnmergedTree = true).assertIsDisplayed()

        // 1-tap dismiss button (X) skips rest without propagating click to expand the card.
        composeRule.onNode(hasContentDescription(ctx.getString(R.string.rest_panel_skip_desc))).performClick()
        composeRule.waitForIdle()
        assertEquals(1, skipCount)
        assertTrue(collapsedState)

        // Tapping the card expands it and reveals −15, Pause, +15, Edit (no duplicate Skip button).
        composeRule.onNodeWithText(ctx.getString(R.string.rest_panel_title), useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertFalse(collapsedState)

        composeRule.onNodeWithText("−15", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNode(hasContentDescription(ctx.getString(R.string.common_pause))).assertIsDisplayed()
        composeRule.onNodeWithText("+15", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNode(hasContentDescription(ctx.getString(R.string.rest_panel_edit_time_desc))).assertIsDisplayed()
        composeRule.onAllNodesWithText(ctx.getString(R.string.common_skip)).assertCountEquals(0)

        // Tapping the bottom drag handle collapses the card back down.
        composeRule.onNodeWithTag("rest_timer_drag_handle", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertTrue(collapsedState)
    }

    @Test
    fun expiredRest_dismissButtonShowsCompletedDescriptionAndDismissesWithoutExpanding() {
        var skipCount = 0
        var collapsedState = true
        val now = System.currentTimeMillis()
        val state = ActiveRestTimerState(
            isActive = true,
            startedAtEpochMs = now - 65_000L,
            targetEndsAtEpochMs = now - 5_000L,
            totalDurationSeconds = 60,
        )

        composeRule.setContent {
            var isCollapsed by remember { mutableStateOf(true) }
            var skips by remember { mutableIntStateOf(0) }
            collapsedState = isCollapsed
            skipCount = skips
            ForgeTheme {
                DockedRestTimerPanel(
                    restState = state,
                    isCollapsed = isCollapsed,
                    onToggleCollapsed = { isCollapsed = it },
                    onPause = {},
                    onResume = {},
                    onAdjustSeconds = {},
                    onSetRemainingSeconds = {},
                    onSkip = { skips += 1 },
                )
            }
        }

        composeRule.onNodeWithText(ctx.getString(R.string.rest_panel_over_title), useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNode(hasContentDescription(ctx.getString(R.string.rest_panel_dismiss_done_desc))).performClick()
        composeRule.waitForIdle()
        assertEquals(1, skipCount)
        assertTrue(collapsedState)
    }
}
