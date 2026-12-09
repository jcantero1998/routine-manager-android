package com.forge.workout.ui.history

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.exercises.ExercisePickerSheet
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogPastWorkoutScreen(
    routineId: String?,
    container: AppContainer,
    onBack: () -> Unit,
    onSaved: (sessionId: String) -> Unit,
) {
    val vm: LogPastWorkoutViewModel = viewModel(
        key = "log_past_${routineId.orEmpty()}",
        factory = LogPastWorkoutViewModel.factory(routineId, container),
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val c = ForgeThemeTokens.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val locale = LocalAppLocale.current
    val isSpanish = remember(locale) { locale.language.equals("es", ignoreCase = true) }
    val catalogTemplates = remember { container.exerciseCatalogRepository.getAll() }
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val isImeVisible = WindowInsets.isImeVisible

    var showRoutinePicker by remember { mutableStateOf(false) }
    var showExercisePicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val dateFormatter = remember(locale) { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", locale) }
    val timeFormatter = remember(locale, is24Hour) {
        DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", locale)
    }

    ForgeImeBackHandler()
    BackHandler(enabled = !isImeVisible && !state.isSaving && (showRoutinePicker || showExercisePicker || showDatePicker || showTimePicker)) {
        showRoutinePicker = false
        showExercisePicker = false
        showDatePicker = false
        showTimePicker = false
    }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.log_past_title),
                onBack = { if (!state.isSaving) onBack() },
            )
        },
        bottomBar = {
            if (!state.isLoading) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    ForgeHairline()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        ForgePrimaryButton(
                            text = if (state.isSaving) stringResource(R.string.common_saving) else stringResource(R.string.summary_save_workout),
                            icon = Icons.Default.Check,
                            enabled = !state.isSaving && state.entries.isNotEmpty(),
                            loading = state.isSaving,
                            tooltip = stringResource(R.string.tooltip_log_past_save),
                            onClick = { vm.saveWorkout(onSaved) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
    ) { padding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = c.accent)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.routines.isNotEmpty()) {
                item(key = "routine_selector") {
                    val selectedName = state.routines
                        .firstOrNull { it.routine.id == state.selectedRoutineId }
                        ?.routine?.name ?: stringResource(R.string.log_past_none_routine)
                    ForgeSurface(
                        onClick = { showRoutinePicker = true },
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        tooltip = stringResource(R.string.tooltip_routine_row),
                    ) {
                        Text(stringResource(R.string.log_past_template_header), style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(selectedName, style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                    }
                }
            }

            item(key = "session_meta") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.title,
                        onValueChange = vm::setTitle,
                        label = { Text(stringResource(R.string.log_past_workout_title)) },
                        placeholder = { Text(stringResource(R.string.log_past_default_title)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ForgeSurface(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.weight(1.25f),
                            cornerRadius = 14.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            tooltip = stringResource(R.string.tooltip_log_past_date_time),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column {
                                    Text(stringResource(R.string.log_past_date_header), style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                                    Text(
                                        text = state.date.format(dateFormatter),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(Icons.Default.CalendarMonth, null, tint = c.accent, modifier = Modifier.size(18.dp))
                            }
                        }

                        ForgeSurface(
                            onClick = { showTimePicker = true },
                            modifier = Modifier.weight(0.75f),
                            cornerRadius = 14.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            tooltip = stringResource(R.string.tooltip_log_past_date_time),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column {
                                    Text(stringResource(R.string.log_past_time_header), style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                                    Text(
                                        text = LocalTime.of(state.startHour, state.startMinute).format(timeFormatter),
                                        style = ForgeNumericStyles.metricMedium,
                                        color = c.inkPrimary,
                                    )
                                }
                                Icon(Icons.Default.Schedule, null, tint = c.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.durationText,
                        onValueChange = vm::setDurationText,
                        label = { Text(stringResource(R.string.log_past_duration_label)) },
                        placeholder = { Text("45") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = state.notes,
                        onValueChange = vm::setNotes,
                        label = { Text(stringResource(R.string.log_past_notes_label)) },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "exercises_header") {
                ForgeSectionLabel(
                    title = stringResource(R.string.nav_exercises),
                    actionLabel = stringResource(R.string.common_add),
                    onActionClick = { showExercisePicker = true },
                )
            }

            if (state.entries.isEmpty()) {
                item(key = "empty_exercises") {
                    ForgeEmptyBlock(
                        title = stringResource(R.string.log_past_no_ex_title),
                        description = stringResource(R.string.log_past_no_ex_desc),
                        primaryActionLabel = stringResource(R.string.rt_builder_add_exercises),
                        onPrimaryAction = { showExercisePicker = true },
                    )
                }
            } else {
                state.entries.forEach { entryDraft ->
                    item(key = "entry_${entryDraft.localId}") {
                        LogPastEntryCard(
                            entryDraft = entryDraft,
                            unitSymbol = state.settings.weightUnit.symbol,
                            onAddSet = { vm.addSet(entryDraft.localId) },
                            onRemoveSet = { setId -> vm.removeSet(entryDraft.localId, setId) },
                            onUpdateSet = { set -> vm.updateSetDraft(entryDraft.localId, set) },
                            onRemoveEntry = { vm.removeEntry(entryDraft.localId) },
                        )
                    }
                }
            }

            item(key = "bottom_pad") {
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showRoutinePicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showRoutinePicker = false },
            sheetState = sheetState,
            containerColor = c.surfaceSheet,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text(stringResource(R.string.log_past_preload_title), style = MaterialTheme.typography.titleMedium, color = c.inkPrimary)
                Spacer(Modifier.height(12.dp))
                com.forge.workout.ui.components.ForgeTooltipBox(
                    tooltip = stringResource(R.string.log_past_none_routine),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.log_past_none_routine),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (state.selectedRoutineId == null) c.accent else c.inkPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                vm.selectRoutine(null)
                                showRoutinePicker = false
                            }
                            .padding(vertical = 12.dp),
                    )
                }
                ForgeHairline()
                state.routines.forEachIndexed { idx, rt ->
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_routine_row),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = rt.routine.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (state.selectedRoutineId == rt.routine.id) c.accent else c.inkPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.selectRoutine(rt.routine.id)
                                    showRoutinePicker = false
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                    if (idx < state.routines.lastIndex) ForgeHairline()
                }
            }
        }
    }

    if (showExercisePicker) {
        ExercisePickerSheet(
            title = stringResource(R.string.rt_builder_add_exercises),
            exercises = state.allExercises,
            multiSelect = true,
            catalogTemplates = catalogTemplates,
            onImportCatalogTemplates = { tpls -> container.importCatalogTemplates(tpls, isSpanish) },
            onConfirmSelection = { chosen ->
                vm.addExercises(chosen)
                showExercisePicker = false
            },
            onDismiss = { showExercisePicker = false },
        )
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                val okText = stringResource(R.string.common_ok)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = okText,
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            vm.setDate(Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate())
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(okText, color = c.accent)
                }
            },
            dismissButton = {
                val cancelText = stringResource(R.string.common_cancel)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = cancelText,
                    onClick = { showDatePicker = false },
                ) {
                    Text(cancelText, color = c.inkSecondary)
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = state.startHour,
            initialMinute = state.startMinute,
            is24Hour = is24Hour,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = c.surfaceSheet,
            title = { Text(stringResource(R.string.log_past_start_time_title), color = c.inkPrimary) },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                val okText = stringResource(R.string.common_ok)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = okText,
                    onClick = {
                        vm.setStartTime(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    },
                ) {
                    Text(okText, color = c.accent)
                }
            },
            dismissButton = {
                val cancelText = stringResource(R.string.common_cancel)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = cancelText,
                    onClick = { showTimePicker = false },
                ) {
                    Text(cancelText, color = c.inkSecondary)
                }
            },
        )
    }
}

