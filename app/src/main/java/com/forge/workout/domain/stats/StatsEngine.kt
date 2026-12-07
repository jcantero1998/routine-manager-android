package com.forge.workout.domain.stats

import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class BestMetric(val label: String) {
    E1RM("Est. 1RM"),
    WEIGHT("Weight"),
    REPS("Reps"),
    TIME("Duration"),
    DISTANCE("Distance"),
    VOLUME("Set Volume"),
}

data class WeightNormalization(
    val weightCountMode: WeightCountMode = WeightCountMode.TOTAL,
    val weightIncludesBar: Boolean = true,
    val usesBar: Boolean = false,
    val unilateral: Boolean = false,
    val barKg: Double = 20.0,
    val bodyweightKg: Double? = null,
    val isAssisted: Boolean = false,
)

data class BestRecord(
    val value: Double,
    val set: LoggedSet,
    val sessionId: String,
    val sessionDate: Long,
)

data class PrClass(
    val metric: BestMetric,
    val setFilter: ((LoggedSet) -> Boolean)? = null,
)

data class PrAchievement(
    val exerciseId: String,
    val exerciseName: String,
    val exerciseKind: ExerciseKind,
    val sessionId: String,
    val date: Long,
    val metric: BestMetric,
    val value: Double,
    val previousValue: Double?,
)

data class SeriesPoint(
    val sessionId: String,
    val date: Long,
    val value: Double,
)

data class DayActivity(
    val date: LocalDate,
    val sessionCount: Int,
    val totalVolumeKg: Double,
    val sessionIds: List<String>,
)

data class MonthlySummary(
    val sessionCount: Int,
    val activeDays: Int,
    val totalVolumeKg: Double,
    val avgDurationMs: Long,
)

data class MonthCell(
    val date: LocalDate,
    val inMonth: Boolean,
    val isToday: Boolean,
)

object StatsEngine {

    const val STANDARD_BAR_KG = 20.0
    const val MAX_EPLEY_REPS = 20

    fun isBodyweightContributionActive(
        kind: ExerciseKind,
        settings: AppSettings,
        latestBodyweightKg: Double?,
    ): Boolean {
        if (!settings.showEffectiveWeight) return false
        val bw = latestBodyweightKg ?: return false
        if (bw <= 0.0) return false
        return when (kind) {
            ExerciseKind.BODYWEIGHT_REPS -> settings.includeBodyweightInE1rm
            ExerciseKind.ASSISTED_REPS -> true
            else -> false
        }
    }

    fun isLowerBetter(
        kind: ExerciseKind?,
        metric: BestMetric,
        bodyweightContributionActive: Boolean,
    ): Boolean = kind == ExerciseKind.ASSISTED_REPS && metric == BestMetric.WEIGHT && !bodyweightContributionActive

    fun normalizationForExercise(
        exercise: Exercise?,
        settings: AppSettings,
        latestBodyweightKg: Double?,
    ): WeightNormalization? {
        if (!settings.showEffectiveWeight || exercise == null) return null
        val bw = if (isBodyweightContributionActive(exercise.kind, settings, latestBodyweightKg)) {
            latestBodyweightKg
        } else {
            null
        }
        return WeightNormalization(
            weightCountMode = exercise.weightCountMode,
            weightIncludesBar = exercise.weightIncludesBar,
            usesBar = exercise.usesBar,
            unilateral = exercise.unilateral,
            barKg = exercise.customBarWeightKg ?: settings.defaultBarbellKg,
            bodyweightKg = bw,
            isAssisted = exercise.kind.isAssisted,
        )
    }

    fun normalizationForEntry(
        entry: SessionEntryWithSets,
        exercisesById: Map<String, Exercise>,
        settings: AppSettings,
        latestBodyweightKg: Double?,
    ): WeightNormalization? {
        if (!settings.showEffectiveWeight) return null
        val catalogExercise = exercisesById[entry.entry.exerciseId]
        val usesBar = catalogExercise?.usesBar
            ?: (entry.entry.barWeightKgSnapshot != null || !entry.entry.weightIncludesBarSnapshot)
        val kind = entry.entry.effectiveKind
        val bw = if (isBodyweightContributionActive(kind, settings, latestBodyweightKg)) {
            latestBodyweightKg
        } else {
            null
        }
        return WeightNormalization(
            weightCountMode = entry.entry.weightCountModeSnapshot,
            weightIncludesBar = entry.entry.weightIncludesBarSnapshot,
            usesBar = usesBar,
            unilateral = entry.entry.unilateralSnapshot,
            barKg = entry.entry.barWeightKgSnapshot ?: settings.defaultBarbellKg,
            bodyweightKg = bw,
            isAssisted = kind.isAssisted,
        )
    }

    fun effectiveWeightKg(weightKg: Double, norm: WeightNormalization?): Double {
        if (norm == null || !weightKg.isFinite() || weightKg <= 0.0) return weightKg
        var out = weightKg
        if (norm.weightCountMode == WeightCountMode.PER_SIDE && !norm.unilateral) {
            out *= 2.0
        }
        if (!norm.weightIncludesBar && norm.usesBar) {
            out += norm.barKg
        }
        return out
    }

