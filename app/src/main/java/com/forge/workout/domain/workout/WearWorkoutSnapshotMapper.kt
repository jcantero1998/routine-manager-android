package com.forge.workout.domain.workout

import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.model.formatRange
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.wear.protocol.WearEntrySummary
import com.forge.workout.wear.protocol.WearOutlineEntry
import com.forge.workout.wear.protocol.WearRestSnapshot
import com.forge.workout.wear.protocol.WearSetSummary
import com.forge.workout.wear.protocol.WearWorkoutSnapshot
import kotlin.math.abs

object WearWorkoutSnapshotMapper {

    fun build(
        session: WorkoutSessionWithDetails?,
        focusedEntryIndex: Int,
        restState: ActiveRestTimerState,
        settings: AppSettings,
        isSpanish: Boolean,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): WearWorkoutSnapshot {
        val langCode = if (isSpanish) "es" else "en"
        if (session == null) {
            return WearWorkoutSnapshot(
                updatedAtEpochMs = nowEpochMs,
                hasActiveSession = false,
                themeColorName = settings.themeColor.name,
                languageCode = langCode,
                weightUnitSymbol = settings.weightUnit.symbol,
                weightStepDisplay = UnitConverter.weightStepDisplay(settings.weightUnit),
                soundEnabled = settings.soundEnabled,
                vibrationEnabled = settings.vibrationEnabled,
            )
        }

        val entries = session.entries
        val safeIdx = if (entries.isEmpty()) 0 else focusedEntryIndex.coerceIn(0, entries.lastIndex)
        val focused = entries.getOrNull(safeIdx)
        val pendingSet = focused?.sets?.firstOrNull { !it.isCompleted }

        val rawWeightKg = pendingSet?.let { it.weightKg ?: it.targetWeightKg }
        val currentDisplayWeight = rawWeightKg?.let { UnitConverter.kgToDisplay(abs(it), settings.weightUnit) } ?: 0.0
        val weightStep = UnitConverter.adaptiveWeightStepDisplay(settings.weightUnit, currentDisplayWeight)

        val currentEntrySummary = focused?.let { entryWithSets ->
            val e = entryWithSets.entry
            val kind = e.effectiveKind
            val useHalf = e.unilateralSnapshot && settings.unilateralHalfSets && !kind.isTimedBlock
            val barKg = e.barWeightKgSnapshot ?: settings.defaultBarbellKg
            val setSummary = pendingSet?.let { s ->
                val wKg = s.weightKg ?: s.targetWeightKg
                val wDisplay = wKg?.let { UnitConverter.kgToDisplay(it, settings.weightUnit) }
                val wFormatted = if (kind.allowsOptionalWeight && wKg != null && (wKg != 0.0 || kind.requiresWeight)) {
                    val base = UnitConverter.formatWeight(abs(wKg), settings.weightUnit)
                    when {
                        kind.isAssisted || (kind.usesBodyweight && wKg < 0.0) -> "-$base"
                        kind.usesBodyweight && wKg > 0.0 -> "+$base"
                        else -> base
                    }
                } else {
                    null
                }

                val repsVal = s.reps ?: s.targetReps
                val repsFormatted = if (kind.tracksRepsOrRounds) {
                    if (s.reps != null && s.reps != s.targetReps) {
                        s.reps.toString()
                    } else if (s.targetReps != null && s.targetRepsMax != null && s.targetRepsMax > s.targetReps) {
                        formatRange(s.targetReps, s.targetRepsMax)
                    } else {
                        repsVal?.toString()
                    }
                } else {
                    null
                }

                val durationFormatted = if (kind.tracksDuration) {
                    (s.timeSeconds ?: s.targetTimeSeconds)?.takeIf { it > 0 }?.let { sec ->
                        if (sec < 60) "${sec}s" else UnitConverter.formatCountdownSeconds(sec)
                    }
                } else {
                    null
                }

                val distanceFormatted = if (kind.requiresDistance) {
                    (s.distanceMeters ?: s.targetDistanceMeters)?.takeIf { it > 0.0 }?.let { meters ->
                        UnitConverter.formatDistanceMeters(meters)
                    }
                } else {
                    null
                }

                WearSetSummary(
                    setId = s.id,
                    position = s.position,
                    setType = s.setType.name,
                    isHalfCompleted = s.isHalfCompleted,
                    weightDisplayValue = wDisplay,
                    weightFormatted = wFormatted,
                    reps = repsVal,
                    targetRepsMin = s.targetReps,
                    targetRepsMax = s.targetRepsMax,
                    repsFormatted = repsFormatted,
                    durationFormatted = durationFormatted,
                    distanceFormatted = distanceFormatted,
                )
            }

            WearEntrySummary(
                entryId = e.id,
                exerciseName = e.exerciseNameSnapshot,
                position = e.position,
                completedSets = entryWithSets.sets.count { it.isCompleted },
                totalSets = entryWithSets.sets.size,
                isUnilateral = e.unilateralSnapshot,
                useHalfSets = useHalf,
                weightCountMode = e.weightCountModeSnapshot.name,
                weightIncludesBar = e.weightIncludesBarSnapshot,
                barWeightDisplay = if (!e.weightIncludesBarSnapshot) {
                    UnitConverter.formatWeight(barKg, settings.weightUnit)
                } else {
                    null
                },
                isAssisted = kind.isAssisted,
                usesBodyweight = kind.usesBodyweight,
                tracksWeight = kind.allowsOptionalWeight,
                tracksReps = kind.tracksRepsOrRounds,
                tracksDuration = kind.tracksDuration,
                tracksDistance = kind.requiresDistance,
                currentSet = setSummary,
            )
        }

        val restActive = restState.isActive
        val restSnapshot = if (restActive) {
            WearRestSnapshot(
                isActive = true,
                isPaused = restState.isPaused,
                targetEndsAtEpochMs = restState.targetEndsAtEpochMs,
                remainingMsWhenPaused = if (restState.isPaused) restState.remainingMs(nowEpochMs) else 0L,
                overtimeMsWhenPaused = if (restState.isPaused) restState.overtimeMs(nowEpochMs) else 0L,
                totalDurationSeconds = restState.totalDurationSeconds,
                completedExerciseName = restState.exerciseName,
            )
        } else {
            WearRestSnapshot()
        }

        val outline = entries.mapIndexed { idx, item ->
            WearOutlineEntry(
                entryId = item.entry.id,
                position = idx,
                exerciseName = item.entry.exerciseNameSnapshot,
                completedSets = item.sets.count { it.isCompleted },
                totalSets = item.sets.size,
                weightCountMode = item.entry.weightCountModeSnapshot.name,
            )
        }

        return WearWorkoutSnapshot(
            updatedAtEpochMs = nowEpochMs,
            hasActiveSession = true,
            sessionId = session.session.id,
            routineName = session.session.routineNameSnapshot,
            isPaused = session.session.status == SessionStatus.PAUSED,
            completedSetsTotal = session.totalCompletedSets,
            totalSetsTotal = session.totalSets,
            focusedEntryIndex = safeIdx,
            entryCount = entries.size,
            themeColorName = settings.themeColor.name,
            languageCode = langCode,
            weightUnitSymbol = settings.weightUnit.symbol,
            weightStepDisplay = weightStep,
            soundEnabled = settings.soundEnabled,
            vibrationEnabled = settings.vibrationEnabled,
            currentEntry = currentEntrySummary,
            nextExerciseName = entries.getOrNull(safeIdx + 1)?.entry?.exerciseNameSnapshot,
            rest = restSnapshot,
            entriesOutline = outline,
        )
    }
}
