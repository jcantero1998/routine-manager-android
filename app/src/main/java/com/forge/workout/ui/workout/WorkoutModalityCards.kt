package com.forge.workout.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.ModalityRunnerPhase
import com.forge.workout.domain.workout.WorkoutModalityRunnerState
import com.forge.workout.ui.components.ForgeCustomNumberDialog
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.ui.components.ForgeNumericStepper
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.exercises.ExerciseKindSelector
import com.forge.workout.ui.exercises.ModalityConfigSection
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens

@Composable
fun CircuitStationBanner(
    stationNumber: Int,
    totalStations: Int,
    nextStationName: String?,
    stationWorkSeconds: Int?,
    runnerState: WorkoutModalityRunnerState?,
    onStartStationClock: (Int) -> Unit,
    onPauseRunner: () -> Unit,
    onResumeRunner: () -> Unit,
    onResetRunner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    val activeTimedRunner = runnerState?.takeIf {
        it.kind == null &&
            it.circuitStationWorkSec != null &&
            it.phase != ModalityRunnerPhase.IDLE &&
            it.phase != ModalityRunnerPhase.DONE
    }

    ForgeSurface(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.circuit_badge_label, stationNumber, totalStations),
                        style = ForgeNumericStyles.metricSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.onAccentTint,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.accentTint)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    if (!nextStationName.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.circuit_next_station, nextStationName),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (stationWorkSeconds != null && activeTimedRunner == null) {
                    ForgeTonalButton(
                        text = "${stationWorkSeconds}s",
                        icon = Icons.Default.Timer,
                        onClick = { onStartStationClock(stationWorkSeconds) },
                        tooltip = stringResource(R.string.tooltip_timers_start),
                    )
                }
            }

            if (activeTimedRunner != null) {
                val remSec = ((activeTimedRunner.phaseRemainingMs + 999L) / 1000L).toInt()
                val progress = if (activeTimedRunner.phaseTotalMs > 0L) {
                    (activeTimedRunner.phaseRemainingMs.toFloat() / activeTimedRunner.phaseTotalMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (activeTimedRunner.phase == ModalityRunnerPhase.PREP) {
                                stringResource(R.string.timers_status_get_ready)
                            } else {
                                stringResource(R.string.circuit_station_work_s)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (activeTimedRunner.phase == ModalityRunnerPhase.ACTIVE) c.accent else c.inkSecondary,
                        )
                        Text(
                            text = UnitConverter.formatCountdownSeconds(remSec),
                            style = ForgeNumericStyles.metricLarge,
                            color = c.inkPrimary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activeTimedRunner.paused) {
                            ForgeTonalButton(
                                text = stringResource(R.string.common_reset),
                                icon = Icons.Default.Refresh,
                                onClick = onResetRunner,
                                tooltip = stringResource(R.string.tooltip_timers_reset),
                            )
                            ForgePrimaryButton(
                                text = stringResource(R.string.common_resume),
                                icon = Icons.Default.PlayArrow,
                                onClick = onResumeRunner,
                                tooltip = stringResource(R.string.tooltip_timers_resume),
                            )
                        } else {
                            ForgeTonalButton(
                                text = stringResource(R.string.common_pause),
                                icon = Icons.Default.Pause,
                                onClick = onPauseRunner,
                                tooltip = stringResource(R.string.tooltip_timers_pause),
                            )
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = if (activeTimedRunner.phase == ModalityRunnerPhase.ACTIVE) c.accent else c.inkSecondary,
                    trackColor = c.hairline,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(percent = 50)),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutEmomRunnerCard(
    entry: SessionEntry,
    runnerState: WorkoutModalityRunnerState?,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onConfigure: (ModalityConfig) -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val cfg = entry.resolvedModalityConfig()
    val intervalSec = cfg.resolvedEmomInterval()
    val rounds = cfg.resolvedEmomRounds()
    val targetReps = cfg.resolvedEmomTargetReps()
    val phase = runnerState?.takeIf { it.kind == ExerciseKind.EMOM }?.phase ?: ModalityRunnerPhase.IDLE
    val paused = runnerState?.paused == true
    val curRound = runnerState?.currentRound ?: 1
    val loggedReps = runnerState?.loggedRepsTotal ?: 0
    val remMs = runnerState?.phaseRemainingMs ?: (intervalSec * 1000L)
    val totalMs = runnerState?.phaseTotalMs ?: (intervalSec * 1000L)
    var editingField by remember { mutableStateOf<String?>(null) }
    val remSec = when (phase) {
        ModalityRunnerPhase.IDLE -> intervalSec
        ModalityRunnerPhase.DONE -> 0
        else -> ((remMs + 999L) / 1000L).toInt()
    }
    val progress = when (phase) {
        ModalityRunnerPhase.IDLE -> 1f
        ModalityRunnerPhase.DONE -> 0f
        else -> if (totalMs > 0L) (remMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
    }
    val phaseColor = when (phase) {
        ModalityRunnerPhase.ACTIVE -> c.accent
        ModalityRunnerPhase.DONE -> c.success
        else -> c.inkSecondary
    }
    val statusText = when (phase) {
        ModalityRunnerPhase.IDLE -> stringResource(R.string.runner_emom_idle, rounds, intervalSec, targetReps)
        ModalityRunnerPhase.PREP -> stringResource(R.string.timers_status_get_ready)
        ModalityRunnerPhase.ACTIVE -> stringResource(R.string.runner_emom_round_active, curRound, rounds, targetReps)
        ModalityRunnerPhase.REST -> stringResource(R.string.runner_emom_round_resting, curRound, rounds)
        ModalityRunnerPhase.DONE -> stringResource(R.string.runner_emom_complete, loggedReps)
        else -> ""
    }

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
                text = statusText.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = phaseColor,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = UnitConverter.formatCountdownSeconds(remSec),
                style = ForgeNumericStyles.countdownHero,
                color = c.inkPrimary,
            )
            if (phase != ModalityRunnerPhase.IDLE) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.runner_emom_reps_logged, loggedReps),
                    style = ForgeNumericStyles.metricSmall,
                    color = c.inkSecondary,
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                color = phaseColor,
                trackColor = c.hairline,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(percent = 50)),
            )

            when {
                phase == ModalityRunnerPhase.IDLE || phase == ModalityRunnerPhase.DONE -> {
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ForgeTooltipBox(tooltip = stringResource(R.string.modality_emom_rounds)) {
                            Surface(
                                shape = RoundedCornerShape(percent = 50),
                                color = c.surfaceSheet,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .clickable(role = Role.Button) { editingField = "rounds" },
                            ) {
                                Text(
                                    text = stringResource(R.string.runner_emom_edit_rounds, rounds),
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.inkPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                        ForgeTooltipBox(tooltip = stringResource(R.string.modality_emom_interval_s)) {
                            Surface(
                                shape = RoundedCornerShape(percent = 50),
                                color = c.surfaceSheet,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .clickable(role = Role.Button) { editingField = "interval" },
                            ) {
                                Text(
                                    text = stringResource(R.string.runner_emom_edit_interval, intervalSec),
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.inkPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                        ForgeTooltipBox(tooltip = stringResource(R.string.modality_emom_target_reps)) {
                            Surface(
                                shape = RoundedCornerShape(percent = 50),
                                color = c.surfaceSheet,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .clickable(role = Role.Button) { editingField = "reps" },
                            ) {
                                Text(
                                    text = stringResource(R.string.runner_emom_edit_reps, targetReps),
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.inkPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }
                paused -> {
                    Spacer(Modifier.height(14.dp))
                    ForgeTonalButton(
                        text = stringResource(R.string.common_reset),
                        icon = Icons.Default.Refresh,
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_timers_reset),
                    )
                }
                phase == ModalityRunnerPhase.ACTIVE -> {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ForgeTonalButton(
                            text = stringResource(R.string.common_reset),
                            icon = Icons.Default.Refresh,
                            onClick = onReset,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_timers_reset),
                        )
                        ForgeTonalButton(
                            text = stringResource(R.string.common_pause),
                            icon = Icons.Default.Pause,
                            onClick = onPause,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_timers_pause),
                        )
                    }
                }
                else -> {
                    Spacer(Modifier.height(14.dp))
                    ForgeTonalButton(
                        text = stringResource(R.string.common_reset),
                        icon = Icons.Default.Refresh,
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_timers_reset),
                    )
                }
            }
        }
    }

    when (editingField) {
        "rounds" -> ForgeCustomNumberDialog(
            title = stringResource(R.string.modality_emom_rounds),
            initialValue = rounds.toString(),
            unitSuffix = "",
            minValue = 1.0,
            maxValue = 60.0,
            onConfirm = { v ->
                editingField = null
                onConfigure(cfg.copy(emomRounds = v.toInt().coerceIn(1, 60)))
            },
            onDismiss = { editingField = null },
        )
        "interval" -> ForgeCustomNumberDialog(
            title = stringResource(R.string.modality_emom_interval_s),
            initialValue = intervalSec.toString(),
            unitSuffix = "s",
            minValue = 15.0,
            maxValue = 300.0,
            onConfirm = { v ->
                editingField = null
                onConfigure(cfg.copy(emomIntervalSeconds = v.toInt().coerceIn(15, 300)))
            },
            onDismiss = { editingField = null },
        )
        "reps" -> ForgeCustomNumberDialog(
            title = stringResource(R.string.modality_emom_target_reps),
            initialValue = targetReps.toString(),
            unitSuffix = "",
            minValue = 1.0,
            maxValue = 200.0,
            onConfirm = { v ->
                editingField = null
                onConfigure(cfg.copy(emomTargetReps = v.toInt().coerceIn(1, 200)))
            },
            onDismiss = { editingField = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutAmrapRunnerCard(
    entry: SessionEntry,
    runnerState: WorkoutModalityRunnerState?,
    onMinusRound: () -> Unit,
    onFinishEarly: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onConfigure: (ModalityConfig) -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val cfg = entry.resolvedModalityConfig()
    val durSec = cfg.resolvedAmrapDuration()
    val durMin = (durSec / 60).coerceAtLeast(1)
    val phase = runnerState?.takeIf { it.kind == ExerciseKind.AMRAP }?.phase ?: ModalityRunnerPhase.IDLE
    val paused = runnerState?.paused == true
    val rounds = runnerState?.amrapRounds ?: 0
    val remMs = runnerState?.phaseRemainingMs ?: (durSec * 1000L)
    val totalMs = runnerState?.phaseTotalMs ?: (durSec * 1000L)
    var editingDuration by remember { mutableStateOf(false) }
    val remSec = when (phase) {
        ModalityRunnerPhase.IDLE -> durSec
        ModalityRunnerPhase.DONE -> 0
        else -> ((remMs + 999L) / 1000L).toInt()
    }
    val progress = when (phase) {
        ModalityRunnerPhase.IDLE -> 1f
        ModalityRunnerPhase.DONE -> 0f
        else -> if (totalMs > 0L) (remMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
    }
    val phaseColor = when (phase) {
        ModalityRunnerPhase.ACTIVE -> c.accent
        ModalityRunnerPhase.DONE -> c.success
        else -> c.inkSecondary
    }
    val statusText = when (phase) {
        ModalityRunnerPhase.IDLE -> stringResource(R.string.runner_amrap_idle, durMin)
        ModalityRunnerPhase.PREP -> stringResource(R.string.timers_status_get_ready)
        ModalityRunnerPhase.ACTIVE -> stringResource(R.string.runner_amrap_running)
        ModalityRunnerPhase.DONE -> stringResource(R.string.runner_amrap_complete, rounds)
        else -> ""
    }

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
                text = statusText.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = phaseColor,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = UnitConverter.formatCountdownSeconds(remSec),
                style = ForgeNumericStyles.countdownHero,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.runner_amrap_rounds_count, rounds),
                style = ForgeNumericStyles.metricMedium,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                color = phaseColor,
                trackColor = c.hairline,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(percent = 50)),
            )

            when {
                phase == ModalityRunnerPhase.IDLE || phase == ModalityRunnerPhase.DONE -> {
                    Spacer(Modifier.height(12.dp))
                    ForgeTooltipBox(tooltip = stringResource(R.string.modality_amrap_duration_min)) {
                        Surface(
                            shape = RoundedCornerShape(percent = 50),
                            color = c.surfaceSheet,
                            modifier = Modifier
                                .clip(RoundedCornerShape(percent = 50))
                                .clickable(role = Role.Button) { editingDuration = true },
                        ) {
                            Text(
                                text = stringResource(R.string.runner_amrap_edit_duration, durMin),
                                style = ForgeNumericStyles.metricSmall,
                                color = c.inkPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                paused -> {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ForgeTonalButton(
                            text = stringResource(R.string.common_reset),
                            icon = Icons.Default.Refresh,
                            onClick = onReset,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_timers_reset),
                        )
                        ForgeTonalButton(
                            text = stringResource(R.string.runner_amrap_finish_now),
                            icon = Icons.Default.Check,
                            onClick = onFinishEarly,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.runner_amrap_finish_now),
                        )
                    }
                }
                phase == ModalityRunnerPhase.ACTIVE -> {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ForgeTonalButton(
                            text = stringResource(R.string.workout_amrap_minus_round),
                            icon = Icons.Default.Remove,
                            onClick = onMinusRound,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.workout_amrap_minus_round),
                        )
                        ForgeTonalButton(
                            text = stringResource(R.string.common_pause),
                            icon = Icons.Default.Pause,
                            onClick = onPause,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_timers_pause),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    ForgeTonalButton(
                        text = stringResource(R.string.runner_amrap_finish_now),
                        icon = Icons.Default.Check,
                        onClick = onFinishEarly,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.runner_amrap_finish_now),
                    )
                }
                else -> {
                    Spacer(Modifier.height(14.dp))
                    ForgeTonalButton(
                        text = stringResource(R.string.common_reset),
                        icon = Icons.Default.Refresh,
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_timers_reset),
                    )
                }
            }
        }
    }

    if (editingDuration) {
        ForgeCustomNumberDialog(
            title = stringResource(R.string.modality_amrap_duration_min),
            initialValue = durMin.toString(),
            unitSuffix = "min",
            minValue = 1.0,
            maxValue = 60.0,
            onConfirm = { v ->
                editingDuration = false
                onConfigure(cfg.copy(amrapDurationSeconds = v.toInt().coerceIn(1, 60) * 60))
            },
            onDismiss = { editingDuration = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutHoldRunnerCard(
    entry: SessionEntry,
    runnerState: WorkoutModalityRunnerState?,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onConfigure: (ModalityConfig) -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val cfg = entry.resolvedModalityConfig()
    val targetSec = cfg.resolvedHoldTarget()
    val prepSec = cfg.resolvedHoldPrep()
    val phase = runnerState?.takeIf { it.kind == ExerciseKind.ISOMETRIC_HOLD }?.phase ?: ModalityRunnerPhase.IDLE
    val paused = runnerState?.paused == true
    val remMs = runnerState?.phaseRemainingMs ?: (targetSec * 1000L)
    val totalMs = runnerState?.phaseTotalMs ?: (targetSec * 1000L)
    var editingField by remember { mutableStateOf<String?>(null) }
    val remSec = when (phase) {
        ModalityRunnerPhase.IDLE -> targetSec
        ModalityRunnerPhase.DONE -> (runnerState?.elapsedMs?.div(1000L))?.toInt() ?: targetSec
        else -> ((remMs + 999L) / 1000L).toInt()
    }
    val progress = when (phase) {
        ModalityRunnerPhase.IDLE -> 1f
        ModalityRunnerPhase.DONE -> 0f
        else -> if (totalMs > 0L) (remMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
    }
    val phaseColor = when (phase) {
        ModalityRunnerPhase.ACTIVE -> c.accent
        ModalityRunnerPhase.DONE -> c.success
        else -> c.inkSecondary
    }
    val statusText = when (phase) {
        ModalityRunnerPhase.IDLE -> stringResource(R.string.runner_hold_idle, targetSec, prepSec)
        ModalityRunnerPhase.PREP -> stringResource(R.string.runner_hold_prep, remSec)
        ModalityRunnerPhase.ACTIVE -> stringResource(R.string.runner_hold_holding, targetSec)
        ModalityRunnerPhase.DONE -> stringResource(R.string.runner_hold_complete, remSec)
        else -> ""
    }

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
                text = statusText.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = phaseColor,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = UnitConverter.formatCountdownSeconds(remSec),
                style = ForgeNumericStyles.countdownHero,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                color = phaseColor,
                trackColor = c.hairline,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(percent = 50)),
            )
            Spacer(Modifier.height(14.dp))

            when {
                phase == ModalityRunnerPhase.IDLE || phase == ModalityRunnerPhase.DONE -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ForgeTooltipBox(tooltip = stringResource(R.string.modality_hold_target_s)) {
                            Surface(
                                shape = RoundedCornerShape(percent = 50),
                                color = c.surfaceSheet,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .clickable(role = Role.Button) { editingField = "target" },
                            ) {
                                Text(
                                    text = stringResource(R.string.runner_hold_edit_target, targetSec),
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.inkPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                        ForgeTooltipBox(tooltip = stringResource(R.string.modality_hold_prep_s)) {
                            Surface(
                                shape = RoundedCornerShape(percent = 50),
                                color = c.surfaceSheet,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .clickable(role = Role.Button) { editingField = "prep" },
                            ) {
                                Text(
                                    text = stringResource(R.string.runner_hold_edit_prep, prepSec),
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.inkPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }
                paused -> {
                    ForgeTonalButton(
                        text = stringResource(R.string.common_reset),
                        icon = Icons.Default.Refresh,
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_timers_reset),
                    )
                }
                phase == ModalityRunnerPhase.ACTIVE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ForgeTonalButton(
                            text = stringResource(R.string.common_reset),
                            icon = Icons.Default.Refresh,
                            onClick = onReset,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_timers_reset),
                        )
                        ForgeTonalButton(
                            text = stringResource(R.string.common_pause),
                            icon = Icons.Default.Pause,
                            onClick = onPause,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_timers_pause),
                        )
                    }
                }
                else -> {
                    ForgeTonalButton(
                        text = stringResource(R.string.common_reset),
                        icon = Icons.Default.Refresh,
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_timers_reset),
                    )
                }
            }
        }
    }

    when (editingField) {
        "target" -> ForgeCustomNumberDialog(
            title = stringResource(R.string.modality_hold_target_s),
            initialValue = targetSec.toString(),
            unitSuffix = "s",
            minValue = 3.0,
            maxValue = 600.0,
            onConfirm = { v ->
                editingField = null
                onConfigure(cfg.copy(holdTargetSeconds = v.toInt().coerceIn(3, 600)))
            },
            onDismiss = { editingField = null },
        )
        "prep" -> ForgeCustomNumberDialog(
            title = stringResource(R.string.modality_hold_prep_s),
            initialValue = prepSec.toString(),
            unitSuffix = "s",
            minValue = 0.0,
            maxValue = 15.0,
            onConfirm = { v ->
                editingField = null
                onConfigure(cfg.copy(holdPrepSeconds = v.toInt().coerceIn(0, 15)))
            },
            onDismiss = { editingField = null },
        )
    }
}

