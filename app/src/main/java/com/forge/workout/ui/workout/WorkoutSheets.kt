package com.forge.workout.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import java.io.File
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SupersetLayout
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.ForgeTooltipTextButton
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.i18n.localizeTargetSummary
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutExercisesSheet(
    entries: List<SessionEntryWithSets>,
    currentIndex: Int,
    onSelectExercise: (Int) -> Unit,
    onMoveExercise: (Int, Int) -> Unit,
    onRemoveExercise: (String) -> Unit,
    onAddExercise: () -> Unit,
    onDismiss: () -> Unit,
    onToggleSuperset: ((String) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = ForgeThemeTokens.colors
    val supersetLabels = SupersetLayout.computeLabels(entries.map { it.entry.supersetGroup })
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.workout_sheets_exercises_count, entries.size),
                    style = MaterialTheme.typography.titleLarge,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_close),
                    onClick = onDismiss,
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), tint = c.inkSecondary)
                }
            }
            Spacer(Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
            ) {
                itemsIndexed(entries, key = { _, item -> item.entry.id }) { idx, item ->
                    val completedCount = item.sets.count { it.isCompleted }
                    val isCurrent = idx == currentIndex
                    val ssLabel = supersetLabels.getOrNull(idx)
                    val linkedToPrev = idx > 0 &&
                        !item.entry.supersetGroup.isNullOrBlank() &&
                        item.entry.supersetGroup == entries[idx - 1].entry.supersetGroup
                    ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_workout_exercise_row),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isCurrent) c.accentTint else c.surfaceSheet)
                                .clickable {
                                    onSelectExercise(idx)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (ssLabel != null) {
                                    Text(
                                        text = ssLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCurrent) c.accent else c.onAccentTint,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isCurrent) c.surfaceSheet else c.accentTint)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Text(
                                    text = "${idx + 1}. ${item.entry.exerciseNameSnapshot}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isCurrent) c.onAccentTint else c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                            Text(
                                text = stringResource(R.string.workout_sheets_done_of_total, completedCount, item.sets.size),
                                style = ForgeNumericStyles.metricSmall,
                                color = c.inkSecondary,
                            )
                        }

                        Row {
                            if (idx > 0 && onToggleSuperset != null) {
                                val ssDesc = stringResource(
                                    if (linkedToPrev) R.string.superset_unlink else R.string.superset_link_previous,
                                )
                                ForgeTooltipIconButton(
                                    tooltip = ssDesc,
                                    onClick = { onToggleSuperset(item.entry.id) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = if (linkedToPrev) Icons.Default.LinkOff else Icons.Default.Link,
                                        contentDescription = ssDesc,
                                        tint = if (linkedToPrev) c.accent else c.inkSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            ForgeTooltipIconButton(
                                tooltip = stringResource(R.string.rt_builder_move_up),
                                onClick = { onMoveExercise(idx, idx - 1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    Icons.Default.ArrowUpward,
                                    contentDescription = stringResource(R.string.rt_builder_move_up),
                                    tint = if (idx > 0) c.inkSecondary else c.inkMuted.copy(alpha = 0.45f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            ForgeTooltipIconButton(
                                tooltip = stringResource(R.string.rt_builder_move_down),
                                onClick = { onMoveExercise(idx, idx + 1) },
                                enabled = idx < entries.lastIndex,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    Icons.Default.ArrowDownward,
                                    contentDescription = stringResource(R.string.rt_builder_move_down),
                                    tint = if (idx < entries.lastIndex) c.inkSecondary else c.inkMuted.copy(alpha = 0.45f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (entries.size > 1) {
                                ForgeTooltipIconButton(
                                    tooltip = stringResource(R.string.rt_builder_remove_exercise),
                                    onClick = { onRemoveExercise(item.entry.id) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.rt_builder_remove_exercise),
                                        tint = c.destructive,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        }
                    }
                    if (idx < entries.lastIndex) ForgeHairline()
                }
            }

            Spacer(Modifier.height(14.dp))
            ForgeTonalButton(
                text = stringResource(R.string.workout_sheets_add_to_workout),
                icon = Icons.Default.Add,
                tooltip = stringResource(R.string.tooltip_workout_add_exercise),
                onClick = {
                    onDismiss()
                    onAddExercise()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseInfoSheet(
    exercise: Exercise?,
    entry: SessionEntryWithSets,
    alternatives: List<Exercise> = emptyList(),
    imageFileProvider: ((String) -> Any?)? = null,
    onOpenExerciseDetail: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = ForgeThemeTokens.colors
    var zoomedImage by remember { mutableStateOf<Any?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = exercise?.name ?: entry.entry.exerciseNameSnapshot,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.inkPrimary,
                    modifier = Modifier.weight(1f),
                )
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_close),
                    onClick = onDismiss,
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), tint = c.inkSecondary)
                }
            }

            val kindLabel = entry.entry.exerciseKindSnapshot.localizedLabel()
            val unilateralLabel = stringResource(R.string.common_unilateral)
            val muscleLabels = exercise?.muscleGroups?.map { it.localizedLabel() }.orEmpty()
            val equipLabels = exercise?.equipment?.map { it.localizedLabel() }.orEmpty()
            val metaLine = buildList {
                add(kindLabel)
                if (entry.entry.unilateralSnapshot) add(unilateralLabel)
                if (muscleLabels.isNotEmpty()) {
                    add(muscleLabels.joinToString(", "))
                }
                if (equipLabels.isNotEmpty()) {
                    add(equipLabels.joinToString(", "))
                }
            }.joinToString(" · ")
            Text(text = metaLine, style = MaterialTheme.typography.bodyMedium, color = c.inkSecondary)

            if (entry.entry.targetSummarySnapshot.isNotBlank()) {
                Text(
                    text = stringResource(
                        R.string.workout_sheets_target_prefix,
                        localizeTargetSummary(entry.entry.targetSummarySnapshot),
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = c.accent,
                )
            }

            val resolvedImages = if (exercise != null && exercise.imagePaths.isNotEmpty() && imageFileProvider != null) {
                exercise.imagePaths.mapNotNull { rel -> imageFileProvider(rel) }
            } else {
                emptyList()
            }
            if (resolvedImages.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    resolvedImages.forEach { model ->
                        ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_workout_photo_zoom)) {
                            AsyncImage(
                                model = model,
                                contentDescription = stringResource(R.string.workout_sheets_photo_desc),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { zoomedImage = model },
                            )
                        }
                    }
                }
            }

            ForgeHairline()

            if (exercise != null && exercise.notes.isNotBlank()) {
                Text(stringResource(R.string.workout_sheets_instructions_title), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                Text(
                    text = exercise.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkSecondary,
                )
            } else {
                Text(
                    text = stringResource(R.string.workout_sheets_no_instructions),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkSecondary,
                )
            }

            if (alternatives.isNotEmpty()) {
                ForgeHairline()
                Text(stringResource(R.string.workout_sheets_alternatives_title), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                Text(
                    text = alternatives.joinToString(" · ") { it.name },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkSecondary,
                )
            }

            if (exercise != null && onOpenExerciseDetail != null) {
                Spacer(Modifier.height(4.dp))
                ForgeTonalButton(
                    text = stringResource(R.string.rx_sheet_view_details),
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    tooltip = stringResource(R.string.tooltip_workout_open_details),
                    onClick = {
                        onDismiss()
                        onOpenExerciseDetail(exercise.id)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    val zoomTarget = zoomedImage
    if (zoomTarget != null) {
        Dialog(onDismissRequest = { zoomedImage = null }) {
            AsyncImage(
                model = zoomTarget,
                contentDescription = stringResource(R.string.workout_sheets_zoomed_photo_desc),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { zoomedImage = null },
            )
        }
    }
}

@Composable
fun NotesEditDialog(
    title: String,
    initialNotes: String,
    placeholder: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    var text by remember(initialNotes) { mutableStateOf(initialNotes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceSheet,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title, color = c.inkPrimary) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(placeholder) },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            val saveText = stringResource(R.string.common_save)
            ForgeTooltipBox(tooltip = saveText) {
                Button(
                    onClick = { onSave(text) },
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(containerColor = c.inkPrimary, contentColor = c.canvas),
                ) {
                    Text(saveText)
                }
            }
        },
        dismissButton = {
            val cancelText = stringResource(R.string.common_cancel)
            ForgeTooltipTextButton(tooltip = cancelText, onClick = onDismiss) {
                Text(cancelText, color = c.inkSecondary)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutActionsSheet(
    hasCurrentExercise: Boolean,
    currentModalityLabel: String? = null,
    hasCircuit: Boolean = false,
    canConfigureCircuit: Boolean = false,
    isPaused: Boolean,
    onOpenExercises: () -> Unit,
    onTogglePause: () -> Unit,
    onStartManualRest: () -> Unit,
    onOpenSessionNotes: () -> Unit,
    onSwapExercise: () -> Unit,
    onChangeModality: (() -> Unit)? = null,
    onConfigureCircuit: (() -> Unit)? = null,
    onOpenExerciseNotes: () -> Unit,
    onAddExercise: () -> Unit,
    onOpenWarmup: () -> Unit,
    onStartHandsFree: () -> Unit,
    onShowOnWatch: () -> Unit,
    onOpenGuide: () -> Unit,
    onDiscardWorkout: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = ForgeThemeTokens.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (hasCurrentExercise) {
                    QuickActionTile(
                        icon = Icons.AutoMirrored.Filled.List,
                        label = stringResource(R.string.workout_all_exercises),
                        tooltip = stringResource(R.string.tooltip_workout_actions_exercises),
                        onClick = { onDismiss(); onOpenExercises() },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    QuickActionTile(
                        icon = Icons.Default.Add,
                        label = stringResource(R.string.common_add),
                        tooltip = stringResource(R.string.workout_add_exercise_cta),
                        onClick = { onDismiss(); onAddExercise() },
                        modifier = Modifier.weight(1f),
                    )
                }
                QuickActionTile(
                    icon = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    label = stringResource(if (isPaused) R.string.common_resume else R.string.workout_quick_pause),
                    tooltip = stringResource(R.string.tooltip_workout_actions_pause),
                    containerColor = if (isPaused) c.accentTint else c.surfaceSubtle,
                    contentColor = if (isPaused) c.onAccentTint else c.inkPrimary,
                    onClick = { onDismiss(); onTogglePause() },
                    modifier = Modifier.weight(1f),
                )
                if (hasCurrentExercise) {
                    QuickActionTile(
                        icon = Icons.Default.Timer,
                        label = stringResource(R.string.workout_quick_rest),
                        tooltip = stringResource(R.string.tooltip_workout_actions_rest),
                        onClick = { onDismiss(); onStartManualRest() },
                        modifier = Modifier.weight(1f),
                    )
                }
                QuickActionTile(
                    icon = Icons.Default.EditNote,
                    label = stringResource(R.string.workout_quick_notes),
                    tooltip = stringResource(R.string.tooltip_workout_actions_notes),
                    onClick = { onDismiss(); onOpenSessionNotes() },
                    modifier = Modifier.weight(1f),
                )
            }

            if (hasCurrentExercise) {
                Spacer(Modifier.height(20.dp))
                ForgeSectionLabel(title = stringResource(R.string.workout_actions_exercise_section))
                Spacer(Modifier.height(4.dp))
                ActionSheetRow(
                    icon = Icons.Default.SwapHoriz,
                    label = stringResource(R.string.workout_swap_exercise_title),
                    tooltip = stringResource(R.string.tooltip_workout_actions_swap),
                    onClick = { onDismiss(); onSwapExercise() },
                )
                if (onChangeModality != null) {
                    ForgeHairline()
                    val modalityRowLabel = if (!currentModalityLabel.isNullOrBlank()) {
                        "${stringResource(R.string.workout_change_modality_menu)} · $currentModalityLabel"
                    } else {
                        stringResource(R.string.workout_change_modality_menu)
                    }
                    ActionSheetRow(
                        icon = Icons.Default.Tune,
                        label = modalityRowLabel,
                        tooltip = stringResource(R.string.modality_picker_subtitle),
                        tint = c.accent,
                        onClick = { onDismiss(); onChangeModality() },
                    )
                }
                if (canConfigureCircuit && onConfigureCircuit != null) {
                    ForgeHairline()
                    ActionSheetRow(
                        icon = Icons.Default.Timer,
                        label = stringResource(R.string.workout_configure_circuit_menu),
                        tooltip = stringResource(R.string.circuit_config_subtitle),
                        tint = if (hasCircuit) c.accent else c.inkPrimary,
                        onClick = { onDismiss(); onConfigureCircuit() },
                    )
                }
                ForgeHairline()
                ActionSheetRow(
                    icon = Icons.Default.EditNote,
                    label = stringResource(R.string.workout_ex_notes_title),
                    tooltip = stringResource(R.string.tooltip_workout_actions_ex_notes),
                    onClick = { onDismiss(); onOpenExerciseNotes() },
                )
            }

            Spacer(Modifier.height(18.dp))
            ForgeSectionLabel(title = stringResource(R.string.workout_actions_session_section))
            Spacer(Modifier.height(4.dp))
            ActionSheetRow(
                icon = Icons.Default.Add,
                label = stringResource(R.string.workout_add_exercise_cta),
                tooltip = stringResource(R.string.workout_add_exercise_cta),
                onClick = { onDismiss(); onAddExercise() },
            )
            ForgeHairline()
            ActionSheetRow(
                icon = Icons.Default.PlayArrow,
                label = stringResource(R.string.workout_hands_free_mode),
                tooltip = stringResource(R.string.tooltip_workout_handsfree_banner),
                onClick = { onDismiss(); onStartHandsFree() },
            )
            ForgeHairline()
            ActionSheetRow(
                icon = Icons.Default.Watch,
                label = stringResource(R.string.workout_show_on_watch_menu),
                tooltip = stringResource(R.string.tooltip_workout_show_on_watch),
                onClick = { onDismiss(); onShowOnWatch() },
            )
            ForgeHairline()
            ActionSheetRow(
                icon = Icons.Default.SelfImprovement,
                label = stringResource(R.string.workout_warmup_timer),
                tooltip = stringResource(R.string.tooltip_workout_actions_warmup),
                onClick = { onDismiss(); onOpenWarmup() },
            )
            ForgeHairline()
            ActionSheetRow(
                icon = Icons.Default.Lightbulb,
                label = stringResource(R.string.workout_guide_menu),
                tooltip = stringResource(R.string.tooltip_workout_guide_banner),
                onClick = { onDismiss(); onOpenGuide() },
            )

            Spacer(Modifier.height(12.dp))
            ForgeHairline()
            Spacer(Modifier.height(4.dp))
            ActionSheetRow(
                icon = Icons.Default.Delete,
                label = stringResource(R.string.workout_discard_menu),
                tooltip = stringResource(R.string.tooltip_workout_actions_discard),
                tint = c.destructive,
                onClick = { onDismiss(); onDiscardWorkout() },
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tooltip: String = label,
    containerColor: Color = ForgeThemeTokens.colors.surfaceSubtle,
    contentColor: Color = ForgeThemeTokens.colors.inkPrimary,
) {
    ForgeTooltipBox(tooltip = tooltip, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(containerColor)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ActionSheetRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tooltip: String = label,
    tint: Color = ForgeThemeTokens.colors.inkPrimary,
) {
    ForgeTooltipBox(tooltip = tooltip, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(horizontal = 4.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = tint,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
