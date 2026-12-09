package com.forge.workout.ui.workout

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.SupersetLayout
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.stats.PrAchievement
import com.forge.workout.domain.stats.StatsEngine
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeHeroCard
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizeTargetSummary
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedPluralsEffectiveSets
import com.forge.workout.ui.i18n.localizedPluralsSets
import com.forge.workout.ui.i18n.localizedValue
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutSummaryScreen(
    sessionId: String,
    container: AppContainer,
    onDone: () -> Unit,
) {
    val sessionDetails by container.workoutRepository.observeSessionById(sessionId)
        .collectAsStateWithLifecycle(initialValue = null)
    val allSessions by container.workoutRepository.observeCompletedSessions()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allExercises by container.exerciseRepository.observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by container.settingsRepository.settingsFlow
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val bwList by container.metricsRepository.observeBodyweight()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val scope = rememberCoroutineScope()
    val c = ForgeThemeTokens.colors
    val details = sessionDetails
    if (details == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(c.canvas),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                color = c.accent,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp),
            )
        }
        return
    }

    val haptics = LocalHapticFeedback.current
    val locale = LocalAppLocale.current
    var notes by rememberSaveable(details.session.id) { mutableStateOf(details.session.notes) }
    var cooldownExpanded by rememberSaveable(details.session.id) { mutableStateOf(false) }
    var cooldownStartMs by rememberSaveable(details.session.id) { mutableStateOf<Long?>(null) }
    var cooldownNow by rememberSaveable(details.session.id) { mutableLongStateOf(System.currentTimeMillis()) }
    var cooldownNotes by rememberSaveable(details.session.id) { mutableStateOf("") }
    var recordCooldown by rememberSaveable(details.session.id) { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var expandedEntryIds by remember(details.session.id) { mutableStateOf(emptySet<String>()) }
    var showShareSheet by rememberSaveable(details.session.id) { mutableStateOf(false) }
    var showCreateRoutineSheet by rememberSaveable(details.session.id) { mutableStateOf(false) }
    var routineNameDraft by rememberSaveable(details.session.id) { mutableStateOf("") }
    var routineNameError by remember { mutableStateOf<String?>(null) }
    val scrollState = rememberScrollState()

    LaunchedEffect(cooldownExpanded) {
        if (cooldownExpanded) {
            delay(180L)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    LaunchedEffect(cooldownExpanded, recordCooldown) {
        if ((cooldownExpanded || recordCooldown) && cooldownStartMs == null) {
            val now = System.currentTimeMillis()
            cooldownStartMs = now
            cooldownNow = now
        }
        while (cooldownExpanded || recordCooldown) {
            cooldownNow = System.currentTimeMillis()
            delay(500L)
        }
    }

    val exercisesById = remember(allExercises) { allExercises.associateBy { it.id } }
    val latestBw = bwList.firstOrNull()?.weightKg

    val totalVolumeKg = remember(details, exercisesById, settings, latestBw) {
        StatsEngine.volumeOfSession(details) { entry ->
            StatsEngine.normalizationForEntry(entry, exercisesById, settings, latestBw)
        }
    }

    val volumeDelta = remember(details, allSessions, exercisesById, settings, latestBw) {
        StatsEngine.previousRoutineVolumeDelta(
            target = details,
            allCompletedSessions = allSessions,
            exercisesById = exercisesById,
            settings = settings,
            latestBodyweightKg = latestBw,
        )
    }

    val prs = remember(details, allSessions, exercisesById, settings, latestBw) {
        StatsEngine.prsAchievedInSession(
            target = details,
            allCompletedSessions = allSessions,
            exercisesById = exercisesById,
            settings = settings,
            latestBodyweightKg = latestBw,
        )
    }
    val prsByExerciseId = remember(prs) { prs.associateBy { it.exerciseId } }
    val prSetIds = remember(details, allSessions, exercisesById, settings, latestBw) {
        StatsEngine.prSetIdsForSession(
            target = details,
            allCompletedSessions = allSessions,
            exercisesById = exercisesById,
            settings = settings,
            latestBodyweightKg = latestBw,
        )
    }

    val muscleFocus = remember(details, exercisesById) {
        StatsEngine.muscleFocusForSession(details, exercisesById, limit = 6)
    }
    val hasSavableExercises = remember(details.entries, exercisesById) {
        details.entries.any { it.entry.exerciseId in exercisesById }
    }
    val canPromptCreateRoutine = details.session.routineId == null && hasSavableExercises
    val savableExerciseNames = remember(details.entries, exercisesById) {
        details.entries
            .sortedBy { it.entry.position }
            .filter { it.entry.exerciseId in exercisesById }
            .map { it.entry.exerciseNameSnapshot }
    }
    val freeWorkoutFallback = stringResource(R.string.common_free_workout)
    val suggestedRoutineName = muscleFocus
        .take(2)
        .map { it.muscle.localizedLabel() }
        .joinToString(" · ")
        .ifBlank { freeWorkoutFallback }
    val routineNameRequiredText = stringResource(R.string.summary_save_routine_name_required)

    val totalCompletedReps = remember(details) {
        details.entries.sumOf { entry ->
            entry.sets
                .filter { it.isCompleted && it.setType.countsForStats }
                .sumOf { s ->
                    if (s.hasSplitSides) {
                        (s.reps ?: 0) + (s.resolvedRightReps() ?: 0)
                    } else {
                        s.reps ?: 0
                    }
                }
        }
    }

    val sessionNumberAndWeek = remember(details, allSessions, settings.firstDayOfWeek) {
        val uniqueSessions = (allSessions.map { it.session } + details.session).distinctBy { it.id }
        val zone = ZoneId.systemDefault()
        val firstDay = DayOfWeek.of(settings.firstDayOfWeek.coerceIn(1, 7))
        val targetDate = Instant.ofEpochMilli(details.session.startedAt).atZone(zone).toLocalDate()
        val weekStart = targetDate.with(TemporalAdjusters.previousOrSame(firstDay))
        val weekEnd = weekStart.plusDays(6)
        val weekCount = uniqueSessions.count { s ->
            val d = Instant.ofEpochMilli(s.startedAt).atZone(zone).toLocalDate()
            !d.isBefore(weekStart) && !d.isAfter(weekEnd)
        }
        uniqueSessions.size to weekCount.coerceAtLeast(1)
    }

    val emptyWorkoutLabel = stringResource(R.string.common_empty_workout)
    val routineDisplayName = details.session.routineNameSnapshot.ifBlank { emptyWorkoutLabel }
    val durationFormatted = UnitConverter.formatDurationMs(details.session.netDurationMs())
    val shareHeaderText = stringResource(R.string.summary_share_header, routineDisplayName)

    val cooldownElapsedMs = cooldownStartMs?.let { (cooldownNow - it).coerceAtLeast(0L) } ?: 0L
    val cooldownTags = listOf(
        stringResource(R.string.summary_tag_stretching),
        stringResource(R.string.summary_tag_foam_roll),
        stringResource(R.string.summary_tag_walk),
        stringResource(R.string.summary_tag_breathing),
    )
    val persistAndExit: (String?) -> Unit = { createRoutineName ->
        if (!isSaving) {
            isSaving = true
            scope.launch {
                try {
                    container.workoutEngine.updateSessionNotes(sessionId, notes)
                    if (recordCooldown || cooldownNotes.isNotBlank()) {
                        container.workoutEngine.recordCooldown(
                            sessionId = sessionId,
                            durationMs = cooldownElapsedMs,
                            notes = cooldownNotes,
                        )
                    }
                    if (!createRoutineName.isNullOrBlank()) {
                        container.workoutEngine.saveSessionAsRoutine(
                            sessionId = sessionId,
                            routineName = createRoutineName,
                        )
                    }
                    withContext(Dispatchers.Main.immediate) {
                        showCreateRoutineSheet = false
                        onDone()
                    }
                } finally {
                    isSaving = false
                }
            }
        }
    }

    BackHandler(onBack = { persistAndExit(null) })

    Scaffold(
        containerColor = c.canvas,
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
                        text = stringResource(R.string.summary_save_workout),
                        enabled = !isSaving,
                        loading = isSaving,
                        icon = Icons.Default.Check,
                        onClick = {
                            if (canPromptCreateRoutine) {
                                if (routineNameDraft.isBlank()) {
                                    routineNameDraft = suggestedRoutineName
                                }
                                routineNameError = null
                                showCreateRoutineSheet = true
                            } else {
                                persistAndExit(null)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_summary_save),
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
                .statusBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(14.dp))

            // Top celebratory badge + share trigger
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(c.accentTint),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (prs.isNotEmpty()) Icons.Outlined.EmojiEvents else Icons.Default.Check,
                        contentDescription = null,
                        tint = c.onAccentTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                com.forge.workout.ui.components.ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.tooltip_summary_share),
                    onClick = { showShareSheet = true },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.summary_share_desc),
                        tint = c.inkSecondary,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 1. Focal Summary Hero Card
            ForgeHeroCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(
                        R.string.summary_session_context,
                        sessionNumberAndWeek.first,
                        sessionNumberAndWeek.second,
                    ).uppercase(locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.accent,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.summary_complete_badge),
                    style = MaterialTheme.typography.displaySmall,
                    color = c.inkPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = routineDisplayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(18.dp))
                ForgeHairline()
                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SummaryStatColumn(
                        label = stringResource(R.string.summary_stat_duration),
                        value = durationFormatted,
                        modifier = Modifier.weight(1f),
                    )
                    SummaryStatColumn(
                        label = stringResource(R.string.summary_stat_sets),
                        value = "${details.totalCompletedSets}/${details.totalSets}",
                        modifier = Modifier.weight(1f),
                    )
                }

                if (totalVolumeKg > 0.0 || totalCompletedReps > 0 || prs.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (totalVolumeKg > 0.0) {
                            val deltaText = volumeDelta?.let { vd ->
                                val sign = if (vd.deltaKg >= 0.0) "+" else "-"
                                val formattedDelta = UnitConverter.formatVolume(abs(vd.deltaKg), settings.weightUnit)
                                val pctText = if (vd.percentChange >= 0) "+${vd.percentChange}%" else "${vd.percentChange}%"
                                "$sign$formattedDelta ($pctText) ${stringResource(R.string.summary_vs_last)}"
                            }
                            SummaryStatColumn(
                                label = stringResource(R.string.summary_stat_volume),
                                value = UnitConverter.formatVolume(totalVolumeKg, settings.weightUnit),
                                supporting = deltaText,
                                supportingColor = if ((volumeDelta?.deltaKg ?: 0.0) >= 0.0) c.accent else c.inkSecondary,
                                modifier = Modifier.weight(1f),
                            )
                        } else if (totalCompletedReps > 0) {
                            SummaryStatColumn(
                                label = stringResource(R.string.summary_stat_reps),
                                value = "$totalCompletedReps",
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (prs.isNotEmpty()) {
                            SummaryStatColumn(
                                label = stringResource(R.string.summary_stat_prs),
                                value = "${prs.size} ${stringResource(R.string.common_pr_badge)}",
                                valueColor = c.accent,
                                modifier = Modifier.weight(1f),
                            )
                        } else if (totalVolumeKg > 0.0 && totalCompletedReps > 0) {
                            SummaryStatColumn(
                                label = stringResource(R.string.summary_stat_reps),
                                value = "$totalCompletedReps",
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // 2a. Compact Horizontal Personal Records Strip
            if (prs.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                ForgeSectionLabel(title = stringResource(R.string.summary_prs_header, prs.size))
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    prs.forEach { pr ->
                        SummaryPrCard(
                            pr = pr,
                            unit = settings.weightUnit,
                        )
                    }
                }
            }

            // 3. Muscles Worked Breakdown
            if (muscleFocus.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                ForgeSectionLabel(title = stringResource(R.string.summary_muscles_header))
                Spacer(Modifier.height(10.dp))
                ForgeSurface(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        muscleFocus.forEach { item ->
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = item.muscle.localizedLabel(),
                                        style = MaterialTheme.typography.titleSmall,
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
                                        .clip(RoundedCornerShape(percent = 50))
                                        .background(c.hairline),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(item.share.coerceIn(0.08f, 1f))
                                            .clip(RoundedCornerShape(percent = 50))
                                            .background(c.accent),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2b. Expandable Completed Exercises Breakdown
            Spacer(Modifier.height(24.dp))
            ForgeSectionLabel(title = stringResource(R.string.summary_completed_header, details.entries.size))
            Spacer(Modifier.height(6.dp))
            val supersetLabels = SupersetLayout.computeLabels(details.entries.map { it.entry.supersetGroup })
            val summaryRoundsUnit = stringResource(R.string.workout_amrap_rounds_unit)
            val summaryAssistSuffix = stringResource(R.string.modality_assistance_short)
            details.entries.forEachIndexed { idx, entryWithSets ->
                val ssLabel = supersetLabels.getOrNull(idx)
                val doneCount = entryWithSets.sets.count { it.isCompleted }
                val catalogExercise = exercisesById[entryWithSets.entry.exerciseId]
                val norm = StatsEngine.normalizationForEntry(entryWithSets, exercisesById, settings, latestBw)
                val entryVolumeKg = StatsEngine.volumeOfEntry(entryWithSets, norm)
                val bestSetText = bestSetSummaryForEntry(
                    entryWithSets = entryWithSets,
                    exercise = catalogExercise,
                    settings = settings,
                    latestBodyweightKg = latestBw,
                    leftCode = stringResource(R.string.workout_side_left_short),
                    rightCode = stringResource(R.string.workout_side_right_short),
                    roundsUnit = summaryRoundsUnit,
                    assistSuffix = summaryAssistSuffix,
                )
                val prAchievement = prsByExerciseId[entryWithSets.entry.exerciseId]
                val isExpanded = entryWithSets.entry.id in expandedEntryIds

                val subtitle = buildList {
                    if (bestSetText != null) {
                        add(stringResource(R.string.summary_best_set_prefix, bestSetText))
                    } else if (doneCount == 0) {
                        add(stringResource(R.string.summary_no_sets_completed))
                    }
                    if (entryVolumeKg > 0.0) {
                        add(UnitConverter.formatVolume(entryVolumeKg, settings.weightUnit))
                    }
                }.joinToString(" · ")

                Column(modifier = Modifier.fillMaxWidth()) {
                    ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_workout_summary_expand),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) {
                                    expandedEntryIds = if (isExpanded) {
                                        expandedEntryIds - entryWithSets.entry.id
                                    } else {
                                        expandedEntryIds + entryWithSets.entry.id
                                    }
                                }
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (ssLabel != null) {
                                        Text(
                                            text = ssLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = c.onAccentTint,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(c.accentTint)
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    Text(
                                        text = entryWithSets.entry.exerciseNameSnapshot,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (prAchievement != null) {
                                        Text(
                                            text = stringResource(R.string.common_pr_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = c.onAccentTint,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(c.accentTint)
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                if (subtitle.isNotEmpty()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "$doneCount/${entryWithSets.sets.size}",
                                    style = ForgeNumericStyles.metricSmall,
                                    color = if (doneCount > 0) c.inkSecondary else c.inkMuted,
                                )
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = c.inkMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = isExpanded) {
                        val leftCode = stringResource(R.string.workout_side_left_short)
                        val rightCode = stringResource(R.string.workout_side_right_short)
                        val repsUnit = stringResource(R.string.common_reps_short)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            entryWithSets.sets.forEachIndexed { setIdx, set ->
                                val setValues = formatLoggedSetSummary(
                                    set = set,
                                    unit = settings.weightUnit,
                                    leftCode = leftCode,
                                    rightCode = rightCode,
                                    repsUnit = repsUnit,
                                    kind = entryWithSets.entry.effectiveKind,
                                    roundsUnit = summaryRoundsUnit,
                                    assistSuffix = summaryAssistSuffix,
                                )
                                val rpeText = set.rpe?.let { stringResource(R.string.common_rpe_value, it.toString()) }
                                val rirText = set.rir?.let { stringResource(R.string.common_rir_value, it.toString()) }
                                val metaSuffix = listOfNotNull(rpeText, rirText).joinToString(" · ")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (metaSuffix.isNotEmpty()) {
                                            "${setIdx + 1}. $setValues · $metaSuffix"
                                        } else {
                                            "${setIdx + 1}. $setValues"
                                        },
                                        style = ForgeNumericStyles.metricSmall,
                                        color = if (set.isCompleted) c.inkSecondary else c.inkMuted,
                                    )
                                    if (set.id in prSetIds) {
                                        Text(
                                            text = stringResource(R.string.common_pr_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = c.accent,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (idx < details.entries.lastIndex) ForgeHairline()
            }

            if (settings.cooldownScreenEnabled) {
                Spacer(Modifier.height(14.dp))
                ForgeHairline()
                ForgeTooltipBox(
                    tooltip = stringResource(R.string.summary_add_cooldown),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val nextExpanded = !cooldownExpanded
                                cooldownExpanded = nextExpanded
                                if (nextExpanded) {
                                    recordCooldown = true
                                }
                            }
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (recordCooldown) {
                                stringResource(R.string.summary_cooldown_with_time, UnitConverter.formatDurationMs(cooldownElapsedMs))
                            } else {
                                stringResource(R.string.summary_add_cooldown)
                            },
                            style = MaterialTheme.typography.titleSmall.merge(ForgeNumericStyles.metricSmall),
                            color = if (recordCooldown) c.accent else c.inkPrimary,
                        )
                        Icon(
                            imageVector = if (cooldownExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = c.inkSecondary,
                        )
                    }
                }

                AnimatedVisibility(visible = cooldownExpanded) {
                    Column(
                        modifier = Modifier.padding(bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = UnitConverter.formatDurationMs(cooldownElapsedMs),
                                style = ForgeNumericStyles.metricLarge,
                                color = c.accent,
                            )
                            ForgeTonalChip(
                                label = if (recordCooldown) stringResource(R.string.summary_cooldown_included) else stringResource(R.string.summary_include_cooldown),
                                selected = recordCooldown,
                                onClick = { recordCooldown = !recordCooldown },
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            cooldownTags.forEach { tag ->
                                val hasTag = cooldownNotes.lineSequence().any { it.trim().equals(tag, ignoreCase = true) }
                                ForgeTonalChip(
                                    label = tag,
                                    selected = hasTag,
                                    onClick = {
                                        if (settings.vibrationEnabled) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        val lines = cooldownNotes.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                        cooldownNotes = if (hasTag) {
                                            lines.filterNot { it.equals(tag, ignoreCase = true) }.joinToString("\n")
                                        } else {
                                            recordCooldown = true
                                            (lines + tag).joinToString("\n")
                                        }
                                    },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = cooldownNotes,
                            onValueChange = {
                                cooldownNotes = it
                                if (it.isNotBlank()) recordCooldown = true
                            },
                            label = { Text(stringResource(R.string.summary_cooldown_notes)) },
                            minLines = 2,
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            ForgeHairline()
            Spacer(Modifier.height(18.dp))
            ForgeSectionLabel(title = stringResource(R.string.common_notes))
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                placeholder = { Text(stringResource(R.string.summary_session_notes_hint)) },
                minLines = 2,
                maxLines = 5,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(28.dp))
        }
    }

    if (showCreateRoutineSheet) {
        CreateRoutineFromSessionSheet(
            title = stringResource(R.string.summary_create_routine_prompt_title),
            subtitle = stringResource(R.string.summary_add_to_routines_subtitle),
            name = routineNameDraft,
            onNameChange = {
                routineNameDraft = it
                if (routineNameError != null) routineNameError = null
            },
            exerciseNames = savableExerciseNames,
            error = routineNameError,
            isCreating = isSaving,
            confirmLabel = stringResource(R.string.ses_detail_create_routine_confirm),
            onConfirm = {
                if (routineNameDraft.isBlank()) {
                    routineNameError = routineNameRequiredText
                } else {
                    persistAndExit(routineNameDraft)
                }
            },
            secondaryLabel = stringResource(R.string.summary_create_routine_not_now),
            onSecondary = { persistAndExit(null) },
            onDismiss = { if (!isSaving) showCreateRoutineSheet = false },
        )
    }

    if (showShareSheet) {
        val activeCooldownMs = when {
            recordCooldown && cooldownElapsedMs > 0L -> cooldownElapsedMs
            (details.session.cooldownDurationMs ?: 0L) > 0L -> details.session.cooldownDurationMs!!
            else -> 0L
        }
        val shareData = rememberWorkoutShareCardData(
            details = details,
            allSessions = allSessions,
            exercisesById = exercisesById,
            settings = settings,
            latestBodyweightKg = latestBw,
            sessionNotesOverride = notes,
            cooldownDurationMsOverride = activeCooldownMs,
        )
        WorkoutSharePreviewSheet(
            data = shareData,
            themeColor = settings.themeColor,
            initialDarkMode = c.isDark,
            shareSubject = shareHeaderText,
            onDismiss = { showShareSheet = false },
        )
    }
}

@Composable
private fun SummaryStatColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = ForgeThemeTokens.colors.inkPrimary,
    supporting: String? = null,
    supportingColor: androidx.compose.ui.graphics.Color = ForgeThemeTokens.colors.inkSecondary,
) {
    val c = ForgeThemeTokens.colors
    Column(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(text = value, style = ForgeNumericStyles.metricLarge, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!supporting.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = supporting,
                style = MaterialTheme.typography.labelSmall,
                color = supportingColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SummaryPrCard(
    pr: PrAchievement,
    unit: WeightUnit,
) {
    val c = ForgeThemeTokens.colors
    val formattedVal = pr.metric.localizedValue(pr.value, unit)
    val improvement = pr.previousValue?.let { prev ->
        val diff = (pr.value - prev).coerceAtLeast(0.0)
        if (diff > 0.0) "+${pr.metric.localizedValue(diff, unit)}" else null
    }
    Column(
        modifier = Modifier
            .widthIn(min = 148.dp, max = 210.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.accentTint)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.EmojiEvents,
                contentDescription = null,
                tint = c.onAccentTint,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = pr.metric.localizedLabel().uppercase(LocalAppLocale.current),
                style = MaterialTheme.typography.labelSmall,
                color = c.onAccentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = formattedVal,
            style = ForgeNumericStyles.metricLarge,
            color = c.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = improvement ?: stringResource(R.string.summary_first_pr_label),
            style = MaterialTheme.typography.labelSmall,
            color = c.onAccentTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = pr.exerciseName,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = c.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun bestSetSummaryForEntry(
    entryWithSets: SessionEntryWithSets,
    exercise: Exercise?,
    settings: AppSettings,
    latestBodyweightKg: Double?,
    leftCode: String = "L",
    rightCode: String = "R",
    roundsUnit: String = "rounds",
    assistSuffix: String = "assist",
): String? {
    val completedSets = entryWithSets.sets.filter { it.isCompleted }
    if (completedSets.isEmpty()) return null
    val norm = StatsEngine.normalizationForEntry(
        entry = entryWithSets,
        exercisesById = if (exercise != null) mapOf(exercise.id to exercise) else emptyMap(),
        settings = settings,
        latestBodyweightKg = latestBodyweightKg,
    )
    val bwActive = norm?.bodyweightKg != null
    val kind = entryWithSets.entry.effectiveKind
    val metric = StatsEngine.defaultBestMetric(kind, bwActive)
    val workingBest = completedSets
        .filter { it.setType.countsForStats }
        .maxByOrNull { StatsEngine.scoreSet(it, metric, norm) ?: -1.0 }
    val chosen = workingBest ?: completedSets.last()
    return formatLoggedSetSummary(
        set = chosen,
        unit = settings.weightUnit,
        leftCode = leftCode,
        rightCode = rightCode,
        kind = kind,
        roundsUnit = roundsUnit,
        assistSuffix = assistSuffix,
    )
}
