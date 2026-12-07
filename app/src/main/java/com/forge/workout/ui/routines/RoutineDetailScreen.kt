package com.forge.workout.ui.routines

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.RoutineExerciseDetail
import com.forge.workout.domain.model.SupersetLayout
import com.forge.workout.domain.model.formatRange
import com.forge.workout.domain.share.RoutineShareCodec
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.i18n.localizedPluralsExercises
import com.forge.workout.ui.i18n.localizedPluralsSessions
import com.forge.workout.ui.i18n.localizedWeekdayShort
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.util.Locale

@Composable
fun RoutineDetailScreen(
    routineId: String,
    container: AppContainer,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenExercise: (String) -> Unit,
    onDuplicated: (String) -> Unit,
    onStartWorkout: (withWarmup: Boolean) -> Unit,
    onLogPastWorkout: (String) -> Unit = {},
) {
    val vm: RoutineDetailViewModel = viewModel(
        key = "rt_detail_$routineId",
        factory = RoutineDetailViewModel.factory(routineId, container),
    )
    val state by vm.uiState.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDuplicateDialog by remember { mutableStateOf(false) }
    var duplicateName by remember { mutableStateOf("") }
    var editingItem by remember { mutableStateOf<RoutineExerciseDetail?>(null) }

    val detail = state.detail
    val routine = detail?.routine

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = "",
                onBack = onBack,
                actions = {
                    if (routine != null) {
                        ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.rt_detail_edit_desc),
                            onClick = { onEdit(routine.id) },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.rt_detail_edit_desc),
                                tint = c.inkPrimary,
                            )
                        }
                        Box {
                            ForgeTooltipIconButton(
                                tooltip = stringResource(R.string.common_more_options),
                                onClick = { showMenu = true },
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.common_more_options),
                                    tint = c.inkPrimary,
                                )
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                containerColor = c.surfaceSheet,
                            ) {
                                if (!state.hasActiveWorkout) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.rt_detail_start_warmup)) },
                                        leadingIcon = { Icon(Icons.Default.Timer, null) },
                                        onClick = {
                                            showMenu = false
                                            vm.startWorkout(forceWarmup = true, onStarted = onStartWorkout)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.rt_detail_log_past)) },
                                    leadingIcon = { Icon(Icons.Default.History, null) },
                                    onClick = {
                                        showMenu = false
                                        onLogPastWorkout(routine.id)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.rt_detail_share_link)) },
                                    leadingIcon = { Icon(Icons.Default.Share, null) },
                                    onClick = {
                                        showMenu = false
                                        val shareDetail = detail ?: return@DropdownMenuItem
                                        val url = RoutineShareCodec.encodeShareUrl(shareDetail)
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, routine.name)
                                            putExtra(Intent.EXTRA_TEXT, "${routine.name}\n$url")
                                        }
                                        val shareChooserTitle = resources.getString(R.string.rt_detail_share_chooser)
                                        context.startActivity(
                                            Intent.createChooser(
                                                sendIntent,
                                                shareChooserTitle,
                                            ),
                                        )
                                    },
                                )
                                val defaultDupName = stringResource(R.string.common_copy_suffix, routine.name)
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.common_duplicate)) },
                                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                    onClick = {
                                        showMenu = false
                                        duplicateName = defaultDupName
                                        showDuplicateDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(stringResource(if (routine.isArchived) R.string.common_unarchive else R.string.common_archive))
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (routine.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                            null,
                                        )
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
        bottomBar = {
            if (routine != null && detail.items.isNotEmpty() && !state.hasActiveWorkout) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ForgeHairline()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    ) {
                        ForgePrimaryButton(
                            text = stringResource(R.string.home_start_workout),
                            icon = Icons.Default.PlayArrow,
                            onClick = { vm.startWorkout(forceWarmup = null, onStarted = onStartWorkout) },
                            modifier = Modifier.fillMaxWidth(),
                            tooltip = stringResource(R.string.tooltip_routines_start),
                        )
                    }
                }
            }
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
        if (routine == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.rt_detail_not_found), color = c.inkSecondary)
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
                text = routine.name,
                style = MaterialTheme.typography.headlineMedium,
                color = c.inkPrimary,
            )

            if (routine.description.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = routine.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkSecondary,
                )
            }

            Spacer(Modifier.height(10.dp))

            // Quiet single-line metadata summary (replaces stat cards)
            val exCountStr = localizedPluralsExercises(detail.items.size)
            val daysStr = routine.scheduledDays.sorted().map { localizedWeekdayShort(it) }.joinToString(", ")
            val sessionsStr = if (state.sessionCount > 0) localizedPluralsSessions(state.sessionCount) else null
            val avgStr = if (state.sessionCount > 0 && state.avgVolumeKg > 0.0) {
                stringResource(
                    R.string.rt_detail_avg_volume,
                    UnitConverter.formatVolume(state.avgVolumeKg, state.settings.weightUnit),
                )
            } else null
            val metaLine = buildList {
                add(exCountStr)
                if (daysStr.isNotEmpty()) add(daysStr)
                if (sessionsStr != null) add(sessionsStr)
                if (avgStr != null) add(avgStr)
            }.joinToString(" · ")
            Text(
                text = metaLine,
                style = ForgeNumericStyles.metricSmall,
                color = c.inkMuted,
            )

            Spacer(Modifier.height(24.dp))
            ForgeSectionLabel(
                title = stringResource(R.string.rt_detail_exercises_header, detail.items.size),
                actionLabel = stringResource(R.string.common_edit),
                onActionClick = { onEdit(routine.id) },
            )
            Spacer(Modifier.height(6.dp))

            if (detail.items.isEmpty()) {
                Text(
                    text = stringResource(R.string.rt_detail_no_exercises),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkSecondary,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                val supersetLabels = SupersetLayout.computeLabels(detail.items.map { it.prescription.supersetGroup })
                detail.items.forEachIndexed { idx, item ->
                    val ssLabel = supersetLabels.getOrNull(idx)
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_routine_prescription_row),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingItem = item }
                                .padding(vertical = 16.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                        Box(
                            modifier = Modifier.width(38.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (ssLabel != null) {
                                Text(
                                    text = ssLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = c.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(c.accentTint)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            } else {
                                Text(
                                    text = String.format(Locale.US, "%02d", idx + 1),
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.inkMuted,
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.exercise.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = formatPrescriptionSummary(item.prescription, item.exercise, state.settings),
                                style = ForgeNumericStyles.metricSmall,
                                color = c.inkSecondary,
                            )
                            if (item.prescription.setTargets.isNotEmpty() && item.prescription.setTargets.distinct().size > 1) {
                                Spacer(Modifier.height(6.dp))
                                item.prescription.setTargets.forEachIndexed { sIdx, st ->
                                    val setParts = buildList {
                                        if (item.exercise.kind.allowsOptionalWeight && st.weightKg != null) {
                                            add(UnitConverter.formatWeight(st.weightKg, state.settings.weightUnit))
                                        }
                                        if (item.exercise.kind.requiresReps) {
                                            val r = formatRange(st.reps, st.repsMax)
                                            if (r.isNotEmpty()) add(stringResource(R.string.common_reps_value, r))
                                        }
                                        if (item.exercise.kind.requiresTime && st.timeSeconds != null) {
                                            add(stringResource(R.string.common_seconds_short, st.timeSeconds))
                                        }
                                        if (item.exercise.kind.requiresDistance && st.distanceMeters != null) {
                                            add(UnitConverter.formatDistanceMeters(st.distanceMeters))
                                        }
                                        val rir = formatRange(st.rir, st.rirMax)
                                        if (rir.isNotEmpty()) add(stringResource(R.string.common_rir_value, rir))
                                    }
                                    if (setParts.isNotEmpty()) {
                                        Text(
                                            text = stringResource(R.string.ex_detail_set_line, sIdx + 1, setParts.joinToString(" · ")),
                                            style = ForgeNumericStyles.metricSmall,
                                            color = c.inkMuted,
                                            modifier = Modifier.padding(vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                            if (item.prescription.notes.isNotBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = item.prescription.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkMuted,
                                )
                            }
                        }
                    }
                    }
                    if (idx < detail.items.lastIndex) ForgeHairline()
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }

    // Inline Prescription Sheet directly from Routine Detail
    val targetEdit = editingItem
    if (targetEdit != null) {
        RoutinePrescriptionSheet(
            exercise = targetEdit.exercise,
            prescription = targetEdit.prescription,
            settings = state.settings,
            onOpenExerciseDetails = {
                editingItem = null
                onOpenExercise(targetEdit.exercise.id)
            },
            onSave = { updated ->
                vm.updatePrescription(updated)
                editingItem = null
            },
            onDismiss = { editingItem = null },
        )
    }

    if (showDuplicateDialog && routine != null) {
        AlertDialog(
            onDismissRequest = { showDuplicateDialog = false },
            containerColor = c.surfaceSheet,
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.routines_dup_title), color = c.inkPrimary) },
            text = {
                OutlinedTextField(
                    value = duplicateName,
                    onValueChange = { duplicateName = it },
                    label = { Text(stringResource(R.string.routines_dup_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                val dupLabel = stringResource(R.string.common_duplicate)
                com.forge.workout.ui.components.ForgeTooltipBox(tooltip = dupLabel) {
                    Button(
                        onClick = {
                            showDuplicateDialog = false
                            vm.duplicate(duplicateName) { newId -> onDuplicated(newId) }
                        },
                        enabled = duplicateName.trim().isNotEmpty(),
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.buttonColors(containerColor = c.inkPrimary, contentColor = c.canvas),
                    ) {
                        Text(dupLabel)
                    }
                }
            },
            dismissButton = {
                val cancelLabel = stringResource(R.string.common_cancel)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = cancelLabel,
                    onClick = { showDuplicateDialog = false },
                ) {
                    Text(cancelLabel, color = c.inkSecondary)
                }
            },
        )
    }

    if (showDeleteConfirm && routine != null) {
        ForgeConfirmDialog(
            title = stringResource(R.string.routines_delete_title),
            message = stringResource(R.string.routines_delete_msg_detail, routine.name),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                vm.deleteRoutine(onDeleted = onBack)
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
