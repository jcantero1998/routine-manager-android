package com.forge.workout.ui.timers

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.timer.CountdownPhase
import com.forge.workout.domain.timer.CountdownUiState
import com.forge.workout.domain.timer.StopwatchPhase
import com.forge.workout.domain.timer.StopwatchUiState
import com.forge.workout.domain.timer.TabataPhase
import com.forge.workout.domain.timer.TabataUiState
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeAccentButton
import com.forge.workout.ui.components.ForgeCustomNumberDialog
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSegmentedControl
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.KeepScreenOnEffect
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.components.forgeSwitchColors
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun TimersScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val controller = container.standaloneTimersController
    val state by controller.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val c = ForgeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val vibe = state.settings.vibrationEnabled

    var selectedTab by rememberSaveable {
        mutableIntStateOf(
            when {
                state.tabata.phase != TabataPhase.IDLE -> 2
                state.countdown.phase != CountdownPhase.IDLE -> 1
                else -> 0
            },
        )
    }
    var showPresetsSheet by remember { mutableStateOf(false) }
    var showQuickSettings by remember { mutableStateOf(false) }

    KeepScreenOnEffect(state.settings.keepScreenOn && state.isAnyRunning)

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.timers_title),
                onBack = onBack,
                actions = {
                    ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.timers_settings_desc),
                        onClick = { showQuickSettings = true },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.timers_settings_desc),
                            tint = c.inkPrimary,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            ForgeSegmentedControl(
                options = listOf(
                    stringResource(R.string.timers_tab_stopwatch),
                    stringResource(R.string.timers_tab_countdown),
                    stringResource(R.string.timers_tab_tabata),
                ),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                tooltips = listOf(
                    stringResource(R.string.tooltip_timers_tab_stopwatch),
                    stringResource(R.string.tooltip_timers_tab_countdown),
                    stringResource(R.string.tooltip_timers_tab_tabata),
                ),
            )
            Spacer(Modifier.height(20.dp))

            when (selectedTab) {
                0 -> StopwatchPane(
                    state = state.stopwatch,
                    onStart = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        controller.startStopwatch()
                    },
                    onPause = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.pauseStopwatch()
                    },
                    onResume = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.resumeStopwatch()
                    },
                    onLap = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        controller.lapStopwatch()
                    },
                    onReset = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.resetStopwatch()
                    },
                    modifier = Modifier.weight(1f),
                )
                1 -> CountdownPane(
                    state = state.countdown,
                    presetsSeconds = state.settings.timerPresetsSeconds,
                    onSelectDuration = controller::setCountdownDuration,
                    onAdjust = controller::adjustCountdown,
                    onStart = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        controller.startCountdown()
                    },
                    onPause = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.pauseCountdown()
                    },
                    onResume = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.resumeCountdown()
                    },
                    onReset = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.resetCountdown()
                    },
                    onOpenEditPresets = { showPresetsSheet = true },
                    modifier = Modifier.weight(1f),
                )
                2 -> TabataPane(
                    state = state.tabata,
                    onConfigure = controller::configureTabata,
                    onStart = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        controller.startTabata()
                    },
                    onPause = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.pauseTabata()
                    },
                    onResume = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.resumeTabata()
                    },
                    onSkip = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.skipTabataPhase()
                    },
                    onReset = {
                        if (vibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.resetTabata()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (showPresetsSheet) {
        CountdownPresetsEditorSheet(
            presets = state.settings.timerPresetsSeconds,
            onSave = { next ->
                controller.savePresets(next)
                showPresetsSheet = false
            },
            onDismiss = { showPresetsSheet = false },
        )
    }

    if (showQuickSettings) {
        QuickTimerSettingsSheet(
            prepSeconds = state.settings.prepCountdownSeconds,
            intervalEnabled = state.settings.intervalBeepEnabled,
            intervalSeconds = state.settings.intervalBeepSeconds,
            onUpdate = { prep, enabled, intervalSec ->
                scope.launch {
                    container.settingsRepository.updateSettings {
                        it.copy(
                            prepCountdownSeconds = prep,
                            intervalBeepEnabled = enabled,
                            intervalBeepSeconds = intervalSec,
                        )
                    }
                }
                showQuickSettings = false
            },
            onDismiss = { showQuickSettings = false },
        )
    }
}

@Composable
private fun StopwatchPane(
    state: StopwatchUiState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    Column(modifier = modifier.fillMaxWidth()) {
        ForgeSurface(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(vertical = 28.dp, horizontal = 20.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val isPrepOrPrepPaused = state.phase == StopwatchPhase.PREP ||
                    (state.phase == StopwatchPhase.PAUSED && state.prepRemainingMs > 0L)
                Text(
                    text = when {
                        state.phase == StopwatchPhase.IDLE -> stringResource(R.string.timers_status_ready)
                        state.phase == StopwatchPhase.PREP -> stringResource(R.string.timers_status_get_ready)
                        state.phase == StopwatchPhase.RUNNING -> stringResource(R.string.timers_status_elapsed)
                        state.phase == StopwatchPhase.PAUSED && state.prepRemainingMs > 0L -> stringResource(R.string.timers_status_prep_paused)
                        else -> stringResource(R.string.timers_status_paused)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.phase == StopwatchPhase.PREP) c.accent else c.inkMuted,
                )
                Spacer(Modifier.height(10.dp))
                val displayText = if (isPrepOrPrepPaused) {
                    val sec = ((state.prepRemainingMs + 999L) / 1000L).toInt()
                    sec.toString()
                } else {
                    formatStopwatchMs(state.elapsedMs)
                }
                Text(
                    text = displayText,
                    style = ForgeNumericStyles.countdownHero,
                    color = if (state.phase == StopwatchPhase.PREP) c.accent else c.inkPrimary,
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        when (state.phase) {
            StopwatchPhase.IDLE -> {
                ForgePrimaryButton(
                    text = stringResource(R.string.timers_start_stopwatch),
                    icon = Icons.Default.PlayArrow,
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth(),
                    tooltip = stringResource(R.string.tooltip_timers_start),
                )
            }
            StopwatchPhase.PREP, StopwatchPhase.RUNNING -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.phase == StopwatchPhase.RUNNING) {
                        ForgeTonalButton(
                            text = stringResource(R.string.timers_lap),
                            icon = Icons.Default.Flag,
                            onClick = onLap,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_timers_lap),
                        )
                    }
                    ForgeAccentButton(
                        text = stringResource(R.string.common_pause),
                        icon = Icons.Default.Pause,
                        onClick = onPause,
                        modifier = Modifier.weight(1f),
                        tooltip = stringResource(R.string.tooltip_timers_pause),
                    )
                }
            }
            StopwatchPhase.PAUSED -> {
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
                    ForgePrimaryButton(
                        text = stringResource(R.string.common_resume),
                        icon = Icons.Default.PlayArrow,
                        onClick = onResume,
                        modifier = Modifier.weight(1f),
                        tooltip = stringResource(R.string.tooltip_timers_resume),
                    )
                }
            }
        }

        if (state.laps.isNotEmpty()) {
            Spacer(Modifier.height(22.dp))
            ForgeSectionLabel(title = stringResource(R.string.timers_laps_header, state.laps.size))
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(
                    items = state.laps,
                    key = { _, lap -> lap.index },
                ) { idx, lap ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.timers_lap_n, lap.index),
                            style = MaterialTheme.typography.titleSmall,
                            color = c.inkPrimary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(
                                text = "+${formatStopwatchMs(lap.splitMs)}",
                                style = ForgeNumericStyles.metricSmall,
                                color = c.inkSecondary,
                            )
                            Text(
                                text = formatStopwatchMs(lap.totalMs),
                                style = ForgeNumericStyles.metricMedium,
                                color = c.inkPrimary,
                            )
                        }
                    }
                    if (idx < state.laps.lastIndex) ForgeHairline()
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CountdownPane(
    state: CountdownUiState,
    presetsSeconds: List<Int>,
    onSelectDuration: (Int) -> Unit,
    onAdjust: (Int) -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onReset: () -> Unit,
    onOpenEditPresets: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val isPrepOrPrepPaused = state.phase == CountdownPhase.PREP ||
            (state.phase == CountdownPhase.PAUSED && state.prepRemainingMs > 0L)
        val progress = when {
            state.phase == CountdownPhase.IDLE || isPrepOrPrepPaused -> 1f
            state.phase == CountdownPhase.FINISHED -> 1f
            else -> if (state.totalMs > 0L) (state.remainingMs.toFloat() / state.totalMs.toFloat()).coerceIn(0f, 1f) else 0f
        }
        val mainSec = when {
            isPrepOrPrepPaused -> ((state.prepRemainingMs + 999L) / 1000L).toInt()
            state.phase == CountdownPhase.FINISHED -> 0
            else -> ((state.remainingMs + 999L) / 1000L).toInt()
        }

        CircularProgressClock(
            progress = progress,
            ringColor = if (state.phase == CountdownPhase.FINISHED) c.destructive else c.accent,
            trackColor = c.surfaceSubtle,
            phaseLabel = when {
                state.phase == CountdownPhase.IDLE -> stringResource(R.string.timers_status_duration)
                state.phase == CountdownPhase.PREP -> stringResource(R.string.timers_status_get_ready)
                isPrepOrPrepPaused -> stringResource(R.string.timers_status_prep_paused)
                state.phase == CountdownPhase.RUNNING -> stringResource(R.string.timers_status_remaining)
                state.phase == CountdownPhase.PAUSED -> stringResource(R.string.timers_status_paused)
                else -> stringResource(R.string.timers_status_time_up)
            },
            timeText = if (isPrepOrPrepPaused) "$mainSec" else UnitConverter.formatCountdownSeconds(mainSec),
        )

        Spacer(Modifier.height(14.dp))

        val canAdjustMinus = !isPrepOrPrepPaused && when (state.phase) {
            CountdownPhase.IDLE, CountdownPhase.FINISHED -> state.configuredSeconds > 5
            CountdownPhase.RUNNING, CountdownPhase.PAUSED -> mainSec > 5
            CountdownPhase.PREP -> false
        }
        val canAdjustPlus = !isPrepOrPrepPaused
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ForgeTonalChip(
                label = "-15s",
                selected = false,
                enabled = canAdjustMinus,
                onClick = { onAdjust(-15) },
                tooltip = stringResource(R.string.rest_panel_minus_desc),
            )
            ForgeTonalChip(
                label = "+15s",
                selected = false,
                enabled = canAdjustPlus,
                onClick = { onAdjust(15) },
                tooltip = stringResource(R.string.rest_panel_plus_desc),
            )
        }

        Spacer(Modifier.height(18.dp))

        when (state.phase) {
            CountdownPhase.IDLE, CountdownPhase.FINISHED -> {
                ForgePrimaryButton(
                    text = if (state.phase == CountdownPhase.FINISHED) stringResource(R.string.timers_restart) else stringResource(R.string.timers_start_countdown),
                    icon = Icons.Default.PlayArrow,
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth(),
                    tooltip = stringResource(R.string.tooltip_timers_start),
                )
            }
            CountdownPhase.PREP, CountdownPhase.RUNNING -> {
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
                    ForgeAccentButton(
                        text = stringResource(R.string.common_pause),
                        icon = Icons.Default.Pause,
                        onClick = onPause,
                        modifier = Modifier.weight(1f),
                        tooltip = stringResource(R.string.tooltip_timers_pause),
                    )
                }
            }
            CountdownPhase.PAUSED -> {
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
                    ForgePrimaryButton(
                        text = stringResource(R.string.common_resume),
                        icon = Icons.Default.PlayArrow,
                        onClick = onResume,
                        modifier = Modifier.weight(1f),
                        tooltip = stringResource(R.string.tooltip_timers_resume),
                    )
                }
            }
        }

        if (state.phase == CountdownPhase.IDLE || state.phase == CountdownPhase.FINISHED) {
            var showCustomCountdown by remember { mutableStateOf(false) }
            Spacer(Modifier.height(22.dp))
            ForgeSectionLabel(
                title = stringResource(R.string.timers_presets_header),
                actionLabel = stringResource(R.string.common_edit),
                onActionClick = onOpenEditPresets,
                actionTooltip = stringResource(R.string.tooltip_timers_edit_presets),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presetsSeconds.forEach { sec ->
                    ForgeTonalChip(
                        label = formatCompactSeconds(sec),
                        selected = state.configuredSeconds == sec,
                        onClick = { onSelectDuration(sec) },
                    )
                }
                val isCustomDur = state.configuredSeconds !in presetsSeconds
                ForgeTonalChip(
                    label = if (isCustomDur) {
                        stringResource(R.string.common_custom_value_param, formatCompactSeconds(state.configuredSeconds))
                    } else {
                        stringResource(R.string.common_custom)
                    },
                    selected = isCustomDur,
                    onClick = { showCustomCountdown = true },
                )
            }
            if (showCustomCountdown) {
                ForgeCustomNumberDialog(
                    title = stringResource(R.string.timers_custom_duration_title),
                    initialValue = state.configuredSeconds.toString(),
                    unitSuffix = "s",
                    minValue = 5.0,
                    maxValue = 36000.0,
                    onConfirm = { v ->
                        showCustomCountdown = false
                        onSelectDuration(v.toInt().coerceIn(5, 36000))
                    },
                    onDismiss = { showCustomCountdown = false },
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TabataPane(
    state: TabataUiState,
    onConfigure: (workSec: Int, restSec: Int, rounds: Int) -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkip: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val progress = when (state.phase) {
            TabataPhase.IDLE -> 1f
            TabataPhase.DONE -> 0f
            else -> if (state.phaseTotalMs > 0L) (state.phaseRemainingMs.toFloat() / state.phaseTotalMs.toFloat()).coerceIn(0f, 1f) else 0f
        }
        val remSec = when (state.phase) {
            TabataPhase.IDLE -> state.workSeconds
            TabataPhase.DONE -> 0
            else -> ((state.phaseRemainingMs + 999L) / 1000L).toInt()
        }
        val phaseLabel = when (state.phase) {
            TabataPhase.IDLE -> stringResource(R.string.timers_tabata_config_summary, state.totalRounds, state.workSeconds, state.restSeconds)
            TabataPhase.PREP -> stringResource(R.string.timers_status_get_ready)
            TabataPhase.WORK -> stringResource(R.string.timers_tabata_work_round, state.currentRound, state.totalRounds)
            TabataPhase.REST -> stringResource(R.string.timers_tabata_rest_round, state.currentRound, state.totalRounds)
            TabataPhase.DONE -> stringResource(R.string.timers_tabata_complete)
        }

        CircularProgressClock(
            progress = progress,
            ringColor = when (state.phase) {
                TabataPhase.WORK -> c.accent
                TabataPhase.REST -> c.inkSecondary
                TabataPhase.PREP -> c.inkMuted
                else -> c.accent
            },
            trackColor = c.surfaceSubtle,
            phaseLabel = phaseLabel,
            timeText = UnitConverter.formatCountdownSeconds(remSec),
        )

        Spacer(Modifier.height(18.dp))

        when {
            state.phase == TabataPhase.IDLE || state.phase == TabataPhase.DONE -> {
                ForgePrimaryButton(
                    text = if (state.phase == TabataPhase.DONE) stringResource(R.string.timers_run_again) else stringResource(R.string.timers_start_tabata),
                    icon = Icons.Default.PlayArrow,
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth(),
                    tooltip = stringResource(R.string.tooltip_timers_start),
                )
            }
            state.paused -> {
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
                    ForgePrimaryButton(
                        text = stringResource(R.string.common_resume),
                        icon = Icons.Default.PlayArrow,
                        onClick = onResume,
                        modifier = Modifier.weight(1f),
                        tooltip = stringResource(R.string.tooltip_timers_resume),
                    )
                }
            }
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ForgeTonalButton(
                        text = stringResource(R.string.common_skip),
                        icon = Icons.Default.SkipNext,
                        onClick = onSkip,
                        modifier = Modifier.weight(1f),
                        tooltip = stringResource(R.string.tooltip_timers_skip),
                    )
                    ForgeAccentButton(
                        text = stringResource(R.string.common_pause),
                        icon = Icons.Default.Pause,
                        onClick = onPause,
                        modifier = Modifier.weight(1f),
                        tooltip = stringResource(R.string.tooltip_timers_pause),
                    )
                }
            }
        }

        if (state.phase == TabataPhase.IDLE || state.phase == TabataPhase.DONE) {
            Spacer(Modifier.height(22.dp))
            ForgeSectionLabel(title = stringResource(R.string.timers_protocol_header), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ForgeTonalChip(
                    label = stringResource(R.string.timers_preset_classic),
                    selected = state.workSeconds == 20 && state.restSeconds == 10 && state.totalRounds == 8,
                    onClick = { onConfigure(20, 10, 8) },
                )
                ForgeTonalChip(
                    label = stringResource(R.string.timers_preset_hiit),
                    selected = state.workSeconds == 30 && state.restSeconds == 30 && state.totalRounds == 10,
                    onClick = { onConfigure(30, 30, 10) },
                )
                ForgeTonalChip(
                    label = stringResource(R.string.timers_preset_emom),
                    selected = state.workSeconds == 45 && state.restSeconds == 15 && state.totalRounds == 6,
                    onClick = { onConfigure(45, 15, 6) },
                )
            }
            Spacer(Modifier.height(14.dp))
            var editingTabataField by remember { mutableStateOf<String?>(null) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TabataStepperTile(
                    label = stringResource(R.string.timers_col_work_s),
                    value = state.workSeconds,
                    canMinus = state.workSeconds > 5,
                    canPlus = state.workSeconds < 600,
                    onMinus = { onConfigure((state.workSeconds - 5).coerceAtLeast(5), state.restSeconds, state.totalRounds) },
                    onPlus = { onConfigure((state.workSeconds + 5).coerceAtMost(600), state.restSeconds, state.totalRounds) },
                    onEditValue = { editingTabataField = "work" },
                    modifier = Modifier.weight(1f),
                )
                TabataStepperTile(
                    label = stringResource(R.string.timers_col_rest_s),
                    value = state.restSeconds,
                    canMinus = state.restSeconds > 0,
                    canPlus = state.restSeconds < 600,
                    onMinus = { onConfigure(state.workSeconds, (state.restSeconds - 5).coerceAtLeast(0), state.totalRounds) },
                    onPlus = { onConfigure(state.workSeconds, (state.restSeconds + 5).coerceAtMost(600), state.totalRounds) },
                    onEditValue = { editingTabataField = "rest" },
                    modifier = Modifier.weight(1f),
                )
                TabataStepperTile(
                    label = stringResource(R.string.timers_col_rounds),
                    value = state.totalRounds,
                    canMinus = state.totalRounds > 1,
                    canPlus = state.totalRounds < 50,
                    onMinus = { onConfigure(state.workSeconds, state.restSeconds, (state.totalRounds - 1).coerceAtLeast(1)) },
                    onPlus = { onConfigure(state.workSeconds, state.restSeconds, (state.totalRounds + 1).coerceAtMost(50)) },
                    onEditValue = { editingTabataField = "rounds" },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tabata_edit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = c.inkMuted,
            )
            when (editingTabataField) {
                "work" -> ForgeCustomNumberDialog(
                    title = stringResource(R.string.timers_col_work_s),
                    initialValue = state.workSeconds.toString(),
                    unitSuffix = "s",
                    minValue = 5.0,
                    maxValue = 600.0,
                    onConfirm = { v ->
                        editingTabataField = null
                        onConfigure(v.toInt().coerceIn(5, 600), state.restSeconds, state.totalRounds)
                    },
                    onDismiss = { editingTabataField = null },
                )
                "rest" -> ForgeCustomNumberDialog(
                    title = stringResource(R.string.timers_col_rest_s),
                    initialValue = state.restSeconds.toString(),
                    unitSuffix = "s",
                    minValue = 0.0,
                    maxValue = 600.0,
                    onConfirm = { v ->
                        editingTabataField = null
                        onConfigure(state.workSeconds, v.toInt().coerceIn(0, 600), state.totalRounds)
                    },
                    onDismiss = { editingTabataField = null },
                )
                "rounds" -> ForgeCustomNumberDialog(
                    title = stringResource(R.string.timers_col_rounds),
                    initialValue = state.totalRounds.toString(),
                    unitSuffix = "",
                    minValue = 1.0,
                    maxValue = 50.0,
                    onConfirm = { v ->
                        editingTabataField = null
                        onConfigure(state.workSeconds, state.restSeconds, v.toInt().coerceIn(1, 50))
                    },
                    onDismiss = { editingTabataField = null },
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun TabataStepperTile(
    label: String,
    value: Int,
    canMinus: Boolean,
    canPlus: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onEditValue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    ForgeSurface(
        modifier = modifier,
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(10.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            ForgeTooltipBox(tooltip = stringResource(R.string.tabata_edit_hint)) {
                Text(
                    text = value.toString(),
                    style = ForgeNumericStyles.metricMedium,
                    color = c.accent,
                    modifier = Modifier
                        .clickable(onClick = onEditValue)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_decrease_param, label),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMinus()
                    },
                    enabled = canMinus,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = stringResource(R.string.common_decrease_param, label),
                        tint = if (canMinus) c.inkSecondary else c.inkMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_increase_param, label),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPlus()
                    },
                    enabled = canPlus,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.common_increase_param, label),
                        tint = if (canPlus) c.accent else c.inkMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CircularProgressClock(
    progress: Float,
    ringColor: Color,
    trackColor: Color,
    phaseLabel: String,
    timeText: String,
) {
    val c = ForgeThemeTokens.colors
    Box(
        modifier = Modifier.size(220.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val strokeWidth = 8.dp.toPx()
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }
        Column(
            modifier = Modifier.padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = phaseLabel,
                style = MaterialTheme.typography.labelSmall.merge(ForgeNumericStyles.metricSmall),
                color = c.inkMuted,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = timeText,
                style = ForgeNumericStyles.countdownHero,
                color = c.inkPrimary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CountdownPresetsEditorSheet(
    presets: List<Int>,
    onSave: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var items by remember { mutableStateOf(presets) }
    var newPresetText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.timers_presets_sheet_title), style = MaterialTheme.typography.titleMedium, color = c.inkPrimary)
                ForgeTooltipIconButton(tooltip = stringResource(R.string.common_close), onClick = onDismiss) {
                    Icon(Icons.Default.Close, stringResource(R.string.common_close), tint = c.inkSecondary)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items.forEach { sec ->
                    ForgeTonalChip(
                        label = "${formatCompactSeconds(sec)} ×",
                        selected = true,
                        onClick = { items = items.filterNot { it == sec } },
                    )
                }
            }

            val focusManager = LocalFocusManager.current
            val parsedPending = newPresetText.toIntOrNull()?.coerceIn(5, 36000)
            val canAddPreset = parsedPending != null && parsedPending !in items
            val addPendingPreset: () -> Unit = {
                if (parsedPending != null && parsedPending !in items) {
                    items = (items + parsedPending).sorted()
                    newPresetText = ""
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newPresetText,
                    onValueChange = { newPresetText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(stringResource(R.string.timers_add_preset_label)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (canAddPreset) addPendingPreset() else focusManager.clearFocus()
                        },
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.tooltip_timers_add_preset),
                    onClick = addPendingPreset,
                    enabled = canAddPreset,
                ) {
                    Icon(
                        Icons.Default.Add,
                        stringResource(R.string.timers_add_preset_desc),
                        tint = if (canAddPreset) c.accent else c.inkMuted.copy(alpha = 0.4f),
                    )
                }
            }

            ForgePrimaryButton(
                text = stringResource(R.string.timers_save_presets),
                tooltip = stringResource(R.string.tooltip_timers_save_presets),
                onClick = {
                    val pending = newPresetText.toIntOrNull()?.coerceIn(5, 36000)
                    val merged = if (pending != null && pending !in items) {
                        (items + pending).sorted()
                    } else {
                        items
                    }
                    onSave(merged.ifEmpty { listOf(30, 60, 90, 120) })
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun QuickTimerSettingsSheet(
    prepSeconds: Int,
    intervalEnabled: Boolean,
    intervalSeconds: Int,
    onUpdate: (prep: Int, intervalEnabled: Boolean, intervalSeconds: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var prep by remember { mutableIntStateOf(prepSeconds) }
    var beepEnabled by remember { mutableStateOf(intervalEnabled) }
    var beepSec by remember { mutableIntStateOf(intervalSeconds) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
    ) {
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
                Text(
                    text = stringResource(R.string.timers_quick_settings_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                ForgeTooltipIconButton(tooltip = stringResource(R.string.common_close), onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), tint = c.inkSecondary)
                }
            }

            var showCustomPrep by remember { mutableStateOf(false) }
            var showCustomBeep by remember { mutableStateOf(false) }

            Text(stringResource(R.string.settings_prep_countdown), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0, 3, 5, 10).forEach { sec ->
                    ForgeTonalChip(
                        label = if (sec == 0) stringResource(R.string.common_off) else "${sec}s",
                        selected = prep == sec,
                        onClick = { prep = sec },
                    )
                }
                val isCustomPrep = prep !in listOf(0, 3, 5, 10)
                ForgeTonalChip(
                    label = if (isCustomPrep) {
                        stringResource(R.string.common_custom_value_param, "${prep}s")
                    } else {
                        stringResource(R.string.common_custom)
                    },
                    selected = isCustomPrep,
                    onClick = { showCustomPrep = true },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_interval_beep_title), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                    Text(stringResource(R.string.timers_interval_beep_sub), style = MaterialTheme.typography.bodySmall, color = c.inkSecondary)
                }
                Switch(
                    checked = beepEnabled,
                    onCheckedChange = { beepEnabled = it },
                    colors = forgeSwitchColors(),
                )
            }

            if (beepEnabled) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(15, 30, 60, 120).forEach { sec ->
                        ForgeTonalChip(
                            label = formatCompactSeconds(sec),
                            selected = beepSec == sec,
                            onClick = { beepSec = sec },
                        )
                    }
                    val isCustomBeep = beepSec !in listOf(15, 30, 60, 120)
                    ForgeTonalChip(
                        label = if (isCustomBeep) {
                            stringResource(R.string.common_custom_value_param, formatCompactSeconds(beepSec))
                        } else {
                            stringResource(R.string.common_custom)
                        },
                        selected = isCustomBeep,
                        onClick = { showCustomBeep = true },
                    )
                }
            }

            if (showCustomPrep) {
                ForgeCustomNumberDialog(
                    title = stringResource(R.string.settings_prep_countdown),
                    initialValue = prep.coerceAtLeast(1).toString(),
                    unitSuffix = "s",
                    minValue = 1.0,
                    maxValue = 60.0,
                    onConfirm = { v ->
                        prep = v.toInt().coerceIn(1, 60)
                        showCustomPrep = false
                    },
                    onDismiss = { showCustomPrep = false },
                )
            }
            if (showCustomBeep) {
                ForgeCustomNumberDialog(
                    title = stringResource(R.string.settings_interval_beep_title),
                    initialValue = beepSec.toString(),
                    unitSuffix = "s",
                    minValue = 5.0,
                    maxValue = 600.0,
                    onConfirm = { v ->
                        beepSec = v.toInt().coerceIn(5, 600)
                        showCustomBeep = false
                    },
                    onDismiss = { showCustomBeep = false },
                )
            }

            ForgePrimaryButton(
                text = stringResource(R.string.common_apply),
                onClick = { onUpdate(prep, beepEnabled, beepSec) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun formatStopwatchMs(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalTenths = clamped / 100L
    val tenths = (totalTenths % 10L).toInt()
    val totalSec = (totalTenths / 10L).toInt()
    val mins = totalSec / 60
    val secs = totalSec % 60
    return String.format(Locale.US, "%02d:%02d.%d", mins, secs, tenths)
}

private fun formatCompactSeconds(sec: Int): String = when {
    sec >= 60 && sec % 60 == 0 -> "${sec / 60}m"
    sec >= 60 -> "${sec / 60}m ${sec % 60}s"
    else -> "${sec}s"
}
