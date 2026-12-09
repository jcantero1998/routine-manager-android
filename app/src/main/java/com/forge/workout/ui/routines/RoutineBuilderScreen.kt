package com.forge.workout.ui.routines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.SupersetLayout
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.exercises.CircuitConfigSheet
import com.forge.workout.ui.exercises.CircuitStationCandidate
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.components.forgeSwitchColors
import com.forge.workout.ui.exercises.ExercisePickerSheet
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.i18n.localizedWeekdaySingle
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutineBuilderScreen(
    routineId: String?,
    newlyCreatedExerciseId: String?,
    onConsumedNewExerciseId: () -> Unit,
    container: AppContainer,
    onBack: () -> Unit,
    onCreateNewExercise: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val vm: RoutineBuilderViewModel = viewModel(
        key = "rt_builder_${routineId ?: "new"}",
        factory = RoutineBuilderViewModel.factory(routineId, container),
    )
    val state by vm.uiState.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val isSpanish = remember(locale) { locale.language.equals("es", ignoreCase = true) }
    val catalogTemplates = remember { container.exerciseCatalogRepository.getAll() }
    val isImeVisible = WindowInsets.isImeVisible
    var showExercisePicker by remember { mutableStateOf(false) }
    var showCircuitSheet by remember { mutableStateOf(false) }
    var editingPrescriptionIndex by remember { mutableStateOf<Int?>(null) }
    var replacingExerciseIndex by remember { mutableStateOf<Int?>(null) }
    var pendingReplaceIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    val hasUnsaved = state.isLoaded && vm.hasUnsavedChanges()
    val requestBack: () -> Unit = {
        if (hasUnsaved) showDiscardConfirm = true else onBack()
    }

    ForgeImeBackHandler()
    BackHandler(enabled = hasUnsaved && !isImeVisible) { showDiscardConfirm = true }

    LaunchedEffect(newlyCreatedExerciseId) {
        if (newlyCreatedExerciseId != null) {
            vm.refreshCatalogAndAttach(newlyCreatedExerciseId, replaceIndex = pendingReplaceIndex)
            pendingReplaceIndex = null
            onConsumedNewExerciseId()
        }
    }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(if (state.isEditing) R.string.rt_builder_edit_title else R.string.rt_builder_new_title),
                onBack = requestBack,
            )
        },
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
                        text = stringResource(if (state.isEditing) R.string.rt_builder_save else R.string.rt_builder_create),
                        enabled = state.isLoaded && !state.isSaving,
                        loading = state.isSaving,
                        onClick = { vm.save(onSaved) },
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_routines_save),
                    )
                }
            }
        },
    ) { padding ->
        if (!state.isLoaded) {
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            ForgeSectionLabel(title = stringResource(R.string.rt_builder_details))
            Spacer(Modifier.height(10.dp))

            val resolvedNameError = state.nameError?.asString()
            OutlinedTextField(
                value = state.name,
                onValueChange = vm::setName,
                label = { Text(stringResource(R.string.rt_builder_name_label)) },
                placeholder = { Text(stringResource(R.string.rt_builder_name_placeholder)) },
                isError = resolvedNameError != null,
                supportingText = resolvedNameError?.let { { Text(it) } },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = state.description,
                onValueChange = vm::setDescription,
                label = { Text(stringResource(R.string.rt_builder_desc_label)) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = state.folderGroup,
                onValueChange = vm::setFolderGroup,
                label = { Text(stringResource(R.string.rt_builder_group_label)) },
                placeholder = { Text(stringResource(R.string.rt_builder_group_placeholder)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.existingGroups.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.existingGroups.forEach { group ->
                        ForgeTonalChip(
                            label = group,
                            selected = state.folderGroup == group,
                            onClick = {
                                vm.setFolderGroup(if (state.folderGroup == group) "" else group)
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            ForgeSectionLabel(title = stringResource(R.string.rt_builder_scheduled_days))
            Spacer(Modifier.height(12.dp))

            // Single-row 7-circle weekday picker that never overflows on 360dp phones
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                (1..7).forEach { isoDay ->
                    val selected = isoDay in state.scheduledDays
                    ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_routine_day_pill)) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (selected) c.accent else c.surfaceSubtle)
                                .clickable { vm.toggleScheduledDay(isoDay) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = localizedWeekdaySingle(isoDay),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) c.onAccent else c.inkSecondary,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = stringResource(R.string.rt_builder_hands_free_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = c.inkPrimary,
                    )
                    Text(
                        text = stringResource(R.string.rt_builder_hands_free_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
                Switch(
                    checked = state.automatic,
                    onCheckedChange = vm::setAutomatic,
                    colors = forgeSwitchColors(),
                )
            }

            Spacer(Modifier.height(26.dp))
            ForgeSectionLabel(
                title = stringResource(R.string.rt_builder_exercises_header, state.items.size),
                actionLabel = stringResource(R.string.common_add),
                onActionClick = { showExercisePicker = true },
                actionTooltip = stringResource(R.string.tooltip_workout_add_exercise),
            )
            if (state.items.size >= 2) {
                val hasCircuit = state.items.any { it.prescription.isCircuitStation }
                Spacer(Modifier.height(6.dp))
                ForgeTonalChip(
                    label = if (hasCircuit) {
                        stringResource(R.string.circuit_config_title)
                    } else {
                        stringResource(R.string.circuit_btn_label)
                    },
                    selected = hasCircuit,
                    tooltip = stringResource(R.string.circuit_config_subtitle),
                    onClick = { showCircuitSheet = true },
                )
            }
            Spacer(Modifier.height(6.dp))

            if (state.items.isEmpty()) {
                Text(
                    text = stringResource(R.string.rt_builder_exercises_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkSecondary,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                val supersetLabels = SupersetLayout.computeLabels(state.items.map { it.prescription.supersetGroup })
                state.items.forEachIndexed { idx, detail ->
                    val ssLabel = supersetLabels.getOrNull(idx)
                    val linkedToPrev = idx > 0 &&
                        !detail.prescription.supersetGroup.isNullOrBlank() &&
                        detail.prescription.supersetGroup == state.items[idx - 1].prescription.supersetGroup
                    ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_routine_prescription_row),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingPrescriptionIndex = idx }
                                .padding(top = 14.dp, bottom = 6.dp),
                        ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                            }
                            Text(
                                text = "${idx + 1}. ${detail.exercise.name}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = c.inkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = formatPrescriptionSummary(
                                detail.prescription,
                                detail.exercise,
                                state.settings,
                            ),
                            style = ForgeNumericStyles.metricSmall,
                            color = c.inkSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (idx > 0) {
                                val ssDesc = stringResource(
                                    if (linkedToPrev) R.string.superset_unlink else R.string.superset_link_previous,
                                )
                                ForgeTooltipBox(tooltip = ssDesc) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(percent = 50))
                                            .background(if (linkedToPrev) c.accentTint else c.surfaceSubtle)
                                            .clickable { vm.toggleSupersetWithPrevious(idx) }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (linkedToPrev) Icons.Default.LinkOff else Icons.Default.Link,
                                            contentDescription = ssDesc,
                                            tint = if (linkedToPrev) c.accent else c.inkSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = stringResource(
                                                if (linkedToPrev) R.string.superset_linked_short else R.string.superset_link_short,
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (linkedToPrev) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (linkedToPrev) c.onAccentTint else c.inkSecondary,
                                        )
                                    }
                                }
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ForgeTooltipIconButton(
                                    tooltip = stringResource(R.string.rt_builder_move_up),
                                    onClick = { vm.moveExercise(idx, idx - 1) },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowUpward,
                                        contentDescription = stringResource(R.string.rt_builder_move_up),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                ForgeTooltipIconButton(
                                    tooltip = stringResource(R.string.rt_builder_move_down),
                                    onClick = { vm.moveExercise(idx, idx + 1) },
                                    enabled = idx < state.items.lastIndex,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowDownward,
                                        contentDescription = stringResource(R.string.rt_builder_move_down),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                ForgeTooltipIconButton(
                                    tooltip = stringResource(R.string.rt_builder_configure_targets),
                                    onClick = { editingPrescriptionIndex = idx },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = stringResource(R.string.rt_builder_configure_targets),
                                        tint = c.accent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                ForgeTooltipIconButton(
                                    tooltip = stringResource(R.string.rt_builder_remove_exercise),
                                    onClick = { vm.removeExercise(idx) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.rt_builder_remove_exercise),
                                        tint = c.destructive,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                    }
                    if (idx < state.items.lastIndex) ForgeHairline()
                }
            }

            ForgeHairline()
            ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_workout_add_exercise)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showExercisePicker = true }
                        .padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.rt_builder_add_exercises),
                        style = MaterialTheme.typography.titleSmall,
                        color = c.accent,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showExercisePicker) {
        ExercisePickerSheet(
            title = stringResource(R.string.rt_builder_add_to_routine),
            exercises = state.catalogExercises,
            multiSelect = true,
            catalogTemplates = catalogTemplates,
            onImportCatalogTemplates = { tpls -> container.importCatalogTemplates(tpls, isSpanish) },
            onConfirmSelection = { chosen ->
                vm.addExercises(chosen)
                showExercisePicker = false
            },
            onCreateNewExercise = {
                showExercisePicker = false
                onCreateNewExercise()
            },
            onDismiss = { showExercisePicker = false },
        )
    }

    val editIdx = editingPrescriptionIndex
    if (editIdx != null && editIdx in state.items.indices) {
        val targetDetail = state.items[editIdx]
        RoutinePrescriptionSheet(
            exercise = targetDetail.exercise,
            prescription = targetDetail.prescription,
            settings = state.settings,
            onReplaceExercise = {
                editingPrescriptionIndex = null
                replacingExerciseIndex = editIdx
            },
            onSave = { updated ->
                vm.updatePrescription(editIdx, updated)
                editingPrescriptionIndex = null
            },
            onDismiss = { editingPrescriptionIndex = null },
        )
    }

    val replaceIdx = replacingExerciseIndex
    if (replaceIdx != null && replaceIdx in state.items.indices) {
        val currentEx = state.items[replaceIdx].exercise
        val existingIds = state.items.map { it.exercise.id }.toSet()
        ExercisePickerSheet(
            title = stringResource(R.string.rt_builder_replace_title, currentEx.name),
            exercises = state.catalogExercises.filterNot { it.id == currentEx.id },
            suggestedIds = currentEx.alternativeIds.filter { it !in existingIds }.toSet(),
            multiSelect = false,
            catalogTemplates = catalogTemplates,
            onImportCatalogTemplates = { tpls -> container.importCatalogTemplates(tpls, isSpanish) },
            onConfirmSelection = { chosen ->
                chosen.firstOrNull()?.let { vm.replaceExercise(replaceIdx, it) }
                replacingExerciseIndex = null
            },
            onCreateNewExercise = {
                pendingReplaceIndex = replaceIdx
                replacingExerciseIndex = null
                onCreateNewExercise()
            },
            onDismiss = { replacingExerciseIndex = null },
        )
    }

    if (showCircuitSheet) {
        val circuitItems = state.items.filter { it.prescription.isCircuitStation }
        val firstCfg = circuitItems.firstOrNull()?.prescription?.modalityConfig
        CircuitConfigSheet(
            candidates = state.items.map { detail ->
                CircuitStationCandidate(
                    id = detail.prescription.id,
                    name = detail.exercise.name,
                    isInCircuit = detail.prescription.isCircuitStation,
                )
            },
            initialTransitionSeconds = firstCfg?.circuitTransitionSeconds ?: 15,
            initialRoundRestSeconds = firstCfg?.circuitRoundRestSeconds ?: 60,
            initialStationWorkSeconds = firstCfg?.circuitStationWorkSeconds,
            initialRounds = circuitItems.firstOrNull()?.prescription?.targetSets ?: 3,
            hasExistingCircuit = circuitItems.isNotEmpty(),
            onApply = { stationIds, transSec, roundRestSec, workSec, rounds ->
                vm.applyCircuit(stationIds, transSec, roundRestSec, workSec, rounds)
                showCircuitSheet = false
            },
            onClear = {
                vm.clearCircuit()
                showCircuitSheet = false
            },
            onDismiss = { showCircuitSheet = false },
        )
    }

    if (showDiscardConfirm) {
        ForgeConfirmDialog(
            title = stringResource(R.string.unsaved_changes_title),
            message = stringResource(R.string.unsaved_changes_message),
            confirmLabel = stringResource(R.string.common_discard),
            isDestructive = true,
            onConfirm = {
                showDiscardConfirm = false
                onBack()
            },
            onDismiss = { showDiscardConfirm = false },
        )
    }
}
