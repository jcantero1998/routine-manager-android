package com.forge.workout.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.AutoRunnerPhase
import com.forge.workout.domain.workout.AutoRunnerUiState
import com.forge.workout.ui.components.ForgeAccentButton
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.ForgeTooltipTextButton
import com.forge.workout.ui.components.KeepScreenOnEffect
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens

@Composable
fun HandsFreeOverlay(
    state: AutoRunnerUiState,
    onTogglePause: () -> Unit,
    onSkipPhase: () -> Unit,
    onPrevSet: () -> Unit,
    onNextSet: () -> Unit,
    onExit: () -> Unit,
    onFinishWorkout: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    KeepScreenOnEffect(state.isActive)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = c.canvas,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.handsfree_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.accent,
                    fontWeight = FontWeight.SemiBold,
                )
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.tooltip_handsfree_return),
                    onClick = onExit,
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.handsfree_exit_desc),
                        tint = c.inkPrimary,
                    )
                }
            }

            Spacer(Modifier.weight(0.6f))

            when (state.phase) {
                AutoRunnerPhase.FINISHED -> {
                    Text(
                        text = stringResource(R.string.handsfree_complete_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = state.exerciseName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.inkPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(28.dp))
                    ForgePrimaryButton(
                        text = stringResource(R.string.workout_finish_cta),
                        icon = Icons.Default.Check,
                        onClick = {
                            onExit()
                            onFinishWorkout()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_workout_finish),
                    )
                    Spacer(Modifier.height(10.dp))
                    ForgeTonalButton(
                        text = stringResource(R.string.handsfree_return_to_workout),
                        onClick = onExit,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_handsfree_return),
                    )
                }

                else -> {
                    val activePhaseName = when (state.phase) {
                        AutoRunnerPhase.PREP -> stringResource(R.string.handsfree_phase_prep)
                        AutoRunnerPhase.WORK -> stringResource(R.string.handsfree_phase_work)
                        AutoRunnerPhase.REST -> stringResource(R.string.handsfree_phase_rest)
                        else -> stringResource(R.string.handsfree_phase_ready)
                    }
                    val phaseLabel = if (state.paused) {
                        stringResource(R.string.handsfree_phase_paused, activePhaseName)
                    } else {
                        activePhaseName
                    }
                    Text(
                        text = phaseLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (state.phase == AutoRunnerPhase.WORK && !state.paused) c.accent else c.inkSecondary,
                    )

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = UnitConverter.formatCountdownSeconds(state.remainingSeconds),
                        style = ForgeNumericStyles.countdownHero,
                        color = c.inkPrimary,
                    )

                    Spacer(Modifier.height(14.dp))
                    if (state.totalSeconds > 0) {
                        LinearProgressIndicator(
                            progress = {
                                (state.remainingSeconds.toFloat() / state.totalSeconds.toFloat()).coerceIn(0f, 1f)
                            },
                            color = if (state.phase == AutoRunnerPhase.WORK) c.accent else c.inkSecondary,
                            trackColor = c.surfaceSubtle,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                            modifier = Modifier.fillMaxWidth(0.7f),
                        )
                    }

                    Spacer(Modifier.height(28.dp))

                    ForgeSurface(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 20.dp,
                        contentPadding = PaddingValues(18.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = state.exerciseName,
                                style = MaterialTheme.typography.titleLarge,
                                color = c.inkPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(
                                    R.string.handsfree_set_of_total,
                                    state.setNumber,
                                    state.totalSetsInExercise,
                                    state.setTargetLabel,
                                ),
                                style = ForgeNumericStyles.metricMedium,
                                color = c.accent,
                                textAlign = TextAlign.Center,
                            )
                            if (state.nextUpLabel.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.handsfree_up_next, state.nextUpLabel),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkMuted,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ForgeTonalButton(
                            text = stringResource(if (state.paused) R.string.common_resume else R.string.common_pause),
                            icon = if (state.paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            onClick = onTogglePause,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_handsfree_pause),
                        )
                        ForgeAccentButton(
                            text = stringResource(R.string.common_skip),
                            icon = Icons.Default.SkipNext,
                            onClick = onSkipPhase,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_handsfree_skip),
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val prevColor = if (state.hasPrevSet) c.inkSecondary else c.inkMuted.copy(alpha = 0.4f)
                        val nextColor = if (state.hasNextSet) c.inkSecondary else c.inkMuted.copy(alpha = 0.4f)
                        ForgeTooltipTextButton(
                            tooltip = stringResource(R.string.tooltip_handsfree_prev_set),
                            onClick = onPrevSet,
                            enabled = state.hasPrevSet,
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = prevColor)
                            Text(
                                text = stringResource(R.string.handsfree_prev_set),
                                color = prevColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        ForgeTooltipTextButton(
                            tooltip = stringResource(R.string.tooltip_handsfree_next_set),
                            onClick = onNextSet,
                            enabled = state.hasNextSet,
                        ) {
                            Text(
                                text = stringResource(R.string.handsfree_next_set),
                                color = nextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = nextColor)
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))
        }
    }
}
