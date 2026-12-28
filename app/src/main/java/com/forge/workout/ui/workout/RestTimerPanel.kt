package com.forge.workout.ui.workout

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.delay
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forge.workout.R
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeCustomNumberDialog
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlin.math.ceil

/**
 * Minimal, borderless rest bar docked directly above the main workout CTA.
 * Includes a 1-tap circular dismiss button on the header right (close while running, green check
 * when complete) and a Material 3 drag handle pill at the bottom; tapping anywhere else on the
 * card expands/collapses the −15 / Pause / +15 / Edit controls.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun DockedRestTimerPanel(
    restState: ActiveRestTimerState,
    isCollapsed: Boolean,
    onToggleCollapsed: (Boolean) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onAdjustSeconds: (Int) -> Unit,
    onSetRemainingSeconds: ((Int) -> Unit)? = null,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    imeVisible: Boolean = false,
    upNextLabel: String? = null,
    vibrationEnabled: Boolean = true,
) {
    if (!restState.isActive) return

    // Isolated 4 Hz ticker so countdown updates only recompose this panel, not the whole workout screen.
    val nowEpochMs by produceState(
        initialValue = System.currentTimeMillis(),
        restState.isActive,
        restState.isPaused,
        restState.targetEndsAtEpochMs,
    ) {
        while (restState.isActive && !restState.isPaused) {
            value = System.currentTimeMillis()
            delay(250L)
        }
        value = System.currentTimeMillis()
    }

    val c = ForgeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    var showCustomRestDialog by remember { mutableStateOf(false) }
    fun tapHaptic() {
        if (vibrationEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val expired = restState.isExpired(nowEpochMs)
    val displaySec = if (expired) {
        -(restState.overtimeMs(nowEpochMs) / 1000L).toInt()
    } else {
        ceil(restState.remainingMs(nowEpochMs) / 1000.0).toInt()
    }
    val totalMs = (restState.totalDurationSeconds * 1000L).coerceAtLeast(1L)
    val remainingFraction = if (expired) {
        0f
    } else {
        (restState.remainingMs(nowEpochMs).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    }

    val tone = when {
        expired -> c.success
        restState.isPaused -> c.inkSecondary
        else -> c.accent
    }
    val title = when {
        expired -> stringResource(R.string.rest_panel_over_title)
        restState.isPaused -> stringResource(R.string.rest_panel_paused_title)
        else -> stringResource(R.string.rest_panel_title)
    }
    val timeText = UnitConverter.formatCountdownSeconds(displaySec)
    val showExpanded = !isCollapsed && !imeVisible
    val animatedFraction by animateFloatAsState(
        targetValue = remainingFraction,
        animationSpec = tween(durationMillis = 240, easing = LinearEasing),
        label = "rest_inset_progress",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = c.surfaceSubtle,
        border = null,
        shadowElevation = 0.dp,
    ) {
        val toggleLabel = stringResource(
            if (showExpanded) R.string.rest_panel_minimize_desc else R.string.rest_panel_expand_desc,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .clickable(
                    enabled = !imeVisible,
                    role = Role.Button,
                    onClickLabel = toggleLabel,
                ) {
                    onToggleCollapsed(!isCollapsed)
                },
        ) {
            ForgeTooltipBox(
                tooltip = stringResource(R.string.tooltip_rest_bar),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = if (imeVisible) 8.dp else 12.dp,
                            bottom = if (imeVisible) 8.dp else 4.dp,
                        ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = if (imeVisible) 36.dp else 38.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = null,
                                tint = tone,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                color = tone,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }

                        if (showExpanded && onSetRemainingSeconds != null) {
                            ForgeTooltipBox(tooltip = stringResource(R.string.rest_panel_edit_time_desc)) {
                                Text(
                                    text = timeText,
                                    style = ForgeNumericStyles.countdownHero.copy(
                                        fontSize = if (imeVisible) 22.sp else 30.sp,
                                        lineHeight = if (imeVisible) 26.sp else 34.sp,
                                        letterSpacing = (-0.6).sp,
                                    ),
                                    color = if (expired) c.success else c.inkPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showCustomRestDialog = true }
                                        .padding(horizontal = 4.dp),
                                )
                            }
                        } else {
                            Text(
                                text = timeText,
                                style = ForgeNumericStyles.countdownHero.copy(
                                    fontSize = if (imeVisible) 22.sp else 30.sp,
                                    lineHeight = if (imeVisible) 26.sp else 34.sp,
                                    letterSpacing = (-0.6).sp,
                                ),
                                color = if (expired) c.success else c.inkPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }

                        Spacer(Modifier.width(10.dp))
                        RestDismissButton(
                            expired = expired,
                            onClick = {
                                tapHaptic()
                                onSkip()
                            },
                        )
                    }

                    if (!imeVisible) {
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(percent = 50))
                                .background(c.hairline),
                        ) {
                            val fillFraction = animatedFraction.coerceIn(0f, 1f)
                            if (fillFraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(fillFraction)
                                        .clip(RoundedCornerShape(percent = 50))
                                        .background(tone),
                                )
                            }
                        }
                    }
                }
            }

            if (showExpanded) {
                HorizontalDivider(
                    color = c.hairline,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    ForgeTooltipBox(tooltip = stringResource(R.string.rest_panel_minus_desc)) {
                        RestMiniButton(
                            label = "−15",
                            description = stringResource(R.string.rest_panel_minus_desc),
                            enabled = !expired,
                            onClick = {
                                tapHaptic()
                                onAdjustSeconds(-15)
                            },
                        )
                    }
                    if (!expired) {
                        val pauseDesc = if (restState.isPaused) {
                            stringResource(R.string.common_resume)
                        } else {
                            stringResource(R.string.common_pause)
                        }
                        ForgeTooltipIconButton(
                            tooltip = pauseDesc,
                            onClick = {
                                tapHaptic()
                                if (restState.isPaused) onResume() else onPause()
                            },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = if (restState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = pauseDesc,
                                tint = c.inkPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    ForgeTooltipBox(tooltip = stringResource(R.string.rest_panel_plus_desc)) {
                        RestMiniButton(
                            label = "+15",
                            description = stringResource(R.string.rest_panel_plus_desc),
                            enabled = true,
                            onClick = {
                                tapHaptic()
                                onAdjustSeconds(15)
                            },
                        )
                    }
                    if (onSetRemainingSeconds != null) {
                        val editDesc = stringResource(R.string.rest_panel_edit_time_desc)
                        ForgeTooltipIconButton(
                            tooltip = editDesc,
                            onClick = {
                                tapHaptic()
                                showCustomRestDialog = true
                            },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = editDesc,
                                tint = c.inkSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (!imeVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(32.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(c.inkMuted.copy(alpha = 0.4f))
                            .testTag("rest_timer_drag_handle"),
                    )
                }
            }
        }
    }

    if (showCustomRestDialog && onSetRemainingSeconds != null) {
        val initialSec = if (expired) {
            restState.totalDurationSeconds.coerceIn(5, 1800)
        } else {
            displaySec.coerceIn(5, 1800)
        }
        ForgeCustomNumberDialog(
            title = stringResource(R.string.rest_panel_custom_title),
            initialValue = initialSec.toString(),
            unitSuffix = "s",
            minValue = 5.0,
            maxValue = 1800.0,
            allowDecimal = false,
            onConfirm = { v ->
                showCustomRestDialog = false
                onSetRemainingSeconds(v.toInt().coerceIn(5, 1800))
            },
            onDismiss = { showCustomRestDialog = false },
        )
    }
}

@Composable
private fun RestDismissButton(
    expired: Boolean,
    onClick: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val desc = stringResource(
        if (expired) R.string.rest_panel_dismiss_done_desc else R.string.rest_panel_skip_desc,
    )
    val bgColor = if (expired) c.successTint else c.hairline.copy(alpha = 0.75f)
    val iconTint = if (expired) c.success else c.inkSecondary
    ForgeTooltipBox(tooltip = desc) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(bgColor)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = desc },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (expired) Icons.Default.Check else Icons.Default.Close,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun RestMiniButton(
    label: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) c.inkPrimary else c.inkMuted,
            maxLines = 1,
            softWrap = false,
        )
    }
}