    fun inputWeightForCalc(set: LoggedSet, norm: WeightNormalization?): Double? {
        return effectiveSideWeightKg(set.weightKg, norm)
    }

    private fun effectiveSideWeightKg(rawWeightKg: Double?, norm: WeightNormalization?): Double? {
        val bw = norm?.bodyweightKg
        if (norm?.isAssisted == true) {
            if (bw != null && bw > 0.0) {
                return (bw - (rawWeightKg ?: 0.0).coerceAtLeast(0.0)).coerceAtLeast(0.0)
            }
            return rawWeightKg
        }
        if (bw != null && bw > 0.0) {
            return (bw + (rawWeightKg ?: 0.0)).coerceAtLeast(0.0)
        }
        val raw = rawWeightKg ?: return null
        return effectiveWeightKg(raw, norm)
    }

    fun epleyE1rm(weightKg: Double, reps: Int): Double? {
        if (!weightKg.isFinite() || weightKg <= 0.0 || reps <= 0 || reps > MAX_EPLEY_REPS) {
            return null
        }
        return if (reps == 1) weightKg else weightKg * (1.0 + reps / 30.0)
    }

    fun e1rmOfSet(set: LoggedSet, norm: WeightNormalization? = null): Double? {
        if (set.hasSplitSides) {
            val left = effectiveSideWeightKg(set.weightKg, norm)?.let { w ->
                set.reps?.let { r -> epleyE1rm(w, r) }
            }
            val right = effectiveSideWeightKg(set.resolvedRightWeightKg(), norm)?.let { w ->
                set.resolvedRightReps()?.let { r -> epleyE1rm(w, r) }
            }
            return listOfNotNull(left, right).maxOrNull()
        }
        val reps = set.reps ?: return null
        val w = inputWeightForCalc(set, norm) ?: return null
        return epleyE1rm(w, reps)
    }

    fun defaultBestMetric(
        kind: ExerciseKind,
        bodyweightContributionActive: Boolean = false,
    ): BestMetric = when (kind) {
        ExerciseKind.WEIGHT_REPS,
        ExerciseKind.REST_PAUSE,
        ExerciseKind.TEMPO -> BestMetric.E1RM
        ExerciseKind.WEIGHT_TIME -> BestMetric.WEIGHT
        ExerciseKind.WEIGHT_REPS_TIME_DISTANCE -> BestMetric.TIME
        ExerciseKind.BODYWEIGHT_REPS -> if (bodyweightContributionActive) BestMetric.E1RM else BestMetric.REPS
        ExerciseKind.ASSISTED_REPS -> if (bodyweightContributionActive) BestMetric.E1RM else BestMetric.WEIGHT
        ExerciseKind.TIME,
        ExerciseKind.BODYWEIGHT_TIME,
        ExerciseKind.TABATA,
        ExerciseKind.ISOMETRIC_HOLD -> BestMetric.TIME
        ExerciseKind.EMOM,
        ExerciseKind.AMRAP -> BestMetric.REPS
        ExerciseKind.DISTANCE -> BestMetric.DISTANCE
    }

    fun availableMetricsFor(
        kind: ExerciseKind,
        bodyweightContributionActive: Boolean = false,
    ): List<BestMetric> = when (kind) {
        ExerciseKind.WEIGHT_REPS,
        ExerciseKind.REST_PAUSE,
        ExerciseKind.TEMPO -> listOf(BestMetric.E1RM, BestMetric.WEIGHT, BestMetric.REPS, BestMetric.VOLUME)
        ExerciseKind.WEIGHT_TIME -> listOf(BestMetric.WEIGHT, BestMetric.TIME)
        ExerciseKind.WEIGHT_REPS_TIME_DISTANCE -> listOf(
            BestMetric.TIME, BestMetric.WEIGHT, BestMetric.REPS, BestMetric.DISTANCE, BestMetric.VOLUME
        )
        ExerciseKind.BODYWEIGHT_REPS -> if (bodyweightContributionActive) {
            listOf(BestMetric.E1RM, BestMetric.WEIGHT, BestMetric.REPS, BestMetric.VOLUME)
        } else {
            listOf(BestMetric.REPS, BestMetric.WEIGHT)
        }
        ExerciseKind.ASSISTED_REPS -> if (bodyweightContributionActive) {
            listOf(BestMetric.E1RM, BestMetric.WEIGHT, BestMetric.REPS, BestMetric.VOLUME)
        } else {
            listOf(BestMetric.WEIGHT, BestMetric.REPS)
        }
        ExerciseKind.TIME -> listOf(BestMetric.TIME)
        ExerciseKind.BODYWEIGHT_TIME,
        ExerciseKind.ISOMETRIC_HOLD -> listOf(BestMetric.TIME, BestMetric.WEIGHT)
        ExerciseKind.TABATA -> listOf(BestMetric.TIME, BestMetric.REPS)
        ExerciseKind.EMOM,
        ExerciseKind.AMRAP -> listOf(BestMetric.REPS, BestMetric.TIME, BestMetric.WEIGHT)
        ExerciseKind.DISTANCE -> listOf(BestMetric.DISTANCE)
    }