@Composable
fun WorkoutRestPauseRunnerCard(
    entry: SessionEntry,
    runnerState: WorkoutModalityRunnerState?,
    miniSetRepsText: String,
    onMiniSetRepsChange: (String) -> Unit,
    onFinishNow: () -> Unit,
    onCompleteWithoutMiniSets: () -> Unit,
    onReset: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val cfg = entry.resolvedModalityConfig()
    val miniRestSec = cfg.resolvedRestPauseMiniRest()
    val threshold = cfg.resolvedRestPauseRepThreshold()
    val maxMiniSets = cfg.resolvedRestPauseTargetMiniSets()
    val phase = runnerState?.takeIf { it.kind == ExerciseKind.REST_PAUSE }?.phase ?: ModalityRunnerPhase.IDLE
    val chain = runnerState?.restPauseChain.orEmpty()
    val remSec = if (phase == ModalityRunnerPhase.REST) {
        (((runnerState?.phaseRemainingMs ?: 0L) + 999L) / 1000L).toInt()
    } else 0
    val totalMs = runnerState?.phaseTotalMs ?: (miniRestSec * 1000L)
    val progress = if (phase == ModalityRunnerPhase.REST && totalMs > 0L) {
        ((runnerState?.phaseRemainingMs ?: 0L).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    } else 1f

    ForgeSurface(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.runner_rp_idle, miniRestSec, threshold).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (phase == ModalityRunnerPhase.REST) c.accent else c.inkSecondary,
            )

            if (chain.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.runner_rp_chain,
                        chain.joinToString("+"),
                        chain.sum(),
                    ),
                    style = ForgeNumericStyles.metricMedium,
                    color = c.inkPrimary,
                )
            }

            when (phase) {
                ModalityRunnerPhase.IDLE, ModalityRunnerPhase.DONE -> {
                    Text(
                        text = stringResource(R.string.runner_rp_prompt_above),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                    ForgeTonalButton(
                        text = stringResource(R.string.runner_rp_complete_without_cta),
                        icon = Icons.Default.Check,
                        onClick = onCompleteWithoutMiniSets,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.runner_rp_complete_without_cta),
                    )
                }
                ModalityRunnerPhase.REST -> {
                    Text(
                        text = stringResource(R.string.runner_rp_minirest_running, chain.size, maxMiniSets),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkSecondary,
                    )
                    Text(
                        text = UnitConverter.formatCountdownSeconds(remSec),
                        style = ForgeNumericStyles.countdownHero,
                        color = c.inkPrimary,
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        color = c.accent,
                        trackColor = c.hairline,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(percent = 50)),
                    )
                    ForgeTonalButton(
                        text = stringResource(R.string.common_reset),
                        icon = Icons.Default.Refresh,
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_timers_reset),
                    )
                }
                ModalityRunnerPhase.MINI_SET_PROMPT -> {
                    ForgeNumericStepper(
                        label = stringResource(R.string.runner_rp_miniset_title, chain.size),
                        valueText = miniSetRepsText,
                        onValueTextChange = { raw -> onMiniSetRepsChange(raw.filter { it.isDigit() }.take(2)) },
                        onStep = { delta ->
                            val curVal = miniSetRepsText.toIntOrNull() ?: threshold
                            onMiniSetRepsChange((curVal + delta).coerceIn(0, 50).toString())
                        },
                        keyboardType = KeyboardType.Number,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ForgeTonalButton(
                            text = stringResource(R.string.runner_rp_finish_set),
                            icon = Icons.Default.Stop,
                            onClick = onFinishNow,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.runner_rp_finish_set),
                        )
                        ForgeTonalButton(
                            text = stringResource(R.string.common_reset),
                            icon = Icons.Default.Refresh,
                            onClick = onReset,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_timers_reset),
                        )
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
fun WorkoutTempoRunnerCard(
    entry: SessionEntry,
    runnerState: WorkoutModalityRunnerState?,
    onStart: (ModalityConfig) -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val cfg = entry.resolvedModalityConfig()
    val notation = cfg.tempoNotation()
    val phase = runnerState?.takeIf { it.kind == ExerciseKind.TEMPO }?.phase ?: ModalityRunnerPhase.IDLE
    val paused = runnerState?.paused == true
    val tempoIdx = runnerState?.tempoPhaseIndex ?: 0
    val repCount = runnerState?.tempoRepCount ?: 0
    val remSec = if (phase == ModalityRunnerPhase.ACTIVE) {
        (((runnerState?.phaseRemainingMs ?: 0L) + 999L) / 1000L).toInt()
    } else 0
    val cueLabel = when (tempoIdx) {
        0 -> stringResource(R.string.runner_tempo_eccentric)
        1 -> stringResource(R.string.runner_tempo_bottom)
        2 -> stringResource(R.string.runner_tempo_concentric)
        else -> stringResource(R.string.runner_tempo_top)
    }

    if (phase == ModalityRunnerPhase.IDLE || phase == ModalityRunnerPhase.DONE) {
        // Sleek 1-row bar so Weight & Reps stay center stage for classic Tempo lifting
        ForgeSurface(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 16.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.runner_tempo_compact_label, notation),
                        style = ForgeNumericStyles.metricMedium,
                        color = c.inkPrimary,
                    )
                }
                ForgeTonalButton(
                    text = stringResource(R.string.runner_tempo_metronome_btn),
                    icon = Icons.Default.PlayArrow,
                    containerColor = c.accentTint,
                    contentColor = c.onAccentTint,
                    onClick = { onStart(cfg) },
                    tooltip = stringResource(R.string.runner_tempo_start),
                )
            }
        }
        return
    }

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
                text = stringResource(R.string.runner_tempo_idle, notation).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (phase == ModalityRunnerPhase.ACTIVE) c.accent else c.inkSecondary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = cueLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = c.accent,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = UnitConverter.formatCountdownSeconds(remSec),
                style = ForgeNumericStyles.countdownHero,
                color = c.inkPrimary,
            )
            Text(
                text = stringResource(R.string.runner_tempo_rep_counter, repCount + 1),
                style = ForgeNumericStyles.metricMedium,
                color = c.inkSecondary,
            )
            Spacer(Modifier.height(14.dp))

            when {
                paused -> {
                    ForgeTonalButton(
                        text = stringResource(R.string.common_reset),
                        icon = Icons.Default.Refresh,
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_timers_reset),
                    )
                }
                phase == ModalityRunnerPhase.ACTIVE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ForgeTonalButton(
                            text = stringResource(R.string.common_reset),
                            icon = Icons.Default.Refresh,
                            onClick = onReset,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_timers_reset),
                        )
                        ForgeTonalButton(
                            text = stringResource(R.string.common_pause),
                            icon = Icons.Default.Pause,
                            onClick = onPause,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_timers_pause),
                        )
                    }
                }
                else -> {
                    ForgeTonalButton(
                        text = stringResource(R.string.common_reset),
                        icon = Icons.Default.Refresh,
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_timers_reset),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WorkoutModalitySheet(
    exerciseName: String,
    initialKind: ExerciseKind,
    initialConfig: ModalityConfig,
    weightUnit: WeightUnit,
    onSave: (ExerciseKind, ModalityConfig?) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isImeVisible = WindowInsets.isImeVisible
    var selectedKind by remember { mutableStateOf(initialKind) }
    var modalityConfig by remember {
        mutableStateOf(
            if (initialConfig.isEmpty()) ModalityConfig.defaultFor(initialKind) ?: ModalityConfig() else initialConfig,
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !isImeVisible),
    ) {
        ForgeImeBackHandler()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.workout_change_modality_menu),
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary,
                    )
                    Text(
                        text = exerciseName,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_close),
                    onClick = onDismiss,
                ) {
                    Icon(Icons.Default.Close, stringResource(R.string.common_close), tint = c.inkSecondary)
                }
            }

            Text(
                text = stringResource(R.string.exercises_type_label),
                style = MaterialTheme.typography.labelLarge,
                color = c.inkPrimary,
            )
            ExerciseKindSelector(
                selected = selectedKind,
                onSelect = { next ->
                    selectedKind = next
                    val def = ModalityConfig.defaultFor(next)
                    if (def != null) {
                        modalityConfig = when (next) {
                            ExerciseKind.TABATA -> modalityConfig.copy(
                                tabataWorkSeconds = modalityConfig.tabataWorkSeconds ?: def.tabataWorkSeconds,
                                tabataRestSeconds = modalityConfig.tabataRestSeconds ?: def.tabataRestSeconds,
                                tabataRounds = modalityConfig.tabataRounds ?: def.tabataRounds,
                            )
                            ExerciseKind.EMOM -> modalityConfig.copy(
                                emomIntervalSeconds = modalityConfig.emomIntervalSeconds ?: def.emomIntervalSeconds,
                                emomRounds = modalityConfig.emomRounds ?: def.emomRounds,
                                emomTargetReps = modalityConfig.emomTargetReps ?: def.emomTargetReps,
                            )
                            ExerciseKind.AMRAP -> modalityConfig.copy(
                                amrapDurationSeconds = modalityConfig.amrapDurationSeconds ?: def.amrapDurationSeconds,
                            )
                            ExerciseKind.ISOMETRIC_HOLD -> modalityConfig.copy(
                                holdTargetSeconds = modalityConfig.holdTargetSeconds ?: def.holdTargetSeconds,
                                holdPrepSeconds = modalityConfig.holdPrepSeconds ?: def.holdPrepSeconds,
                            )
                            ExerciseKind.REST_PAUSE -> modalityConfig.copy(
                                restPauseMiniRestSeconds = modalityConfig.restPauseMiniRestSeconds ?: def.restPauseMiniRestSeconds,
                                restPauseTargetMiniSets = modalityConfig.restPauseTargetMiniSets ?: def.restPauseTargetMiniSets,
                                restPauseRepThreshold = modalityConfig.restPauseRepThreshold ?: def.restPauseRepThreshold,
                            )
                            ExerciseKind.TEMPO -> modalityConfig.copy(
                                tempoEccentricSec = modalityConfig.tempoEccentricSec ?: def.tempoEccentricSec,
                                tempoBottomPauseSec = modalityConfig.tempoBottomPauseSec ?: def.tempoBottomPauseSec,
                                tempoConcentricSec = modalityConfig.tempoConcentricSec ?: def.tempoConcentricSec,
                                tempoTopPauseSec = modalityConfig.tempoTopPauseSec ?: def.tempoTopPauseSec,
                            )
                            else -> modalityConfig
                        }
                    }
                },
            )
            ModalityConfigSection(
                kind = selectedKind,
                config = modalityConfig,
                onConfigChange = { modalityConfig = it },
                weightUnit = weightUnit,
            )

            ForgePrimaryButton(
                text = stringResource(R.string.common_save),
                icon = Icons.Default.Check,
                tooltip = stringResource(R.string.common_save),
                onClick = {
                    val savedCfg = if (selectedKind.hasModalityConfig) {
                        modalityConfig.takeUnless { it.isEmpty() } ?: ModalityConfig.defaultFor(selectedKind)
                    } else null
                    onSave(selectedKind, savedCfg)
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
