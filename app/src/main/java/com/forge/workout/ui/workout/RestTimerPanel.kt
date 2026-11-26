package com.forge.workout.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlin.math.ceil

@Composable
fun DockedRestTimerPanel(
    restState: ActiveRestTimerState,
    nowEpochMs: Long,
    isCollapsed: Boolean,
    onToggleCollapsed: (Boolean) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onAdjustSeconds: (Int) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!restState.isActive) return

    val c = ForgeThemeTokens.colors
    val expired = restState.isExpired(nowEpochMs)
    val displaySec = if (expired) {
        -(restState.overtimeMs(nowEpochMs) / 1000L).toInt()
    } else {
        ceil(restState.remainingMs(nowEpochMs) / 1000.0).toInt()
    }
    val totalMs = (restState.totalDurationSeconds * 1000L).coerceAtLeast(1L)
    val progress = if (expired) {
        1f
    } else {
        1f - (restState.remainingMs(nowEpochMs).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    }

    val accentColor = if (expired) c.destructive else c.accent

    if (isCollapsed) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable { onToggleCollapsed(false) },
            shape = RoundedCornerShape(18.dp),
            color = c.surfaceSheet,
            shadowElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (expired) stringResource(R.string.rest_panel_rest_over) else stringResource(R.string.rest_panel_resting),
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = UnitConverter.formatCountdownSeconds(displaySec),
                        style = ForgeNumericStyles.metricMedium,
                        color = c.inkPrimary,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onSkip, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.rest_panel_skip_desc), tint = c.inkSecondary)
                    }
                    IconButton(onClick = { onToggleCollapsed(false) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.rest_panel_expand_desc), tint = c.inkSecondary)
                    }
                }
            }
        }
        return
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = c.surfaceSheet,
        shadowElevation = 3.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progress },
                color = accentColor,
                trackColor = if (expired) c.destructiveTint else c.accentTint,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                expired -> stringResource(R.string.rest_panel_complete_badge)
                                restState.isPaused -> stringResource(R.string.rest_panel_paused_badge)
                                else -> stringResource(R.string.rest_panel_timer_badge)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                        )
                        if (restState.exerciseName.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = restState.exerciseName,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                        }
                    }
                    IconButton(
                        onClick = { onToggleCollapsed(true) },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.rest_panel_minimize_desc),
                            tint = c.inkSecondary,
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = UnitConverter.formatCountdownSeconds(displaySec),
                    style = ForgeNumericStyles.countdownHero,
                    color = if (expired) c.destructive else c.inkPrimary,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(c.surfaceSubtle)
                            .clickable { onAdjustSeconds(-15) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "-15s",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.inkPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    Button(
                        onClick = if (restState.isPaused) onResume else onPause,
                        enabled = !expired,
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = c.onAccent,
                            disabledContainerColor = c.surfaceSubtle,
                            disabledContentColor = c.inkMuted,
                        ),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1.45f)
                            .height(42.dp),
                    ) {
                        Icon(
                            imageVector = if (restState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (restState.isPaused) stringResource(R.string.common_resume) else stringResource(R.string.common_pause),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(c.surfaceSubtle)
                            .clickable { onAdjustSeconds(15) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "+15s",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.inkPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(c.surfaceSubtle)
                            .clickable(onClick = onSkip),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.common_skip),
                            style = MaterialTheme.typography.labelLarge,
                            color = c.inkSecondary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}
