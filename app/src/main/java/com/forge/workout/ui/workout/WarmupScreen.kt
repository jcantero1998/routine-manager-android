package com.forge.workout.ui.workout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.KeepScreenOnEffect
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WarmupScreen(
    container: AppContainer,
    onContinueToWorkout: () -> Unit,
    onCancelWorkout: () -> Unit = onContinueToWorkout,
) {
    val active by container.workoutRepository.observeActiveSession()
        .collectAsStateWithLifecycle(initialValue = null)
    val settings by container.settingsRepository.settingsFlow
        .collectAsStateWithLifecycle(initialValue = com.forge.workout.domain.model.AppSettings())
    KeepScreenOnEffect(settings.keepScreenOn)
    val scope = rememberCoroutineScope()
    val c = ForgeThemeTokens.colors

    val haptics = LocalHapticFeedback.current
    val startTime = rememberSaveable { System.currentTimeMillis() }
    var nowMs by rememberSaveable { mutableLongStateOf(startTime) }
    var notes by rememberSaveable { mutableStateOf("") }
    var showCancelConfirm by rememberSaveable { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(500L)
        }
    }

    val elapsedMs = (nowMs - startTime).coerceAtLeast(0L)
    val canCancelSession = (active?.totalCompletedSets ?: 0) == 0
    val quickTags = listOf(
        stringResource(R.string.warmup_tag_mobility),
        stringResource(R.string.warmup_tag_cardio),
        stringResource(R.string.warmup_tag_approach),
        stringResource(R.string.warmup_tag_foam_roll),
    )
    val skipAndOpenWorkout: () -> Unit = {
        if (!isSubmitting) {
            isSubmitting = true
            val sessionId = active?.session?.id
            scope.launch {
                try {
                    if (sessionId != null) {
                        container.workoutEngine.skipWarmup(sessionId)
                    }
                    withContext(Dispatchers.Main.immediate) {
                        onContinueToWorkout()
                    }
                } finally {
                    isSubmitting = false
                }
            }
        }
    }
    val handleBack: () -> Unit = {
        if (canCancelSession) {
            showCancelConfirm = true
        } else {
            skipAndOpenWorkout()
        }
    }

    BackHandler(onBack = handleBack)

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.warmup_title),
                onBack = handleBack,
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                ForgeHairline()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ForgePrimaryButton(
                        text = stringResource(R.string.warmup_start_lifting),
                        icon = Icons.Default.PlayArrow,
                        loading = isSubmitting,
                        tooltip = stringResource(R.string.tooltip_warmup_start_lifting),
                        onClick = {
                            if (isSubmitting) return@ForgePrimaryButton
                            isSubmitting = true
                            val sessionId = active?.session?.id
                            scope.launch {
                                try {
                                    if (sessionId != null) {
                                        container.workoutEngine.recordWarmup(sessionId, elapsedMs, notes)
                                    }
                                    withContext(Dispatchers.Main.immediate) {
                                        onContinueToWorkout()
                                    }
                                } finally {
                                    isSubmitting = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ForgeTonalButton(
                        text = stringResource(R.string.warmup_skip),
                        enabled = !isSubmitting,
                        onClick = skipAndOpenWorkout,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_warmup_skip),
                    )
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.warmup_prep_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = UnitConverter.formatDurationMs(elapsedMs),
                        style = ForgeNumericStyles.countdownHero,
                        color = c.inkPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    val emptyWorkoutLabel = stringResource(R.string.common_empty_workout)
                    Text(
                        text = active?.session?.routineNameSnapshot?.ifBlank { emptyWorkoutLabel } ?: stringResource(R.string.warmup_session_fallback),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column {
                Text(stringResource(R.string.warmup_quick_notes), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    quickTags.forEach { tag ->
                        val hasTag = notes.lineSequence().any { it.trim().equals(tag, ignoreCase = true) }
                        ForgeTonalChip(
                            label = tag,
                            selected = hasTag,
                            onClick = {
                                if (settings.vibrationEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                val lines = notes.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                notes = if (hasTag) {
                                    lines.filterNot { it.equals(tag, ignoreCase = true) }.joinToString("\n")
                                } else {
                                    (lines + tag).joinToString("\n")
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.warmup_notes_label)) },
                    minLines = 3,
                    maxLines = 6,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showCancelConfirm) {
        ForgeConfirmDialog(
            title = stringResource(R.string.warmup_cancel_title),
            message = stringResource(R.string.warmup_cancel_desc),
            confirmLabel = stringResource(R.string.common_discard),
            isDestructive = true,
            onConfirm = {
                showCancelConfirm = false
                val sessionId = active?.session?.id
                scope.launch {
                    if (sessionId != null) {
                        container.workoutEngine.discardWorkout(sessionId)
                    }
                    withContext(Dispatchers.Main.immediate) {
                        onCancelWorkout()
                    }
                }
            },
            onDismiss = { showCancelConfirm = false },
        )
    }
}
