package com.forge.workout.ui.mesocycles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.MesoProgression
import com.forge.workout.domain.model.MesoProgressionMode
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.emptyBaseWeek
import com.forge.workout.domain.model.normalizeWeekDays
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeCustomNumberDialog
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedPluralsWeeks
import com.forge.workout.ui.i18n.localizedWeekdayShort
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MesocycleFormScreen(
    mesocycleId: String?,
    container: AppContainer,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val settings by container.settingsRepository.settingsFlow
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val allRoutines by container.routineRepository.observeAllWithExercises()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val activeRoutines = remember(allRoutines) {
        allRoutines.filterNot { it.routine.isArchived }.map { it.routine }
    }
    val scope = rememberCoroutineScope()
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current

    var existing by remember { mutableStateOf<Mesocycle?>(null) }
    var name by remember { mutableStateOf("") }
    var hasNameError by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var startDateMs by remember { mutableStateOf<Long?>(null) }
    var weekCount by remember { mutableIntStateOf(4) }
    var baseWeek by remember { mutableStateOf(emptyBaseWeek()) }
    var progMode by remember { mutableStateOf(MesoProgressionMode.NONE) }
    var perWeekText by remember { mutableStateOf("2.5") }
    var deloadWeeks by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var deloadFactorPct by remember { mutableIntStateOf(60) }

    var showStartDatePicker by remember { mutableStateOf(false) }
    var editingDayIndex by remember { mutableStateOf<Int?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(mesocycleId) {
        if (mesocycleId != null) {
            val loadedSettings = container.settingsRepository.getSettings()
            val loaded = container.mesocycleRepository.getById(mesocycleId)
            if (loaded != null) {
                existing = loaded
                name = loaded.name
                notes = loaded.notes
                startDateMs = loaded.startDate
                weekCount = loaded.weekCount
                baseWeek = normalizeWeekDays(loaded.baseWeek)
                progMode = loaded.progression.mode
                perWeekText = when (loaded.progression.mode) {
                    MesoProgressionMode.ABSOLUTE -> UnitConverter.formatDecimal(
                        UnitConverter.kgToDisplay(loaded.progression.perWeek, loadedSettings.weightUnit),
                        1,
                    )
                    MesoProgressionMode.PERCENT -> UnitConverter.formatDecimal(loaded.progression.perWeek, 1)
                    MesoProgressionMode.NONE -> "2.5"
                }
                deloadWeeks = loaded.progression.deloadWeeks.toSet()
                deloadFactorPct = loaded.progression.deloadFactorPct
            }
        }
    }

    val routinesById = remember(allRoutines) { allRoutines.associate { it.routine.id to it.routine } }
    val dateFormat = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
    val hasChanges = remember(name, notes, startDateMs, weekCount, baseWeek, progMode, perWeekText, deloadWeeks, deloadFactorPct, existing) {
        if (existing == null) {
            name.isNotBlank() || notes.isNotBlank() || startDateMs != null || baseWeek.any { it != null } || progMode != MesoProgressionMode.NONE
        } else {
            val e = existing!!
            name != e.name || notes != e.notes || startDateMs != e.startDate || weekCount != e.weekCount ||
                baseWeek != normalizeWeekDays(e.baseWeek) || progMode != e.progression.mode ||
                deloadWeeks != e.progression.deloadWeeks.toSet() || deloadFactorPct != e.progression.deloadFactorPct
        }
    }
    BackHandler(enabled = hasChanges && !isSaving) { onBack() }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = if (mesocycleId == null) stringResource(R.string.meso_form_new_title) else stringResource(R.string.meso_form_edit_title),
                onBack = { if (!isSaving) onBack() },
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                ForgeHairline()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    ForgePrimaryButton(
                        text = if (isSaving) stringResource(R.string.common_saving) else stringResource(R.string.meso_form_save),
                        icon = Icons.Default.Check,
                        enabled = !isSaving,
                        loading = isSaving,
                        onClick = {
                            if (isSaving) return@ForgePrimaryButton
                            val trimmed = name.trim()
                            if (trimmed.isEmpty()) {
                                hasNameError = true
                                return@ForgePrimaryButton
                            }
                            isSaving = true
                            scope.launch {
                                try {
                                    val parsedPerWeek = perWeekText.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
                                    val storedPerWeek = when (progMode) {
                                        MesoProgressionMode.NONE -> 0.0
                                        MesoProgressionMode.PERCENT -> parsedPerWeek
                                        MesoProgressionMode.ABSOLUTE -> UnitConverter.displayToKg(parsedPerWeek, settings.weightUnit)
                                    }
                                    val now = System.currentTimeMillis()
                                    val id = existing?.id ?: UUID.randomUUID().toString()
                                    val saved = Mesocycle(
                                        id = id,
                                        name = trimmed,
                                        notes = notes.trim(),
                                        startDate = startDateMs,
                                        weekCount = weekCount.coerceIn(1, 16),
                                        baseWeek = normalizeWeekDays(baseWeek),
                                        weekOverrides = existing?.weekOverrides
                                            ?.filter { it.weekIndex < weekCount.coerceIn(1, 16) }
                                            .orEmpty(),
                                        progression = MesoProgression(
                                            mode = progMode,
                                            perWeek = storedPerWeek,
                                            deloadWeeks = deloadWeeks.filter { it in 0 until weekCount }.sorted(),
                                            deloadFactorPct = deloadFactorPct.coerceIn(30, 95),
                                        ),
                                        isArchived = existing?.isArchived ?: false,
                                        sortOrder = existing?.sortOrder ?: 0,
                                        createdAt = existing?.createdAt ?: now,
                                        updatedAt = now,
                                    )
                                    container.mesocycleRepository.upsert(saved)
                                    withContext(Dispatchers.Main.immediate) {
                                        onSaved(id)
                                    }
                                } finally {
                                    isSaving = false
                                }
                            }
                        },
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
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    hasNameError = false
                },
                label = { Text(stringResource(R.string.meso_form_name_label)) },
                placeholder = { Text(stringResource(R.string.meso_form_name_placeholder)) },
                isError = hasNameError,
                supportingText = if (hasNameError) {
                    { Text(stringResource(R.string.meso_form_name_required)) }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.meso_form_notes_label)) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            // Start date selector
            ForgeSurface(
                onClick = { showStartDatePicker = true },
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(14.dp),
                tooltip = stringResource(R.string.tooltip_meso_start_date),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.meso_form_start_date_header), style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = startDateMs?.let { dateFormat.format(Date(it)) } ?: stringResource(R.string.meso_unscheduled_template),
                            style = MaterialTheme.typography.bodyLarge,
                            color = c.inkPrimary,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (startDateMs != null) {
                            val clearLabel = stringResource(R.string.common_clear)
                            com.forge.workout.ui.components.ForgeTooltipTextButton(
                                tooltip = clearLabel,
                                onClick = { startDateMs = null },
                            ) {
                                Text(clearLabel, color = c.inkSecondary)
                            }
                        }
                        Icon(Icons.Default.CalendarMonth, null, tint = c.accent)
                    }
                }
            }

            // Week count
            var customMesoDialog by remember { mutableStateOf<String?>(null) }
            ForgeSectionLabel(title = stringResource(R.string.meso_form_duration_header, localizedPluralsWeeks(weekCount)))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(2, 4, 6, 8, 12).forEach { w ->
                    ForgeTonalChip(
                        label = stringResource(R.string.common_weeks_short, w),
                        selected = weekCount == w,
                        onClick = { weekCount = w },
                    )
                }
                val isCustomWeeks = weekCount !in listOf(2, 4, 6, 8, 12)
                ForgeTonalChip(
                    label = if (isCustomWeeks) {
                        stringResource(R.string.common_custom_value_param, stringResource(R.string.common_weeks_short, weekCount))
                    } else {
                        stringResource(R.string.common_custom)
                    },
                    selected = isCustomWeeks,
                    onClick = { customMesoDialog = "weeks" },
                )
            }

            // Base Week Schedule (0 = Mon .. 6 = Sun)
            ForgeSectionLabel(title = stringResource(R.string.meso_form_base_schedule))
            Column {
                (0 until 7).forEach { dayIdx ->
                    val rId = baseWeek.getOrNull(dayIdx)
                    val rName = rId?.let { routinesById[it]?.name } ?: stringResource(R.string.common_rest_day)
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_meso_day_slot),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingDayIndex = dayIdx }
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = localizedWeekdayShort(dayIdx + 1),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = c.inkPrimary,
                            )
                            Text(
                                text = rName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (rId != null) c.accent else c.inkMuted,
                            )
                        }
                    }
                    if (dayIdx < 6) ForgeHairline()
                }
            }

            // Progression settings
            ForgeSectionLabel(title = stringResource(R.string.meso_form_progression_header))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MesoProgressionMode.entries.forEach { mode ->
                    val label = when (mode) {
                        MesoProgressionMode.NONE -> stringResource(R.string.common_none)
                        MesoProgressionMode.PERCENT -> stringResource(R.string.meso_form_prog_percent)
                        MesoProgressionMode.ABSOLUTE -> stringResource(R.string.meso_form_prog_abs, settings.weightUnit.symbol)
                    }
                    val modeTooltip = when (mode) {
                        MesoProgressionMode.NONE -> stringResource(R.string.tooltip_meso_prog_none)
                        MesoProgressionMode.PERCENT -> stringResource(R.string.tooltip_meso_prog_percent)
                        MesoProgressionMode.ABSOLUTE -> stringResource(R.string.tooltip_meso_prog_linear)
                    }
                    ForgeTonalChip(
                        label = label,
                        selected = progMode == mode,
                        onClick = { progMode = mode },
                        tooltip = modeTooltip,
                    )
                }
            }

            if (progMode != MesoProgressionMode.NONE) {
                val fieldLabel = if (progMode == MesoProgressionMode.PERCENT) {
                    stringResource(R.string.meso_form_increment_pct)
                } else {
                    stringResource(R.string.meso_form_increment_unit, settings.weightUnit.symbol)
                }
                OutlinedTextField(
                    value = perWeekText,
                    onValueChange = { perWeekText = it },
                    label = { Text(fieldLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            ForgeSectionLabel(title = stringResource(R.string.meso_form_deload_weeks))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (0 until weekCount).forEach { wk ->
                    val selected = wk in deloadWeeks
                    ForgeTonalChip(
                        label = stringResource(R.string.meso_form_wk_short, wk + 1),
                        selected = selected,
                        onClick = {
                            deloadWeeks = if (selected) deloadWeeks - wk else deloadWeeks + wk
                        },
                    )
                }
            }
            if (deloadWeeks.isNotEmpty()) {
                Text(stringResource(R.string.meso_form_deload_intensity), style = MaterialTheme.typography.labelMedium, color = c.inkSecondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(50, 60, 70, 80).forEach { pct ->
                        ForgeTonalChip(
                            label = "$pct%",
                            selected = deloadFactorPct == pct,
                            onClick = { deloadFactorPct = pct },
                        )
                    }
                    val isCustomDeload = deloadFactorPct !in listOf(50, 60, 70, 80)
                    ForgeTonalChip(
                        label = if (isCustomDeload) {
                            stringResource(R.string.common_custom_value_param, "$deloadFactorPct%")
                        } else {
                            stringResource(R.string.common_custom)
                        },
                        selected = isCustomDeload,
                        onClick = { customMesoDialog = "deload" },
                    )
                }
            }

            when (customMesoDialog) {
                "weeks" -> ForgeCustomNumberDialog(
                    title = stringResource(R.string.meso_form_duration_header, localizedPluralsWeeks(weekCount)),
                    initialValue = weekCount.toString(),
                    unitSuffix = "",
                    minValue = 1.0,
                    maxValue = 16.0,
                    onConfirm = { v ->
                        weekCount = v.toInt().coerceIn(1, 16)
                        deloadWeeks = deloadWeeks.filter { it < weekCount }.toSet()
                        customMesoDialog = null
                    },
                    onDismiss = { customMesoDialog = null },
                )
                "deload" -> ForgeCustomNumberDialog(
                    title = stringResource(R.string.meso_form_deload_intensity),
                    initialValue = deloadFactorPct.toString(),
                    unitSuffix = "%",
                    minValue = 30.0,
                    maxValue = 95.0,
                    onConfirm = { v ->
                        deloadFactorPct = v.toInt().coerceIn(30, 95)
                        customMesoDialog = null
                    },
                    onDismiss = { customMesoDialog = null },
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showStartDatePicker) {
        val initUtcMs = UnitConverter.localEpochMsToUtcPickerMillis(startDateMs ?: System.currentTimeMillis())
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initUtcMs)
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                val okText = stringResource(R.string.common_ok)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = okText,
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMs ->
                            startDateMs = UnitConverter.utcPickerMillisToLocalStartOfDayMs(utcMs)
                        }
                        showStartDatePicker = false
                    },
                ) { Text(okText, color = c.accent) }
            },
            dismissButton = {
                val cancelText = stringResource(R.string.common_cancel)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = cancelText,
                    onClick = { showStartDatePicker = false },
                ) { Text(cancelText, color = c.inkSecondary) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    editingDayIndex?.let { dayIdx ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editingDayIndex = null },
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
                Text(
                    text = stringResource(R.string.meso_form_assign_day, localizedWeekdayShort(dayIdx + 1)),
                    style = MaterialTheme.typography.titleMedium,
                    color = c.inkPrimary,
                )
                Spacer(Modifier.height(12.dp))
                com.forge.workout.ui.components.ForgeTooltipBox(
                    tooltip = stringResource(R.string.tooltip_meso_day_slot),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.common_rest_day),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (baseWeek.getOrNull(dayIdx) == null) c.accent else c.inkPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                baseWeek = baseWeek.mapIndexed { i, v -> if (i == dayIdx) null else v }
                                editingDayIndex = null
                            }
                            .padding(vertical = 12.dp),
                    )
                }
                ForgeHairline()
                activeRoutines.forEachIndexed { idx, rt ->
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_meso_day_slot),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = rt.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (baseWeek.getOrNull(dayIdx) == rt.id) c.accent else c.inkPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    baseWeek = baseWeek.mapIndexed { i, v -> if (i == dayIdx) rt.id else v }
                                    editingDayIndex = null
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                    if (idx < activeRoutines.lastIndex) ForgeHairline()
                }
            }
        }
    }
}
