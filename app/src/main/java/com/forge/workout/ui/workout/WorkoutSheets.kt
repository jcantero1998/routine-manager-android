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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import java.io.File
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeTonalButton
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
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.workout_sheets_exercises_count, entries.size), style = MaterialTheme.typography.titleLarge, color = c.inkPrimary)
                IconButton(onClick = onDismiss) {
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
                                Text(
                                    text = "${idx + 1}. ${item.entry.exerciseNameSnapshot}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isCurrent) c.accent else c.inkPrimary,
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
                            IconButton(
                                onClick = { onMoveExercise(idx, idx - 1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = stringResource(R.string.rt_builder_move_up), modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { onMoveExercise(idx, idx + 1) },
                                enabled = idx < entries.lastIndex,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = stringResource(R.string.rt_builder_move_down), modifier = Modifier.size(18.dp))
                            }
                            if (entries.size > 1) {
                                IconButton(
                                    onClick = { onRemoveExercise(item.entry.id) },
                                    modifier = Modifier.size(34.dp),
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
                    if (idx < entries.lastIndex) ForgeHairline()
                }
            }

            Spacer(Modifier.height(14.dp))
            ForgeTonalButton(
                text = stringResource(R.string.workout_sheets_add_to_workout),
                icon = Icons.Default.Add,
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
    imageFileProvider: ((String) -> File)? = null,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = ForgeThemeTokens.colors
    var zoomedImage by remember { mutableStateOf<File?>(null) }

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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = entry.entry.exerciseNameSnapshot,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.inkPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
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

            if (exercise != null && exercise.imagePaths.isNotEmpty() && imageFileProvider != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    exercise.imagePaths.forEach { rel ->
                        val file = imageFileProvider(rel)
                        AsyncImage(
                            model = file,
                            contentDescription = stringResource(R.string.workout_sheets_photo_desc),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { zoomedImage = file },
                        )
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
            Button(
                onClick = { onSave(text) },
                shape = RoundedCornerShape(percent = 50),
                colors = ButtonDefaults.buttonColors(containerColor = c.inkPrimary, contentColor = c.canvas),
            ) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = c.inkSecondary)
            }
        },
    )
}
