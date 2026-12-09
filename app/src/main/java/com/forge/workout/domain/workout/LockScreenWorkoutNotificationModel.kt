package com.forge.workout.domain.workout

import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.model.formatRange
import com.forge.workout.domain.util.UnitConverter
import kotlin.math.abs
import kotlin.math.ceil

enum class LockScreenWorkoutAction {
    COMPLETE_SET,
    PREV_EXERCISE,
    NEXT_EXERCISE,
    EXTEND_REST_15,
    SKIP_REST,
    PAUSE_REST,
    RESUME_REST,
    OPEN_APP,
}

data class LockScreenActionItem(
    val action: LockScreenWorkoutAction,
    val label: String,
)

data class LockScreenMetricTile(
    val value: String,
    val label: String,
)

data class LockScreenNotificationStrings(
    val defaultWorkoutName: String,
    val emptyWorkoutBody: String,
    val exerciseCounter: (index: Int, total: Int) -> String,
    val setCounter: (index: Int, total: Int) -> String,
    val weightPerSide: (formattedWeight: String) -> String,
    val weightTotal: (formattedWeight: String) -> String,
    val plusBar: (formattedBarWeight: String) -> String,
    val bodyweightLabel: String,
    val assistedWeight: (formattedWeight: String) -> String,
    val repsLabel: (formattedReps: String) -> String,
    val unilateralTag: String,
    val firstSideTag: String,
    val secondSideTag: String,
    val warmupTag: String,
    val dropsetTag: String,
    val failureTag: String,
    val nextExerciseHint: (exerciseName: String) -> String,
    val restTitleExercise: (exerciseName: String) -> String,
    val restTitleNextExercise: String,
    val restPausedLine: (formattedTime: String) -> String,
    val upcomingPrefix: (summary: String) -> String,
    val allSetsDoneTitle: (routineName: String?) -> String,
    val allSetsDoneBody: (completed: Int, total: Int) -> String,
    val exerciseDoneBody: (completed: Int, total: Int) -> String,
    val actionCompleteFirstSide: String,
    val actionCompleteSecondSide: String,
    val actionCompleteSet: (setNumber: Int) -> String,
    val actionPrev: String,
    val actionNext: String,
    val actionExtend15: String,
    val actionSkipRest: String,
    val actionResumeRest: String,
    val actionOpenToFinish: String,
    val metricLabelPerSide: String,
    val metricLabelPerSideBar: String,
    val metricLabelTotal: String,
    val metricLabelTotalBar: String,
    val metricLabelAssisted: String,
    val metricLabelAddedWeight: String,
    val metricLabelLoad: String,
    val metricLabelReps: String,
    val metricLabelTime: String,
    val metricLabelDistance: String,
    val metricLabelSet: String,
    val restSubtitleSameEx: String,
    val restSubtitleNextEx: String,
    val actionOpenShort: String,
)

data class LockScreenWorkoutNotificationContent(
    val title: String,
    val collapsedBody: String,
    val expandedBody: String,
    val chronometerTargetEndsAtMs: Long? = null,
    val actions: List<LockScreenActionItem> = emptyList(),
    val headerTitle: String = title,
    val headerSubtitle: String = "",
    val badgeText: String? = null,
    val progressPercent: Int = 0,
    val metricTiles: List<LockScreenMetricTile> = emptyList(),
    val statusBanner: String? = null,
    val collapsedAction: LockScreenActionItem? = null,
    val isResting: Boolean = false,
    val isRestPaused: Boolean = false,
    val isAllDone: Boolean = false,
    val hasPrevExercise: Boolean = false,
    val hasNextExercise: Boolean = false,
)

object LockScreenWorkoutNotificationFormatter {

