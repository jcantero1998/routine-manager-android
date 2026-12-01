package com.forge.workout.domain.workout

import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.data.repository.ExerciseRepository
import com.forge.workout.data.repository.RoutineRepository
import com.forge.workout.data.repository.WorkoutRepository
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetTarget
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.SupersetLayout
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.model.formatRange
import com.forge.workout.domain.stats.StatsEngine
import com.forge.workout.domain.util.UnitConverter
import java.util.UUID
import kotlin.math.max

data class SetCompletionOutcome(
    val updatedSet: LoggedSet,
    val startRestSeconds: Int? = null,
    val cancelActiveRest: Boolean = false,
    val nextEntryIndex: Int? = null,
)

class WorkoutEngine(
    private val workoutRepo: WorkoutRepository,
    private val routineRepo: RoutineRepository,
    private val exerciseRepo: ExerciseRepository,
    private val settingsRepo: SettingsRepository,
) {
    suspend fun startFromRoutine(
        routineId: String,
        nowEpochMs: Long = System.currentTimeMillis(),
        mesocycleId: String? = null,
        mesoWeekIndex: Int? = null,
        mesoDay: Int? = null,
        weightTransform: ((Double) -> Double)? = null,
    ): WorkoutSessionWithDetails? {
        val existing = workoutRepo.getActiveSession()
        if (existing != null) return existing

        val routineWithExercises = routineRepo.getWithExercises(routineId) ?: return null
        val settings = settingsRepo.getSettings()
        val history = workoutRepo.getCompletedSessions()

        val sessionId = UUID.randomUUID().toString()
        val session = WorkoutSession(
            id = sessionId,
            routineId = routineWithExercises.routine.id,
            routineNameSnapshot = routineWithExercises.routine.name,
            status = SessionStatus.IN_PROGRESS,
            startedAt = nowEpochMs,
            mesocycleId = mesocycleId,
            mesoWeekIndex = mesoWeekIndex,
            mesoDay = mesoDay,
            createdAt = nowEpochMs,
            updatedAt = nowEpochMs,
        )

        val entryWithSetsList = routineWithExercises.items.mapIndexed { index, detail ->
            buildEntryFromPrescription(
                sessionId = sessionId,
                position = index,
                exercise = detail.exercise,
                prescription = detail.prescription,
                history = history,
                routineId = routineWithExercises.routine.id,
                mesocycleId = mesocycleId,
                settings = settings,
                weightTransform = weightTransform,
            )
        }

        val full = WorkoutSessionWithDetails(session = session, entries = entryWithSetsList)
        workoutRepo.saveFullSession(full)
        return full
    }

    suspend fun startFreeWorkout(
        nowEpochMs: Long = System.currentTimeMillis(),
    ): WorkoutSessionWithDetails {
        val existing = workoutRepo.getActiveSession()
        if (existing != null) return existing

        val session = WorkoutSession(
            id = UUID.randomUUID().toString(),
            routineId = null,
            routineNameSnapshot = "",
            status = SessionStatus.IN_PROGRESS,
            startedAt = nowEpochMs,
            createdAt = nowEpochMs,
            updatedAt = nowEpochMs,
        )
        val full = WorkoutSessionWithDetails(session = session, entries = emptyList())
        workoutRepo.saveFullSession(full)
        return full
    }

    suspend fun repeatSession(
        sourceSessionId: String,
        replaceActive: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): WorkoutSessionWithDetails? {
        val existing = workoutRepo.getActiveSession()
        if (existing != null) {
            if (!replaceActive) return null
            workoutRepo.deleteSession(existing.session.id)
        }

        val source = workoutRepo.getSessionById(sourceSessionId) ?: return null
        val newSessionId = UUID.randomUUID().toString()

        val newSession = WorkoutSession(
            id = newSessionId,
            routineId = source.session.routineId,
            routineNameSnapshot = source.session.routineNameSnapshot,
            status = SessionStatus.IN_PROGRESS,
            startedAt = nowEpochMs,
            createdAt = nowEpochMs,
            updatedAt = nowEpochMs,
        )

        val entries = source.entries.mapIndexed { entryPos, srcEntry ->
            val newEntryId = UUID.randomUUID().toString()
            val clonedEntry = srcEntry.entry.copy(
                id = newEntryId,
                sessionId = newSessionId,
                position = entryPos,
                notes = "",
            )
            val clonedSets = srcEntry.sets.mapIndexed { setPos, srcSet ->
                srcSet.copy(
                    id = UUID.randomUUID().toString(),
                    sessionEntryId = newEntryId,
                    position = setPos,
                    completedAt = null,
                    firstHalfCompletedAt = null,
                    notes = "",
                )
            }
            SessionEntryWithSets(clonedEntry, clonedSets)
        }

        val full = WorkoutSessionWithDetails(session = newSession, entries = entries)
        workoutRepo.saveFullSession(full)
        return full
    }

    suspend fun recordWarmup(
        sessionId: String,
        durationMs: Long,
        notes: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ) {
        val details = workoutRepo.getSessionById(sessionId) ?: return
        val s = details.session
        val hasProgress = s.warmupDurationMs != null ||
            details.entries.any { e -> e.sets.any { it.isCompleted || it.isHalfCompleted } }
        val pauseDelta = if (hasProgress && s.status == SessionStatus.PAUSED && s.pausedAt != null) {
            (nowEpochMs - s.pausedAt).coerceAtLeast(0L)
        } else 0L
        val updated = s.copy(
            warmupDurationMs = (s.warmupDurationMs ?: 0L) + durationMs.coerceAtLeast(0L),
            warmupNotes = notes.trim().ifEmpty { s.warmupNotes },
            startedAt = if (hasProgress) s.startedAt else nowEpochMs,
            totalPausedMs = if (hasProgress) s.totalPausedMs + pauseDelta else 0L,
            pausedAt = null,
            status = SessionStatus.IN_PROGRESS,
            updatedAt = nowEpochMs,
        )
        workoutRepo.updateSession(updated)
    }

    suspend fun skipWarmup(
        sessionId: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ) {
        val details = workoutRepo.getSessionById(sessionId) ?: return
        val s = details.session
        val hasProgress = s.warmupDurationMs != null ||
            details.entries.any { e -> e.sets.any { it.isCompleted || it.isHalfCompleted } }
        val pauseDelta = if (hasProgress && s.status == SessionStatus.PAUSED && s.pausedAt != null) {
            (nowEpochMs - s.pausedAt).coerceAtLeast(0L)
        } else 0L
        val updated = s.copy(
            warmupDurationMs = if (hasProgress) s.warmupDurationMs else null,
            warmupNotes = if (hasProgress) s.warmupNotes else "",
            startedAt = if (hasProgress) s.startedAt else nowEpochMs,
            totalPausedMs = if (hasProgress) s.totalPausedMs + pauseDelta else 0L,
            pausedAt = null,
            status = SessionStatus.IN_PROGRESS,
            updatedAt = nowEpochMs,
        )
        workoutRepo.updateSession(updated)
    }

    suspend fun toggleSetCompletion(
        sessionId: String,
        entryId: String,
        setId: String,
        nowEpochMs: Long = System.currentTimeMillis(),
        forceCompleteOnly: Boolean = false,
    ): SetCompletionOutcome? {
        val details = workoutRepo.getSessionById(sessionId) ?: return null
        val entryIndex = details.entries.indexOfFirst { it.entry.id == entryId }
        if (entryIndex == -1) return null
        val entryWithSets = details.entries[entryIndex]
        val set = entryWithSets.sets.firstOrNull { it.id == setId } ?: return null
        val settings = settingsRepo.getSettings()

        val useHalfSet = entryWithSets.entry.unilateralSnapshot && settings.unilateralHalfSets

        if (set.isCompleted && forceCompleteOnly) {
            return SetCompletionOutcome(updatedSet = set, startRestSeconds = null, cancelActiveRest = false)
        }

        var nextSupersetEntryIndex: Int? = null
        val (nextSet, triggerRestSeconds, cancelRest) = when {
            set.isCompleted -> {
                // Undo completion
                Triple(set.copy(completedAt = null, firstHalfCompletedAt = null), null, true)
            }
            useHalfSet && !set.isHalfCompleted -> {
                // Empty -> First Half
                val skipWarmupHalfRest = set.setType == SetType.WARMUP &&
                    set.restOverrideSeconds == null &&
                    settings.warmupRestSeconds == 0
                val halfRest = if (settings.autoRestTimer && settings.unilateralHalfRestSeconds > 0 && !skipWarmupHalfRest) {
                    settings.unilateralHalfRestSeconds
                } else {
                    null
                }
                Triple(set.copy(firstHalfCompletedAt = nowEpochMs), halfRest, false)
            }
            else -> {
                // Complete full set (from empty or from first-half)
                val transition = SupersetLayout.resolveTransition(details.entries, entryIndex, set)
                nextSupersetEntryIndex = transition.nextEntryIndex
                val restSec = resolveRestSeconds(set, entryWithSets.entry, settings)
                val suppressForSuperset = transition.suppressRestTimer && set.restOverrideSeconds == null
                val startRest = if (settings.autoRestTimer && restSec > 0 && !suppressForSuperset) restSec else null
                Triple(set.copy(completedAt = nowEpochMs), startRest, false)
            }
        }

        workoutRepo.runInTransaction {
            val s = details.session
            if (s.status == SessionStatus.PAUSED) {
                val pauseDelta = if (s.pausedAt != null) (nowEpochMs - s.pausedAt).coerceAtLeast(0L) else 0L
                workoutRepo.updateSession(
                    s.copy(
                        status = SessionStatus.IN_PROGRESS,
                        pausedAt = null,
                        totalPausedMs = s.totalPausedMs + pauseDelta,
                        updatedAt = nowEpochMs,
                    )
                )
            }
            workoutRepo.upsertSet(nextSet)
        }
        return SetCompletionOutcome(
            updatedSet = nextSet,
            startRestSeconds = triggerRestSeconds,
            cancelActiveRest = cancelRest,
            nextEntryIndex = if (nextSet.isCompleted) nextSupersetEntryIndex else null,
        )
    }

    fun resolveRestSeconds(
        set: LoggedSet,
        entry: SessionEntry,
        settings: AppSettings,
    ): Int {
        set.restOverrideSeconds?.let { return it }
        if (set.setType == SetType.WARMUP && settings.warmupRestSeconds >= 0) {
            return settings.warmupRestSeconds
        }
        return entry.defaultRestSecondsSnapshot
            ?: settings.defaultRestSeconds
    }

    suspend fun updateSet(updated: LoggedSet) {
        workoutRepo.upsertSet(updated)
    }

    suspend fun clearSetCompletion(setId: String) {
        val current = workoutRepo.getSetById(setId) ?: return
        workoutRepo.upsertSet(
            current.copy(
                completedAt = null,
                firstHalfCompletedAt = null,
            )
        )
    }

    suspend fun addSet(entryId: String): LoggedSet? {
        val active = workoutRepo.getActiveSession() ?: return null
        val entryWithSets = active.entries.firstOrNull { it.entry.id == entryId } ?: return null
        val last = entryWithSets.sets.lastOrNull()
        val nextPos = entryWithSets.sets.size

        val newSet = if (last != null) {
            last.copy(
                id = UUID.randomUUID().toString(),
                position = nextPos,
                setType = SetType.WORKING,
                rpe = null,
                rir = null,
                completedAt = null,
                firstHalfCompletedAt = null,
                notes = "",
            )
        } else {
            LoggedSet(
                id = UUID.randomUUID().toString(),
                sessionEntryId = entryId,
                position = nextPos,
            )
        }
        workoutRepo.upsertSet(newSet)
        return newSet
    }

    suspend fun removeSet(entryId: String, setId: String) {
        val active = workoutRepo.getActiveSession() ?: return
        val entryWithSets = active.entries.firstOrNull { it.entry.id == entryId } ?: return
        val remaining = entryWithSets.sets
            .filterNot { it.id == setId }
            .mapIndexed { idx, s -> s.copy(position = idx) }
        workoutRepo.replaceEntryWithSets(entryWithSets.entry, remaining)
    }

    suspend fun reorderSet(entryId: String, fromIndex: Int, toIndex: Int) {
        val active = workoutRepo.getActiveSession() ?: return
        val entryWithSets = active.entries.firstOrNull { it.entry.id == entryId } ?: return
        val mutable = entryWithSets.sets.toMutableList()
        if (fromIndex !in mutable.indices || toIndex !in mutable.indices || fromIndex == toIndex) return
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        val reindexed = mutable.mapIndexed { idx, s -> s.copy(position = idx) }
        workoutRepo.upsertSets(reindexed)
    }

    suspend fun addExerciseToSession(
        sessionId: String,
        exerciseId: String,
    ): Int? {
        val details = workoutRepo.getSessionById(sessionId) ?: return null
        val exercise = exerciseRepo.getById(exerciseId) ?: return null
        val settings = settingsRepo.getSettings()
        val history = workoutRepo.getCompletedSessions()

        val pos = details.entries.size
        val entryWithSets = buildEntryFromExercise(
            sessionId = sessionId,
            position = pos,
            exercise = exercise,
            history = history,
            routineId = details.session.routineId,
            settings = settings,
        )
        workoutRepo.upsertEntry(entryWithSets.entry)
        workoutRepo.upsertSets(entryWithSets.sets)
        return pos
    }

    suspend fun removeEntry(sessionId: String, entryId: String) {
        val details = workoutRepo.getSessionById(sessionId) ?: return
        workoutRepo.deleteEntry(entryId)
        val filtered = details.entries.filterNot { it.entry.id == entryId }
        val cleanedGroups = SupersetLayout.cleanupSingletonGroups(filtered.map { it.entry.supersetGroup })
        val remaining = filtered.mapIndexed { idx, e ->
            e.entry.copy(position = idx, supersetGroup = cleanedGroups[idx])
        }
        workoutRepo.upsertEntries(remaining)
    }

    suspend fun toggleSupersetWithPrevious(sessionId: String, entryId: String) {
        val details = workoutRepo.getSessionById(sessionId) ?: return
        val index = details.entries.indexOfFirst { it.entry.id == entryId }
        if (index <= 0) return
        val rawGroups = details.entries.map { it.entry.supersetGroup }.toMutableList()
        val prevGroup = rawGroups[index - 1]
        val curGroup = rawGroups[index]
        if (!curGroup.isNullOrBlank() && curGroup == prevGroup) {
            rawGroups[index] = null
        } else {
            val targetGroup = prevGroup?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString().take(8)
            rawGroups[index - 1] = targetGroup
            rawGroups[index] = targetGroup
        }
        val cleaned = SupersetLayout.cleanupSingletonGroups(rawGroups)
        val changed = details.entries.mapIndexedNotNull { idx, item ->
            val nextGroup = cleaned[idx]
            if (item.entry.supersetGroup != nextGroup) item.entry.copy(supersetGroup = nextGroup) else null
        }
        if (changed.isNotEmpty()) {
            workoutRepo.upsertEntries(changed)
        }
    }

    suspend fun reorderEntries(sessionId: String, fromIndex: Int, toIndex: Int) {
        val details = workoutRepo.getSessionById(sessionId) ?: return
        val mutable = details.entries.toMutableList()
        if (fromIndex !in mutable.indices || toIndex !in mutable.indices || fromIndex == toIndex) return
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        val updated = mutable.mapIndexed { idx, e -> e.entry.copy(position = idx) }
        workoutRepo.upsertEntries(updated)
    }

    /**
     * Truthful exercise swap:
     * - If 0 completed sets: replaces the entry in-place with the replacement exercise.
     * - If >= 1 completed sets: preserves ALL completed sets on the original exercise entry,
     *   and inserts the replacement exercise immediately after (position + 1) for remaining sets!
     * Returns the new entry index to focus on.
     */
    suspend fun swapExerciseInSession(
        sessionId: String,
        entryId: String,
        replacementExerciseId: String,
    ): Int? {
        val details = workoutRepo.getSessionById(sessionId) ?: return null
        val entryIndex = details.entries.indexOfFirst { it.entry.id == entryId }
        if (entryIndex == -1) return null

        val targetEntryWithSets = details.entries[entryIndex]
        val replacement = exerciseRepo.getById(replacementExerciseId) ?: return null
        val settings = settingsRepo.getSettings()
        val history = workoutRepo.getCompletedSessions()

        val completedSets = targetEntryWithSets.sets.filter { it.isCompleted || it.isHalfCompleted }
        val inheritedGroup = targetEntryWithSets.entry.supersetGroup

        if (completedSets.isEmpty()) {
            // Unstarted exercise: clean in-place replacement
            val rebuilt = buildEntryFromExercise(
                sessionId = sessionId,
                position = targetEntryWithSets.entry.position,
                exercise = replacement,
                history = history,
                routineId = details.session.routineId,
                settings = settings,
                existingEntryId = targetEntryWithSets.entry.id,
                preservedNotes = targetEntryWithSets.entry.notes,
                preservedSupersetGroup = inheritedGroup,
            )
            workoutRepo.replaceEntryWithSets(rebuilt.entry, rebuilt.sets)
            return entryIndex
        } else {
            // Preserves completed or half-completed sets on original exercise, creates replacement entry right after
            val reindexedCompleted = completedSets.mapIndexed { idx, s -> s.copy(position = idx) }
            val insertPos = entryIndex + 1
            val shiftedAfter = details.entries
                .drop(insertPos)
                .mapIndexed { offset, e -> e.entry.copy(position = insertPos + 1 + offset) }
            val inserted = buildEntryFromExercise(
                sessionId = sessionId,
                position = insertPos,
                exercise = replacement,
                history = history,
                routineId = details.session.routineId,
                settings = settings,
                preservedSupersetGroup = inheritedGroup,
            )
            workoutRepo.runInTransaction {
                workoutRepo.replaceEntryWithSets(
                    targetEntryWithSets.entry.copy(supersetGroup = null),
                    reindexedCompleted,
                )
                if (shiftedAfter.isNotEmpty()) {
                    workoutRepo.upsertEntries(shiftedAfter)
                }
                workoutRepo.upsertEntry(inserted.entry)
                workoutRepo.upsertSets(inserted.sets)
            }
            return insertPos
        }
    }

    suspend fun updateEntryNotes(sessionId: String, entryId: String, notes: String) {
        val details = workoutRepo.getSessionById(sessionId) ?: return
        val entry = details.entries.firstOrNull { it.entry.id == entryId }?.entry ?: return
        workoutRepo.upsertEntry(entry.copy(notes = notes))
    }

    suspend fun updateSessionNotes(sessionId: String, notes: String) {
        val details = workoutRepo.getSessionById(sessionId) ?: return
        workoutRepo.updateSession(
            details.session.copy(
                notes = notes,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun pauseWorkout(
        sessionId: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ) {
        val details = workoutRepo.getSessionById(sessionId) ?: return
        if (details.session.status != SessionStatus.IN_PROGRESS) return
        workoutRepo.updateSession(
            details.session.copy(
                status = SessionStatus.PAUSED,
                pausedAt = nowEpochMs,
                updatedAt = nowEpochMs,
            )
        )
    }

    suspend fun resumeWorkout(
        sessionId: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ) {
        val details = workoutRepo.getSessionById(sessionId) ?: return
        val s = details.session
        if (s.status != SessionStatus.PAUSED) return
        val pausedDelta = if (s.pausedAt != null) (nowEpochMs - s.pausedAt).coerceAtLeast(0L) else 0L
        workoutRepo.updateSession(
            s.copy(
                status = SessionStatus.IN_PROGRESS,
                pausedAt = null,
                totalPausedMs = s.totalPausedMs + pausedDelta,
                updatedAt = nowEpochMs,
            )
        )
    }

    suspend fun finishWorkout(
        sessionId: String,
        notes: String? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): WorkoutSessionWithDetails? {
        val details = workoutRepo.getSessionById(sessionId) ?: return null
        val s = details.session
        val finalPauseDelta = if (s.status == SessionStatus.PAUSED && s.pausedAt != null) {
            (nowEpochMs - s.pausedAt).coerceAtLeast(0L)
        } else {
            0L
        }
        val finalized = s.copy(
            status = SessionStatus.COMPLETED,
            endedAt = nowEpochMs,
            pausedAt = null,
            totalPausedMs = s.totalPausedMs + finalPauseDelta,
            notes = notes ?: s.notes,
            updatedAt = nowEpochMs,
        )
        workoutRepo.updateSession(finalized)
        return workoutRepo.getSessionById(sessionId)
    }

    suspend fun recordCooldown(
        sessionId: String,
        durationMs: Long,
        notes: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ) {
        val details = workoutRepo.getSessionById(sessionId) ?: return
        workoutRepo.updateSession(
            details.session.copy(
                cooldownDurationMs = durationMs.coerceAtLeast(0L),
                cooldownNotes = notes.trim(),
                updatedAt = nowEpochMs,
            )
        )
    }

    suspend fun discardWorkout(sessionId: String) {
        workoutRepo.deleteSession(sessionId)
    }

    private fun buildEntryFromPrescription(
        sessionId: String,
        position: Int,
        exercise: Exercise,
        prescription: RoutineExercise,
        history: List<WorkoutSessionWithDetails>,
        routineId: String?,
        mesocycleId: String? = null,
        settings: AppSettings,
        weightTransform: ((Double) -> Double)? = null,
    ): SessionEntryWithSets {
        val entryId = UUID.randomUUID().toString()
        val defaultRest = prescription.restSeconds ?: exercise.defaultRestSeconds
        val effectiveTransform: ((Double) -> Double)? = if (weightTransform != null && exercise.kind.allowsOptionalWeight) {
            adaptWeightTransform(weightTransform, exercise)
        } else {
            null
        }
        val transformedSummaryWeight = prescription.targetWeightKg?.let { base ->
            if (effectiveTransform != null) {
                roundWeightForTarget(effectiveTransform(base), allowNegative = exercise.kind.usesBodyweight)
            } else base
        }
        val setCount = max(1, prescription.targetSets)
        val slotTargets = (0 until setCount).map { slot ->
            val rawTarget = prescription.setTargets.getOrNull(slot) ?: SetTarget(
                weightKg = prescription.targetWeightKg,
                reps = prescription.targetReps,
                repsMax = prescription.targetRepsMax,
                timeSeconds = prescription.targetTimeSeconds,
                distanceMeters = prescription.targetDistanceMeters,
                rir = prescription.targetRir,
                rirMax = prescription.targetRirMax,
            )
            if (effectiveTransform != null && rawTarget.weightKg != null) {
                rawTarget.copy(
                    weightKg = roundWeightForTarget(
                        effectiveTransform(rawTarget.weightKg),
                        allowNegative = exercise.kind.usesBodyweight,
                    )
                )
            } else {
                rawTarget
            }
        }
        val summary = buildTargetSummary(
            sets = prescription.targetSets,
            weightKg = transformedSummaryWeight,
            reps = prescription.targetReps,
            repsMax = prescription.targetRepsMax,
            timeSeconds = prescription.targetTimeSeconds,
            distanceMeters = prescription.targetDistanceMeters,
            rir = prescription.targetRir,
            rirMax = prescription.targetRirMax,
            settings = settings,
            setTargets = if (prescription.setTargets.isNotEmpty()) slotTargets else emptyList(),
        )
        val entry = SessionEntry(
            id = entryId,
            sessionId = sessionId,
            exerciseId = exercise.id,
            position = position,
            exerciseNameSnapshot = exercise.name,
            exerciseKindSnapshot = exercise.kind,
            unilateralSnapshot = exercise.unilateral,
            weightCountModeSnapshot = exercise.weightCountMode,
            weightIncludesBarSnapshot = exercise.weightIncludesBar,
            barWeightKgSnapshot = exercise.customBarWeightKg,
            defaultRestSecondsSnapshot = defaultRest,
            targetSummarySnapshot = summary,
            supersetGroup = prescription.supersetGroup,
            notes = prescription.notes,
        )
        val baselineHistory = if (mesocycleId != null && effectiveTransform != null) {
            history.filter { s ->
                s.session.mesocycleId != mesocycleId || (s.session.mesoWeekIndex ?: 0) == 0
            }
        } else {
            history
        }
        val sets = slotTargets.mapIndexed { slot, slotTarget ->
            seedSetForSlot(
                entryId = entryId,
                slotIndex = slot,
                exerciseId = exercise.id,
                target = slotTarget,
                defaultRestSeconds = defaultRest,
                history = baselineHistory,
                routineId = routineId,
                preferTargetWeight = effectiveTransform != null && slotTarget.weightKg != null,
                weightTransform = effectiveTransform,
                allowNegativeWeight = exercise.kind.usesBodyweight,
            )
        }
        return SessionEntryWithSets(entry = entry, sets = sets)
    }

    private fun buildEntryFromExercise(
        sessionId: String,
        position: Int,
        exercise: Exercise,
        history: List<WorkoutSessionWithDetails>,
        routineId: String?,
        settings: AppSettings,
        existingEntryId: String = UUID.randomUUID().toString(),
        preservedNotes: String = "",
        preservedSupersetGroup: String? = null,
    ): SessionEntryWithSets {
        val setCount = max(1, exercise.defaultSets ?: 3)
        val summary = buildTargetSummary(
            sets = setCount,
            weightKg = exercise.defaultWeightKg,
            reps = exercise.defaultReps,
            repsMax = exercise.defaultRepsMax,
            timeSeconds = exercise.defaultTimeSeconds,
            distanceMeters = exercise.defaultDistanceMeters,
            rir = exercise.defaultRir,
            rirMax = exercise.defaultRirMax,
            settings = settings,
        )
        val entry = SessionEntry(
            id = existingEntryId,
            sessionId = sessionId,
            exerciseId = exercise.id,
            position = position,
            exerciseNameSnapshot = exercise.name,
            exerciseKindSnapshot = exercise.kind,
            unilateralSnapshot = exercise.unilateral,
            weightCountModeSnapshot = exercise.weightCountMode,
            weightIncludesBarSnapshot = exercise.weightIncludesBar,
            barWeightKgSnapshot = exercise.customBarWeightKg,
            defaultRestSecondsSnapshot = exercise.defaultRestSeconds,
            targetSummarySnapshot = summary,
            supersetGroup = preservedSupersetGroup,
            notes = preservedNotes,
        )
        val sets = (0 until setCount).map { slot ->
            val slotTarget = exercise.defaultSetTargets.getOrNull(slot) ?: SetTarget(
                weightKg = exercise.defaultWeightKg,
                reps = exercise.defaultReps,
                repsMax = exercise.defaultRepsMax,
                timeSeconds = exercise.defaultTimeSeconds,
                distanceMeters = exercise.defaultDistanceMeters,
                rir = exercise.defaultRir,
                rirMax = exercise.defaultRirMax,
            )
            seedSetForSlot(
                entryId = existingEntryId,
                slotIndex = slot,
                exerciseId = exercise.id,
                target = slotTarget,
                defaultRestSeconds = exercise.defaultRestSeconds,
                history = history,
                routineId = routineId,
            )
        }
        return SessionEntryWithSets(entry = entry, sets = sets)
    }

    private fun adaptWeightTransform(
        baseTransform: (Double) -> Double,
        exercise: Exercise,
    ): (Double) -> Double {
        val diffCheck = baseTransform(10.0) - baseTransform(0.0)
        val isPureAdditive = kotlin.math.abs(diffCheck - 10.0) < 1e-6
        val addDelta = if (isPureAdditive) baseTransform(0.0) else 0.0
        return { baseKg ->
            when {
                exercise.kind.usesBodyweight && baseKg <= 0.0 -> baseKg
                isPureAdditive && exercise.weightCountMode == WeightCountMode.PER_SIDE ->
                    baseKg + (addDelta / 2.0)
                else -> baseTransform(baseKg)
            }
        }
    }

    private fun roundWeightForTarget(kg: Double, allowNegative: Boolean = false): Double {
        val clamped = if (allowNegative) kg else kg.coerceAtLeast(0.0)
        return kotlin.math.round(clamped * 10.0) / 10.0
    }

    private fun seedSetForSlot(
        entryId: String,
        slotIndex: Int,
        exerciseId: String,
        target: SetTarget,
        defaultRestSeconds: Int?,
        history: List<WorkoutSessionWithDetails>,
        routineId: String?,
        preferTargetWeight: Boolean = false,
        weightTransform: ((Double) -> Double)? = null,
        allowNegativeWeight: Boolean = false,
    ): LoggedSet {
        val prev = StatsEngine.lastSetForSlot(
            completedSessions = history,
            exerciseId = exerciseId,
            slotIndex = slotIndex,
            preferredRoutineId = routineId,
        )
        val resolvedWeight = when {
            preferTargetWeight -> target.weightKg
            weightTransform != null && prev?.weightKg != null ->
                roundWeightForTarget(weightTransform(prev.weightKg), allowNegative = allowNegativeWeight)
            else -> prev?.weightKg ?: target.weightKg
        }
        val resolvedRightWeight = if (prev?.hasSplitSides == true) {
            when {
                preferTargetWeight -> target.weightKg
                weightTransform != null && prev.rightWeightKg != null ->
                    roundWeightForTarget(weightTransform(prev.rightWeightKg), allowNegative = allowNegativeWeight)
                else -> prev.rightWeightKg
            }
        } else {
            null
        }
        val resolvedRightReps = if (prev?.hasSplitSides == true) prev.rightReps else null
        return LoggedSet(
            id = UUID.randomUUID().toString(),
            sessionEntryId = entryId,
            position = slotIndex,
            setType = SetType.WORKING,
            side = Side.BOTH,
            weightKg = resolvedWeight,
            reps = prev?.reps ?: target.reps,
            rightWeightKg = resolvedRightWeight,
            rightReps = resolvedRightReps,
            timeSeconds = prev?.timeSeconds ?: target.timeSeconds,
            distanceMeters = prev?.distanceMeters ?: target.distanceMeters,
            targetWeightKg = target.weightKg,
            targetReps = target.reps,
            targetRepsMax = target.repsMax,
            targetTimeSeconds = target.timeSeconds,
            targetDistanceMeters = target.distanceMeters,
            targetRir = target.rir,
            targetRirMax = target.rirMax,
            restOverrideSeconds = null,
        )
    }

    private fun buildTargetSummary(
        sets: Int,
        weightKg: Double?,
        reps: Int?,
        repsMax: Int?,
        timeSeconds: Int?,
        distanceMeters: Double?,
        rir: Int?,
        rirMax: Int?,
        settings: AppSettings,
        setTargets: List<SetTarget> = emptyList(),
    ): String {
        val parts = mutableListOf<String>()
        parts += "$sets sets"
        if (setTargets.isNotEmpty()) {
            val minR = setTargets.mapNotNull { it.reps }.minOrNull()
            val maxR = setTargets.mapNotNull { it.repsMax ?: it.reps }.maxOrNull()
            val repsText = formatRange(minR, maxR)
            if (repsText.isNotEmpty()) parts += "$repsText reps"

            val weights = setTargets.mapNotNull { it.weightKg }
            val minW = weights.minOrNull()
            val maxW = weights.maxOrNull()
            if (minW != null && maxW != null) {
                parts += if (kotlin.math.abs(maxW - minW) < 0.05) {
                    UnitConverter.formatWeight(minW, settings.weightUnit)
                } else {
                    "${UnitConverter.formatWeight(minW, settings.weightUnit, includeUnit = false)}–${UnitConverter.formatWeight(maxW, settings.weightUnit)}"
                }
            }

            val times = setTargets.mapNotNull { it.timeSeconds }
            val minT = times.minOrNull()
            val maxT = times.maxOrNull()
            if (minT != null && maxT != null) {
                parts += if (minT == maxT) "${minT}s" else "${minT}–${maxT}s"
            }

            val dists = setTargets.mapNotNull { it.distanceMeters }
            val minD = dists.minOrNull()
            val maxD = dists.maxOrNull()
            if (minD != null && maxD != null) {
                parts += if (kotlin.math.abs(maxD - minD) < 0.05) {
                    UnitConverter.formatDistanceMeters(minD)
                } else {
                    "${UnitConverter.formatDistanceMeters(minD)}–${UnitConverter.formatDistanceMeters(maxD)}"
                }
            }

            val minRir = setTargets.mapNotNull { it.rir }.minOrNull()
            val maxRir = setTargets.mapNotNull { it.rirMax ?: it.rir }.maxOrNull()
            val rirText = formatRange(minRir, maxRir)
            if (rirText.isNotEmpty()) parts += "RIR $rirText"
        } else {
            val repsText = formatRange(reps, repsMax)
            if (repsText.isNotEmpty()) parts += "$repsText reps"
            if (weightKg != null) parts += UnitConverter.formatWeight(weightKg, settings.weightUnit)
            if (timeSeconds != null) parts += "${timeSeconds}s"
            if (distanceMeters != null) parts += UnitConverter.formatDistanceMeters(distanceMeters)
            val rirText = formatRange(rir, rirMax)
            if (rirText.isNotEmpty()) parts += "RIR $rirText"
        }
        return parts.joinToString(" · ")
    }
}
