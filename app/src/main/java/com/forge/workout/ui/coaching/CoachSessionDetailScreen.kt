package com.forge.workout.ui.coaching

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.util.Date

@Composable
fun CoachSessionDetailScreen(
    container: AppContainer,
    clientId: String,
    sessionId: String,
    onBack: () -> Unit,
) {
    val vm: CoachSessionDetailViewModel = viewModel(
        key = "coach-session-$clientId-$sessionId",
        factory = CoachSessionDetailViewModel.factory(container, clientId, sessionId),
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settingsFlow
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val statusMessage by vm.statusMessage.collectAsStateWithLifecycle()
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val snackbarHostState = remember { SnackbarHostState() }
    val resolvedStatus = statusMessage?.asString()

    LaunchedEffect(statusMessage, resolvedStatus) {
        if (statusMessage != null && resolvedStatus != null) {
            snackbarHostState.showSnackbar(resolvedStatus)
            vm.clearStatusMessage()
        }
    }

    Scaffold(
        containerColor = c.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ForgeTopBar(
                title = state.session?.session?.routineNameSnapshot?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.coach_session_detail_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                state.isLoading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = c.accent)
                    }
                }

                state.error != null || state.session == null -> {
                    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                        ForgeEmptyBlock(
                            title = state.error?.asString()
                                ?: stringResource(R.string.coach_session_not_found),
                            description = stringResource(R.string.coaching_load_retry_hint),
                            icon = Icons.Outlined.WarningAmber,
                            primaryActionLabel = stringResource(R.string.coaching_retry),
                            onPrimaryAction = vm::refresh,
                        )
                    }
                }

                else -> {
                    val details = state.session!!
                    val session = details.session
                    val unit = settings.weightUnit
                    val repsUnit = stringResource(R.string.common_reps_short)
                    val dateStr = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
                        .format(Date(session.startedAt))
                    val durMin = (session.netDurationMs() / 60_000L).toInt().coerceAtLeast(1)
                    val volumeKg = details.entries.sumOf { entry ->
                        entry.sets.filter { it.isCompleted && it.setType.countsForStats }
                            .sumOf { st ->
                                if (st.hasSplitSides) {
                                    (st.weightKg ?: 0.0) * (st.reps ?: 0) +
                                        (st.resolvedRightWeightKg() ?: 0.0) * (st.resolvedRightReps() ?: 0)
                                } else {
                                    (st.weightKg ?: 0.0) * (st.reps ?: 0)
                                }
                            }
                    }

                    ForgeSurface(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(18.dp),
                    ) {
                        Text(
                            text = dateStr,
                            style = MaterialTheme.typography.titleMedium,
                            color = c.inkPrimary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.coach_session_duration_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.inkMuted,
                                )
                                Text(
                                    text = "${durMin}m",
                                    style = ForgeNumericStyles.metricMedium,
                                    color = c.inkPrimary,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.coach_session_sets_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.inkMuted,
                                )
                                Text(
                                    text = details.totalCompletedSets.toString(),
                                    style = ForgeNumericStyles.metricMedium,
                                    color = c.inkPrimary,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.coach_session_volume_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.inkMuted,
                                )
                                Text(
                                    text = UnitConverter.formatVolume(volumeKg, unit),
                                    style = ForgeNumericStyles.metricMedium,
                                    color = c.inkPrimary,
                                )
                            }
                        }
                        if (session.notes.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            ForgeHairline()
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = session.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                        }
                    }

                    details.entries.forEach { entryBundle ->
                        ForgeSurface(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Text(
                                text = entryBundle.entry.exerciseNameSnapshot,
                                style = MaterialTheme.typography.titleSmall,
                                color = c.inkPrimary,
                            )
                            if (entryBundle.entry.notes.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = entryBundle.entry.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkMuted,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            val leftCode = stringResource(R.string.workout_side_left_short)
                            val rightCode = stringResource(R.string.workout_side_right_short)
                            entryBundle.sets.forEachIndexed { idx, st ->
                                if (idx > 0) ForgeHairline(Modifier.padding(vertical = 6.dp))
                                val summary = if (st.hasSplitSides) {
                                    val base = com.forge.workout.ui.workout.formatLoggedSetSummary(
                                        set = st,
                                        unit = unit,
                                        leftCode = leftCode,
                                        rightCode = rightCode,
                                        repsUnit = repsUnit,
                                        kind = entryBundle.entry.effectiveKind,
                                        roundsUnit = stringResource(R.string.workout_amrap_rounds_unit),
                                        assistSuffix = stringResource(R.string.modality_assistance_short),
                                    )
                                    if (st.rir != null) "$base · RIR ${st.rir}" else base
                                } else {
                                    buildList {
                                        if (st.weightKg != null) {
                                            add(UnitConverter.formatWeight(st.weightKg, unit))
                                        }
                                        if (st.reps != null) {
                                            add(stringResource(R.string.common_reps_int, st.reps))
                                        }
                                        if (st.timeSeconds != null) {
                                            add(stringResource(R.string.common_seconds_short, st.timeSeconds))
                                        }
                                        if (st.distanceMeters != null) {
                                            add(UnitConverter.formatDistanceMeters(st.distanceMeters))
                                        }
                                        if (st.rir != null) {
                                            add("RIR ${st.rir}")
                                        }
                                    }.joinToString(" · ")
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = buildString {
                                            append("#${idx + 1}")
                                            if (st.setType != SetType.WORKING) append(" (${st.setType.localizedLabel()})")
                                            if (st.side != Side.BOTH) append(" · ${st.side.localizedLabel()}")
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.inkSecondary,
                                    )
                                    Text(
                                        text = summary.ifBlank { "—" },
                                        style = ForgeNumericStyles.metricSmall,
                                        color = c.inkPrimary,
                                    )
                                }
                            }
                        }
                    }

                    CoachNotesPanel(
                        title = stringResource(R.string.coach_notes_session_title),
                        notes = state.notes,
                        isLoading = false,
                        isSubmitting = state.isAddingNote,
                        deletingIds = state.deletingNoteIds,
                        onAddNote = vm::addNote,
                        onDeleteNote = vm::deleteNote,
                    )
                }
            }
        }
    }
}