    fun isBodyweightSet(set: LoggedSet): Boolean = if (set.hasSplitSides) {
        (set.weightKg == null || set.weightKg <= 0.0) &&
            (set.rightWeightKg == null || set.rightWeightKg <= 0.0)
    } else {
        set.weightKg == null || set.weightKg <= 0.0
    }

    fun prClassesFor(
        kind: ExerciseKind,
        bodyweightContributionActive: Boolean = false,
    ): List<PrClass> = when (kind) {
        ExerciseKind.WEIGHT_REPS -> listOf(
            PrClass(metric = BestMetric.REPS, setFilter = ::isBodyweightSet),
            PrClass(metric = BestMetric.E1RM),
        )
        ExerciseKind.REST_PAUSE,
        ExerciseKind.TEMPO -> listOf(
            PrClass(metric = BestMetric.REPS, setFilter = ::isBodyweightSet),
            PrClass(metric = BestMetric.E1RM),
        )
        ExerciseKind.BODYWEIGHT_REPS -> listOf(
            PrClass(metric = if (bodyweightContributionActive) BestMetric.E1RM else BestMetric.REPS)
        )
        ExerciseKind.ASSISTED_REPS -> listOf(
            PrClass(metric = if (bodyweightContributionActive) BestMetric.E1RM else BestMetric.WEIGHT)
        )
        else -> listOf(PrClass(metric = defaultBestMetric(kind, bodyweightContributionActive)))
    }

    fun prClassForSet(
        set: LoggedSet,
        kind: ExerciseKind,
        bodyweightContributionActive: Boolean = false,
    ): PrClass {
        val classes = prClassesFor(kind, bodyweightContributionActive)
        return classes.firstOrNull { it.setFilter == null || it.setFilter.invoke(set) }
            ?: classes.last()
    }

    private fun volumeSideMultiplier(set: LoggedSet, norm: WeightNormalization?): Double =
        if (
            norm != null &&
            norm.unilateral &&
            norm.weightCountMode == WeightCountMode.PER_SIDE &&
            set.side == Side.BOTH
        ) {
            2.0
        } else {
            1.0
        }

    private fun splitVolumeKg(set: LoggedSet, norm: WeightNormalization?): Double {
        val leftW = effectiveSideWeightKg(set.weightKg, norm)
        val leftR = set.reps
        val leftVol = if (leftW != null && leftW > 0.0 && leftR != null && leftR > 0) leftW * leftR else 0.0
        val rightW = effectiveSideWeightKg(set.resolvedRightWeightKg(), norm)
        val rightR = set.resolvedRightReps()
        val rightVol = if (rightW != null && rightW > 0.0 && rightR != null && rightR > 0) rightW * rightR else 0.0
        return leftVol + rightVol
    }

    fun scoreSet(
        set: LoggedSet,
        metric: BestMetric,
        norm: WeightNormalization? = null,
    ): Double? = when (metric) {
        BestMetric.E1RM -> e1rmOfSet(set, norm)
        BestMetric.WEIGHT -> if (set.hasSplitSides) {
            listOfNotNull(
                effectiveSideWeightKg(set.weightKg, norm),
                effectiveSideWeightKg(set.resolvedRightWeightKg(), norm),
            ).maxOrNull()
        } else {
            inputWeightForCalc(set, norm)
        }
        BestMetric.REPS -> if (set.hasSplitSides) {
            listOfNotNull(set.reps, set.resolvedRightReps()).maxOrNull()?.toDouble()
        } else {
            set.reps?.toDouble()
        }
        BestMetric.TIME -> set.timeSeconds?.toDouble()
        BestMetric.DISTANCE -> set.distanceMeters
        BestMetric.VOLUME -> if (norm?.isAssisted == true && norm.bodyweightKg == null) {
            null
        } else if (set.hasSplitSides) {
            splitVolumeKg(set, norm).takeIf { it > 0.0 }
        } else {
            val reps = set.reps
            val w = inputWeightForCalc(set, norm)
            if (reps != null && reps > 0 && w != null && w > 0.0) w * reps * volumeSideMultiplier(set, norm) else null
        }
    }

    fun volumeOfSet(set: LoggedSet, norm: WeightNormalization? = null): Double {
        if (!set.isCompleted || !set.setType.countsForStats) return 0.0
        if (norm?.isAssisted == true && norm.bodyweightKg == null) return 0.0
        if (set.hasSplitSides) return splitVolumeKg(set, norm)
        val reps = set.reps ?: return 0.0
        if (reps <= 0) return 0.0
        val w = inputWeightForCalc(set, norm) ?: return 0.0
        if (w <= 0.0) return 0.0
        return w * reps * volumeSideMultiplier(set, norm)
    }

    fun volumeOfEntry(entry: SessionEntryWithSets, norm: WeightNormalization? = null): Double {
        val kind = entry.entry.effectiveKind
        if (kind == ExerciseKind.AMRAP) return 0.0
        if (kind.isAssisted && (norm == null || norm.bodyweightKg == null)) return 0.0
        return entry.sets.sumOf { volumeOfSet(it, norm) }
    }

    fun volumeOfSession(
        session: WorkoutSessionWithDetails,
        normForEntry: (SessionEntryWithSets) -> WeightNormalization? = { null },
    ): Double {
        return session.entries.sumOf { entry ->
            volumeOfEntry(entry, normForEntry(entry))
        }
    }

