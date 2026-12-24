package com.forge.workout.ui.mesocycles

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.mesocycle.MesocycleProgressionEngine
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.MesoWeekOverride
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.Routine
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.domain.model.normalizeWeekDays
import com.forge.workout.domain.model.resolveMesoWeek
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.components.forgeSwitchColors
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedPluralsWeeks
import com.forge.workout.ui.i18n.localizedProgressionLabel
import com.forge.workout.ui.i18n.localizedWeekdayShort
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MesocycleDetailScreen(
    mesocycleId: String,
    container: AppContainer,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onWorkoutStarted: (withWarmup: Boolean) -> Unit,
) {
    val meso by container.mesocycleRepository.observeById(mesocycleId)
        .collectAsStateWithLifecycle(initialValue = null)
    val allRoutines by container.routineRepository.observeAllWithExercises()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val completedSessions by container.workoutRepository.observeCompletedSessions()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val activeSession by container.workoutRepository.observeActiveSession()
        .collectAsStateWithLifecycle(initialValue = null)
    val settings by container.settingsRepository.settingsFlow
        .collectAsStateWithLifecycle(initialValue = AppSettings())

    val scope = rememberCoroutineScope()
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var editingWeekIndex by remember { mutableStateOf<Int?>(null) }

    val routinesById = remember(allRoutines) { allRoutines.associate { it.routine.id to it.routine } }
    val activeRoutines = remember(allRoutines) { allRoutines.filterNot { it.routine.isArchived }.map { it.routine } }
    val dateFormat = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }

    fun launchBlockWorkout(block: Mesocycle, weekIndex: Int, dayIndex: Int, routineId: String) {
        scope.launch {
            val active = container.workoutRepository.getActiveSession()
            if (active != null) {
                withContext(Dispatchers.Main.immediate) {
                    onWorkoutStarted(false)
                }
                return@launch
            }
            container.autoWorkoutRunner.stop()
            val weightTransform: (Double) -> Double = { baseKg ->
                MesocycleProgressionEngine.suggestedWeightKg(block, weekIndex, baseKg)
            }
            val started = container.workoutEngine.startFromRoutine(
                routineId = routineId,
                mesocycleId = block.id,
                mesoWeekIndex = weekIndex,
                mesoDay = dayIndex,
                weightTransform = weightTransform,
            ) ?: return@launch
            withContext(Dispatchers.Main.immediate) {
                if (started.entries.isNotEmpty() || settings.warmupScreenEnabled) {
                    onWorkoutStarted(settings.warmupScreenEnabled)
                } else {
                    onWorkoutStarted(false)
                }
            }
        }
    }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = "",
                onBack = onBack,
                actions = {
                    meso?.let { m ->
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.meso_detail_edit_desc),
                            onClick = { onEdit(m.id) },
                        ) {
                            Icon(Icons.Default.Edit, stringResource(R.string.meso_detail_edit_desc), tint = c.inkPrimary)
                        }
                        Box {
                            com.forge.workout.ui.components.ForgeTooltipIconButton(
                                tooltip = stringResource(R.string.common_more_options),
                                onClick = { showMenu = true },
                            ) {
                                Icon(Icons.Default.MoreVert, stringResource(R.string.common_more_options), tint = c.inkPrimary)
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                containerColor = c.surfaceSheet,
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (m.isArchived) stringResource(R.string.common_unarchive) else stringResource(R.string.common_archive)) },
                                    leadingIcon = { Icon(if (m.isArchived) Icons.Default.Unarchive else Icons.Default.Archive, null) },
                                    onClick = {
                                        showMenu = false
                                        scope.launch { container.mesocycleRepository.setArchived(m.id, !m.isArchived) }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.meso_detail_delete_menu), color = c.destructive) },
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
        val block = meso
        if (block == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                ForgeEmptyBlock(
                    title = stringResource(R.string.meso_detail_not_found_title),
                    description = stringResource(R.string.meso_detail_not_found_desc),
                    primaryActionLabel = stringResource(R.string.common_go_back),
                    onPrimaryAction = onBack,
                )
            }
            return@Scaffold
        }

        val sessionModels = remember(completedSessions) { completedSessions.map { it.session } }
        val adherence = remember(block, sessionModels) {
            MesocycleProgressionEngine.computeAdherence(block, sessionModels)
        }
        val curWeekIdx = remember(block) { MesocycleProgressionEngine.currentWeekIndex(block) }
        val todayDayIdx = remember { (LocalDate.now().dayOfWeek.value - 1).coerceIn(0, 6) }
        val todayRoutineId = curWeekIdx?.let { wk -> resolveMesoWeek(block, wk).getOrNull(todayDayIdx) }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "header") {
                val weeksLabel = localizedPluralsWeeks(block.weekCount)
                val startsSuffix = block.startDate?.let {
                    stringResource(R.string.meso_detail_starts_suffix, dateFormat.format(Date(it)))
                }.orEmpty()
                val curWeekSuffix = if (curWeekIdx != null) {
                    stringResource(R.string.meso_detail_cur_week_suffix, curWeekIdx + 1)
                } else ""
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = block.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.inkPrimary,
                    )
                    if (block.notes.isNotBlank()) {
                        Text(
                            text = block.notes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.inkSecondary,
                        )
                    }
                    Text(
                        text = "$weeksLabel$startsSuffix$curWeekSuffix",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.inkMuted,
                    )
                }
            }

            if (todayRoutineId != null && activeSession == null) {
                item(key = "today_cta") {
                    val todayName = routinesById[todayRoutineId]?.name ?: stringResource(R.string.meso_detail_todays_routine)
                    ForgePrimaryButton(
                        text = stringResource(R.string.meso_detail_start_today, todayName),
                        icon = Icons.Default.PlayArrow,
                        tooltip = stringResource(R.string.tooltip_home_start_meso_today),
                        onClick = { launchBlockWorkout(block, curWeekIdx, todayDayIdx, todayRoutineId) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (adherence.plannedDays > 0) {
                item(key = "adherence_card") {
                    ForgeSurface(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(stringResource(R.string.meso_detail_adherence), style = MaterialTheme.typography.labelMedium, color = c.inkSecondary)
                                Text(
                                    text = stringResource(
                                        R.string.meso_detail_adherence_ratio,
                                        adherence.completedDays,
                                        adherence.plannedDays,
                                        (adherence.ratio * 100).toInt(),
                                    ),
                                    style = ForgeNumericStyles.metricMedium,
                                    color = c.accent,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { adherence.ratio.toFloat().coerceIn(0f, 1f) },
                                color = c.accent,
                                trackColor = c.inkMuted.copy(alpha = 0.2f),
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                            )
                        }
                    }
                }
            }

            item(key = "weeks_header") {
                ForgeSectionLabel(title = stringResource(R.string.meso_detail_weekly_schedule))
            }

            items(block.weekCount) { wkIdx ->
                val resolvedDays = resolveMesoWeek(block, wkIdx)
                val prog = MesocycleProgressionEngine.weekProgression(block, wkIdx)
                val progLabel = localizedProgressionLabel(prog, settings.weightUnit)
                val override = block.weekOverrides.firstOrNull { it.weekIndex == wkIdx }
                val wkAdherence = adherence.weeks.getOrNull(wkIdx)
                val isCurrent = wkIdx == curWeekIdx
                val baseWeekTitle = stringResource(R.string.meso_detail_week_n, wkIdx + 1)
                val restLabel = stringResource(R.string.common_rest)

                ForgeSurface(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = buildString {
                                        append(baseWeekTitle)
                                        val overrideLabel = override?.label
                                        if (!overrideLabel.isNullOrBlank()) append(" · $overrideLabel")
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isCurrent) c.accent else c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = progLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (prog.deload) c.inkSecondary else c.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (prog.deload) c.canvas else c.accentTint)
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                            com.forge.workout.ui.components.ForgeTooltipTextButton(
                                tooltip = stringResource(R.string.tooltip_meso_week_override),
                                onClick = { editingWeekIndex = wkIdx },
                            ) {
                                Text(stringResource(R.string.common_edit), color = c.accent)
                            }
                        }

                        if (wkAdherence != null && wkAdherence.plannedDays > 0) {
                            Text(
                                text = stringResource(R.string.meso_detail_week_completed, wkAdherence.completedDays, wkAdherence.plannedDays),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.inkMuted,
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            (0 until 7).forEach { dayIdx ->
                                val rId = resolvedDays.getOrNull(dayIdx)
                                val rName = rId?.let { routinesById[it]?.name }
                                val dayLabel = localizedWeekdayShort(dayIdx + 1)
                                val isClickableDay = rId != null && rName != null && activeSession == null
                                val dayChip: @Composable () -> Unit = {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (rName != null) c.canvas else c.surfaceSubtle)
                                            .then(
                                                if (isClickableDay) {
                                                    Modifier.clickable { launchBlockWorkout(block, wkIdx, dayIdx, rId) }
                                                } else Modifier,
                                            )
                                            .padding(horizontal = 9.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = if (rName != null) "$dayLabel · $rName" else "$dayLabel · $restLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (rName != null) c.inkPrimary else c.inkMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (isClickableDay) {
                                    com.forge.workout.ui.components.ForgeTooltipBox(
                                        tooltip = stringResource(R.string.tooltip_home_start_routine),
                                    ) {
                                        dayChip()
                                    }
                                } else {
                                    dayChip()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val targetBlock = meso
    val targetWeekIdx = editingWeekIndex
    if (targetBlock != null && targetWeekIdx != null) {
        WeekOverrideSheet(
            block = targetBlock,
            weekIndex = targetWeekIdx,
            routines = activeRoutines,
            onSave = { updatedOverride ->
                scope.launch {
                    val others = targetBlock.weekOverrides.filterNot { it.weekIndex == targetWeekIdx }
                    val nextList = (others + updatedOverride).sortedBy { it.weekIndex }
                    val nextDeloadWeeks = if (updatedOverride.deload) {
                        targetBlock.progression.deloadWeeks
                    } else {
                        targetBlock.progression.deloadWeeks.filterNot { it == targetWeekIdx }
                    }
                    container.mesocycleRepository.upsert(
                        targetBlock.copy(
                            progression = targetBlock.progression.copy(deloadWeeks = nextDeloadWeeks),
                            weekOverrides = nextList,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                    editingWeekIndex = null
                }
            },
            onDismiss = { editingWeekIndex = null },
        )
    }

    if (showDeleteConfirm && meso != null) {
        ForgeConfirmDialog(
            title = stringResource(R.string.meso_detail_delete_title),
            message = stringResource(R.string.meso_detail_delete_msg, meso?.name.orEmpty()),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                val id = meso!!.id
                showDeleteConfirm = false
                scope.launch {
                    container.mesocycleRepository.delete(id)
                    withContext(Dispatchers.Main.immediate) {
                        onBack()
                    }
                }
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WeekOverrideSheet(
    block: Mesocycle,
    weekIndex: Int,
    routines: List<Routine>,
    onSave: (MesoWeekOverride) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val existing = block.weekOverrides.firstOrNull { it.weekIndex == weekIndex }
    var label by remember { mutableStateOf(existing?.label.orEmpty()) }
    var deload by remember { mutableStateOf(existing?.deload ?: (weekIndex in block.progression.deloadWeeks)) }
    var customPctText by remember { mutableStateOf(existing?.progressionOverridePct?.toString().orEmpty()) }
    var customDaysEnabled by remember { mutableStateOf(existing?.days != null) }
    var days by remember { mutableStateOf(normalizeWeekDays(existing?.days ?: block.baseWeek)) }
    var pickingDayIdx by remember { mutableStateOf<Int?>(null) }

    val routinesById = remember(routines) { routines.associateBy { it.id } }
    val isImeVisible = WindowInsets.isImeVisible

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !isImeVisible),
    ) {
        ForgeImeBackHandler()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.meso_detail_week_settings_title, weekIndex + 1), style = MaterialTheme.typography.titleMedium, color = c.inkPrimary)

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(stringResource(R.string.meso_detail_week_label_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.meso_detail_mark_deload), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                Switch(
                    checked = deload,
                    onCheckedChange = { deload = it },
                    colors = forgeSwitchColors(),
                )
            }

            OutlinedTextField(
                value = customPctText,
                onValueChange = { customPctText = it.filter { ch -> ch.isDigit() }.take(3) },
                label = { Text(stringResource(R.string.meso_detail_custom_load_hint)) },
                placeholder = { Text(stringResource(R.string.meso_detail_custom_load_placeholder)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.meso_detail_custom_week_sched), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                Switch(
                    checked = customDaysEnabled,
                    onCheckedChange = { customDaysEnabled = it },
                    colors = forgeSwitchColors(),
                )
            }

            if (customDaysEnabled) {
                (0 until 7).forEach { dayIdx ->
                    val rId = days.getOrNull(dayIdx)
                    val rName = rId?.let { routinesById[it]?.name } ?: stringResource(R.string.common_rest_day)
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_meso_day_slot),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pickingDayIdx = dayIdx }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(localizedWeekdayShort(dayIdx + 1), color = c.inkPrimary)
                            Text(rName, color = if (rId != null) c.accent else c.inkMuted)
                        }
                    }
                    if (dayIdx < 6) ForgeHairline()
                }
            }

            ForgePrimaryButton(
                text = stringResource(R.string.meso_detail_save_week),
                onClick = {
                    onSave(
                        MesoWeekOverride(
                            weekIndex = weekIndex,
                            label = label.trim(),
                            deload = deload,
                            days = if (customDaysEnabled) normalizeWeekDays(days) else null,
                            progressionOverridePct = customPctText.toIntOrNull(),
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    pickingDayIdx?.let { dIdx ->
        val daySheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { pickingDayIdx = null },
            sheetState = daySheet,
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
                Text(localizedWeekdayShort(dIdx + 1), style = MaterialTheme.typography.titleMedium, color = c.inkPrimary)
                com.forge.workout.ui.components.ForgeTooltipBox(
                    tooltip = stringResource(R.string.tooltip_meso_day_slot),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.common_rest_day),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                days = days.mapIndexed { i, v -> if (i == dIdx) null else v }
                                pickingDayIdx = null
                            }
                            .padding(vertical = 12.dp),
                    )
                }
                ForgeHairline()
                routines.forEachIndexed { idx, rt ->
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_meso_day_slot),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = rt.name,
                            color = if (days.getOrNull(dIdx) == rt.id) c.accent else c.inkPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    days = days.mapIndexed { i, v -> if (i == dIdx) rt.id else v }
                                    pickingDayIdx = null
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                    if (idx < routines.lastIndex) ForgeHairline()
                }
            }
        }
    }
}