    fun resolveNextEntryAfterSetCompletion(
        entries: List<SessionEntryWithSets>,
        currentIndex: Int,
        completedEntryId: String,
        completedSetId: String,
        supersetNextEntryIndex: Int?,
    ): Int {
        if (entries.isEmpty()) return 0
        if (supersetNextEntryIndex != null && supersetNextEntryIndex in entries.indices) {
            return supersetNextEntryIndex
        }
        val completedEntry = entries.firstOrNull { it.entry.id == completedEntryId }
        val completedAllSets = completedEntry != null &&
            completedEntry.sets.all { it.id == completedSetId || it.isCompleted }

        if (completedAllSets) {
            val nextAfter = entries.indices.firstOrNull { idx ->
                idx > currentIndex && entries[idx].sets.any { s ->
                    !s.isCompleted && !(entries[idx].entry.id == completedEntryId && s.id == completedSetId)
                }
            }
            if (nextAfter != null) return nextAfter

            val anyEarlierPending = entries.indices.firstOrNull { idx ->
                idx != currentIndex && entries[idx].sets.any { s -> !s.isCompleted }
            }
            if (anyEarlierPending != null) return anyEarlierPending
        }
        return currentIndex.coerceIn(0, entries.lastIndex)
    }

    fun build(
        session: WorkoutSessionWithDetails,
        focusedEntryIndex: Int,
        restState: ActiveRestTimerState,
        settings: AppSettings,
        strings: LockScreenNotificationStrings,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): LockScreenWorkoutNotificationContent {
        val routineName = session.session.routineNameSnapshot.trim().takeIf { it.isNotEmpty() }
        val isRestRunning = restState.isActive &&
            !restState.isPaused &&
            !restState.isExpired(nowEpochMs) &&
            restState.targetEndsAtEpochMs > 0L
        val isRestPaused = restState.isActive && restState.isPaused
        val progressPercent = if (session.totalSets > 0) {
            ((session.totalCompletedSets * 100) / session.totalSets).coerceIn(0, 100)
        } else {
            0
        }

        if (session.entries.isEmpty()) {
            val title = routineName ?: strings.defaultWorkoutName
            return LockScreenWorkoutNotificationContent(
                title = title,
                collapsedBody = strings.emptyWorkoutBody,
                expandedBody = strings.emptyWorkoutBody,
                chronometerTargetEndsAtMs = null,
                actions = emptyList(),
                headerTitle = title,
                headerSubtitle = "",
                badgeText = null,
                progressPercent = 0,
                metricTiles = emptyList(),
                statusBanner = strings.emptyWorkoutBody,
                collapsedAction = null,
                isResting = false,
                isRestPaused = false,
                isAllDone = false,
                hasPrevExercise = false,
                hasNextExercise = false,
            )
        }

        if (session.totalSets > 0 && session.totalCompletedSets >= session.totalSets) {
            val title = strings.allSetsDoneTitle(routineName)
            val body = strings.allSetsDoneBody(session.totalCompletedSets, session.totalSets)
            val actions = if (isRestRunning) {
                listOf(
                    LockScreenActionItem(LockScreenWorkoutAction.EXTEND_REST_15, strings.actionExtend15),
                    LockScreenActionItem(LockScreenWorkoutAction.SKIP_REST, strings.actionSkipRest),
                    LockScreenActionItem(LockScreenWorkoutAction.OPEN_APP, strings.actionOpenToFinish),
                )
            } else {
                listOf(
                    LockScreenActionItem(LockScreenWorkoutAction.OPEN_APP, strings.actionOpenToFinish),
                )
            }
            val collapsedAction = if (isRestRunning) {
                LockScreenActionItem(LockScreenWorkoutAction.SKIP_REST, strings.actionSkipRest)
            } else {
                LockScreenActionItem(LockScreenWorkoutAction.OPEN_APP, strings.actionOpenShort)
            }
            return LockScreenWorkoutNotificationContent(
                title = title,
                collapsedBody = body,
                expandedBody = body,
                chronometerTargetEndsAtMs = if (isRestRunning) restState.targetEndsAtEpochMs else null,
                actions = actions,
                headerTitle = title,
                headerSubtitle = if (isRestRunning) strings.restSubtitleSameEx else "",
                badgeText = if (isRestRunning) null else "${session.totalCompletedSets}/${session.totalSets}",
                progressPercent = 100,
                metricTiles = emptyList(),
                statusBanner = body,
                collapsedAction = collapsedAction,
                isResting = isRestRunning,
                isRestPaused = false,
                isAllDone = true,
                hasPrevExercise = false,
                hasNextExercise = false,
            )
        }

        val safeIdx = focusedEntryIndex.coerceIn(0, session.entries.lastIndex)
        val entryWithSets = session.entries[safeIdx]
        val entry = entryWithSets.entry
        val nextPendingSet = entryWithSets.sets.firstOrNull { !it.isCompleted }
        val hasPrevExercise = safeIdx > 0
        val hasNextExercise = safeIdx < session.entries.lastIndex

        val primaryMetricsLine = if (nextPendingSet != null) {
            formatSetMetricsLine(
                entry = entry,
                set = nextPendingSet,
                totalSets = entryWithSets.sets.size,
                settings = settings,
                strings = strings,
            )
        } else {
            ""
        }

        val useHalfSet = entry.unilateralSnapshot &&
            settings.unilateralHalfSets &&
            !entry.effectiveKind.isTimedBlock

        val unilateralMeta = if (entry.unilateralSnapshot) {
            when {
                useHalfSet && nextPendingSet?.isHalfCompleted == true ->
                    "${strings.unilateralTag} (${strings.secondSideTag})"
                useHalfSet && nextPendingSet != null ->
                    "${strings.unilateralTag} (${strings.firstSideTag})"
                else -> strings.unilateralTag
            }
        } else {
            null
        }

        val completeLabel = if (nextPendingSet != null) {
            when {
                useHalfSet && nextPendingSet.isHalfCompleted -> strings.actionCompleteSecondSide
                useHalfSet -> strings.actionCompleteFirstSide
                else -> strings.actionCompleteSet(nextPendingSet.position + 1)
            }
        } else {
            null
        }

        val metricTiles = if (nextPendingSet != null) {
            buildMetricTiles(
                entry = entry,
                set = nextPendingSet,
                totalSets = entryWithSets.sets.size,
                settings = settings,
                strings = strings,
                useHalfSet = useHalfSet,
            )
        } else {
            emptyList()
        }

        val exerciseDoneText = if (nextPendingSet == null) {
            strings.exerciseDoneBody(
                entryWithSets.sets.count { it.isCompleted },
                entryWithSets.sets.size,
            )
        } else {
            null
        }

        if (isRestRunning) {
            val isTransitioningExercise = restState.exerciseName.isNotBlank() &&
                restState.exerciseName != entry.exerciseNameSnapshot
            val title = if (isTransitioningExercise) {
                strings.restTitleNextExercise
            } else {
                strings.restTitleExercise(entry.exerciseNameSnapshot)
            }
            val upcomingSummary = if (nextPendingSet != null) {
                if (isTransitioningExercise) {
                    "${entry.exerciseNameSnapshot} · $primaryMetricsLine"
                } else {
                    primaryMetricsLine
                }
            } else {
                exerciseDoneText.orEmpty()
            }
            val collapsedBody = strings.upcomingPrefix(upcomingSummary)
            val exCounter = strings.exerciseCounter(safeIdx + 1, session.entries.size)
            val metaLine = listOfNotNull(unilateralMeta, exCounter).joinToString(" · ")
            val expandedBody = listOf(collapsedBody, metaLine)
                .filter { it.isNotBlank() }
                .joinToString("\n")

            val actions = buildList {
                add(LockScreenActionItem(LockScreenWorkoutAction.EXTEND_REST_15, strings.actionExtend15))
                add(LockScreenActionItem(LockScreenWorkoutAction.SKIP_REST, strings.actionSkipRest))
                if (completeLabel != null) {
                    add(LockScreenActionItem(LockScreenWorkoutAction.COMPLETE_SET, completeLabel))
                }
            }
            val headerSubtitle = listOfNotNull(
                if (isTransitioningExercise) strings.restSubtitleNextEx else strings.restSubtitleSameEx,
                unilateralMeta,
                exCounter,
            ).joinToString(" · ")

            return LockScreenWorkoutNotificationContent(
                title = title,
                collapsedBody = collapsedBody,
                expandedBody = expandedBody,
                chronometerTargetEndsAtMs = restState.targetEndsAtEpochMs,
                actions = actions,
                headerTitle = entry.exerciseNameSnapshot,
                headerSubtitle = headerSubtitle,
                badgeText = null,
                progressPercent = progressPercent,
                metricTiles = metricTiles,
                statusBanner = exerciseDoneText,
                collapsedAction = LockScreenActionItem(LockScreenWorkoutAction.SKIP_REST, strings.actionSkipRest),
                isResting = true,
                isRestPaused = false,
                isAllDone = false,
                hasPrevExercise = hasPrevExercise,
                hasNextExercise = hasNextExercise,
            )
        }

        if (isRestPaused) {
            val remSec = ceil(restState.remainingMs(nowEpochMs) / 1000.0).toInt()
            val formattedRem = UnitConverter.formatCountdownSeconds(remSec)
            val title = strings.restTitleExercise(entry.exerciseNameSnapshot)
            val collapsedBody = strings.restPausedLine(formattedRem)
            val upcomingInner = "${entry.exerciseNameSnapshot} · ${
                primaryMetricsLine.ifBlank { exerciseDoneText.orEmpty() }
            }"
            val expandedBody = listOf(
                collapsedBody,
                strings.upcomingPrefix(upcomingInner),
            ).joinToString("\n")
            val headerSubtitle = listOfNotNull(
                strings.restSubtitleSameEx,
                unilateralMeta,
                strings.exerciseCounter(safeIdx + 1, session.entries.size),
            ).joinToString(" · ")
            return LockScreenWorkoutNotificationContent(
                title = title,
                collapsedBody = collapsedBody,
                expandedBody = expandedBody,
                chronometerTargetEndsAtMs = null,
                actions = listOf(
                    LockScreenActionItem(LockScreenWorkoutAction.RESUME_REST, strings.actionResumeRest),
                    LockScreenActionItem(LockScreenWorkoutAction.EXTEND_REST_15, strings.actionExtend15),
                    LockScreenActionItem(LockScreenWorkoutAction.SKIP_REST, strings.actionSkipRest),
                ),
                headerTitle = entry.exerciseNameSnapshot,
                headerSubtitle = headerSubtitle,
                badgeText = "⏸ $formattedRem",
                progressPercent = progressPercent,
                metricTiles = metricTiles,
                statusBanner = exerciseDoneText,
                collapsedAction = LockScreenActionItem(LockScreenWorkoutAction.SKIP_REST, strings.actionSkipRest),
                isResting = true,
                isRestPaused = true,
                isAllDone = false,
                hasPrevExercise = hasPrevExercise,
                hasNextExercise = hasNextExercise,
            )
        }