    fun bestRecord(
        sessions: List<WorkoutSessionWithDetails>,
        exerciseId: String,
        metric: BestMetric,
        setFilter: ((LoggedSet) -> Boolean)? = null,
        norm: WeightNormalization? = null,
        normForEntry: ((SessionEntryWithSets) -> WeightNormalization?)? = null,
        lowerIsBetter: Boolean = false,
    ): BestRecord? {
        var best: BestRecord? = null
        for (session in sessions) {
            for (entry in session.entries) {
                if (entry.entry.exerciseId != exerciseId) continue
                val entryNorm = normForEntry?.invoke(entry) ?: norm
                for (set in entry.sets) {
                    if (!set.isCompleted || !set.setType.countsForStats) continue
                    if (setFilter != null && !setFilter(set)) continue
                    val score = scoreSet(set, metric, entryNorm) ?: continue
                    if (lowerIsBetter) {
                        if (score < 0.0) continue
                        if (best == null || score < best.value) {
                            best = BestRecord(
                                value = score,
                                set = set,
                                sessionId = session.session.id,
                                sessionDate = session.session.startedAt,
                            )
                        }
                    } else {
                        if (score <= 0.0) continue
                        if (best == null || score > best.value) {
                            best = BestRecord(
                                value = score,
                                set = set,
                                sessionId = session.session.id,
                                sessionDate = session.session.startedAt,
                            )
                        }
                    }
                }
            }
        }
        return best
    }

    fun isPotentialPR(
        candidateSet: LoggedSet,
        previousCompletedSessions: List<WorkoutSessionWithDetails>,
        exerciseId: String,
        kind: ExerciseKind,
        bodyweightContributionActive: Boolean = false,
        norm: WeightNormalization? = null,
    ): Boolean {
        if (!candidateSet.setType.countsForStats) return false
        if (kind == ExerciseKind.TABATA) return false
        val prClass = prClassForSet(candidateSet, kind, bodyweightContributionActive)
        val lowerIsBetter = isLowerBetter(kind, prClass.metric, bodyweightContributionActive)
        val score = scoreSet(candidateSet, prClass.metric, norm) ?: return false
        if (if (lowerIsBetter) score < 0.0 else score <= 0.0) return false
        val effectiveFilter: ((LoggedSet) -> Boolean)? = if (
            kind == ExerciseKind.AMRAP && prClass.metric == BestMetric.REPS && candidateSet.timeSeconds != null
        ) {
            val dur = candidateSet.timeSeconds
            val baseFilter = prClass.setFilter
            { s -> (baseFilter == null || baseFilter(s)) && s.timeSeconds == dur }
        } else {
            prClass.setFilter
        }
        val prevBest = bestRecord(
            sessions = previousCompletedSessions,
            exerciseId = exerciseId,
            metric = prClass.metric,
            setFilter = effectiveFilter,
            norm = norm,
            lowerIsBetter = lowerIsBetter,
        )
        return prevBest == null || if (lowerIsBetter) score < prevBest.value else score > prevBest.value
    }

    fun wasPrAt(
        set: LoggedSet,
        referenceSessionId: String,
        allCompletedSessions: List<WorkoutSessionWithDetails>,
        exerciseId: String,
        kind: ExerciseKind,
        bodyweightContributionActive: Boolean = false,
        norm: WeightNormalization? = null,
    ): Boolean {
        if (!set.isCompleted || !set.setType.countsForStats) return false
        if (kind == ExerciseKind.TABATA) return false
        val ref = allCompletedSessions.firstOrNull { it.session.id == referenceSessionId } ?: return false
        val prClass = prClassForSet(set, kind, bodyweightContributionActive)
        val lowerIsBetter = isLowerBetter(kind, prClass.metric, bodyweightContributionActive)
        val score = scoreSet(set, prClass.metric, norm) ?: return false
        if (if (lowerIsBetter) score < 0.0 else score <= 0.0) return false
        val earlierSessions = allCompletedSessions.filter {
            it.session.id != referenceSessionId &&
                it.session.status == SessionStatus.COMPLETED &&
                it.session.startedAt < ref.session.startedAt
        }
        val effectiveFilter: ((LoggedSet) -> Boolean)? = if (
            kind == ExerciseKind.AMRAP && prClass.metric == BestMetric.REPS && set.timeSeconds != null
        ) {
            val dur = set.timeSeconds
            val baseFilter = prClass.setFilter
            { s -> (baseFilter == null || baseFilter(s)) && s.timeSeconds == dur }
        } else {
            prClass.setFilter
        }
        val prevBest = bestRecord(
            sessions = earlierSessions,
            exerciseId = exerciseId,
            metric = prClass.metric,
            setFilter = effectiveFilter,
            norm = norm,
            lowerIsBetter = lowerIsBetter,
        )
        return prevBest == null || if (lowerIsBetter) score < prevBest.value else score > prevBest.value
    }

