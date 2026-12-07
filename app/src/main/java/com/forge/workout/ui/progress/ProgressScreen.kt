package com.forge.workout.ui.progress

import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyPart
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.stats.BestMetric
import com.forge.workout.domain.stats.SeriesPoint
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSegmentedControl
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.history.HistoryCalendarCard
import com.forge.workout.ui.history.HistoryTabContent
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedPluralsActiveDays
import com.forge.workout.ui.i18n.localizedPluralsEffectiveSets
import com.forge.workout.ui.i18n.localizedPluralsSessions
import com.forge.workout.ui.i18n.localizedPluralsSets
import com.forge.workout.ui.i18n.localizedValue
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.util.Date
import java.util.UUID

@Composable
fun ProgressScreen(
    container: AppContainer,
    selectedSegment: Int,
    onSelectSegment: (Int) -> Unit,
    onOpenExerciseProgress: (String) -> Unit,
    onOpenSession: (String) -> Unit,
    onCompareSessions: (String, String) -> Unit,
    onLogPastWorkout: () -> Unit,
) {
    val vm: ProgressViewModel = viewModel(factory = ProgressViewModel.factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val c = ForgeThemeTokens.colors
    var showShareSheet by remember { mutableStateOf(false) }
    val hasShareableData = !state.isLoading && (
        state.totalWorkouts > 0 ||
            state.bodyweightEntries.isNotEmpty() ||
            state.measurementEntries.isNotEmpty()
        )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.progress_title),
                style = MaterialTheme.typography.displaySmall,
                color = c.inkPrimary,
            )
            if (hasShareableData) {
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.progress_share_desc),
                    onClick = { showShareSheet = true },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.progress_share_desc),
                        tint = c.inkPrimary,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        ForgeSegmentedControl(
            options = listOf(
                stringResource(R.string.progress_seg_history),
                stringResource(R.string.progress_seg_trends),
                stringResource(R.string.progress_seg_body),
            ),
            selectedIndex = selectedSegment.coerceIn(0, 2),
            onSelect = onSelectSegment,
            tooltips = listOf(
                stringResource(R.string.tooltip_progress_tab_history),
                stringResource(R.string.tooltip_progress_tab_analytics),
                stringResource(R.string.tooltip_progress_tab_body),
            ),
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(14.dp))

        when (selectedSegment.coerceIn(0, 2)) {
            0 -> {
                HistoryTabContent(
                    container = container,
                    onOpenSession = onOpenSession,
                    onCompareSessions = onCompareSessions,
                    onLogPastWorkout = onLogPastWorkout,
                    modifier = Modifier.weight(1f),
                )
            }

            1 -> {
                TrendsSegment(
                    state = state,
                    onShiftMonth = vm::shiftMonth,
                    onOpenExerciseProgress = onOpenExerciseProgress,
                    onOpenSession = onOpenSession,
                    modifier = Modifier.weight(1f),
                )
            }

            2 -> {
                BodySegment(
                    state = state,
                    onSaveBodyweight = vm::saveBodyweight,
                    onDeleteBodyweight = vm::deleteBodyweight,
                    onSaveMeasurement = vm::saveMeasurement,
                    onDeleteMeasurement = vm::deleteMeasurement,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (showShareSheet) {
        val shareData = rememberProgressShareCardData(state)
        ProgressSharePreviewSheet(
            data = shareData,
            themeColor = state.settings.themeColor,
            initialDarkMode = c.isDark,
            shareSubject = stringResource(R.string.progress_share_subject),
            onDismiss = { showShareSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrendsSegment(
    state: ProgressUiState,
    onShiftMonth: (Long) -> Unit,
    onOpenExerciseProgress: (String) -> Unit,
    onOpenSession: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val dateFormat = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
    val timeFormat = remember(locale) { DateFormat.getTimeInstance(DateFormat.SHORT, locale) }
    var pickerDaySessionIds by remember { mutableStateOf<List<String>?>(null) }

    if (state.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = c.accent)
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
    ) {
        // 3-Column Borderless Consistency Strip
        item(key = "stats_strip") {
            ForgeHairline()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TrendStatColumn(
                    label = stringResource(R.string.progress_stat_workouts),
                    value = state.totalWorkouts.toString(),
                    modifier = Modifier.weight(1f),
                )
                TrendStatColumn(
                    label = stringResource(R.string.progress_stat_streak),
                    value = stringResource(R.string.common_days_short, state.currentStreak),
                    modifier = Modifier.weight(1f),
                )
                TrendStatColumn(
                    label = stringResource(R.string.progress_stat_best_streak),
                    value = stringResource(R.string.common_days_short, state.longestStreak),
                    modifier = Modifier.weight(1f),
                )
            }
            ForgeHairline()
            Spacer(Modifier.height(20.dp))
        }

        // Calm Monthly Consistency Calendar
        item(key = "monthly_calendar") {
            HistoryCalendarCard(
                displayedMonth = state.displayedMonth,
                selectedDay = null,
                filterMonth = null,
                dayActivity = state.dayActivity,
                firstDayOfWeek = state.settings.firstDayOfWeek,
                onShiftMonth = onShiftMonth,
                onSelectDay = { day ->
                    val ids = state.dayActivity[day]?.sessionIds.orEmpty()
                    when {
                        ids.size > 1 -> pickerDaySessionIds = ids
                        ids.size == 1 -> onOpenSession(ids.first())
                    }
                },
                onToggleMonthFilter = null,
            )
            Spacer(Modifier.height(10.dp))
            val ms = state.monthlySummary
            Text(
                text = stringResource(
                    R.string.progress_month_summary,
                    localizedPluralsSessions(ms.sessionCount),
                    localizedPluralsActiveDays(ms.activeDays),
                    UnitConverter.formatVolume(ms.totalVolumeKg, state.settings.weightUnit),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = c.inkSecondary,
            )
            Spacer(Modifier.height(24.dp))
        }

        if (state.totalWorkouts == 0) {
            item(key = "trends_empty") {
                ForgeEmptyBlock(
                    icon = Icons.Outlined.Insights,
                    title = stringResource(R.string.progress_trends_empty_title),
                    description = stringResource(R.string.progress_trends_empty_desc),
                )
            }
            return@LazyColumn
        }

        // Muscle Focus (last 30 days)
        if (state.muscleFocusLast30d.isNotEmpty()) {
            item(key = "muscle_focus") {
                val hasSubMuscles = state.muscleFocusLast30d.any { it.muscle.isSubMuscle }
                var groupByParent by remember { mutableStateOf(false) }
                val activeFocus = if (hasSubMuscles && groupByParent) {
                    state.muscleFocusLast30dGrouped
                } else {
                    state.muscleFocusLast30d
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ForgeSectionLabel(
                        title = stringResource(R.string.progress_muscle_focus),
                        modifier = Modifier.weight(1f),
                    )
                    if (hasSubMuscles) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(c.surfaceSubtle)
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            val detailedLabel = stringResource(R.string.progress_muscle_view_detailed)
                            com.forge.workout.ui.components.ForgeTooltipBox(tooltip = detailedLabel) {
                                Text(
                                    text = detailedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (!groupByParent) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (!groupByParent) c.onAccentTint else c.inkSecondary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (!groupByParent) c.accentTint else androidx.compose.ui.graphics.Color.Transparent)
                                        .clickable { groupByParent = false }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                            val groupedLabel = stringResource(R.string.progress_muscle_view_grouped)
                            com.forge.workout.ui.components.ForgeTooltipBox(tooltip = groupedLabel) {
                                Text(
                                    text = groupedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (groupByParent) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (groupByParent) c.onAccentTint else c.inkSecondary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (groupByParent) c.accentTint else androidx.compose.ui.graphics.Color.Transparent)
                                        .clickable { groupByParent = true }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    activeFocus.forEach { item ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = item.muscle.localizedLabel(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.inkPrimary,
                                )
                                Text(
                                    text = localizedPluralsEffectiveSets(item.effectiveSets),
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.inkSecondary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(c.surfaceSubtle),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(item.share.coerceIn(0.05f, 1f))
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(c.accent),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        // Recent PRs
        if (state.recentPrs.isNotEmpty()) {
            item(key = "recent_prs_header") {
                ForgeSectionLabel(title = stringResource(R.string.progress_recent_prs))
                Spacer(Modifier.height(6.dp))
            }
            itemsIndexed(
                items = state.recentPrs.take(5),
                key = { idx, pr -> "pr_${pr.sessionId}_${pr.exerciseId}_${pr.metric}_$idx" },
            ) { idx, pr ->
                com.forge.workout.ui.components.ForgeTooltipBox(
                    tooltip = stringResource(R.string.tooltip_progress_exercise_row),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenExerciseProgress(pr.exerciseId) }
                            .padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = pr.exerciseName.ifBlank { stringResource(R.string.common_exercise_fallback) },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${pr.metric.localizedLabel()} · ${dateFormat.format(Date(pr.date))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                        }
                        Text(
                            text = pr.metric.localizedValue(pr.value, state.settings.weightUnit),
                            style = ForgeNumericStyles.metricMedium,
                            color = c.accent,
                        )
                    }
                }
                if (idx < state.recentPrs.take(5).lastIndex) {
                    ForgeHairline()
                }
            }
            item(key = "recent_prs_spacer") {
                Spacer(Modifier.height(24.dp))
            }
        }

        // Trained Exercises -> Drill into ExerciseProgressScreen
        if (state.trainedExercises.isNotEmpty()) {
            item(key = "trained_ex_header") {
                ForgeSectionLabel(title = stringResource(R.string.progress_trained_exercises))
                Spacer(Modifier.height(6.dp))
            }
            itemsIndexed(
                items = state.trainedExercises,
                key = { _, ex -> "trained_${ex.exerciseId}" },
            ) { idx, ex ->
                com.forge.workout.ui.components.ForgeTooltipBox(
                    tooltip = stringResource(R.string.tooltip_progress_exercise_row),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenExerciseProgress(ex.exerciseId) }
                            .padding(vertical = 15.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = ex.name.ifBlank { stringResource(R.string.common_exercise_fallback) },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = localizedPluralsSessions(ex.sessionCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ex.bestRecord?.let { best ->
                            Text(
                                text = ex.bestMetric.localizedValue(best.value, state.settings.weightUnit, ex.kind),
                                style = ForgeNumericStyles.metricMedium,
                                color = c.inkPrimary,
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = c.inkMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                }
                if (idx < state.trainedExercises.lastIndex) {
                    ForgeHairline()
                }
            }
        }

        item(key = "trends_bottom_pad") {
            Spacer(Modifier.height(24.dp))
        }
    }

    pickerDaySessionIds?.let { ids ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { pickerDaySessionIds = null },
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
                Text(
                    text = stringResource(R.string.progress_day_workouts_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = c.inkPrimary,
                )
                Spacer(Modifier.height(12.dp))
                ids.forEachIndexed { idx, sId ->
                    val ses = state.sessionsById[sId]
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_history_session_row),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pickerDaySessionIds = null
                                    onOpenSession(sId)
                                }
                                .padding(vertical = 13.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ses?.session?.routineNameSnapshot?.ifBlank { stringResource(R.string.common_free_workout) }
                                        ?: stringResource(R.string.common_workout_fallback),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.inkPrimary,
                                )
                                if (ses != null) {
                                    Text(
                                        text = "${timeFormat.format(Date(ses.session.startedAt))} · ${localizedPluralsSets(ses.totalCompletedSets)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = c.inkMuted,
                            )
                        }
                    }
                    if (idx < ids.lastIndex) ForgeHairline()
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BodySegment(
    state: ProgressUiState,
    onSaveBodyweight: (id: String?, takenAt: Long, weightKg: Double, notes: String) -> Unit,
    onDeleteBodyweight: (String) -> Unit,
    onSaveMeasurement: (BodyMeasurementEntry) -> Unit,
    onDeleteMeasurement: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    val unit = state.settings.weightUnit
    val locale = LocalAppLocale.current
    val dateFormat = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }

    var showBwSheet by remember { mutableStateOf(false) }
    var editingBw by remember { mutableStateOf<BodyweightEntry?>(null) }
    var showMeasSheet by remember { mutableStateOf(false) }
    var editingMeas by remember { mutableStateOf<BodyMeasurementEntry?>(null) }
    var pendingDeleteBwId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteMeasId by remember { mutableStateOf<String?>(null) }

    val latestBw = state.bodyweightEntries.firstOrNull()
    val bwChartPoints = remember(state.bodyweightEntries, unit) {
        state.bodyweightEntries
            .sortedBy { it.takenAt }
            .map { entry ->
                SeriesPoint(
                    sessionId = entry.id,
                    date = entry.takenAt,
                    value = UnitConverter.kgToDisplay(entry.weightKg, unit),
                )
            }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
    ) {
        // 1. Focal Latest Weigh-in Surface
        item(key = "latest_weigh_in") {
            ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.progress_latest_weigh_in),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.inkSecondary,
                    )
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_progress_log_bw),
                    ) {
                        Text(
                            text = stringResource(R.string.progress_log_weight),
                            style = MaterialTheme.typography.labelLarge,
                            color = c.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    editingBw = null
                                    showBwSheet = true
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = latestBw?.let { UnitConverter.formatWeight(it.weightKg, unit) }
                        ?: stringResource(R.string.progress_no_entries),
                    style = ForgeNumericStyles.metricLarge,
                    color = c.inkPrimary,
                )
                if (latestBw != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = buildString {
                            append(dateFormat.format(Date(latestBw.takenAt)))
                            if (latestBw.notes.isNotBlank()) {
                                append(" · ")
                                append(latestBw.notes)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        // 2. Bodyweight Chart
        if (bwChartPoints.size >= 2) {
            item(key = "bw_chart") {
                ForgeSectionLabel(title = stringResource(R.string.progress_weight_trend))
                Spacer(Modifier.height(10.dp))
                ForgeLineChart(
                    points = bwChartPoints,
                    prSessionIds = emptySet(),
                    valueFormatter = { v -> "${UnitConverter.formatDecimal(v, 1)} ${unit.symbol}" },
                )
                Spacer(Modifier.height(24.dp))
            }
        }

        // 3. Weigh-in History
        if (state.bodyweightEntries.isNotEmpty()) {
            item(key = "bw_history_header") {
                ForgeSectionLabel(title = stringResource(R.string.progress_weigh_in_history))
                Spacer(Modifier.height(6.dp))
            }
            itemsIndexed(
                items = state.bodyweightEntries,
                key = { _, bw -> "bw_${bw.id}" },
            ) { idx, bw ->
                val older = state.bodyweightEntries.getOrNull(idx + 1)
                val deltaText = older?.let { prev ->
                    val diffKg = bw.weightKg - prev.weightKg
                    if (kotlin.math.abs(diffKg) >= 0.05) {
                        val sign = if (diffKg > 0) "+" else "-"
                        val disp = UnitConverter.kgToDisplay(kotlin.math.abs(diffKg), unit)
                        "$sign${UnitConverter.formatDecimal(disp, 1)} ${unit.symbol}"
                    } else null
                }
                com.forge.workout.ui.components.ForgeTooltipBox(
                    tooltip = stringResource(R.string.tooltip_progress_bw_row),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editingBw = bw
                                showBwSheet = true
                            }
                            .padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = UnitConverter.formatWeight(bw.weightKg, unit),
                                style = ForgeNumericStyles.metricMedium,
                                color = c.inkPrimary,
                            )
                            if (deltaText != null) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = deltaText,
                                    style = ForgeNumericStyles.metricSmall,
                                    color = if (deltaText.startsWith("+")) c.accent else c.inkMuted,
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = buildString {
                                append(dateFormat.format(Date(bw.takenAt)))
                                if (bw.notes.isNotBlank()) {
                                    append(" · ")
                                    append(bw.notes)
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.progress_delete_weigh_in_desc),
                        onClick = { pendingDeleteBwId = bw.id },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.progress_delete_weigh_in_desc),
                            tint = c.inkMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                }
                if (idx < state.bodyweightEntries.lastIndex) {
                    ForgeHairline()
                }
            }
            item(key = "bw_spacer") {
                Spacer(Modifier.height(24.dp))
            }
        }

        // 4. Body Measurements
        item(key = "meas_header") {
            ForgeSectionLabel(
                title = stringResource(R.string.progress_body_measurements),
                actionLabel = stringResource(R.string.progress_log_short),
                onActionClick = {
                    editingMeas = null
                    showMeasSheet = true
                },
                actionTooltip = stringResource(R.string.tooltip_progress_log_meas),
            )
            Spacer(Modifier.height(8.dp))
        }

        if (state.measurementEntries.isEmpty()) {
            item(key = "meas_empty") {
                ForgeEmptyBlock(
                    icon = Icons.Outlined.MonitorWeight,
                    title = stringResource(R.string.progress_meas_empty_title),
                    description = stringResource(R.string.progress_meas_empty_desc),
                    primaryActionLabel = stringResource(R.string.progress_log_measurements),
                    primaryActionTooltip = stringResource(R.string.tooltip_progress_log_meas),
                    onPrimaryAction = {
                        editingMeas = null
                        showMeasSheet = true
                    },
                )
            }
        } else {
            val latestMeas = state.measurementEntries.first()
            item(key = "meas_latest_grid") {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    latestMeas.recordedParts().forEach { (part, valueCm) ->
                        Column {
                            Text(
                                text = part.localizedLabel(),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.inkMuted,
                            )
                            Text(
                                text = "${UnitConverter.formatDecimal(valueCm, 1)} cm",
                                style = ForgeNumericStyles.metricMedium,
                                color = c.inkPrimary,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                ForgeHairline()
            }

            itemsIndexed(
                items = state.measurementEntries,
                key = { _, m -> "meas_${m.id}" },
            ) { idx, entry ->
                val partsSummary = buildList {
                    for ((part, v) in entry.recordedParts().take(4)) {
                        add("${part.localizedLabel()} ${UnitConverter.formatDecimal(v, 1)}cm")
                    }
                }.joinToString(" · ")
                com.forge.workout.ui.components.ForgeTooltipBox(
                    tooltip = stringResource(R.string.tooltip_progress_meas_row),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editingMeas = entry
                                showMeasSheet = true
                            }
                            .padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = dateFormat.format(Date(entry.takenAt)),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = c.inkPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = partsSummary.ifBlank { stringResource(R.string.progress_logged_entry) },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (entry.notes.isNotBlank()) {
                            Text(
                                text = entry.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.progress_delete_measurement_desc),
                        onClick = { pendingDeleteMeasId = entry.id },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.progress_delete_measurement_desc),
                            tint = c.inkMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                }
                if (idx < state.measurementEntries.lastIndex) {
                    ForgeHairline()
                }
            }
        }

        item(key = "body_bottom_pad") {
            Spacer(Modifier.height(24.dp))
        }
    }

    pendingDeleteBwId?.let { targetId ->
        ForgeConfirmDialog(
            title = stringResource(R.string.progress_delete_bw_title),
            message = stringResource(R.string.progress_delete_bw_msg),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                pendingDeleteBwId = null
                onDeleteBodyweight(targetId)
            },
            onDismiss = { pendingDeleteBwId = null },
        )
    }

    pendingDeleteMeasId?.let { targetId ->
        ForgeConfirmDialog(
            title = stringResource(R.string.progress_delete_meas_title),
            message = stringResource(R.string.progress_delete_meas_msg),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                pendingDeleteMeasId = null
                onDeleteMeasurement(targetId)
            },
            onDismiss = { pendingDeleteMeasId = null },
        )
    }

    if (showBwSheet) {
        BodyweightEntrySheet(
            existing = editingBw,
            unit = unit,
            onSave = { takenAtMs, kg, notes ->
                onSaveBodyweight(editingBw?.id, takenAtMs, kg, notes)
                showBwSheet = false
            },
            onDismiss = { showBwSheet = false },
        )
    }

    if (showMeasSheet) {
        BodyMeasurementEntrySheet(
            existing = editingMeas,
            onSave = { entry ->
                onSaveMeasurement(entry)
                showMeasSheet = false
            },
            onDismiss = { showMeasSheet = false },
        )
    }
}

@Composable
private fun TrendStatColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = ForgeNumericStyles.metricMedium,
            color = c.inkPrimary,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BodyweightEntrySheet(
    existing: BodyweightEntry?,
    unit: WeightUnit,
    onSave: (takenAtMs: Long, kg: Double, notes: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val dateFormat = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var weightText by remember(existing) {
        mutableStateOf(
            existing?.weightKg?.let {
                UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, unit), 1)
            }.orEmpty(),
        )
    }
    var takenAtMs by remember(existing) { mutableLongStateOf(existing?.takenAt ?: System.currentTimeMillis()) }
    var notes by remember(existing) { mutableStateOf(existing?.notes ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }

    var weightTouched by remember(existing) { mutableStateOf(false) }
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
            Text(
                text = if (existing == null) stringResource(R.string.progress_log_bw_title) else stringResource(R.string.progress_edit_bw_title),
                style = MaterialTheme.typography.titleLarge,
                color = c.inkPrimary,
            )
            val parsedDisplay = weightText.trim().replace(',', '.').toDoubleOrNull()
            val showWeightError = weightTouched && weightText.isNotBlank() && (parsedDisplay == null || parsedDisplay <= 0.0)
            OutlinedTextField(
                value = weightText,
                onValueChange = {
                    weightText = it
                    weightTouched = true
                },
                label = { Text(stringResource(R.string.progress_weight_field, unit.symbol)) },
                isError = showWeightError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
                Text(
                    text = stringResource(R.string.common_date_prefix, dateFormat.format(Date(takenAtMs))),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkSecondary,
                )
                val changeDateLabel = stringResource(R.string.progress_change_date)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = changeDateLabel,
                    onClick = { showDatePicker = true },
                ) {
                    Text(changeDateLabel, color = c.accent)
                }
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.progress_notes_optional)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            ForgePrimaryButton(
                text = stringResource(R.string.progress_save_weight),
                enabled = parsedDisplay != null && parsedDisplay > 0.0,
                onClick = {
                    val kg = UnitConverter.displayToKg(parsedDisplay!!, unit)
                    onSave(takenAtMs, kg, notes)
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = UnitConverter.localEpochMsToUtcPickerMillis(takenAtMs),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                val okText = stringResource(R.string.common_ok)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = okText,
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            takenAtMs = UnitConverter.utcPickerMillisToLocalNoonMs(it)
                        }
                        showDatePicker = false
                    },
                ) { Text(okText, color = c.accent) }
            },
            dismissButton = {
                val cancelText = stringResource(R.string.common_cancel)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = cancelText,
                    onClick = { showDatePicker = false },
                ) { Text(cancelText, color = c.inkSecondary) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BodyMeasurementEntrySheet(
    existing: BodyMeasurementEntry?,
    onSave: (BodyMeasurementEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val dateFormat = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var takenAtMs by remember(existing) { mutableLongStateOf(existing?.takenAt ?: System.currentTimeMillis()) }
    var values by remember(existing) {
        mutableStateOf(
            BodyPart.entries.associateWith { part ->
                existing?.valueFor(part)?.let { UnitConverter.formatDecimal(it, 1) }.orEmpty()
            },
        )
    }
    var notes by remember(existing) { mutableStateOf(existing?.notes ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (existing == null) stringResource(R.string.progress_log_meas_cm_title) else stringResource(R.string.progress_edit_meas_cm_title),
                style = MaterialTheme.typography.titleLarge,
                color = c.inkPrimary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.common_date_prefix, dateFormat.format(Date(takenAtMs))),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkSecondary,
                )
                val changeDateLabel = stringResource(R.string.progress_change_date)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = changeDateLabel,
                    onClick = { showDatePicker = true },
                ) { Text(changeDateLabel, color = c.accent) }
            }

            BodyPart.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { part ->
                        OutlinedTextField(
                            value = values[part].orEmpty(),
                            onValueChange = { txt ->
                                values = values.toMutableMap().apply { put(part, txt) }
                            },
                            label = { Text(stringResource(R.string.progress_part_cm_field, part.localizedLabel())) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.progress_notes_optional)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            val parsedMap = BodyPart.entries.associateWith { part ->
                values[part]?.trim()?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0.0 }
            }
            val hasAny = parsedMap.values.any { it != null }

            ForgePrimaryButton(
                text = stringResource(R.string.progress_save_measurements),
                enabled = hasAny,
                onClick = {
                    val now = System.currentTimeMillis()
                    onSave(
                        BodyMeasurementEntry(
                            id = existing?.id ?: UUID.randomUUID().toString(),
                            takenAt = takenAtMs,
                            neckCm = parsedMap[BodyPart.NECK],
                            chestCm = parsedMap[BodyPart.CHEST],
                            waistCm = parsedMap[BodyPart.WAIST],
                            hipsCm = parsedMap[BodyPart.HIPS],
                            leftArmCm = parsedMap[BodyPart.LEFT_ARM],
                            rightArmCm = parsedMap[BodyPart.RIGHT_ARM],
                            leftThighCm = parsedMap[BodyPart.LEFT_THIGH],
                            rightThighCm = parsedMap[BodyPart.RIGHT_THIGH],
                            leftCalfCm = parsedMap[BodyPart.LEFT_CALF],
                            rightCalfCm = parsedMap[BodyPart.RIGHT_CALF],
                            notes = notes.trim(),
                            createdAt = existing?.createdAt ?: now,
                            updatedAt = now,
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = UnitConverter.localEpochMsToUtcPickerMillis(takenAtMs),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                val okText = stringResource(R.string.common_ok)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = okText,
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            takenAtMs = UnitConverter.utcPickerMillisToLocalNoonMs(it)
                        }
                        showDatePicker = false
                    },
                ) { Text(okText, color = c.accent) }
            },
            dismissButton = {
                val cancelText = stringResource(R.string.common_cancel)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = cancelText,
                    onClick = { showDatePicker = false },
                ) { Text(cancelText, color = c.inkSecondary) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

fun formatMetricVal(
    metric: BestMetric,
    value: Double,
    settings: AppSettings,
    context: Context,
    kind: com.forge.workout.domain.model.ExerciseKind? = null,
): String = when (metric) {
    BestMetric.E1RM, BestMetric.WEIGHT -> UnitConverter.formatWeight(value, settings.weightUnit)
    BestMetric.VOLUME -> UnitConverter.formatVolume(value, settings.weightUnit)
    BestMetric.REPS -> context.getString(
        if (kind == com.forge.workout.domain.model.ExerciseKind.AMRAP) R.string.common_rounds_int else R.string.common_reps_int,
        value.toInt(),
    )
    BestMetric.TIME -> context.getString(R.string.common_seconds_short, value.toInt())
    BestMetric.DISTANCE -> UnitConverter.formatDistanceMeters(value)
}
