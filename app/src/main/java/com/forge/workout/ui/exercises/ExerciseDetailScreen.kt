package com.forge.workout.ui.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.formatRange
import com.forge.workout.domain.stats.BestMetric
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedPluralsSessions
import com.forge.workout.ui.i18n.localizedValue
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun ExerciseDetailScreen(
    exerciseId: String,
    container: AppContainer,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenProgress: (String) -> Unit,
    onOpenAlternative: (String) -> Unit,
    onOpenRoutine: (String) -> Unit,
    onDuplicated: (String) -> Unit = {},
) {
    val vm: ExerciseDetailViewModel = viewModel(
        key = "ex_detail_$exerciseId",
        factory = ExerciseDetailViewModel.factory(exerciseId, container),
    )
    val state by vm.uiState.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var zoomedImageFile by remember { mutableStateOf<Any?>(null) }

    val ex = state.exercise

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = "",
                onBack = onBack,
                actions = {
                    if (ex != null) {
                        ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.ex_detail_edit_desc),
                            onClick = { onEdit(ex.id) },
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.ex_detail_edit_desc), tint = c.inkPrimary)
                        }
                        Box {
                            ForgeTooltipIconButton(
                                tooltip = stringResource(R.string.common_more_options),
                                onClick = { showMenu = true },
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.common_more_options), tint = c.inkPrimary)
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                containerColor = c.surfaceSheet,
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.common_duplicate)) },
                                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                    onClick = {
                                        showMenu = false
                                        vm.duplicate(onDuplicated)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (ex.isArchived) R.string.common_unarchive else R.string.common_archive)) },
                                    leadingIcon = {
                                        Icon(if (ex.isArchived) Icons.Default.Unarchive else Icons.Default.Archive, null)
                                    },
                                    onClick = {
                                        showMenu = false
                                        vm.toggleArchive()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.common_delete), color = c.destructive) },
                                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = c.destructive) },
                                    onClick = {
                                        showMenu = false
                                        showDeleteConfirm = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = c.accent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(28.dp),
                )
            }
            return@Scaffold
        }
        if (ex == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.ex_detail_not_found), color = c.inkSecondary)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text(
                text = ex.name,
                style = MaterialTheme.typography.headlineMedium,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(6.dp))
            val tags = buildList {
                add(ex.kind.localizedLabel())
                if (ex.muscleGroups.isNotEmpty()) {
                    add(ex.muscleGroups.map { it.localizedLabel() }.joinToString(", "))
                }
                if (ex.equipment.isNotEmpty()) {
                    add(ex.equipment.map { it.localizedLabel() }.joinToString(", "))
                }
                if (ex.unilateral) add(stringResource(R.string.common_unilateral))
                if (ex.isArchived) add(stringResource(R.string.common_archived))
            }.joinToString(" · ")
            Text(
                text = tags,
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkSecondary,
            )

            val resolvedImages = remember(ex.imagePaths) {
                ex.imagePaths.mapNotNull { relPath -> container.imageStorageManager.resolveModel(relPath) }
            }
            if (resolvedImages.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    resolvedImages.forEach { model ->
                        com.forge.workout.ui.components.ForgeTooltipBox(
                            tooltip = stringResource(R.string.tooltip_workout_photo_zoom),
                        ) {
                            AsyncImage(
                                model = model,
                                contentDescription = stringResource(R.string.ex_detail_photo_desc),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(116.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { zoomedImageFile = model },
                            )
                        }
                    }
                }
            }
            }

            Spacer(Modifier.height(22.dp))

            // Personal Best Highlight
            com.forge.workout.ui.components.ForgeTooltipBox(
                tooltip = stringResource(R.string.tooltip_exercise_view_progress),
            ) {
                ForgeSurface(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenProgress(ex.id) },
                    contentPadding = PaddingValues(20.dp),
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.bestRecord != null) {
                                stringResource(R.string.ex_detail_pb_header, state.bestMetric.localizedLabel().uppercase(locale))
                            } else {
                                stringResource(R.string.ex_detail_progression_header)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accent,
                        )
                        Spacer(Modifier.height(6.dp))
                        val best = state.bestRecord
                        if (best != null) {
                            Text(
                                text = state.bestMetric.localizedValue(best.value, state.settings.weightUnit),
                                style = ForgeNumericStyles.metricLarge,
                                color = c.inkPrimary,
                            )
                            val dateStr = DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
                                .format(Date(best.sessionDate))
                            val sessionsStr = localizedPluralsSessions(state.sessionCount)
                            Text(
                                text = stringResource(R.string.ex_detail_meta_date_sessions, dateStr, sessionsStr),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.ex_detail_no_sets),
                                style = MaterialTheme.typography.titleMedium,
                                color = c.inkPrimary,
                            )
                            Text(
                                text = stringResource(R.string.ex_detail_tap_charts),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.ex_detail_view_charts_desc),
                        tint = c.inkMuted,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            ForgeSectionLabel(title = stringResource(R.string.ex_detail_defaults))
            Spacer(Modifier.height(6.dp))
            val summary = formatExerciseTargetsSummary(ex, state.settings)
                .ifEmpty { stringResource(R.string.ex_detail_none_configured) }
            Text(
                text = summary,
                style = ForgeNumericStyles.metricMedium,
                color = c.inkPrimary,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            if (ex.kind.allowsOptionalWeight) {
                val baseWeightMode = when {
                    ex.weightCountMode == WeightCountMode.PER_SIDE && ex.unilateral ->
                        stringResource(R.string.ex_detail_per_limb)
                    ex.weightCountMode == WeightCountMode.PER_SIDE ->
                        stringResource(R.string.ex_detail_per_side)
                    else ->
                        stringResource(R.string.ex_detail_total_weight)
                }
                val barSuffix = when {
                    !ex.weightIncludesBar -> {
                        val bar = ex.customBarWeightKg ?: state.settings.defaultBarbellKg
                        stringResource(R.string.ex_detail_bar_added, UnitConverter.formatWeight(bar, state.settings.weightUnit))
                    }
                    ex.usesBar -> {
                        val bar = ex.customBarWeightKg ?: state.settings.defaultBarbellKg
                        stringResource(R.string.ex_detail_bar_included, UnitConverter.formatWeight(bar, state.settings.weightUnit))
                    }
                    else -> ""
                }
                Text(
                    text = baseWeightMode + barSuffix,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                )
            }
            if (ex.defaultSetTargets.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                ex.defaultSetTargets.forEachIndexed { idx, st ->
                    val parts = buildList {
                        if (ex.kind.allowsOptionalWeight && st.weightKg != null) {
                            add(UnitConverter.formatWeight(st.weightKg, state.settings.weightUnit))
                        }
                        if (ex.kind.requiresReps) {
                            val r = formatRange(st.reps, st.repsMax)
                            if (r.isNotEmpty()) add(stringResource(R.string.common_reps_value, r))
                        }
                        if (ex.kind.requiresTime && st.timeSeconds != null) {
                            add(stringResource(R.string.common_seconds_short, st.timeSeconds))
                        }
                        if (ex.kind.requiresDistance && st.distanceMeters != null) {
                            add(UnitConverter.formatDistanceMeters(st.distanceMeters))
                        }
                        val rir = formatRange(st.rir, st.rirMax)
                        if (rir.isNotEmpty()) add(stringResource(R.string.common_rir_value, rir))
                    }
                    if (parts.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.ex_detail_set_line, idx + 1, parts.joinToString(" · ")),
                            style = ForgeNumericStyles.metricSmall,
                            color = c.inkSecondary,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }

            if (ex.notes.isNotBlank()) {
                Spacer(Modifier.height(22.dp))
                ForgeSectionLabel(title = stringResource(R.string.ex_detail_instructions))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = ex.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkPrimary,
                )
            }

            if (state.alternatives.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                ForgeSectionLabel(title = stringResource(R.string.ex_detail_alternatives))
                Spacer(Modifier.height(4.dp))
                state.alternatives.forEachIndexed { idx, alt ->
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_exercise_row),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenAlternative(alt.id) }
                                .padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = alt.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = c.inkPrimary,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = c.inkMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (idx < state.alternatives.lastIndex) ForgeHairline()
                }
            }

            if (state.usedInRoutines.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                ForgeSectionLabel(title = stringResource(R.string.ex_detail_used_in_routines))
                Spacer(Modifier.height(4.dp))
                state.usedInRoutines.forEachIndexed { idx, routine ->
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_routine_row),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenRoutine(routine.id) }
                                .padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = routine.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = c.inkPrimary,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = c.inkMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (idx < state.usedInRoutines.lastIndex) ForgeHairline()
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }

    if (showDeleteConfirm && ex != null) {
        val message = if (state.hasHistory) {
            stringResource(R.string.ex_detail_delete_history_msg)
        } else {
            stringResource(R.string.ex_detail_delete_plain_msg, ex.name)
        }
        ForgeConfirmDialog(
            title = stringResource(R.string.ex_detail_delete_title),
            message = message,
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                vm.deleteExercise(onDeleted = onBack)
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }

    val zoomFile = zoomedImageFile
    if (zoomFile != null) {
        Dialog(onDismissRequest = { zoomedImageFile = null }) {
            AsyncImage(
                model = zoomFile,
                contentDescription = stringResource(R.string.ex_detail_zoomed_photo),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { zoomedImageFile = null },
            )
        }
    }
}
