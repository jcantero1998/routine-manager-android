package com.forge.workout.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.delay
import kotlin.math.ceil

@Composable
private fun rememberActiveTickerNowMs(
    sessionId: String,
    status: SessionStatus,
    restActive: Boolean,
): Long {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sessionId, status, restActive) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(500L)
        }
    }
    return nowMs
}

@Composable
private fun ActiveRestCountdownPill(
    restState: ActiveRestTimerState,
    nowMs: Long,
    modifier: Modifier = Modifier,
) {
    if (!restState.isActive) return
    val c = ForgeThemeTokens.colors
    val restSec = if (restState.isExpired(nowMs)) {
        -(restState.overtimeMs(nowMs) / 1000L).toInt()
    } else {
        ceil(restState.remainingMs(nowMs) / 1000.0).toInt()
    }
    val pillTooltip = stringResource(R.string.tooltip_rest_pill_active)
    ForgeTooltipBox(tooltip = pillTooltip, modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(percent = 50),
            color = if (restSec < 0) c.successTint else c.accentTint,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = null,
                    tint = if (restSec < 0) c.success else c.onAccentTint,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = UnitConverter.formatCountdownSeconds(restSec),
                    style = ForgeNumericStyles.metricSmall,
                    color = if (restSec < 0) c.success else c.onAccentTint,
                )
            }
        }
    }
}

/**
 * Unified Home spotlight card for the currently active workout session.
 * Shares the same border, live rest pill, and Cobalt accent CTA language as [ActiveWorkoutMiniBar]
 * so the transition when scrolling or leaving Home feels anchored.
 */
@Composable
fun ActiveWorkoutHeroCard(
    sessionDetails: WorkoutSessionWithDetails,
    restState: ActiveRestTimerState,
    onContinueClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nowMs = rememberActiveTickerNowMs(
        sessionId = sessionDetails.session.id,
        status = sessionDetails.session.status,
        restActive = restState.isActive,
    )
    val c = ForgeThemeTokens.colors
    val isPaused = sessionDetails.session.status == SessionStatus.PAUSED
    val title = sessionDetails.session.routineNameSnapshot.ifBlank { stringResource(R.string.common_empty_workout) }

    ForgeTooltipBox(
        tooltip = stringResource(R.string.tooltip_home_continue_workout),
        modifier = modifier,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable(onClick = onContinueClick),
            shape = RoundedCornerShape(22.dp),
            color = c.surfaceSubtle,
            border = BorderStroke(1.dp, c.accent.copy(alpha = 0.28f)),
            shadowElevation = 0.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isPaused) c.inkMuted else c.accent),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (isPaused) {
                                    R.string.home_workout_paused_badge
                                } else {
                                    R.string.home_workout_in_progress_badge
                                },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPaused) c.inkSecondary else c.accent,
                        )
                    }
                    ActiveRestCountdownPill(restState = restState, nowMs = nowMs)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = c.inkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        R.string.home_sets_of_total,
                        sessionDetails.totalCompletedSets,
                        sessionDetails.totalSets,
                        UnitConverter.formatDurationMs(sessionDetails.session.netDurationMs(nowMs)),
                    ),
                    style = ForgeNumericStyles.metricSmall,
                    color = c.inkSecondary,
                )
                Spacer(Modifier.height(18.dp))
                ForgeAccentButton(
                    text = stringResource(R.string.home_continue_workout),
                    icon = Icons.Default.PlayArrow,
                    onClick = onContinueClick,
                    modifier = Modifier.fillMaxWidth(),
                    tooltip = stringResource(R.string.tooltip_home_continue_workout),
                )
            }
        }
    }
}

@Composable
fun ActiveWorkoutMiniBar(
    sessionDetails: WorkoutSessionWithDetails,
    restState: ActiveRestTimerState,
    onResumeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nowMs = rememberActiveTickerNowMs(
        sessionId = sessionDetails.session.id,
        status = sessionDetails.session.status,
        restActive = restState.isActive,
    )

    val c = ForgeThemeTokens.colors
    val netMs = sessionDetails.session.netDurationMs(nowMs)
    val completedSets = sessionDetails.totalCompletedSets
    val totalSets = sessionDetails.totalSets
    val title = sessionDetails.session.routineNameSnapshot.ifBlank { stringResource(R.string.common_empty_workout) }

    ForgeTooltipBox(
        tooltip = stringResource(R.string.tooltip_home_continue_workout),
        modifier = modifier,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onResumeClick),
            shape = RoundedCornerShape(18.dp),
            color = c.surfaceSubtle,
            border = BorderStroke(1.dp, c.accent.copy(alpha = 0.28f)),
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (sessionDetails.session.status == SessionStatus.PAUSED) c.inkMuted else c.accent,
                            ),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val pausedSuffix = if (sessionDetails.session.status == SessionStatus.PAUSED) {
                            " " + stringResource(R.string.minibar_paused_suffix).trimStart()
                        } else ""
                        val setsSuffix = " " + stringResource(R.string.minibar_sets_progress, completedSets, totalSets).trimStart()
                        val subtitle = UnitConverter.formatDurationMs(netMs) + pausedSuffix + setsSuffix
                        Text(
                            text = subtitle,
                            style = ForgeNumericStyles.metricSmall,
                            color = c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                ActiveRestCountdownPill(
                    restState = restState,
                    nowMs = nowMs,
                    modifier = Modifier.padding(end = 8.dp),
                )

                ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_home_continue_workout)) {
                    Surface(
                        shape = RoundedCornerShape(percent = 50),
                        color = c.accent,
                        contentColor = c.onAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .clickable(onClick = onResumeClick),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = stringResource(R.string.minibar_resume_desc),
                                tint = c.onAccent,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.common_continue),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = c.onAccent,
                            )
                        }
                    }
                }
            }
        }
    }
}
