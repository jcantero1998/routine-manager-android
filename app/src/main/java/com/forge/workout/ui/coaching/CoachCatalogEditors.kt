package com.forge.workout.ui.coaching

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.ui.exercises.ExerciseKindSelector
import com.forge.workout.ui.exercises.ModalityConfigSection
import com.forge.workout.domain.model.MesoProgression
import com.forge.workout.domain.model.MesoProgressionMode
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineExerciseDetail
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.model.emptyBaseWeek
import com.forge.workout.domain.model.formatRange
import com.forge.workout.domain.model.normalizeFolderGroup
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.components.forgeSwitchColors
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedPluralsExercises
import com.forge.workout.ui.i18n.localizedShortLabel
import com.forge.workout.ui.i18n.localizedWeekdayShort
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachRoutineDetailDialog(
    routine: RoutineWithExercises,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceSheet,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text(
                    text = routine.routine.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.inkPrimary,
                )
                Text(
                    text = localizedPluralsExercises(routine.items.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkMuted,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (routine.routine.description.isNotBlank()) {
                    Text(
                        text = routine.routine.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
                if (routine.routine.scheduledDays.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        routine.routine.scheduledDays.sorted().forEach { day ->
                            ForgeTonalChip(
                                label = localizedWeekdayShort(day),
                                selected = true,
                                onClick = {},
                            )
                        }
                    }
                }
                ForgeHairline()
                if (routine.items.isEmpty()) {
                    Text(
                        text = stringResource(R.string.routine_detail_no_exercises),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkMuted,
                    )
                } else {
                    routine.items.sortedBy { it.prescription.position }.forEachIndexed { idx, item ->
                        val exName = item.exercise.name.ifBlank {
                            stringResource(R.string.coach_unknown_exercise)
                        }
                        val rx = item.prescription
                        val repsText = formatRange(rx.targetReps, rx.targetRepsMax)
                        Column {
                            Text(
                                text = "${idx + 1}. $exName",
                                style = MaterialTheme.typography.titleSmall,
                                color = c.inkPrimary,
                            )
                            Text(
                                text = buildString {
                                    append("${rx.targetSets}×")
                                    if (repsText.isNotEmpty()) append(" $repsText")
                                    if (rx.restSeconds != null) append(" · ${rx.restSeconds}s")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (canEdit) {
                val editLabel = stringResource(R.string.common_edit)
                com.forge.workout.ui.components.ForgeTooltipBox(tooltip = editLabel) {
                    Button(
                        onClick = onEdit,
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.inkPrimary,
                            contentColor = c.canvas,
                        ),
                    ) {
                        Text(editLabel)
                    }
                }
            } else {
                val closeLabel = stringResource(R.string.common_close)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = closeLabel,
                    onClick = onDismiss,
                ) {
                    Text(closeLabel, color = c.inkPrimary)
                }
            }
        },
        dismissButton = {
            if (canEdit) {
                val closeLabel = stringResource(R.string.common_close)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = closeLabel,
                    onClick = onDismiss,
                ) {
                    Text(closeLabel, color = c.inkSecondary)
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachRoutineEditorDialog(
    existing: RoutineWithExercises?,
    availableExercises: List<Exercise>,
    nextOrder: Int,
    isSaving: Boolean,
    onSave: (RoutineWithExercises, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val isNew = existing == null
    val routineId = remember(existing) { existing?.routine?.id ?: UUID.randomUUID().toString() }

    var name by rememberSaveable { mutableStateOf(existing?.routine?.name.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(existing?.routine?.description.orEmpty()) }
    var folderGroup by rememberSaveable { mutableStateOf(existing?.routine?.folderGroup.orEmpty()) }
    val scheduledDays = remember {
        mutableStateListOf<Int>().apply {
            addAll(existing?.routine?.scheduledDays.orEmpty())
        }
    }
    val items = remember {
        mutableStateListOf<RoutineExerciseDetail>().apply {
            addAll(existing?.items?.sortedBy { it.prescription.position }.orEmpty())
        }
    }

    val activePool = remember(availableExercises) {
        availableExercises.filter { !it.isArchived }.sortedBy { it.name.lowercase() }
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = c.surfaceSheet,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(
                    if (isNew) R.string.coach_routine_create_title else R.string.coach_routine_edit_title,
                ),
                style = MaterialTheme.typography.titleLarge,
                color = c.inkPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.routine_builder_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.routine_builder_notes_label)) },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )
                OutlinedTextField(
                    value = folderGroup,
                    onValueChange = { folderGroup = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.routine_builder_folder_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )
                Text(
                    text = stringResource(R.string.routine_builder_days_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..7).forEach { day ->
                        val selected = day in scheduledDays
                        ForgeTonalChip(
                            label = localizedWeekdayShort(day),
                            selected = selected,
                            onClick = {
                                if (selected) scheduledDays.remove(day) else scheduledDays.add(day)
                            },
                        )
                    }
                }

                ForgeHairline()
                Text(
                    text = stringResource(R.string.coach_routine_exercises_section),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )

                items.forEachIndexed { idx, detail ->
                    val rx = detail.prescription
                    val setsVal = rx.targetSets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${idx + 1}. ${detail.exercise.name.ifBlank { stringResource(R.string.coach_unknown_exercise) }}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.coach_routine_sets_inline, setsVal),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.inkMuted,
                            )
                        }
                        com.forge.workout.ui.components.ForgeTooltipTextButton(
                            tooltip = stringResource(R.string.tooltip_coach_add_set_inline),
                            onClick = {
                                val nextSets = (setsVal % 8) + 1
                                items[idx] = detail.copy(prescription = rx.copy(targetSets = nextSets))
                            },
                        ) {
                            Text("+1", color = c.accent)
                        }
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.rt_builder_remove_exercise),
                            onClick = { items.removeAt(idx) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.common_delete),
                                tint = c.destructive,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                if (activePool.isNotEmpty()) {
                    var exFilter by rememberSaveable { mutableStateOf("") }
                    val matchingPool = remember(activePool, exFilter) {
                        val q = exFilter.trim().lowercase()
                        if (q.isEmpty()) activePool else activePool.filter { it.name.lowercase().contains(q) }
                    }
                    Text(
                        text = stringResource(R.string.coach_routine_add_exercise_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkMuted,
                    )
                    OutlinedTextField(
                        value = exFilter,
                        onValueChange = { exFilter = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.exercises_search_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        matchingPool.forEach { ex ->
                            ForgeTonalChip(
                                label = "+ ${ex.name}",
                                selected = false,
                                onClick = {
                                    items.add(
                                        RoutineExerciseDetail(
                                            prescription = RoutineExercise(
                                                id = UUID.randomUUID().toString(),
                                                routineId = routineId,
                                                exerciseId = ex.id,
                                                position = items.size,
                                                targetSets = ex.defaultSets ?: 3,
                                                targetWeightKg = ex.defaultWeightKg,
                                                targetReps = ex.defaultReps ?: 10,
                                                targetRepsMax = ex.defaultRepsMax,
                                                targetTimeSeconds = ex.defaultTimeSeconds,
                                                targetDistanceMeters = ex.defaultDistanceMeters,
                                                targetRir = ex.defaultRir,
                                                targetRirMax = ex.defaultRirMax,
                                                restSeconds = ex.defaultRestSeconds ?: 90,
                                            ),
                                            exercise = ex,
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val trimmedName = name.trim()
            val saveLabel = stringResource(R.string.common_save)
            com.forge.workout.ui.components.ForgeTooltipBox(tooltip = saveLabel) {
                Button(
                    enabled = !isSaving && trimmedName.isNotEmpty(),
                    onClick = {
                        val now = System.currentTimeMillis()
                        val indexed = items.mapIndexed { idx, d ->
                            d.copy(prescription = d.prescription.copy(routineId = routineId, position = idx))
                        }
                        val built = RoutineWithExercises(
                            routine = Routine(
                                id = routineId,
                                name = trimmedName,
                                description = description.trim(),
                                folderGroup = normalizeFolderGroup(folderGroup),
                                scheduledDays = scheduledDays.sorted().distinct(),
                                isArchived = existing?.routine?.isArchived ?: false,
                                automatic = existing?.routine?.automatic ?: false,
                                sortOrder = existing?.routine?.sortOrder ?: nextOrder,
                                createdAt = existing?.routine?.createdAt ?: now,
                                updatedAt = now,
                            ),
                            items = indexed,
                        )
                        onSave(built, isNew)
                    },
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.inkPrimary,
                        contentColor = c.canvas,
                    ),
                ) {
                    Text(saveLabel)
                }
            }
        },
        dismissButton = {
            val cancelLabel = stringResource(R.string.common_cancel)
            com.forge.workout.ui.components.ForgeTooltipTextButton(
                tooltip = cancelLabel,
                onClick = onDismiss,
                enabled = !isSaving,
            ) {
                Text(cancelLabel, color = c.inkSecondary)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachExerciseEditorDialog(
    existing: Exercise?,
    isSaving: Boolean,
    onSave: (Exercise, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val isNew = existing == null
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var kind by remember { mutableStateOf(existing?.kind ?: ExerciseKind.WEIGHT_REPS) }
    var modalityConfig by remember {
        mutableStateOf(existing?.modalityConfig ?: ModalityConfig.defaultFor(kind) ?: ModalityConfig())
    }
    val selectedMuscles = remember {
        mutableStateListOf<MuscleGroup>().apply {
            addAll(existing?.muscleGroups ?: listOf(MuscleGroup.CHEST))
        }
    }
    val selectedEquipment = remember {
        mutableStateListOf<Equipment>().apply {
            addAll(existing?.equipment ?: listOf(Equipment.BARBELL))
        }
    }
    var unilateral by rememberSaveable { mutableStateOf(existing?.unilateral ?: false) }
    var weightCountMode by remember { mutableStateOf(existing?.weightCountMode ?: WeightCountMode.TOTAL) }
    var setsText by rememberSaveable { mutableStateOf((existing?.defaultSets ?: 3).toString()) }
    var repsText by rememberSaveable { mutableStateOf((existing?.defaultReps ?: 10).toString()) }
    var restText by rememberSaveable { mutableStateOf((existing?.defaultRestSeconds ?: 90).toString()) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = c.surfaceSheet,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(
                    if (isNew) R.string.coach_exercise_create_title else R.string.coach_exercise_edit_title,
                ),
                style = MaterialTheme.typography.titleLarge,
                color = c.inkPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.exercise_edit_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )
                Text(
                    text = stringResource(R.string.exercise_edit_type_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
                ExerciseKindSelector(
                    selected = kind,
                    onSelect = { next ->
                        kind = next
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
                    kind = kind,
                    config = modalityConfig,
                    onConfigChange = { modalityConfig = it },
                )
                Text(
                    text = stringResource(R.string.exercise_edit_muscles_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
                com.forge.workout.ui.exercises.MuscleGroupSelector(
                    selectedMuscles = selectedMuscles,
                    onToggleMuscle = { m ->
                        if (m in selectedMuscles) selectedMuscles.remove(m) else selectedMuscles.add(m)
                    },
                )
                Text(
                    text = stringResource(R.string.exercise_edit_equipment_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Equipment.entries.forEach { eq ->
                        val active = eq in selectedEquipment
                        ForgeTonalChip(
                            label = eq.localizedLabel(),
                            selected = active,
                            onClick = {
                                if (active) selectedEquipment.remove(eq) else selectedEquipment.add(eq)
                            },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.exercise_edit_unilateral_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkPrimary,
                    )
                    Switch(
                        checked = unilateral,
                        colors = forgeSwitchColors(),
                        onCheckedChange = { unilateral = it },
                    )
                }
                if (kind.allowsOptionalWeight) {
                    Text(
                        text = stringResource(R.string.ex_edit_weight_mode_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkPrimary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        WeightCountMode.entries.forEach { mode ->
                            ForgeTonalChip(
                                label = mode.localizedLabel(),
                                selected = weightCountMode == mode,
                                onClick = { weightCountMode = mode },
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = setsText,
                        onValueChange = { setsText = it.filter { ch -> ch.isDigit() } },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.exercise_edit_sets_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                    )
                    OutlinedTextField(
                        value = repsText,
                        onValueChange = { repsText = it.filter { ch -> ch.isDigit() } },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.exercise_edit_reps_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                    )
                    OutlinedTextField(
                        value = restText,
                        onValueChange = { restText = it.filter { ch -> ch.isDigit() } },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.exercise_edit_rest_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.exercise_edit_notes_label)) },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )
            }
        },
        confirmButton = {
            val trimmed = name.trim()
            val saveLabel = stringResource(R.string.common_save)
            com.forge.workout.ui.components.ForgeTooltipBox(tooltip = saveLabel) {
                Button(
                    enabled = !isSaving && trimmed.isNotEmpty(),
                    onClick = {
                        val now = System.currentTimeMillis()
                        val built = (existing ?: Exercise(id = UUID.randomUUID().toString(), name = trimmed)).copy(
                            name = trimmed,
                            kind = kind,
                            modalityConfig = if (kind.hasModalityConfig) modalityConfig.takeUnless { it.isEmpty() } else null,
                            muscleGroups = selectedMuscles.toList(),
                            equipment = selectedEquipment.toList(),
                            unilateral = unilateral,
                            weightCountMode = weightCountMode,
                            defaultSets = setsText.toIntOrNull()?.coerceIn(1, 20),
                            defaultReps = repsText.toIntOrNull()?.coerceIn(1, 200),
                            defaultRestSeconds = restText.toIntOrNull()?.coerceIn(0, 900),
                            notes = notes.trim(),
                            createdAt = existing?.createdAt ?: now,
                            updatedAt = now,
                        )
                        onSave(built, isNew)
                    },
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.inkPrimary,
                        contentColor = c.canvas,
                    ),
                ) {
                    Text(saveLabel)
                }
            }
        },
        dismissButton = {
            val cancelLabel = stringResource(R.string.common_cancel)
            com.forge.workout.ui.components.ForgeTooltipTextButton(
                tooltip = cancelLabel,
                onClick = onDismiss,
                enabled = !isSaving,
            ) {
                Text(cancelLabel, color = c.inkSecondary)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachMesocycleEditorDialog(
    existing: Mesocycle?,
    clientRoutines: List<RoutineWithExercises>,
    nextOrder: Int,
    isSaving: Boolean,
    onSave: (Mesocycle, Boolean) -> Unit,
    onDismiss: () -> Unit,
    weightUnit: WeightUnit = WeightUnit.KG,
) {
    val c = ForgeThemeTokens.colors
    val isNew = existing == null
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes.orEmpty()) }
    var weekCount by rememberSaveable { mutableIntStateOf(existing?.weekCount ?: 4) }
    var progMode by remember { mutableStateOf(existing?.progression?.mode ?: MesoProgressionMode.NONE) }
    var perWeekText by rememberSaveable {
        mutableStateOf(
            existing?.progression?.perWeek?.takeIf { it > 0.0 }?.toString().orEmpty(),
        )
    }
    val baseWeek = remember {
        mutableStateListOf<String?>().apply {
            val source = existing?.baseWeek ?: emptyBaseWeek()
            for (i in 0 until 7) add(source.getOrNull(i))
        }
    }
    val activeRoutines = remember(clientRoutines) {
        clientRoutines.filter { !it.routine.isArchived }.sortedBy { it.routine.sortOrder }
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = c.surfaceSheet,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(
                    if (isNew) R.string.coach_meso_create_title else R.string.coach_meso_edit_title,
                ),
                style = MaterialTheme.typography.titleLarge,
                color = c.inkPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.meso_form_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.meso_form_notes_label)) },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )
                Text(
                    text = stringResource(R.string.meso_form_weeks_label, weekCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(4, 6, 8, 12).forEach { w ->
                        ForgeTonalChip(
                            label = "$w",
                            selected = weekCount == w,
                            onClick = { weekCount = w },
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.meso_form_progression_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MesoProgressionMode.entries.forEach { m ->
                        ForgeTonalChip(
                            label = m.localizedLabel(weightUnit),
                            selected = progMode == m,
                            onClick = { progMode = m },
                        )
                    }
                }
                if (progMode != MesoProgressionMode.NONE) {
                    OutlinedTextField(
                        value = perWeekText,
                        onValueChange = { perWeekText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.coach_meso_step_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                    )
                }

                if (activeRoutines.isNotEmpty()) {
                    ForgeHairline()
                    Text(
                        text = stringResource(R.string.coach_meso_week_split_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.inkSecondary,
                    )
                    (0 until 7).forEach { dayIdx ->
                        val isoDay = dayIdx + 1
                        val currentId = baseWeek[dayIdx]
                        val currentName = activeRoutines.firstOrNull { it.routine.id == currentId }?.routine?.name
                            ?: stringResource(R.string.coach_meso_rest_day)
                        com.forge.workout.ui.components.ForgeTooltipBox(
                            tooltip = stringResource(R.string.tooltip_meso_day_slot),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val cycle = listOf<String?>(null) + activeRoutines.map { it.routine.id }
                                        val curPos = cycle.indexOf(currentId).coerceAtLeast(0)
                                        baseWeek[dayIdx] = cycle[(curPos + 1) % cycle.size]
                                    }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = localizedWeekdayShort(isoDay),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = c.inkPrimary,
                                )
                                Text(
                                    text = currentName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (currentId != null) c.accent else c.inkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val trimmed = name.trim()
            val saveLabel = stringResource(R.string.common_save)
            com.forge.workout.ui.components.ForgeTooltipBox(tooltip = saveLabel) {
                Button(
                    enabled = !isSaving && trimmed.isNotEmpty(),
                    onClick = {
                        val now = System.currentTimeMillis()
                        val step = perWeekText.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
                        val built = Mesocycle(
                            id = existing?.id ?: UUID.randomUUID().toString(),
                            name = trimmed,
                            notes = notes.trim(),
                            startDate = existing?.startDate ?: now,
                            weekCount = weekCount,
                            baseWeek = baseWeek.toList(),
                            weekOverrides = existing?.weekOverrides ?: emptyList(),
                            progression = MesoProgression(
                                mode = progMode,
                                perWeek = if (progMode == MesoProgressionMode.NONE) 0.0 else step,
                                deloadWeeks = existing?.progression?.deloadWeeks ?: emptyList(),
                                deloadFactorPct = existing?.progression?.deloadFactorPct ?: 60,
                            ),
                            isArchived = existing?.isArchived ?: false,
                            sortOrder = existing?.sortOrder ?: nextOrder,
                            createdAt = existing?.createdAt ?: now,
                            updatedAt = now,
                        )
                        onSave(built, isNew)
                    },
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.inkPrimary,
                        contentColor = c.canvas,
                    ),
                ) {
                    Text(saveLabel)
                }
            }
        },
        dismissButton = {
            val cancelLabel = stringResource(R.string.common_cancel)
            com.forge.workout.ui.components.ForgeTooltipTextButton(
                tooltip = cancelLabel,
                onClick = onDismiss,
                enabled = !isSaving,
            ) {
                Text(cancelLabel, color = c.inkSecondary)
            }
        },
    )
}