    /**
     * Entry-granular PR count for a single completed session relative to strictly earlier sessions.
     */
    fun prCountInSession(
        target: WorkoutSessionWithDetails,
        allCompletedSessions: List<WorkoutSessionWithDetails>,
        exercisesById: Map<String, Exercise>,
        settings: AppSettings,
        latestBodyweightKg: Double?,
    ): Int {
        return prsAchievedInSession(
            target = target,
            allCompletedSessions = allCompletedSessions,
            exercisesById = exercisesById,
            settings = settings,
            latestBodyweightKg = latestBodyweightKg,
        ).size
    }

    fun prsAchievedInSession(
        target: WorkoutSessionWithDetails,
        allCompletedSessions: List<WorkoutSessionWithDetails>,
        exercisesById: Map<String, Exercise>,
        settings: AppSettings,
        latestBodyweightKg: Double?,
    ): List<PrAchievement> {
        val earlier = allCompletedSessions.filter {
            it.session.id != target.session.id &&
                it.session.status == SessionStatus.COMPLETED &&
                it.session.startedAt < target.session.startedAt
        }
        val achievements = mutableListOf<PrAchievement>()
        for (entry in target.entries) {
            val kind = entry.entry.effectiveKind
            if (kind == ExerciseKind.TABATA) continue
            val bwActive = isBodyweightContributionActive(kind, settings, latestBodyweightKg)
            val norm = normalizationForEntry(entry, exercisesById, settings, latestBodyweightKg)
            val classes = prClassesFor(kind, bwActive)

            var wonForEntry = false
            for (cls in classes) {
                if (wonForEntry) break
                val lowerIsBetter = isLowerBetter(kind, cls.metric, bwActive)
                val scoredPairs = entry.sets
                    .filter { it.isCompleted && it.setType.countsForStats && (cls.setFilter == null || cls.setFilter.invoke(it)) }
                    .mapNotNull { s ->
                        val sc = scoreSet(s, cls.metric, norm)?.takeIf { if (lowerIsBetter) it >= 0.0 else it > 0.0 }
                        if (sc != null) s to sc else null
                    }
                val bestPair = if (lowerIsBetter) {
                    scoredPairs.minByOrNull { it.second }
                } else {
                    scoredPairs.maxByOrNull { it.second }
                }
                bestPair ?: continue
                val (bestSet, bestCandidate) = bestPair
                val effectiveFilter: ((LoggedSet) -> Boolean)? = if (
                    kind == ExerciseKind.AMRAP && cls.metric == BestMetric.REPS && bestSet.timeSeconds != null
                ) {
                    val dur = bestSet.timeSeconds
                    val baseFilter = cls.setFilter
                    { s -> (baseFilter == null || baseFilter(s)) && s.timeSeconds == dur }
                } else {
                    cls.setFilter
                }

                val prevBest = bestRecord(
                    sessions = earlier,
                    exerciseId = entry.entry.exerciseId,
                    metric = cls.metric,
                    setFilter = effectiveFilter,
                    normForEntry = { histEntry ->
                        normalizationForEntry(histEntry, exercisesById, settings, latestBodyweightKg)
                    },
                    lowerIsBetter = lowerIsBetter,
                )
                if (prevBest == null || if (lowerIsBetter) bestCandidate < prevBest.value else bestCandidate > prevBest.value) {
                    achievements += PrAchievement(
                        exerciseId = entry.entry.exerciseId,
                        exerciseName = entry.entry.exerciseNameSnapshot,
                        exerciseKind = kind,
                        sessionId = target.session.id,
                        date = target.session.startedAt,
                        metric = cls.metric,
                        value = bestCandidate,
                        previousValue = prevBest?.value,
                    )
                    wonForEntry = true
                }
            }
        }
        return achievements
    }

    /**
     * Returns individual set IDs within [target] that achieved a new personal record
     * compared against completed sessions strictly prior to [target.session.startedAt].
     */
    fun prSetIdsForSession(
        target: WorkoutSessionWithDetails,
        allCompletedSessions: List<WorkoutSessionWithDetails>,
        exercisesById: Map<String, Exercise>,
        settings: AppSettings,
        latestBodyweightKg: Double?,
    ): Set<String> {
        val earlier = allCompletedSessions.filter {
            it.session.status == SessionStatus.COMPLETED &&
                it.session.id != target.session.id &&
                it.session.startedAt < target.session.startedAt
        }
        val winningIds = mutableSetOf<String>()
        for (entry in target.entries) {
            val kind = entry.entry.effectiveKind
            val bwActive = isBodyweightContributionActive(kind, settings, latestBodyweightKg)
            val norm = normalizationForEntry(entry, exercisesById, settings, latestBodyweightKg)
            var wonForEntry = false
            for (cls in prClassesFor(kind, bwActive)) {
                if (wonForEntry) break
                val lowerIsBetter = isLowerBetter(kind, cls.metric, bwActive)
                val eligibleSets = entry.sets
                    .filter { it.isCompleted && it.setType.countsForStats && (cls.setFilter == null || cls.setFilter.invoke(it)) }
                val scored = eligibleSets.mapNotNull { s ->
                    scoreSet(s, cls.metric, norm)?.takeIf { if (lowerIsBetter) it >= 0.0 else it > 0.0 }?.let { s.id to it }
                }
                val bestVal = if (lowerIsBetter) scored.minOfOrNull { it.second } else scored.maxOfOrNull { it.second }
                bestVal ?: continue
                val prevBest = bestRecord(
                    sessions = earlier,
                    exerciseId = entry.entry.exerciseId,
                    metric = cls.metric,
                    setFilter = cls.setFilter,
                    normForEntry = { histEntry ->
                        normalizationForEntry(histEntry, exercisesById, settings, latestBodyweightKg)
                    },
                    lowerIsBetter = lowerIsBetter,
                )
                if (prevBest == null || if (lowerIsBetter) bestVal < prevBest.value else bestVal > prevBest.value) {
                    val topSetId = if (lowerIsBetter) {
                        scored.firstOrNull { it.second <= bestVal + 1e-9 }?.first
                    } else {
                        scored.firstOrNull { it.second >= bestVal - 1e-9 }?.first
                    }
                    if (topSetId != null) {
                        winningIds += topSetId
                        wonForEntry = true
                    }
                }
            }
        }
        return winningIds
    }

