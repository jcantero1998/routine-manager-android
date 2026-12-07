package com.forge.workout.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.stats.DayActivity
import com.forge.workout.domain.stats.StatsEngine
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeSearchBar
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedPluralsSets
import com.forge.workout.ui.i18n.localizedWeekdaySingle
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryTabContent(
    container: AppContainer,
    onOpenSession: (String) -> Unit,
    onCompareSessions: (String, String) -> Unit,
    onLogPastWorkout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: HistoryViewModel = viewModel(factory = HistoryViewModel.factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val c = ForgeThemeTokens.colors

    var showCalendar by remember { mutableStateOf(false) }
    var compareMode by remember { mutableStateOf(false) }
    var compareIds by remember { mutableStateOf<List<String>>(emptyList()) }

    val locale = LocalAppLocale.current
    val dateFormat = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
    val dayChipFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val monthFilterFormat = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    val canCompare = state.items.size >= 2
    val listState = rememberLazyListState()
    val isImeVisible = WindowInsets.isImeVisible
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && isImeVisible) {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }

    BackHandler(enabled = compareMode) {
        compareMode = false
        compareIds = emptyList()
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Search + Calendar, Compare & Log Past Workout icon actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ForgeSearchBar(
                query = state.searchQuery,
                onQueryChange = vm::setSearchQuery,
                placeholder = stringResource(R.string.history_search_hint),
                modifier = Modifier.weight(1f),
            )

            com.forge.workout.ui.components.ForgeTooltipBox(
                tooltip = stringResource(R.string.history_toggle_calendar_desc),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (showCalendar || state.selectedDay != null || state.filterMonth != null) c.accentTint else c.surfaceSubtle)
                        .clickable { showCalendar = !showCalendar },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = stringResource(R.string.history_toggle_calendar_desc),
                        tint = if (showCalendar || state.selectedDay != null || state.filterMonth != null) c.accent else c.inkSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            com.forge.workout.ui.components.ForgeTooltipBox(
                tooltip = stringResource(R.string.tooltip_history_compare),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (compareMode) c.accentTint else c.surfaceSubtle)
                        .clickable(enabled = canCompare || compareMode) {
                            compareMode = !compareMode
                            if (!compareMode) compareIds = emptyList()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                        contentDescription = stringResource(R.string.history_compare_desc),
                        tint = when {
                            compareMode -> c.accent
                            !canCompare -> c.inkMuted.copy(alpha = 0.4f)
                            else -> c.inkSecondary
                        },
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            com.forge.workout.ui.components.ForgeTooltipBox(
                tooltip = stringResource(R.string.tooltip_history_log_past),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(c.accentTint)
                        .clickable(onClick = onLogPastWorkout),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.history_log_past_desc),
                        tint = c.onAccentTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Compare Mode Bar
        AnimatedVisibility(visible = compareMode) {
            ForgeSurface(
                containerColor = c.accentTint,
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when (compareIds.size) {
                            0 -> stringResource(R.string.history_compare_select_2)
                            1 -> stringResource(R.string.history_compare_select_1)
                            else -> stringResource(R.string.history_compare_selected_2)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.onAccentTint,
                        modifier = Modifier.weight(1f),
                    )
                    if (compareIds.size == 2) {
                        val cmpLabel = stringResource(R.string.history_compare_btn)
                        com.forge.workout.ui.components.ForgeTooltipTextButton(
                            tooltip = cmpLabel,
                            onClick = {
                                val a = compareIds[0]
                                val b = compareIds[1]
                                compareMode = false
                                compareIds = emptyList()
                                onCompareSessions(a, b)
                            },
                        ) {
                            Text(cmpLabel, color = c.accent, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        val cancelLabel = stringResource(R.string.common_cancel)
                        com.forge.workout.ui.components.ForgeTooltipTextButton(
                            tooltip = cancelLabel,
                            onClick = {
                                compareMode = false
                                compareIds = emptyList()
                            },
                        ) {
                            Text(cancelLabel, color = c.onAccentTint)
                        }
                    }
                }
            }
        }

        // Collapsible Calendar Heatmap
        AnimatedVisibility(visible = showCalendar) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp),
            ) {
                HistoryCalendarCard(
                    displayedMonth = state.displayedMonth,
                    selectedDay = state.selectedDay,
                    filterMonth = state.filterMonth,
                    dayActivity = state.dayActivity,
                    firstDayOfWeek = state.settings.firstDayOfWeek,
                    onShiftMonth = vm::shiftMonth,
                    onSelectDay = vm::selectDay,
                    onToggleMonthFilter = vm::toggleMonthFilter,
                )
            }
        }

        // Routine Filter Chips
        if (state.routineFilterOptions.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = state.routineFilterOptions,
                    key = { it.id ?: "__all__" },
                ) { opt ->
                    val chipLabel = when (opt.id) {
                        null -> stringResource(R.string.common_all)
                        HistoryViewModel.FREE_FILTER_ID -> stringResource(R.string.common_free)
                        else -> opt.label.ifBlank { stringResource(R.string.common_routine_fallback) }
                    }
                    ForgeTonalChip(
                        label = chipLabel,
                        selected = state.selectedRoutineFilter == opt.id,
                        onClick = {
                            vm.selectRoutineFilter(
                                if (opt.id == null || state.selectedRoutineFilter == opt.id) null else opt.id,
                            )
                        },
                    )
                }
            }
        }

        // Active date filter chip notice
        if (state.selectedDay != null || state.filterMonth != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val filterDesc = when {
                    state.selectedDay != null -> stringResource(R.string.history_day_chip, state.selectedDay!!.format(dayChipFormat))
                    state.filterMonth != null -> state.filterMonth!!.format(monthFilterFormat)
                        .replaceFirstChar { it.titlecase(locale) }
                    else -> ""
                }
                Text(
                    text = filterDesc,
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
                val clearLabel = stringResource(R.string.common_clear)
                com.forge.workout.ui.components.ForgeTooltipBox(tooltip = stringResource(R.string.exercises_clear_filters)) {
                    Text(
                        text = clearLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = c.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { vm.clearFilters() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = c.accent)
            }
            return@Column
        }

        when {
            state.totalHistoryCount == 0 -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ForgeEmptyBlock(
                        icon = Icons.Outlined.History,
                        title = stringResource(R.string.history_empty_title),
                        description = stringResource(R.string.history_empty_desc),
                        primaryActionLabel = stringResource(R.string.history_log_past_btn),
                        onPrimaryAction = onLogPastWorkout,
                    )
                }
            }

            state.items.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ForgeEmptyBlock(
                        title = stringResource(R.string.history_no_match_title),
                        description = stringResource(R.string.history_no_match_desc),
                        primaryActionLabel = stringResource(R.string.exercises_clear_filters),
                        onPrimaryAction = vm::clearFilters,
                    )
                }
            }

            else -> {
                val freeWorkoutLabel = stringResource(R.string.common_free_workout)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                ) {
                    itemsIndexed(
                        items = state.items,
                        key = { _, card -> card.details.session.id },
                    ) { idx, card ->
                        val session = card.details.session
                        val isSelectedForCompare = session.id in compareIds
                        val durText = UnitConverter.formatDurationMs(session.netDurationMs())
                        val volText = UnitConverter.formatVolume(card.volumeKg, state.settings.weightUnit)
                        val setsText = localizedPluralsSets(card.details.totalCompletedSets)
                        val metaLine = buildString {
                            append(dateFormat.format(Date(session.startedAt)))
                            append(" · ")
                            append(durText)
                            if (card.volumeKg > 0.0) {
                                append(" · ")
                                append(volText)
                            }
                            append(" · ")
                            append(setsText)
                        }

                        com.forge.workout.ui.components.ForgeTooltipBox(
                            tooltip = stringResource(R.string.tooltip_history_session_row),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (compareMode) {
                                            compareIds = when {
                                                session.id in compareIds -> compareIds - session.id
                                                compareIds.size < 2 -> compareIds + session.id
                                                else -> listOf(compareIds[1], session.id)
                                            }
                                        } else {
                                            onOpenSession(session.id)
                                        }
                                    }
                                    .padding(vertical = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                            if (compareMode) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelectedForCompare) c.accent else c.surfaceSubtle),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelectedForCompare) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = c.onAccent,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = session.routineNameSnapshot.ifBlank { freeWorkoutLabel },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = metaLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (session.notes.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = session.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            if (card.prCount > 0) {
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.history_pr_badge, card.prCount),
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.accent,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        }

                        if (idx < state.items.lastIndex) {
                            ForgeHairline()
                        }
                    }

                    item(key = "history_bottom_pad") {
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun HistoryCalendarCard(
    displayedMonth: YearMonth,
    selectedDay: LocalDate?,
    filterMonth: YearMonth?,
    dayActivity: Map<LocalDate, DayActivity>,
    firstDayOfWeek: Int,
    onShiftMonth: (Long) -> Unit,
    onSelectDay: (LocalDate) -> Unit,
    onToggleMonthFilter: ((Boolean) -> Unit)?,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val cells = remember(displayedMonth, firstDayOfWeek) {
        StatsEngine.buildMonthGrid(displayedMonth, firstDayOfWeek)
    }
    val maxMonthVol = remember(displayedMonth, dayActivity) {
        dayActivity
            .filterKeys { YearMonth.from(it) == displayedMonth }
            .values
            .maxOfOrNull { it.totalVolumeKg } ?: 0.0
    }
    val monthTitle = remember(displayedMonth, locale) {
        displayedMonth.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
            .replaceFirstChar { it.titlecase(locale) }
    }
    val weekdayHeaders = (0 until 7).map { offset ->
        val dowInt = ((firstDayOfWeek - 1 + offset) % 7) + 1
        localizedWeekdaySingle(dowInt)
    }

    ForgeSurface(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.forge.workout.ui.components.ForgeTooltipIconButton(
                tooltip = stringResource(R.string.history_prev_month_desc),
                onClick = { onShiftMonth(-1L) },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.history_prev_month_desc),
                    tint = c.inkPrimary,
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = monthTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = c.inkPrimary,
                )
                if (onToggleMonthFilter != null) {
                    val isMonthFiltered = filterMonth == displayedMonth
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_history_month_filter),
                    ) {
                        Text(
                            text = if (isMonthFiltered) stringResource(R.string.history_showing_month) else stringResource(R.string.history_tap_filter_month),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isMonthFiltered) c.accent else c.inkMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onToggleMonthFilter(!isMonthFiltered) }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            com.forge.workout.ui.components.ForgeTooltipIconButton(
                tooltip = stringResource(R.string.history_next_month_desc),
                onClick = { onShiftMonth(1L) },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.history_next_month_desc),
                    tint = c.inkPrimary,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            weekdayHeaders.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        cells.chunked(7).forEachIndexed { rowIdx, week ->
            if (rowIdx > 0 && week.all { !it.inMonth }) return@forEachIndexed
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                week.forEach { cell ->
                    val activity = if (cell.inMonth) dayActivity[cell.date] else null
                    val bucket = StatsEngine.intensityBucket(activity, maxMonthVol)
                    val cellBg = when {
                        !cell.inMonth -> Color.Transparent
                        bucket == 0 -> c.canvas
                        bucket == 1 -> c.heatLevel1
                        bucket == 2 -> c.heatLevel2
                        bucket == 3 -> c.heatLevel3
                        else -> c.heatLevel4
                    }
                    val isSelected = selectedDay == cell.date && cell.inMonth
                    val textColor = when {
                        !cell.inMonth -> c.inkMuted.copy(alpha = 0.35f)
                        bucket >= 4 -> c.onAccent
                        else -> c.inkPrimary
                    }

                    if (cell.inMonth) {
                        com.forge.workout.ui.components.ForgeTooltipBox(
                            tooltip = stringResource(R.string.tooltip_history_calendar_day),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(cellBg)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(1.5.dp, c.inkPrimary, RoundedCornerShape(8.dp))
                                        } else if (cell.isToday) {
                                            Modifier.border(1.dp, c.accent, RoundedCornerShape(8.dp))
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable { onSelectDay(cell.date) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = cell.date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = textColor,
                                    fontWeight = if (bucket > 0 || cell.isToday) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(cellBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = cell.date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = textColor,
                                fontWeight = FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}