        val exCounter = strings.exerciseCounter(safeIdx + 1, session.entries.size)
        val title = "${entry.exerciseNameSnapshot} · $exCounter"
        val collapsedBody = if (nextPendingSet != null) {
            primaryMetricsLine
        } else {
            exerciseDoneText.orEmpty()
        }
        val nextExHint = session.entries.getOrNull(safeIdx + 1)
            ?.entry
            ?.exerciseNameSnapshot
            ?.let { strings.nextExerciseHint(it) }
        val metaLine = listOfNotNull(unilateralMeta, nextExHint).joinToString(" · ")
        val expandedBody = listOf(collapsedBody, metaLine)
            .filter { it.isNotBlank() }
            .joinToString("\n")

        val actions = buildList {
            if (completeLabel != null) {
                add(LockScreenActionItem(LockScreenWorkoutAction.COMPLETE_SET, completeLabel))
            }
            if (hasPrevExercise) {
                add(LockScreenActionItem(LockScreenWorkoutAction.PREV_EXERCISE, strings.actionPrev))
            }
            if (hasNextExercise) {
                add(LockScreenActionItem(LockScreenWorkoutAction.NEXT_EXERCISE, strings.actionNext))
            }
        }
        val collapsedAction = when {
            completeLabel != null -> LockScreenActionItem(LockScreenWorkoutAction.COMPLETE_SET, completeLabel)
            hasNextExercise -> LockScreenActionItem(LockScreenWorkoutAction.NEXT_EXERCISE, strings.actionNext)
            hasPrevExercise -> LockScreenActionItem(LockScreenWorkoutAction.PREV_EXERCISE, strings.actionPrev)
            else -> null
        }
        return LockScreenWorkoutNotificationContent(
            title = title,
            collapsedBody = collapsedBody,
            expandedBody = expandedBody,
            chronometerTargetEndsAtMs = null,
            actions = actions,
            headerTitle = entry.exerciseNameSnapshot,
            headerSubtitle = metaLine,
            badgeText = exCounter,
            progressPercent = progressPercent,
            metricTiles = metricTiles,
            statusBanner = exerciseDoneText,
            collapsedAction = collapsedAction,
            isResting = false,
            isRestPaused = false,
            isAllDone = false,
            hasPrevExercise = hasPrevExercise,
            hasNextExercise = hasNextExercise,
        )
    }

    private fun buildMetricTiles(
        entry: SessionEntry,
        set: LoggedSet,
        totalSets: Int,
        settings: AppSettings,
        strings: LockScreenNotificationStrings,
        useHalfSet: Boolean,
    ): List<LockScreenMetricTile> {
        val tiles = mutableListOf<LockScreenMetricTile>()

        if (entry.effectiveKind.allowsOptionalWeight) {
            val w = set.weightKg ?: set.targetWeightKg
            if (w != null && (w != 0.0 || entry.effectiveKind.requiresWeight)) {
                val formatted = UnitConverter.formatWeight(abs(w), settings.weightUnit)
                val valueText = when {
                    entry.effectiveKind.isAssisted || (entry.effectiveKind.usesBodyweight && w < 0.0) ->
                        "-$formatted"
                    entry.effectiveKind.usesBodyweight && w > 0.0 ->
                        "+$formatted"
                    else -> formatted
                }
                val captionText = when {
                    entry.effectiveKind.isAssisted || (entry.effectiveKind.usesBodyweight && w < 0.0) ->
                        strings.metricLabelAssisted
                    entry.effectiveKind.usesBodyweight && w > 0.0 ->
                        strings.metricLabelAddedWeight
                    entry.weightCountModeSnapshot == WeightCountMode.PER_SIDE && !entry.weightIncludesBarSnapshot ->
                        strings.metricLabelPerSideBar
                    entry.weightCountModeSnapshot == WeightCountMode.PER_SIDE ->
                        strings.metricLabelPerSide
                    !entry.weightIncludesBarSnapshot ->
                        strings.metricLabelTotalBar
                    else -> strings.metricLabelTotal
                }
                tiles += LockScreenMetricTile(value = valueText, label = captionText)
            } else if (entry.effectiveKind.usesBodyweight) {
                tiles += LockScreenMetricTile(value = strings.bodyweightLabel, label = strings.metricLabelLoad)
            }
        }

        val repsValue = if (entry.effectiveKind.tracksRepsOrRounds) {
            if (set.targetReps != null && set.targetRepsMax != null && set.targetRepsMax > set.targetReps) {
                formatRange(set.targetReps, set.targetRepsMax)
            } else {
                (set.reps ?: set.targetReps)?.toString().orEmpty()
            }
        } else {
            ""
        }

        val timeValue = if (entry.effectiveKind.tracksDuration) {
            (set.timeSeconds ?: set.targetTimeSeconds)?.takeIf { it > 0 }?.let { sec ->
                if (sec < 60) "${sec}s" else UnitConverter.formatCountdownSeconds(sec)
            }.orEmpty()
        } else {
            ""
        }

        val distValue = if (entry.effectiveKind.requiresDistance) {
            (set.distanceMeters ?: set.targetDistanceMeters)?.takeIf { it > 0.0 }?.let { meters ->
                UnitConverter.formatDistanceMeters(meters)
            }.orEmpty()
        } else {
            ""
        }

        when {
            repsValue.isNotEmpty() -> {
                tiles += LockScreenMetricTile(value = repsValue, label = strings.metricLabelReps)
                if (tiles.size < 2 && timeValue.isNotEmpty()) {
                    tiles += LockScreenMetricTile(value = timeValue, label = strings.metricLabelTime)
                }
            }
            timeValue.isNotEmpty() -> {
                tiles += LockScreenMetricTile(value = timeValue, label = strings.metricLabelTime)
                if (tiles.size < 2 && distValue.isNotEmpty()) {
                    tiles += LockScreenMetricTile(value = distValue, label = strings.metricLabelDistance)
                }
            }
            distValue.isNotEmpty() -> {
                tiles += LockScreenMetricTile(value = distValue, label = strings.metricLabelDistance)
            }
        }

        val setBase = "${set.position + 1} / $totalSets"
        val setValue = if (set.setType != SetType.WORKING) "$setBase · ${set.setType.shortCode}" else setBase
        val setCaption = when {
            useHalfSet && set.isHalfCompleted -> strings.secondSideTag.uppercase()
            useHalfSet -> strings.firstSideTag.uppercase()
            else -> strings.metricLabelSet
        }
        tiles += LockScreenMetricTile(value = setValue, label = setCaption)

        return tiles.take(3)
    }

    private fun formatSetMetricsLine(
        entry: SessionEntry,
        set: LoggedSet,
        totalSets: Int,
        settings: AppSettings,
        strings: LockScreenNotificationStrings,
    ): String {
        val parts = mutableListOf<String>()
        val setTypeTag = when (set.setType) {
            SetType.WARMUP -> " (${strings.warmupTag})"
            SetType.DROPSET -> " (${strings.dropsetTag})"
            SetType.FAILURE -> " (${strings.failureTag})"
            SetType.WORKING -> ""
        }
        parts += strings.setCounter(set.position + 1, totalSets) + setTypeTag

        if (entry.effectiveKind.allowsOptionalWeight) {
            val w = set.weightKg ?: set.targetWeightKg
            if (w != null && (w != 0.0 || entry.effectiveKind.requiresWeight)) {
                val formatted = UnitConverter.formatWeight(abs(w), settings.weightUnit)
                val baseWeightText = when {
                    entry.effectiveKind.isAssisted || (entry.effectiveKind.usesBodyweight && w < 0.0) ->
                        strings.assistedWeight(formatted)
                    entry.effectiveKind.usesBodyweight && w > 0.0 -> "+$formatted"
                    entry.weightCountModeSnapshot == WeightCountMode.PER_SIDE ->
                        strings.weightPerSide(formatted)
                    else -> strings.weightTotal(formatted)
                }
                val withBar = if (!entry.weightIncludesBarSnapshot) {
                    val barKg = entry.barWeightKgSnapshot ?: settings.defaultBarbellKg
                    "$baseWeightText (${strings.plusBar(UnitConverter.formatWeight(barKg, settings.weightUnit))})"
                } else {
                    baseWeightText
                }
                parts += withBar
            } else if (entry.effectiveKind.usesBodyweight) {
                parts += strings.bodyweightLabel
            }
        }

        if (entry.effectiveKind.tracksRepsOrRounds) {
            val repsText = if (set.targetReps != null && set.targetRepsMax != null && set.targetRepsMax > set.targetReps) {
                formatRange(set.targetReps, set.targetRepsMax)
            } else {
                (set.reps ?: set.targetReps)?.toString().orEmpty()
            }
            if (repsText.isNotEmpty()) {
                parts += strings.repsLabel(repsText)
            }
        }

        if (entry.effectiveKind.tracksDuration) {
            (set.timeSeconds ?: set.targetTimeSeconds)?.takeIf { it > 0 }?.let { sec ->
                parts += if (sec < 60) "${sec}s" else UnitConverter.formatCountdownSeconds(sec)
            }
        }

        if (entry.effectiveKind.requiresDistance) {
            (set.distanceMeters ?: set.targetDistanceMeters)?.takeIf { it > 0.0 }?.let { meters ->
                parts += UnitConverter.formatDistanceMeters(meters)
            }
        }

        return parts.joinToString(" · ")
    }
}
