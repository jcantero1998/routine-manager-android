package com.forge.workout.ui.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.stats.BestMetric
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedPluralsSessions
import com.forge.workout.ui.i18n.localizedValue
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.util.Date

@Composable
fun ExerciseProgressScreen(
    exerciseId: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSession: (String) -> Unit,
) {
    val vm: ExerciseProgressViewModel = viewModel(
        key = "ex_prog_$exerciseId",
        factory = ExerciseProgressViewModel.factory(exerciseId, container),
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val c = ForgeThemeTokens.colors
    val context = LocalContext.current
    val locale = LocalAppLocale.current
    val dateFormat = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = state.exerciseName.ifBlank { stringResource(R.string.ex_prog_title) },
                onBack = onBack,
            )
        },
    ) { padding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = c.accent)
            }
            return@Scaffold
        }

        val reverseSeries = remember(state.metricSeries) {
            state.metricSeries.sortedByDescending { it.date }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        ) {
            // 1. Focal All-Time Best Hero Surface
            item(key = "hero_best") {
                val metricLabel = state.selectedMetric.localizedLabel(state.exerciseKind)
                val sessionsTotalLabel = stringResource(
                    R.string.ex_prog_sessions_total,
                    localizedPluralsSessions(state.allTimeSessionCount),
                )
                ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.ex_prog_all_time_best, metricLabel),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.inkSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    val best = state.bestRecord
                    Text(
                        text = best?.let {
                            state.selectedMetric.localizedValue(it.value, state.settings.weightUnit, state.exerciseKind)
                        } ?: stringResource(R.string.ex_prog_no_records),
                        style = ForgeNumericStyles.metricLarge,
                        color = c.inkPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    val summaryParts = buildList {
                        add(sessionsTotalLabel)
                        best?.let { add(dateFormat.format(Date(it.sessionDate))) }
                    }.joinToString(" · ")
                    Text(
                        text = summaryParts,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
                Spacer(Modifier.height(18.dp))
            }

            // 2. Metric Selector Chips & Date Range Filter
            if (state.availableMetrics.size > 1) {
                item(key = "metric_chips") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.availableMetrics.forEach { metric ->
                            ForgeTonalChip(
                                label = metric.localizedLabel(state.exerciseKind),
                                selected = state.selectedMetric == metric,
                                onClick = { vm.selectMetric(metric) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            item(key = "range_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProgressRange.entries.forEach { r ->
                        ForgeTonalChip(
                            label = r.localizedLabel(),
                            selected = state.selectedRange == r,
                            onClick = { vm.selectRange(r) },
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))
            }

            // 3. Trend Curve
            item(key = "trend_chart") {
                ForgeSectionLabel(title = stringResource(R.string.ex_prog_metric_trend, state.selectedMetric.localizedLabel(state.exerciseKind)))
                Spacer(Modifier.height(10.dp))
                ForgeLineChart(
                    points = state.metricSeries,
                    prSessionIds = state.prSessionIds,
                    valueFormatter = { v -> formatMetricVal(state.selectedMetric, v, state.settings, context, state.exerciseKind) },
                )
                Spacer(Modifier.height(26.dp))
            }

            // 4. Optional Session Volume Curve
            if (state.volumeSeries.size >= 2 && state.selectedMetric != BestMetric.VOLUME) {
                item(key = "volume_chart") {
                    ForgeSectionLabel(title = stringResource(R.string.ex_prog_session_volume))
                    Spacer(Modifier.height(10.dp))
                    ForgeLineChart(
                        points = state.volumeSeries,
                        prSessionIds = emptySet(),
                        valueFormatter = { v -> UnitConverter.formatVolume(v, state.settings.weightUnit) },
                        lineColor = c.inkSecondary,
                        prColor = c.accent,
                    )
                    Spacer(Modifier.height(26.dp))
                }
            }

            // 5. Hairline Session History List
            item(key = "history_header") {
                val historyTitle = if (state.selectedRange == ProgressRange.ALL) {
                    stringResource(R.string.ex_prog_session_history)
                } else {
                    stringResource(R.string.ex_prog_session_history_count, reverseSeries.size)
                }
                ForgeSectionLabel(title = historyTitle)
                Spacer(Modifier.height(8.dp))
            }

            if (reverseSeries.isEmpty()) {
                item(key = "history_empty") {
                    val offerAll = state.selectedRange != ProgressRange.ALL
                    ForgeEmptyBlock(
                        title = stringResource(R.string.ex_prog_empty_title),
                        description = stringResource(R.string.ex_prog_empty_desc),
                        primaryActionLabel = if (offerAll) ProgressRange.ALL.localizedLabel() else null,
                        onPrimaryAction = if (offerAll) {
                            { vm.selectRange(ProgressRange.ALL) }
                        } else null,
                    )
                }
            } else {
                itemsIndexed(
                    items = reverseSeries,
                    key = { _, pt -> pt.sessionId },
                ) { idx, pt ->
                    val isPr = pt.sessionId in state.prSessionIds
                    val prevPt = reverseSeries.getOrNull(idx + 1)
                    val deltaText = prevPt?.let {
                        formatSignedMetricDelta(state.selectedMetric, pt.value - it.value, state.settings)
                    }
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_history_session_row),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenSession(pt.sessionId) }
                                .padding(vertical = 15.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = dateFormat.format(Date(pt.date)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (deltaText != null) {
                                    Text(
                                        text = deltaText,
                                        style = ForgeNumericStyles.metricSmall,
                                        color = if (deltaText.startsWith("+")) c.accent else c.inkMuted,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                }
                                if (isPr) {
                                    Text(
                                        text = stringResource(R.string.common_pr_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.accent,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                }
                                Text(
                                    text = state.selectedMetric.localizedValue(pt.value, state.settings.weightUnit, state.exerciseKind),
                                    style = ForgeNumericStyles.metricMedium,
                                    color = c.inkPrimary,
                                )
                            }
                        }
                    }
                    if (idx < reverseSeries.lastIndex) {
                        ForgeHairline()
                    }
                }
            }
        }
    }
}

private fun formatSignedMetricDelta(
    metric: BestMetric,
    delta: Double,
    settings: com.forge.workout.domain.model.AppSettings,
): String? {
    val sign = if (delta > 0) "+" else "-"
    val absVal = kotlin.math.abs(delta)
    return when (metric) {
        BestMetric.E1RM, BestMetric.WEIGHT -> {
            val converted = UnitConverter.kgToDisplay(absVal, settings.weightUnit)
            if (converted < 0.05) null else "$sign${UnitConverter.formatDecimal(converted, 1)} ${settings.weightUnit.symbol}"
        }
        BestMetric.REPS -> if (absVal < 1.0) null else "$sign${absVal.toInt()}"
        BestMetric.TIME -> if (absVal < 1.0) null else "$sign${absVal.toInt()}s"
        BestMetric.DISTANCE -> if (absVal < 0.01) null else "$sign${UnitConverter.formatDecimal(absVal, 2)} m"
        BestMetric.VOLUME -> if (UnitConverter.kgToDisplay(absVal, settings.weightUnit) < 0.5) {
            null
        } else {
            "$sign${UnitConverter.formatVolume(absVal, settings.weightUnit)}"
        }
    }
}
