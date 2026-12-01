package com.forge.workout.ui.history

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.stats.StatsEngine
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

@Composable
fun HistoryCompareScreen(
    sessionAId: String,
    sessionBId: String,
    container: AppContainer,
    onBack: () -> Unit,
) {
    val vmA: SessionDetailViewModel = viewModel(
        key = "cmp_a_$sessionAId",
        factory = SessionDetailViewModel.factory(sessionAId, container),
    )
    val vmB: SessionDetailViewModel = viewModel(
        key = "cmp_b_$sessionBId",
        factory = SessionDetailViewModel.factory(sessionBId, container),
    )
    val stateA by vmA.uiState.collectAsStateWithLifecycle()
    val stateB by vmB.uiState.collectAsStateWithLifecycle()
    val c = ForgeThemeTokens.colors

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.compare_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        if (stateA.isLoading || stateB.isLoading) {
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

        val sessionA = stateA.details
        val sessionB = stateB.details
        if (sessionA == null || sessionB == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                ForgeEmptyBlock(
                    title = stringResource(R.string.compare_missing_title),
                    description = stringResource(R.string.compare_missing_desc),
                    primaryActionLabel = stringResource(R.string.common_go_back),
                    onPrimaryAction = onBack,
                )
            }
            return@Scaffold
        }

        val settings = stateA.settings
        val durA = sessionA.session.netDurationMs()
        val durB = sessionB.session.netDurationMs()
        val volA = stateA.totalVolumeKg
        val volB = stateB.totalVolumeKg
        val prA = stateA.prCount
        val prB = stateB.prCount
        val zeroSetsLabel = stringResource(R.string.common_sets_count_compact, 0)
        val context = androidx.compose.ui.platform.LocalContext.current

        val compareRows = remember(sessionA, sessionB, stateA.exercisesById, stateB.exercisesById, settings, stateA.latestBodyweightKg, zeroSetsLabel) {
            buildExerciseComparisonRows(
                sessionA = sessionA,
                sessionB = sessionB,
                stateA = stateA,
                stateB = stateB,
                settings = settings,
                zeroSetsLabel = zeroSetsLabel,
                setsLabel = { count -> context.resources.getQuantityString(R.plurals.plural_sets, count, count) },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CompareHeaderTile(
                    tag = stringResource(R.string.compare_session_a),
                    details = sessionA,
                    modifier = Modifier.weight(1f),
                )
                CompareHeaderTile(
                    tag = stringResource(R.string.compare_session_b),
                    details = sessionB,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(22.dp))
            ForgeSectionLabel(title = stringResource(R.string.compare_summary_delta))
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.compare_session_a),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                    modifier = Modifier.weight(0.9f),
                )
                Text(
                    text = stringResource(R.string.compare_session_b),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                    modifier = Modifier.weight(0.9f),
                )
                Text(
                    text = "Δ",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.8f),
                )
            }

            CompareMetricRow(
                label = stringResource(R.string.compare_duration),
                valueA = UnitConverter.formatDurationMs(durA),
                valueB = UnitConverter.formatDurationMs(durB),
                deltaText = formatSignedDurationDelta(durA - durB),
            )
            ForgeHairline()
            CompareMetricRow(
                label = stringResource(R.string.compare_volume),
                valueA = UnitConverter.formatVolume(volA, settings.weightUnit),
                valueB = UnitConverter.formatVolume(volB, settings.weightUnit),
                deltaText = formatSignedVolumeDelta(volA - volB, settings.weightUnit),
            )
            ForgeHairline()
            CompareMetricRow(
                label = stringResource(R.string.compare_sets),
                valueA = sessionA.totalCompletedSets.toString(),
                valueB = sessionB.totalCompletedSets.toString(),
                deltaText = formatSignedIntDelta(sessionA.totalCompletedSets - sessionB.totalCompletedSets),
            )
            ForgeHairline()
            CompareMetricRow(
                label = stringResource(R.string.compare_prs),
                valueA = prA.toString(),
                valueB = prB.toString(),
                deltaText = formatSignedIntDelta(prA - prB),
            )

            Spacer(Modifier.height(26.dp))
            ForgeSectionLabel(title = stringResource(R.string.compare_breakdown))
            Spacer(Modifier.height(8.dp))

            if (compareRows.isEmpty()) {
                ForgeEmptyBlock(
                    title = stringResource(R.string.exercises_not_found_title),
                    description = stringResource(R.string.summary_no_sets_completed),
                )
            } else {
                compareRows.forEachIndexed { idx, row ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = row.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                            )
                            Text(
                                text = row.volumeDeltaText,
                                style = ForgeNumericStyles.metricSmall,
                                color = if (row.volumeDeltaText.startsWith("+")) c.accent else c.inkMuted,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.compare_row_summary, row.summaryA, row.summaryB),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (idx < compareRows.lastIndex) {
                        ForgeHairline()
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CompareHeaderTile(
    tag: String,
    details: WorkoutSessionWithDetails,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val dateFmt = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
    val freeLabel = stringResource(R.string.common_free_workout)
    ForgeSurface(
        modifier = modifier,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Text(
            text = tag,
            style = MaterialTheme.typography.labelSmall,
            color = c.accent,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = details.session.routineNameSnapshot.ifBlank { freeLabel },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = c.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = dateFmt.format(Date(details.session.startedAt)),
            style = MaterialTheme.typography.bodySmall,
            color = c.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CompareMetricRow(
    label: String,
    valueA: String,
    valueB: String,
    deltaText: String,
) {
    val c = ForgeThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = c.inkPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = valueA,
            style = ForgeNumericStyles.metricSmall,
            color = c.inkSecondary,
            modifier = Modifier.weight(0.9f),
        )
        Text(
            text = valueB,
            style = ForgeNumericStyles.metricSmall,
            color = c.inkSecondary,
            modifier = Modifier.weight(0.9f),
        )
        Text(
            text = deltaText,
            style = ForgeNumericStyles.metricSmall,
            color = if (deltaText.startsWith("+")) c.accent else c.inkMuted,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.8f),
        )
    }
}

private fun formatSignedIntDelta(delta: Int): String = when {
    delta > 0 -> "+$delta"
    delta < 0 -> "$delta"
    else -> "0"
}

private fun formatSignedDurationDelta(deltaMs: Long): String {
    val sec = (deltaMs / 1000L).toInt()
    return when {
        sec > 0 -> "+${UnitConverter.formatDurationMs(deltaMs)}"
        sec < 0 -> "-${UnitConverter.formatDurationMs(-deltaMs)}"
        else -> "0:00"
    }
}

private data class ExerciseCompareRow(
    val name: String,
    val summaryA: String,
    val summaryB: String,
    val volumeDeltaText: String,
)

private fun buildExerciseComparisonRows(
    sessionA: WorkoutSessionWithDetails,
    sessionB: WorkoutSessionWithDetails,
    stateA: SessionDetailUiState,
    stateB: SessionDetailUiState,
    settings: AppSettings,
    zeroSetsLabel: String,
    setsLabel: (Int) -> String,
): List<ExerciseCompareRow> {
    val rows = mutableListOf<ExerciseCompareRow>()
    val remainingB = sessionB.entries.toMutableList()

    fun summarizeEntry(
        entry: SessionEntryWithSets?,
        state: SessionDetailUiState,
    ): Pair<String, Double> {
        if (entry == null) return "—" to 0.0
        val completed = entry.sets.filter { it.isCompleted && it.setType.countsForStats }
        if (completed.isEmpty()) return zeroSetsLabel to 0.0
        val norm = StatsEngine.normalizationForEntry(entry, state.exercisesById, settings, state.latestBodyweightKg)
        val bwActive = settings.showEffectiveWeight &&
            settings.includeBodyweightInE1rm &&
            (state.latestBodyweightKg ?: 0.0) > 0.0
        val metric = StatsEngine.defaultBestMetric(entry.entry.exerciseKindSnapshot, bwActive)
        val bestSet = completed.maxByOrNull { StatsEngine.scoreSet(it, metric, norm) ?: Double.NEGATIVE_INFINITY }
        val bestLabel = bestSet?.let { formatHistoricalSetMetrics(it, entry.entry.exerciseKindSnapshot, settings) }
            ?.takeIf { it.isNotBlank() }
        val vol = StatsEngine.volumeOfEntry(entry, norm)
        val setsStr = setsLabel(completed.size)
        val text = if (bestLabel != null) "$setsStr ($bestLabel)" else setsStr
        return text to vol
    }

    for (eA in sessionA.entries) {
        val normNameA = UnitConverter.normalizeSearch(eA.entry.exerciseNameSnapshot)
        val matchIdx = remainingB.indexOfFirst { it.entry.exerciseId == eA.entry.exerciseId }.takeIf { it >= 0 }
            ?: remainingB.indexOfFirst { UnitConverter.normalizeSearch(it.entry.exerciseNameSnapshot) == normNameA }
        val eB = if (matchIdx >= 0) remainingB.removeAt(matchIdx) else null
        val (sumA, volA) = summarizeEntry(eA, stateA)
        val (sumB, volB) = summarizeEntry(eB, stateB)
        rows += ExerciseCompareRow(
            name = eA.entry.exerciseNameSnapshot,
            summaryA = sumA,
            summaryB = sumB,
            volumeDeltaText = formatSignedVolumeDelta(volA - volB, settings.weightUnit),
        )
    }

    for (eB in remainingB) {
        val (sumB, volB) = summarizeEntry(eB, stateB)
        rows += ExerciseCompareRow(
            name = eB.entry.exerciseNameSnapshot,
            summaryA = "—",
            summaryB = sumB,
            volumeDeltaText = formatSignedVolumeDelta(-volB, settings.weightUnit),
        )
    }

    return rows
}

private fun formatSignedVolumeDelta(
    deltaKg: Double,
    unit: WeightUnit,
): String {
    val formatted = UnitConverter.formatVolume(abs(deltaKg), unit)
    return when {
        deltaKg > 0.5 -> "+$formatted"
        deltaKg < -0.5 -> "-$formatted"
        else -> "0 ${unit.symbol}"
    }
}