    data class MuscleFocusSummary(
        val muscle: MuscleGroup,
        val setCount: Int,
        val share: Float,
        val effectiveSets: Double = setCount.toDouble(),
    )

    private fun accumulateMuscleFocus(
        entries: List<SessionEntryWithSets>,
        exercisesById: Map<String, Exercise>,
        counts: MutableMap<MuscleGroup, Double>,
        groupByParent: Boolean = false,
    ) {
        for (entry in entries) {
            val completedWorking = entry.sets.count { it.isCompleted && it.setType.countsForStats }
            if (completedWorking == 0) continue
            val raw = exercisesById[entry.entry.exerciseId]?.muscleGroups.orEmpty()
            val muscles = if (groupByParent) {
                raw.map { it.broadGroup }.distinct()
            } else {
                raw.distinct()
            }
            if (muscles.isEmpty()) continue
            val primary = muscles.first()
            counts[primary] = (counts[primary] ?: 0.0) + completedWorking.toDouble()
            for (secondary in muscles.drop(1)) {
                counts[secondary] = (counts[secondary] ?: 0.0) + completedWorking * 0.5
            }
        }
    }

    private fun summarizeMuscleFocus(
        counts: Map<MuscleGroup, Double>,
        limit: Int,
    ): List<MuscleFocusSummary> {
        val maxEffective = counts.values.maxOrNull()?.takeIf { it > 0.0 } ?: return emptyList()
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<MuscleGroup, Double>> { it.value }.thenBy { it.key.ordinal })
            .take(limit)
            .map { (muscle, eff) ->
                MuscleFocusSummary(
                    muscle = muscle,
                    setCount = eff.roundToInt(),
                    share = (eff / maxEffective).toFloat().coerceIn(0f, 1f),
                    effectiveSets = eff,
                )
            }
    }

    fun muscleFocusLast30Days(
        allCompletedSessions: List<WorkoutSessionWithDetails>,
        exercisesById: Map<String, Exercise>,
        nowMs: Long = System.currentTimeMillis(),
        limit: Int = 5,
        groupByParent: Boolean = false,
    ): List<MuscleFocusSummary> {
        val cutoff = nowMs - 30L * 24 * 60 * 60 * 1000L
        val counts = mutableMapOf<MuscleGroup, Double>()
        for (session in allCompletedSessions) {
            if (session.session.status != SessionStatus.COMPLETED) continue
            if (session.session.startedAt < cutoff) continue
            accumulateMuscleFocus(session.entries, exercisesById, counts, groupByParent = groupByParent)
        }
        return summarizeMuscleFocus(counts, limit)
    }

    data class VolumeDelta(
        val deltaKg: Double,
        val percentChange: Int,
    )

    fun muscleFocusForSession(
        session: WorkoutSessionWithDetails,
        exercisesById: Map<String, Exercise>,
        limit: Int = 5,
        groupByParent: Boolean = false,
    ): List<MuscleFocusSummary> {
        val counts = mutableMapOf<MuscleGroup, Double>()
        accumulateMuscleFocus(session.entries, exercisesById, counts, groupByParent = groupByParent)
        return summarizeMuscleFocus(counts, limit)
    }

    fun previousRoutineVolumeDelta(
        target: WorkoutSessionWithDetails,
        allCompletedSessions: List<WorkoutSessionWithDetails>,
        exercisesById: Map<String, Exercise>,
        settings: AppSettings,
        latestBodyweightKg: Double?,
    ): VolumeDelta? {
        val routineId = target.session.routineId?.takeIf { it.isNotBlank() } ?: return null
        val prevSession = allCompletedSessions
            .filter {
                it.session.id != target.session.id &&
                    it.session.status == SessionStatus.COMPLETED &&
                    it.session.routineId == routineId &&
                    it.session.startedAt < target.session.startedAt
            }
            .maxByOrNull { it.session.startedAt }
            ?: return null

        val currentVol = volumeOfSession(target) { entry ->
            normalizationForEntry(entry, exercisesById, settings, latestBodyweightKg)
        }
        val prevVol = volumeOfSession(prevSession) { entry ->
            normalizationForEntry(entry, exercisesById, settings, latestBodyweightKg)
        }
        if (currentVol <= 0.0 || prevVol <= 0.0) return null

        val delta = currentVol - prevVol
        val pct = ((delta / prevVol) * 100.0).roundToInt()
        return VolumeDelta(deltaKg = delta, percentChange = pct)
    }

    fun recentPrs(
        allCompletedSessions: List<WorkoutSessionWithDetails>,
        exercisesById: Map<String, Exercise>,
        settings: AppSettings,
        latestBodyweightKg: Double?,
        limit: Int = 10,
    ): List<PrAchievement> {
        val sortedAsc = allCompletedSessions
            .filter { it.session.status == SessionStatus.COMPLETED }
            .sortedBy { it.session.startedAt }

        // Key: (exerciseId, metric) -> running max
        val runningMax = mutableMapOf<Pair<String, BestMetric>, Double>()
        val results = mutableListOf<PrAchievement>()

        for (session in sortedAsc) {
            for (entry in session.entries) {
                val kind = entry.entry.effectiveKind
                val bwActive = isBodyweightContributionActive(kind, settings, latestBodyweightKg)
                val norm = normalizationForEntry(entry, exercisesById, settings, latestBodyweightKg)
                val classes = prClassesFor(kind, bwActive)

                for (cls in classes) {
                    val lowerIsBetter = isLowerBetter(kind, cls.metric, bwActive)
                    val candidates = entry.sets
                        .filter { it.isCompleted && it.setType.countsForStats && (cls.setFilter == null || cls.setFilter.invoke(it)) }
                        .mapNotNull { scoreSet(it, cls.metric, norm)?.takeIf { sc -> if (lowerIsBetter) sc >= 0.0 else sc > 0.0 } }
                    val bestScore = if (lowerIsBetter) candidates.minOrNull() else candidates.maxOrNull()
                    bestScore ?: continue

                    val key = entry.entry.exerciseId to cls.metric
                    val prev = runningMax[key]
                    if (prev == null || if (lowerIsBetter) bestScore < prev else bestScore > prev) {
                        runningMax[key] = bestScore
                        results += PrAchievement(
                            exerciseId = entry.entry.exerciseId,
                            exerciseName = entry.entry.exerciseNameSnapshot,
                            exerciseKind = kind,
                            sessionId = session.session.id,
                            date = session.session.startedAt,
                            metric = cls.metric,
                            value = bestScore,
                            previousValue = prev,
                        )
                    }
                }
            }
        }

        return results.sortedByDescending { it.date }.take(limit)
    }

    fun bestPerSessionSeries(
        sessions: List<WorkoutSessionWithDetails>,
        exerciseId: String,
        metric: BestMetric,
        norm: WeightNormalization? = null,
        normForEntry: ((SessionEntryWithSets) -> WeightNormalization?)? = null,
        lowerIsBetter: Boolean = false,
    ): List<SeriesPoint> {
        val points = mutableListOf<SeriesPoint>()
        for (session in sessions.sortedBy { it.session.startedAt }) {
            var best: Double? = null
            for (entry in session.entries) {
                if (entry.entry.exerciseId != exerciseId) continue
                val entryNorm = normForEntry?.invoke(entry) ?: norm
                for (set in entry.sets) {
                    if (!set.isCompleted || !set.setType.countsForStats) continue
                    val value = scoreSet(set, metric, entryNorm) ?: continue
                    if (lowerIsBetter) {
                        if (value < 0.0) continue
                        if (best == null || value < best) best = value
                    } else {
                        if (value <= 0.0) continue
                        if (best == null || value > best) best = value
                    }
                }
            }
            if (best != null) {
                points += SeriesPoint(
                    sessionId = session.session.id,
                    date = session.session.startedAt,
                    value = best,
                )
            }
        }
        return points
    }

    fun volumePerSessionSeries(
        sessions: List<WorkoutSessionWithDetails>,
        exerciseId: String,
        norm: WeightNormalization? = null,
        normForEntry: ((SessionEntryWithSets) -> WeightNormalization?)? = null,
    ): List<SeriesPoint> {
        return sessions.sortedBy { it.session.startedAt }.mapNotNull { session ->
            val vol = session.entries
                .filter { it.entry.exerciseId == exerciseId }
                .sumOf { entry -> volumeOfEntry(entry, normForEntry?.invoke(entry) ?: norm) }
            if (vol > 0.0) {
                SeriesPoint(
                    sessionId = session.session.id,
                    date = session.session.startedAt,
                    value = vol,
                )
            } else {
                null
            }
        }
    }

    fun prSessionIdsFromSeries(series: List<SeriesPoint>, lowerIsBetter: Boolean = false): Set<String> {
        val ids = mutableSetOf<String>()
        var bestSoFar = if (lowerIsBetter) Double.POSITIVE_INFINITY else Double.NEGATIVE_INFINITY
        for (point in series) {
            if (if (lowerIsBetter) point.value < bestSoFar else point.value > bestSoFar) {
                ids += point.sessionId
                bestSoFar = point.value
            }
        }
        return ids
    }

    /**
     * Finds the most recent completed WORKING/DROPSET/FAILURE set at [slotIndex] for [exerciseId].
     * Prefers sessions from [preferredRoutineId] if supplied before falling back to any session.
     */
    fun lastSetForSlot(
        completedSessions: List<WorkoutSessionWithDetails>,
        exerciseId: String,
        slotIndex: Int,
        preferredRoutineId: String? = null,
    ): LoggedSet? {
        val ordered = completedSessions
            .filter { it.session.status == SessionStatus.COMPLETED }
            .sortedByDescending { it.session.startedAt }

        fun findIn(pool: List<WorkoutSessionWithDetails>): LoggedSet? {
            for (session in pool) {
                for (entry in session.entries) {
                    if (entry.entry.exerciseId != exerciseId) continue
                    val set = entry.sets.getOrNull(slotIndex) ?: continue
                    if (set.isCompleted && set.setType.countsForStats) {
                        return set
                    }
                }
            }
            return null
        }

        if (preferredRoutineId != null) {
            val routineMatch = findIn(ordered.filter { it.session.routineId == preferredRoutineId })
            if (routineMatch != null) return routineMatch
        }
        return findIn(ordered)
    }

    fun groupSessionsByDay(
        sessions: List<WorkoutSessionWithDetails>,
        exercisesById: Map<String, Exercise>,
        settings: AppSettings,
        latestBodyweightKg: Double?,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Map<LocalDate, DayActivity> {
        val map = mutableMapOf<LocalDate, DayActivity>()
        for (s in sessions.filter { it.session.status == SessionStatus.COMPLETED }) {
            val date = Instant.ofEpochMilli(s.session.startedAt).atZone(zoneId).toLocalDate()
            val vol = volumeOfSession(s) { entry ->
                normalizationForEntry(entry, exercisesById, settings, latestBodyweightKg)
            }
            val existing = map[date]
            map[date] = if (existing == null) {
                DayActivity(date, 1, vol, listOf(s.session.id))
            } else {
                existing.copy(
                    sessionCount = existing.sessionCount + 1,
                    totalVolumeKg = existing.totalVolumeKg + vol,
                    sessionIds = existing.sessionIds + s.session.id,
                )
            }
        }
        return map
    }

    fun currentStreak(
        activity: Map<LocalDate, DayActivity>,
        today: LocalDate = LocalDate.now(),
    ): Int {
        var cursor = when {
            activity.containsKey(today) -> today
            activity.containsKey(today.minusDays(1)) -> today.minusDays(1)
            else -> return 0
        }
        var streak = 0
        while (activity.containsKey(cursor)) {
            streak += 1
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun longestStreak(activity: Map<LocalDate, DayActivity>): Int {
        if (activity.isEmpty()) return 0
        val days = activity.keys.sorted()
        var best = 1
        var current = 1
        for (i in 1 until days.size) {
            if (days[i - 1].plusDays(1) == days[i]) {
                current += 1
                if (current > best) best = current
            } else {
                current = 1
            }
        }
        return best
    }

    fun monthlySummary(
        sessions: List<WorkoutSessionWithDetails>,
        yearMonth: YearMonth,
        exercisesById: Map<String, Exercise>,
        settings: AppSettings,
        latestBodyweightKg: Double?,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): MonthlySummary {
        val matching = sessions.filter { s ->
            s.session.status == SessionStatus.COMPLETED &&
                YearMonth.from(Instant.ofEpochMilli(s.session.startedAt).atZone(zoneId)) == yearMonth
        }
        if (matching.isEmpty()) return MonthlySummary(0, 0, 0.0, 0L)
        val days = matching.map {
            Instant.ofEpochMilli(it.session.startedAt).atZone(zoneId).toLocalDate()
        }.toSet()
        val totalVol = matching.sumOf { s ->
            volumeOfSession(s) { entry ->
                normalizationForEntry(entry, exercisesById, settings, latestBodyweightKg)
            }
        }
        val durations = matching.map { it.session.netDurationMs() }.filter { it > 0L }
        val avgDur = if (durations.isEmpty()) 0L else (durations.average()).roundToLong()
        return MonthlySummary(
            sessionCount = matching.size,
            activeDays = days.size,
            totalVolumeKg = totalVol,
            avgDurationMs = avgDur,
        )
    }

    fun buildMonthGrid(
        yearMonth: YearMonth,
        firstDayOfWeekIso: Int = 1,
        today: LocalDate = LocalDate.now(),
    ): List<MonthCell> {
        val firstOfMonth = yearMonth.atDay(1)
        val firstDow = firstOfMonth.dayOfWeek.value // 1..7
        val leadingDays = ((firstDow - firstDayOfWeekIso) + 7) % 7
        val start = firstOfMonth.minusDays(leadingDays.toLong())
        return (0 until 42).map { offset ->
            val d = start.plusDays(offset.toLong())
            MonthCell(
                date = d,
                inMonth = YearMonth.from(d) == yearMonth,
                isToday = d == today,
            )
        }
    }

    fun intensityBucket(day: DayActivity?, maxVolumeKg: Double): Int {
        if (day == null || day.sessionCount <= 0) return 0
        if (maxVolumeKg <= 0.0 || day.totalVolumeKg <= 0.0) return 1
        val ratio = day.totalVolumeKg / maxVolumeKg
        return when {
            ratio <= 0.25 -> 1
            ratio <= 0.50 -> 2
            ratio <= 0.75 -> 3
            else -> 4
        }
    }
}