@Composable
private fun LogPastEntryCard(
    entryDraft: LogPastEntryDraft,
    unitSymbol: String,
    onAddSet: () -> Unit,
    onRemoveSet: (String) -> Unit,
    onUpdateSet: (LogPastSetDraft) -> Unit,
    onRemoveEntry: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val kind = entryDraft.exercise.kind
    val repsLabel = stringResource(R.string.ex_edit_col_reps)
    val secLabel = stringResource(R.string.ex_edit_col_sec)
    val metersLabel = stringResource(R.string.ex_edit_col_meters)
    ForgeSurface(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = entryDraft.exercise.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                com.forge.workout.ui.components.ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.rt_builder_remove_exercise),
                    onClick = onRemoveEntry,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(Icons.Outlined.Delete, stringResource(R.string.rt_builder_remove_exercise), tint = c.destructive, modifier = Modifier.size(18.dp))
                }
            }

            entryDraft.sets.forEachIndexed { idx, set ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val badge = if (set.setType == SetType.WORKING) "${idx + 1}" else set.setType.shortCode
                        com.forge.workout.ui.components.ForgeTooltipBox(
                            tooltip = stringResource(R.string.tooltip_log_past_set_type),
                        ) {
                            Text(
                                text = badge,
                                style = ForgeNumericStyles.metricSmall,
                                color = c.inkMuted,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        val next = SetType.entries[(set.setType.ordinal + 1) % SetType.entries.size]
                                        onUpdateSet(set.copy(setType = next))
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }

                        if (entryDraft.exercise.unilateral) {
                            com.forge.workout.ui.components.ForgeTooltipBox(
                                tooltip = stringResource(R.string.tooltip_log_past_side),
                            ) {
                                Text(
                                    text = set.side.shortCode,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            val nextSide = Side.entries[(set.side.ordinal + 1) % Side.entries.size]
                                            onUpdateSet(set.copy(side = nextSide))
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }
                        }

                        if (kind == ExerciseKind.WEIGHT_REPS_TIME_DISTANCE) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CompactSetField(
                                        value = set.weightText,
                                        onValueChange = { onUpdateSet(set.copy(weightText = it)) },
                                        label = unitSymbol,
                                        decimal = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    CompactSetField(
                                        value = set.repsText,
                                        onValueChange = { onUpdateSet(set.copy(repsText = it)) },
                                        label = repsLabel,
                                        decimal = false,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CompactSetField(
                                        value = set.timeText,
                                        onValueChange = { onUpdateSet(set.copy(timeText = it)) },
                                        label = secLabel,
                                        decimal = false,
                                        modifier = Modifier.weight(1f),
                                    )
                                    CompactSetField(
                                        value = set.distanceText,
                                        onValueChange = { onUpdateSet(set.copy(distanceText = it)) },
                                        label = metersLabel,
                                        decimal = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (kind.allowsOptionalWeight) {
                                    val wLabel = if (kind.isAssisted) {
                                        stringResource(R.string.modality_assistance_label, unitSymbol)
                                    } else {
                                        unitSymbol
                                    }
                                    CompactSetField(
                                        value = set.weightText,
                                        onValueChange = { onUpdateSet(set.copy(weightText = it)) },
                                        label = wLabel,
                                        decimal = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (kind.tracksRepsOrRounds) {
                                    CompactSetField(
                                        value = set.repsText,
                                        onValueChange = { onUpdateSet(set.copy(repsText = it)) },
                                        label = if (kind == ExerciseKind.AMRAP) {
                                            stringResource(R.string.metric_rounds)
                                        } else {
                                            repsLabel
                                        },
                                        decimal = false,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (kind.tracksDuration) {
                                    CompactSetField(
                                        value = set.timeText,
                                        onValueChange = { onUpdateSet(set.copy(timeText = it)) },
                                        label = secLabel,
                                        decimal = false,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (kind.requiresDistance) {
                                    CompactSetField(
                                        value = set.distanceText,
                                        onValueChange = { onUpdateSet(set.copy(distanceText = it)) },
                                        label = metersLabel,
                                        decimal = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        if (entryDraft.sets.size > 1) {
                            com.forge.workout.ui.components.ForgeTooltipIconButton(
                                tooltip = stringResource(R.string.tooltip_delete_set),
                                onClick = { onRemoveSet(set.id) },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(Icons.Outlined.Delete, stringResource(R.string.log_past_remove_set_desc), tint = c.inkMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            com.forge.workout.ui.components.ForgeTooltipTextButton(
                tooltip = stringResource(R.string.tooltip_add_set),
                onClick = onAddSet,
            ) {
                Icon(Icons.Default.Add, null, tint = c.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.workout_add_set), color = c.accent, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun CompactSetField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    decimal: Boolean,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
        ),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = forgeFieldColors(),
        modifier = modifier,
    )
}
