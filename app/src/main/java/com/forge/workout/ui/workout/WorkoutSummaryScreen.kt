package com.forge.workout.ui.workout

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.stats.StatsEngine
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedPluralsSets
import com.forge.workout.ui.i18n.localizedValue
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutSummaryScreen(
    sessionId: String,
    container: AppContainer,
    onDone: () -> Unit,
) {
    val sessionDetails by container.workoutRepository.observeSessionById(sessionId)
        .collectAsStateWithLifecycle(initialValue = null)
    val allSessions by container.workoutRepository.observeCompletedSessions()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allExercises by container.exerciseRepository.observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by container.settingsRepository.settingsFlow
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val bwList by container.metricsRepository.observeBodyweight()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val scope = rememberCoroutineScope()
    val c = ForgeThemeTokens.colors
    val details = sessionDetails
    if (details == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    var notes by remember(details.session.id) { mutableStateOf(details.session.notes) }
    var cooldownExpanded by remember { mutableStateOf(false) }
    var cooldownStartMs by remember(details.session.id) { mutableStateOf<Long?>(null) }
    var cooldownNow by remember(details.session.id) { mutableLongStateOf(System.currentTimeMillis()) }
    var cooldownNotes by remember { mutableStateOf("") }
    var recordCooldown by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(cooldownExpanded, recordCooldown) {
        if ((cooldownExpanded || recordCooldown) && cooldownStartMs == null) {
            val now = System.currentTimeMillis()
            cooldownStartMs = now
            cooldownNow = now
        }
        while (cooldownExpanded) {
            cooldownNow = System.currentTimeMillis()
            delay(500L)
        }
    }

    val exercisesById = remember(allExercises) { allExercises.associateBy { it.id } }
    val latestBw = bwList.firstOrNull()?.weightKg

    val totalVolumeKg = remember(details, exercisesById, settings, latestBw) {
        StatsEngine.volumeOfSession(details) { entry ->
            StatsEngine.normalizationForEntry(entry, exercisesById, settings, latestBw)
        }
    }

    val prs = remember(details, allSessions, exercisesById, settings, latestBw) {
        StatsEngine.prsAchievedInSession(
            target = details,
            allCompletedSessions = allSessions,
            exercisesById = exercisesById,
            settings = settings,
            latestBodyweightKg = latestBw,
        )
    }

    val cooldownElapsedMs = cooldownStartMs?.let { (cooldownNow - it).coerceAtLeast(0L) } ?: 0L
    val cooldownTags = listOf(
        stringResource(R.string.summary_tag_stretching),
        stringResource(R.string.summary_tag_foam_roll),
        stringResource(R.string.summary_tag_walk),
        stringResource(R.string.summary_tag_breathing),
    )
    val saveAndExit: () -> Unit = {
        if (!isSaving) {
            isSaving = true
            scope.launch {
                container.workoutEngine.updateSessionNotes(sessionId, notes)
                if (recordCooldown || cooldownNotes.isNotBlank()) {
                    container.workoutEngine.recordCooldown(
                        sessionId = sessionId,
                        durationMs = cooldownElapsedMs,
                        notes = cooldownNotes,
                    )
                }
                withContext(Dispatchers.Main.immediate) {
                    onDone()
                }
            }
        }
    }

    BackHandler(onBack = saveAndExit)

    Scaffold(
        containerColor = c.canvas,
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                ForgeHairline()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    ForgePrimaryButton(
                        text = stringResource(R.string.summary_save_workout),
                        enabled = !isSaving,
                        icon = Icons.Default.Check,
                        onClick = saveAndExit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(20.dp))

            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(30.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.summary_complete_badge),
                style = MaterialTheme.typography.displaySmall,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(4.dp))
            val emptyWorkoutLabel = stringResource(R.string.common_empty_workout)
            Text(
                text = details.session.routineNameSnapshot.ifBlank { emptyWorkoutLabel },
                style = MaterialTheme.typography.titleMedium,
                color = c.inkSecondary,
            )

            Spacer(Modifier.height(24.dp))
            ForgeHairline()
            Spacer(Modifier.height(18.dp))

            // Borderless 3-column typographic metric strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SummaryStatColumn(
                    label = stringResource(R.string.summary_stat_duration),
                    value = UnitConverter.formatDurationMs(details.session.netDurationMs()),
                    modifier = Modifier.weight(1f),
                )
                SummaryStatColumn(
                    label = stringResource(R.string.summary_stat_sets),
                    value = "${details.totalCompletedSets}/${details.totalSets}",
                    modifier = Modifier.weight(1f),
                )
                if (totalVolumeKg > 0.0) {
                    SummaryStatColumn(
                        label = stringResource(R.string.summary_stat_volume),
                        value = UnitConverter.formatVolume(totalVolumeKg, settings.weightUnit),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            ForgeHairline()

            if (prs.isNotEmpty()) {
                Spacer(Modifier.height(22.dp))
                ForgeSectionLabel(title = stringResource(R.string.summary_prs_header, prs.size))
                Spacer(Modifier.height(6.dp))
                prs.forEachIndexed { idx, pr ->
                    val formatted = pr.metric.localizedValue(pr.value, settings.weightUnit)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pr.exerciseName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = c.inkPrimary,
                            )
                            Text(
                                text = pr.metric.localizedLabel(),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                        }
                        Text(
                            text = formatted,
                            style = ForgeNumericStyles.metricMedium,
                            color = c.accent,
                        )
                    }
                    if (idx < prs.lastIndex) ForgeHairline()
                }
            }

            Spacer(Modifier.height(22.dp))
            ForgeSectionLabel(title = stringResource(R.string.summary_completed_header, details.entries.size))
            Spacer(Modifier.height(6.dp))
            details.entries.forEachIndexed { idx, entryWithSets ->
                val doneCount = entryWithSets.sets.count { it.isCompleted }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = entryWithSets.entry.exerciseNameSnapshot,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "$doneCount/${localizedPluralsSets(entryWithSets.sets.size)}",
                        style = ForgeNumericStyles.metricSmall,
                        color = if (doneCount > 0) c.inkSecondary else c.inkMuted,
                    )
                }
                if (idx < details.entries.lastIndex) ForgeHairline()
            }

            if (settings.cooldownScreenEnabled) {
                Spacer(Modifier.height(14.dp))
                ForgeHairline()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { cooldownExpanded = !cooldownExpanded }
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (recordCooldown) {
                            stringResource(R.string.summary_cooldown_with_time, UnitConverter.formatDurationMs(cooldownElapsedMs))
                        } else {
                            stringResource(R.string.summary_add_cooldown)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (recordCooldown) c.accent else c.inkPrimary,
                    )
                    Icon(
                        imageVector = if (cooldownExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = c.inkSecondary,
                    )
                }

                AnimatedVisibility(visible = cooldownExpanded) {
                    Column(
                        modifier = Modifier.padding(bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = UnitConverter.formatDurationMs(cooldownElapsedMs),
                                style = ForgeNumericStyles.metricLarge,
                                color = c.accent,
                            )
                            ForgeTonalChip(
                                label = if (recordCooldown) stringResource(R.string.summary_cooldown_included) else stringResource(R.string.summary_include_cooldown),
                                selected = recordCooldown,
                                onClick = { recordCooldown = !recordCooldown },
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            cooldownTags.forEach { tag ->
                                ForgeTonalChip(
                                    label = tag,
                                    selected = cooldownNotes.contains(tag, ignoreCase = true),
                                    onClick = {
                                        recordCooldown = true
                                        if (!cooldownNotes.contains(tag, ignoreCase = true)) {
                                            cooldownNotes = if (cooldownNotes.isBlank()) tag else "$cooldownNotes\n$tag"
                                        }
                                    },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = cooldownNotes,
                            onValueChange = {
                                cooldownNotes = it
                                if (it.isNotBlank()) recordCooldown = true
                            },
                            label = { Text(stringResource(R.string.summary_cooldown_notes)) },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            ForgeHairline()
            Spacer(Modifier.height(18.dp))
            ForgeSectionLabel(title = stringResource(R.string.common_notes))
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                placeholder = { Text(stringResource(R.string.summary_session_notes_hint)) },
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SummaryStatColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    Column(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
        Spacer(Modifier.height(4.dp))
        Text(text = value, style = ForgeNumericStyles.metricLarge, color = c.inkPrimary, maxLines = 1)
    }
}
