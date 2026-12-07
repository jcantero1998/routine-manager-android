package com.forge.workout

import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.stats.BestMetric
import com.forge.workout.domain.stats.StatsEngine
import com.forge.workout.domain.stats.WeightNormalization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StatsEngineTest {

    @Test
    fun `epley e1RM validates bounds correctly`() {
        assertEquals(100.0, StatsEngine.epleyE1rm(100.0, 1)!!, 0.001)
        assertEquals(120.0, StatsEngine.epleyE1rm(100.0, 6)!!, 0.001)
        assertNull(StatsEngine.epleyE1rm(100.0, 21))
        assertNull(StatsEngine.epleyE1rm(0.0, 8))
        assertNull(StatsEngine.epleyE1rm(100.0, 0))
    }

    @Test
    fun `weight normalization applies per_side before bar and skips zero weight`() {
        val barPlatesPerSide = WeightNormalization(
            weightCountMode = WeightCountMode.PER_SIDE,
            weightIncludesBar = false,
            usesBar = true,
            unilateral = false,
            barKg = 20.0,
        )
        // 20kg per side * 2 + 20kg bar = 60kg
        assertEquals(60.0, StatsEngine.effectiveWeightKg(20.0, barPlatesPerSide), 0.001)

        // Unilateral per_side does NOT double
        val uniDumbbell = WeightNormalization(
            weightCountMode = WeightCountMode.PER_SIDE,
            weightIncludesBar = true,
            usesBar = false,
            unilateral = true,
        )
        assertEquals(22.5, StatsEngine.effectiveWeightKg(22.5, uniDumbbell), 0.001)

        // Zero weight is not bumped by bar weight
        assertEquals(0.0, StatsEngine.effectiveWeightKg(0.0, barPlatesPerSide), 0.001)
    }

    @Test
    fun `warmup sets are excluded from volume PR checks and best records`() {
        val ex = Exercise(id = "ex-sq", name = "Squat", kind = ExerciseKind.WEIGHT_REPS, equipment = listOf(Equipment.BARBELL))
        val settings = AppSettings()

        val warmupHeavy = LoggedSet("s-w", "e1", 0, setType = SetType.WARMUP, weightKg = 150.0, reps = 5, completedAt = 100L)
        val workingSet = LoggedSet("s-1", "e1", 1, setType = SetType.WORKING, weightKg = 100.0, reps = 5, completedAt = 200L)
        val ses1 = WorkoutSessionWithDetails(
            session = WorkoutSession("ses-1", null, "", SessionStatus.COMPLETED, 1000L, 2000L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("e1", "ses-1", ex.id, 0, ex.name, ExerciseKind.WEIGHT_REPS),
                    listOf(warmupHeavy, workingSet),
                )
            ),
        )

        // Volume ignores warmup: 100 * 5 = 500
        assertEquals(500.0, StatsEngine.volumeOfSession(ses1), 0.001)

        // Best record ignores heavy warmup: picks 100 x 5 (116.67), not 150 x 5
        val best = StatsEngine.bestRecord(listOf(ses1), ex.id, BestMetric.E1RM)!!
        assertEquals(workingSet.id, best.set.id)

        // Warmup candidate is never a PR
        assertFalse(StatsEngine.isPotentialPR(warmupHeavy, listOf(ses1), ex.id, ExerciseKind.WEIGHT_REPS))
        assertFalse(StatsEngine.wasPrAt(warmupHeavy, ses1.session.id, listOf(ses1), ex.id, ExerciseKind.WEIGHT_REPS))
    }

    @Test
    fun `dual PR classes separate bodyweight reps from weighted sets in weight_reps`() {
        val bwSet = LoggedSet("s-bw", "e1", 0, setType = SetType.WORKING, weightKg = null, reps = 20, completedAt = 100L)
        val weightedSet = LoggedSet("s-wt", "e1", 1, setType = SetType.WORKING, weightKg = 20.0, reps = 8, completedAt = 200L)
        val ses = WorkoutSessionWithDetails(
            session = WorkoutSession("ses-1", null, "", SessionStatus.COMPLETED, 1000L, 2000L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("e1", "ses-1", "ex-dips", 0, "Dips", ExerciseKind.WEIGHT_REPS),
                    listOf(bwSet, weightedSet),
                )
            ),
        )

        val candidateBw = LoggedSet("c1", "e2", 0, weightKg = 0.0, reps = 22)
        assertTrue(StatsEngine.isPotentialPR(candidateBw, listOf(ses), "ex-dips", ExerciseKind.WEIGHT_REPS))

        val candidateBwLower = LoggedSet("c2", "e2", 0, weightKg = null, reps = 15)
        assertFalse(StatsEngine.isPotentialPR(candidateBwLower, listOf(ses), "ex-dips", ExerciseKind.WEIGHT_REPS))
    }

    @Test
    fun `streaks handle 1 day grace period and consecutive runs`() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.of(2026, 11, 19)
        fun sessionOn(day: LocalDate, id: String): WorkoutSessionWithDetails {
            val ts = day.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
            return WorkoutSessionWithDetails(
                session = WorkoutSession(id, null, "", SessionStatus.COMPLETED, ts, ts + 3600_000L),
                entries = emptyList(),
            )
        }
        val sessions = listOf(
            sessionOn(today.minusDays(5), "s1"),
            sessionOn(today.minusDays(4), "s2"),
            sessionOn(today.minusDays(3), "s3"),
            sessionOn(today.minusDays(1), "s4"), // yesterday, today empty -> grace streak 1
        )
        val activity = StatsEngine.groupSessionsByDay(sessions, emptyMap(), AppSettings(), null, zone)
        assertEquals(1, StatsEngine.currentStreak(activity, today))
        assertEquals(3, StatsEngine.longestStreak(activity))
    }

    @Test
    fun `availableMetricsFor exposes WEIGHT on bodyweight kinds and omits TIME on DISTANCE`() {
        val bwRepsNoBw = StatsEngine.availableMetricsFor(ExerciseKind.BODYWEIGHT_REPS, bodyweightContributionActive = false)
        assertTrue(BestMetric.REPS in bwRepsNoBw)
        assertTrue(BestMetric.WEIGHT in bwRepsNoBw)

        val bwTime = StatsEngine.availableMetricsFor(ExerciseKind.BODYWEIGHT_TIME, bodyweightContributionActive = false)
        assertEquals(listOf(BestMetric.TIME, BestMetric.WEIGHT), bwTime)

        val distance = StatsEngine.availableMetricsFor(ExerciseKind.DISTANCE)
        assertEquals(listOf(BestMetric.DISTANCE), distance)
    }

    @Test
    fun `prSetIdsForSession marks winning PR sets against earlier sessions and excludes warmups`() {
        val bench = Exercise(id = "ex-bench", name = "Bench", kind = ExerciseKind.WEIGHT_REPS, muscleGroups = listOf(MuscleGroup.CHEST))
        val exercisesById = mapOf(bench.id to bench)
        val settings = AppSettings()

        val earlier = WorkoutSessionWithDetails(
            session = WorkoutSession("s1", null, "", SessionStatus.COMPLETED, 1000L, 2000L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("e1", "s1", bench.id, 0, bench.name, bench.kind),
                    listOf(
                        LoggedSet("s1-w", "e1", 0, setType = SetType.WORKING, weightKg = 80.0, reps = 5, completedAt = 1200L),
                    ),
                ),
            ),
        )
        val later = WorkoutSessionWithDetails(
            session = WorkoutSession("s2", null, "", SessionStatus.COMPLETED, 5000L, 6000L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("e2", "s2", bench.id, 0, bench.name, bench.kind),
                    listOf(
                        LoggedSet("s2-warmup", "e2", 0, setType = SetType.WARMUP, weightKg = 120.0, reps = 10, completedAt = 5100L),
                        LoggedSet("s2-nonpr", "e2", 1, setType = SetType.WORKING, weightKg = 70.0, reps = 5, completedAt = 5200L),
                        LoggedSet("s2-pr", "e2", 2, setType = SetType.WORKING, weightKg = 90.0, reps = 5, completedAt = 5300L),
                    ),
                ),
            ),
        )

        val prIds = StatsEngine.prSetIdsForSession(later, listOf(earlier, later), exercisesById, settings, null)
        assertEquals(setOf("s2-pr"), prIds)
    }

    @Test
    fun `muscleFocusLast30Days counts working sets in window and ignores older sessions`() {
        val now = 1_800_000_000_000L
        val oldTime = now - 40L * 24 * 60 * 60 * 1000L
        val recentTime = now - 5L * 24 * 60 * 60 * 1000L

        val bench = Exercise(id = "ex-chest", name = "Bench", kind = ExerciseKind.WEIGHT_REPS, muscleGroups = listOf(MuscleGroup.CHEST))
        val row = Exercise(id = "ex-back", name = "Row", kind = ExerciseKind.WEIGHT_REPS, muscleGroups = listOf(MuscleGroup.BACK))
        val exercisesById = mapOf(bench.id to bench, row.id to row)

        val recent = WorkoutSessionWithDetails(
            session = WorkoutSession("s-rec", null, "", SessionStatus.COMPLETED, recentTime, recentTime + 3600_000L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("e-c", "s-rec", bench.id, 0, bench.name, bench.kind),
                    listOf(
                        LoggedSet("c1", "e-c", 0, setType = SetType.WARMUP, completedAt = recentTime),
                        LoggedSet("c2", "e-c", 1, setType = SetType.WORKING, completedAt = recentTime),
                        LoggedSet("c3", "e-c", 2, setType = SetType.WORKING, completedAt = recentTime),
                    ),
                ),
                SessionEntryWithSets(
                    SessionEntry("e-b", "s-rec", row.id, 1, row.name, row.kind),
                    listOf(
                        LoggedSet("b1", "e-b", 0, setType = SetType.WORKING, completedAt = recentTime),
                    ),
                ),
            ),
        )
        val stale = WorkoutSessionWithDetails(
            session = WorkoutSession("s-old", null, "", SessionStatus.COMPLETED, oldTime, oldTime + 3600_000L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("e-old", "s-old", row.id, 0, row.name, row.kind),
                    listOf(
                        LoggedSet("o1", "e-old", 0, setType = SetType.WORKING, completedAt = oldTime),
                        LoggedSet("o2", "e-old", 1, setType = SetType.WORKING, completedAt = oldTime),
                        LoggedSet("o3", "e-old", 2, setType = SetType.WORKING, completedAt = oldTime),
                    ),
                ),
            ),
        )

        val focus = StatsEngine.muscleFocusLast30Days(listOf(recent, stale), exercisesById, nowMs = now, limit = 5)
        assertEquals(2, focus.size)
        assertEquals(MuscleGroup.CHEST, focus[0].muscle)
        assertEquals(2, focus[0].setCount)
        assertEquals(1.0f, focus[0].share, 0.001f)
        assertEquals(MuscleGroup.BACK, focus[1].muscle)
        assertEquals(1, focus[1].setCount)
        assertEquals(0.5f, focus[1].share, 0.001f)
    }

    @Test
    fun `normForEntry preserves historical session snapshots over later catalog edits`() {
        val currentCatalogEx = Exercise(
            id = "ex-sq",
            name = "Squat",
            kind = ExerciseKind.WEIGHT_REPS,
            equipment = listOf(Equipment.BARBELL),
            weightIncludesBar = true, // Later switched to total weight including bar
            customBarWeightKg = null,
        )
        val exercisesById = mapOf(currentCatalogEx.id to currentCatalogEx)
        val settings = AppSettings(showEffectiveWeight = true, defaultBarbellKg = 20.0)

        // Session 1 recorded when exercise was plates-only with 15kg specialty bar: 80kg entered -> 95kg effective
        val s1 = WorkoutSessionWithDetails(
            session = WorkoutSession("s1", null, "", SessionStatus.COMPLETED, 1_000_000L, 1_003_600L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry(
                        id = "e1",
                        sessionId = "s1",
                        exerciseId = currentCatalogEx.id,
                        position = 0,
                        exerciseNameSnapshot = "Squat",
                        exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                        weightIncludesBarSnapshot = false,
                        barWeightKgSnapshot = 15.0,
                    ),
                    listOf(LoggedSet("set-1", "e1", 0, weightKg = 80.0, reps = 5, completedAt = 1_001_000L)),
                ),
            ),
        )
        // Session 2 recorded after catalog switched to total-with-bar: 90kg entered -> 90kg effective
        val s2 = WorkoutSessionWithDetails(
            session = WorkoutSession("s2", null, "", SessionStatus.COMPLETED, 2_000_000L, 2_003_600L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry(
                        id = "e2",
                        sessionId = "s2",
                        exerciseId = currentCatalogEx.id,
                        position = 0,
                        exerciseNameSnapshot = "Squat",
                        exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                        weightIncludesBarSnapshot = true,
                        barWeightKgSnapshot = null,
                    ),
                    listOf(LoggedSet("set-2", "e2", 0, weightKg = 90.0, reps = 5, completedAt = 2_001_000L)),
                ),
            ),
        )

        val normLookup: (SessionEntryWithSets) -> com.forge.workout.domain.stats.WeightNormalization? = { entry ->
            StatsEngine.normalizationForEntry(entry, exercisesById, settings, latestBodyweightKg = null)
        }
        val best = StatsEngine.bestRecord(listOf(s1, s2), currentCatalogEx.id, BestMetric.WEIGHT, normForEntry = normLookup)!!
        assertEquals("s1", best.sessionId)
        assertEquals(95.0, best.value, 0.001)

        val series = StatsEngine.bestPerSessionSeries(listOf(s1, s2), currentCatalogEx.id, BestMetric.WEIGHT, normForEntry = normLookup)
        assertEquals(listOf(95.0, 90.0), series.map { it.value })
    }

    @Test
    fun `handles 60 exercises 120 sessions and 2400 sets within benchmark budget`() {
        val exercises = (0 until 60).map { i ->
            Exercise(
                id = "ex-$i",
                name = "Exercise $i",
                kind = ExerciseKind.WEIGHT_REPS,
                muscleGroups = listOf(MuscleGroup.entries[i % MuscleGroup.entries.size]),
            )
        }
        val exercisesById = exercises.associateBy { it.id }
        val baseTime = 1_700_000_000_000L
        val sessions = (0 until 120).map { sIdx ->
            val sesId = "ses-$sIdx"
            val t = baseTime + sIdx * 86_400_000L
            val entries = (0 until 5).map { slot ->
                val ex = exercises[(sIdx * 5 + slot) % 60]
                val entryId = "e-$sIdx-$slot"
                val sets = (0 until 4).map { setIdx ->
                    LoggedSet(
                        id = "st-$sIdx-$slot-$setIdx",
                        sessionEntryId = entryId,
                        position = setIdx,
                        weightKg = 60.0 + sIdx * 0.5 + setIdx * 2.5,
                        reps = 8,
                        completedAt = t + setIdx * 60_000L,
                    )
                }
                SessionEntryWithSets(
                    SessionEntry(entryId, sesId, ex.id, slot, ex.name, ex.kind),
                    sets,
                )
            }
            WorkoutSessionWithDetails(
                WorkoutSession(sesId, null, "Day ${sIdx % 3}", SessionStatus.COMPLETED, t, t + 3_600_000L),
                entries,
            )
        }

        val totalSets = sessions.sumOf { s -> s.entries.sumOf { it.sets.size } }
        assertEquals(2400, totalSets)

        val startMs = System.nanoTime()
        val best = StatsEngine.bestRecord(sessions, "ex-0", BestMetric.E1RM)
        val series = StatsEngine.bestPerSessionSeries(sessions, "ex-0", BestMetric.WEIGHT)
        val volSeries = StatsEngine.volumePerSessionSeries(sessions, "ex-0")
        val focus = StatsEngine.muscleFocusLast30Days(sessions, exercisesById, nowMs = baseTime + 120L * 86_400_000L)
        val elapsedMs = (System.nanoTime() - startMs) / 1_000_000L

        assertTrue(best != null && best.value > 0.0)
        assertTrue(series.isNotEmpty())
        assertTrue(volSeries.isNotEmpty())
        assertTrue(focus.isNotEmpty())
        assertTrue("Expected benchmark < 2000ms but took ${elapsedMs}ms", elapsedMs < 2000L)
    }

    @Test
    fun `muscleFocusForSession counts primary and 0_5x secondary muscles of completed working sets`() {
        val bench = Exercise("ex-bench", "Bench", ExerciseKind.WEIGHT_REPS, muscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS))
        val row = Exercise("ex-row", "Row", ExerciseKind.WEIGHT_REPS, muscleGroups = listOf(MuscleGroup.BACK, MuscleGroup.BICEPS))
        val exercisesById = listOf(bench, row).associateBy { it.id }

        val session = WorkoutSessionWithDetails(
            session = WorkoutSession("ses-1", "rt-1", "Upper", SessionStatus.COMPLETED, 1_000_000L, 1_003_600L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("e1", "ses-1", "ex-bench", 0, "Bench", ExerciseKind.WEIGHT_REPS),
                    listOf(
                        LoggedSet("s1", "e1", 0, setType = SetType.WARMUP, weightKg = 40.0, reps = 8, completedAt = 1_000_100L),
                        LoggedSet("s2", "e1", 1, setType = SetType.WORKING, weightKg = 80.0, reps = 6, completedAt = 1_000_200L),
                        LoggedSet("s3", "e1", 2, setType = SetType.WORKING, weightKg = 80.0, reps = 6, completedAt = 1_000_300L),
                    ),
                ),
                SessionEntryWithSets(
                    SessionEntry("e2", "ses-1", "ex-row", 1, "Row", ExerciseKind.WEIGHT_REPS),
                    listOf(
                        LoggedSet("s4", "e2", 0, setType = SetType.WORKING, weightKg = 70.0, reps = 8, completedAt = 1_000_400L),
                        LoggedSet("s5", "e2", 1, setType = SetType.WORKING, weightKg = 70.0, reps = 8, completedAt = null),
                    ),
                ),
            ),
        )

        val focus = StatsEngine.muscleFocusForSession(session, exercisesById)
        assertEquals(4, focus.size)
        assertEquals(MuscleGroup.CHEST, focus[0].muscle)
        assertEquals(2.0, focus[0].effectiveSets, 0.001)
        assertEquals(1.0f, focus[0].share, 0.001f)
        assertEquals(MuscleGroup.BACK, focus[1].muscle)
        assertEquals(1.0, focus[1].effectiveSets, 0.001)
        assertEquals(0.5f, focus[1].share, 0.001f)
        assertEquals(MuscleGroup.TRICEPS, focus[2].muscle)
        assertEquals(1.0, focus[2].effectiveSets, 0.001)
        assertEquals(0.5f, focus[2].share, 0.001f)
        assertEquals(MuscleGroup.BICEPS, focus[3].muscle)
        assertEquals(0.5, focus[3].effectiveSets, 0.001)
        assertEquals(0.25f, focus[3].share, 0.001f)
    }

    @Test
    fun `muscleFocusLast30Days aggregates 0_5x secondary muscles across exercises`() {
        val now = 1_800_000_000_000L
        val recent = now - 2L * 86_400_000L
        val bench = Exercise("ex-b", "Bench", ExerciseKind.WEIGHT_REPS, muscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS))
        val ohp = Exercise("ex-ohp", "OHP", ExerciseKind.WEIGHT_REPS, muscleGroups = listOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS))
        val exercisesById = listOf(bench, ohp).associateBy { it.id }

        val session = WorkoutSessionWithDetails(
            session = WorkoutSession("s1", null, "", SessionStatus.COMPLETED, recent, recent + 3600_000L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("e1", "s1", bench.id, 0, bench.name, bench.kind),
                    List(3) { i -> LoggedSet("b-$i", "e1", i, completedAt = recent + i) },
                ),
                SessionEntryWithSets(
                    SessionEntry("e2", "s1", ohp.id, 1, ohp.name, ohp.kind),
                    List(2) { i -> LoggedSet("o-$i", "e2", i, completedAt = recent + 10 + i) },
                ),
            ),
        )

        val focus = StatsEngine.muscleFocusLast30Days(listOf(session), exercisesById, nowMs = now, limit = 5)
        // SHOULDERS: 3 * 0.5 + 2 * 1.0 = 3.5; CHEST: 3.0; TRICEPS: 3 * 0.5 + 2 * 0.5 = 2.5
        assertEquals(listOf(MuscleGroup.SHOULDERS, MuscleGroup.CHEST, MuscleGroup.TRICEPS), focus.map { it.muscle })
        assertEquals(3.5, focus[0].effectiveSets, 0.001)
        assertEquals(3.0, focus[1].effectiveSets, 0.001)
        assertEquals(2.5, focus[2].effectiveSets, 0.001)
    }

    @Test
    fun `previousRoutineVolumeDelta compares against most recent earlier session of same routine`() {
        val ex = Exercise("ex-bench", "Bench", ExerciseKind.WEIGHT_REPS, muscleGroups = listOf(MuscleGroup.CHEST))
        val exercisesById = mapOf(ex.id to ex)
        val settings = AppSettings(showEffectiveWeight = false)

        val older = WorkoutSessionWithDetails(
            session = WorkoutSession("s1", "rt-push", "Push", SessionStatus.COMPLETED, 1_000_000L, 1_003_600L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("e1", "s1", ex.id, 0, "Bench", ExerciseKind.WEIGHT_REPS),
                    listOf(LoggedSet("st1", "e1", 0, weightKg = 100.0, reps = 10, completedAt = 1_001_000L)),
                ),
            ),
        )
        val current = WorkoutSessionWithDetails(
            session = WorkoutSession("s2", "rt-push", "Push", SessionStatus.COMPLETED, 2_000_000L, 2_003_600L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("e2", "s2", ex.id, 0, "Bench", ExerciseKind.WEIGHT_REPS),
                    listOf(LoggedSet("st2", "e2", 0, weightKg = 110.0, reps = 10, completedAt = 2_001_000L)),
                ),
            ),
        )

        val delta = StatsEngine.previousRoutineVolumeDelta(current, listOf(older, current), exercisesById, settings, null)!!
        assertEquals(100.0, delta.deltaKg, 0.001)
        assertEquals(10, delta.percentChange)
    }

    @Test
    fun `unilateral per_side doubles volume for Side BOTH without doubling effectiveWeight or single side`() {
        val uniPerSide = WeightNormalization(
            weightCountMode = WeightCountMode.PER_SIDE,
            weightIncludesBar = true,
            usesBar = false,
            unilateral = true,
        )
        val uniTotal = WeightNormalization(
            weightCountMode = WeightCountMode.TOTAL,
            weightIncludesBar = true,
            usesBar = false,
            unilateral = true,
        )
        val sideBoth = LoggedSet("s1", "e1", 0, side = Side.BOTH, weightKg = 12.5, reps = 12, completedAt = 100L)
        val sideLeft = LoggedSet("s2", "e1", 1, side = Side.LEFT, weightKg = 12.5, reps = 12, completedAt = 200L)

        // Single-arm load stays 12.5 kg for E1RM/WEIGHT
        assertEquals(12.5, StatsEngine.effectiveWeightKg(12.5, uniPerSide), 0.001)
        // Both sides performed -> volume doubles to 300 kg
        assertEquals(300.0, StatsEngine.volumeOfSet(sideBoth, uniPerSide), 0.001)
        assertEquals(300.0, StatsEngine.scoreSet(sideBoth, BestMetric.VOLUME, uniPerSide)!!, 0.001)
        // Single side only -> 150 kg
        assertEquals(150.0, StatsEngine.volumeOfSet(sideLeft, uniPerSide), 0.001)
        // Unilateral + TOTAL mode -> does not double (user already logged total)
        assertEquals(150.0, StatsEngine.volumeOfSet(sideBoth, uniTotal), 0.001)
    }

    @Test
    fun `split L R unilateral set sums side volumes without double multiplier and takes max e1rm weight reps`() {
        val uniPerSide = WeightNormalization(
            weightCountMode = WeightCountMode.PER_SIDE,
            weightIncludesBar = true,
            usesBar = false,
            unilateral = true,
        )
        val splitEqualW = LoggedSet(
            id = "split-1",
            sessionEntryId = "e1",
            position = 0,
            side = Side.BOTH,
            weightKg = 12.5,
            reps = 11,
            rightWeightKg = 12.5,
            rightReps = 12,
            completedAt = 100L,
        )
        val splitAsymW = LoggedSet(
            id = "split-2",
            sessionEntryId = "e1",
            position = 1,
            side = Side.BOTH,
            weightKg = 12.5,
            reps = 10,
            rightWeightKg = 10.0,
            rightReps = 12,
            completedAt = 200L,
        )

        // Volume sums L + R explicitly (12.5*11 + 12.5*12 = 287.5), no extra x2 multiplier!
        assertEquals(287.5, StatsEngine.volumeOfSet(splitEqualW, uniPerSide), 0.001)
        assertEquals(287.5, StatsEngine.scoreSet(splitEqualW, BestMetric.VOLUME, uniPerSide)!!, 0.001)
        // Reps score takes max across L and R
        assertEquals(12.0, StatsEngine.scoreSet(splitEqualW, BestMetric.REPS, uniPerSide)!!, 0.001)
        // E1RM takes max of L (12.5*1.3667) and R (12.5*1.4 = 17.5)
        assertEquals(17.5, StatsEngine.e1rmOfSet(splitEqualW, uniPerSide)!!, 0.001)

        // Asymmetric weight: volume = 12.5*10 + 10.0*12 = 245.0; max weight = 12.5
        assertEquals(245.0, StatsEngine.volumeOfSet(splitAsymW, uniPerSide), 0.001)
        assertEquals(12.5, StatsEngine.scoreSet(splitAsymW, BestMetric.WEIGHT, uniPerSide)!!, 0.001)
        assertEquals(12.0, StatsEngine.scoreSet(splitAsymW, BestMetric.REPS, uniPerSide)!!, 0.001)
        // E1RM: max(12.5 * (1 + 10/30) = 16.6667, 10.0 * (1 + 12/30) = 14.0)
        assertEquals(12.5 * (1.0 + 10.0 / 30.0), StatsEngine.e1rmOfSet(splitAsymW, uniPerSide)!!, 0.001)
    }

    @Test
    fun `muscleFocusForSession tracks granular sub-muscles and rolls up without double counting`() {
        val incline = Exercise(
            id = "ex-inc",
            name = "Incline Press",
            kind = ExerciseKind.WEIGHT_REPS,
            muscleGroups = listOf(MuscleGroup.UPPER_CHEST, MuscleGroup.CHEST, MuscleGroup.FRONT_DELTS),
        )
        val latRaise = Exercise(
            id = "ex-lat",
            name = "Lateral Raise",
            kind = ExerciseKind.WEIGHT_REPS,
            muscleGroups = listOf(MuscleGroup.SIDE_DELTS),
        )
        val exById = mapOf(incline.id to incline, latRaise.id to latRaise)
        val session = WorkoutSessionWithDetails(
            session = WorkoutSession("s1", null, "Push", SessionStatus.COMPLETED, 1_000L, 2_000L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("e1", "s1", incline.id, 0, incline.name, incline.kind),
                    listOf(
                        LoggedSet("st1", "e1", 0, completedAt = 1_100L),
                        LoggedSet("st2", "e1", 1, completedAt = 1_200L),
                    ),
                ),
                SessionEntryWithSets(
                    SessionEntry("e2", "s1", latRaise.id, 1, latRaise.name, latRaise.kind),
                    listOf(
                        LoggedSet("st3", "e2", 0, completedAt = 1_300L),
                    ),
                ),
            ),
        )

        val detailed = StatsEngine.muscleFocusForSession(session, exById, limit = 6, groupByParent = false)
        assertEquals(
            listOf(MuscleGroup.UPPER_CHEST, MuscleGroup.CHEST, MuscleGroup.FRONT_DELTS, MuscleGroup.SIDE_DELTS),
            detailed.map { it.muscle },
        )
        assertEquals(2.0, detailed[0].effectiveSets, 0.001)

        // Rolled up: Incline [UPPER_CHEST, CHEST, FRONT_DELTS] deduplicates to [CHEST (1.0), SHOULDERS (0.5)] -> CHEST 2.0, SHOULDERS 1.0 + 1.0 = 2.0
        val grouped = StatsEngine.muscleFocusForSession(session, exById, limit = 6, groupByParent = true)
        assertEquals(listOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS), grouped.map { it.muscle })
        assertEquals(2.0, grouped[0].effectiveSets, 0.001)
        assertEquals(2.0, grouped[1].effectiveSets, 0.001)

        assertTrue(MuscleGroup.SIDE_DELTS.matchesFilter(MuscleGroup.SHOULDERS))
        assertTrue(MuscleGroup.SIDE_DELTS.matchesFilter(MuscleGroup.SIDE_DELTS))
        assertFalse(MuscleGroup.SIDE_DELTS.matchesFilter(MuscleGroup.BACK))
    }

    @Test
    fun `assistedReps invert load with lowerIsBetter PR and effective weight calculation`() {
        val assistedPullup = Exercise(
            id = "ex-assist",
            name = "Assisted Pull-Up",
            kind = ExerciseKind.ASSISTED_REPS,
            muscleGroups = listOf(MuscleGroup.BACK),
        )
        val settings = AppSettings(showEffectiveWeight = true)
        val bwKg = 80.0

        val s1Set = LoggedSet("sa1", "ea1", 0, weightKg = 30.0, reps = 10, completedAt = 1_100L)
        val s2BetterSet = LoggedSet("sa2", "ea2", 0, weightKg = 20.0, reps = 10, completedAt = 2_100L)
        val s3WorseSet = LoggedSet("sa3", "ea3", 0, weightKg = 35.0, reps = 10, completedAt = 3_100L)

        val ses1 = WorkoutSessionWithDetails(
            session = WorkoutSession("sa-1", null, "Pull", SessionStatus.COMPLETED, 1_000L, 1_500L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("ea1", "sa-1", assistedPullup.id, 0, assistedPullup.name, assistedPullup.kind),
                    listOf(s1Set),
                ),
            ),
        )
        val ses2 = WorkoutSessionWithDetails(
            session = WorkoutSession("sa-2", null, "Pull", SessionStatus.COMPLETED, 2_000L, 2_500L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("ea2", "sa-2", assistedPullup.id, 0, assistedPullup.name, assistedPullup.kind),
                    listOf(s2BetterSet),
                ),
            ),
        )

        val assistNorm = com.forge.workout.domain.stats.WeightNormalization(
            isAssisted = true,
            bodyweightKg = bwKg,
        )
        // Effective load for 20 kg assistance at 80 kg bodyweight = 60 kg
        assertEquals(60.0, StatsEngine.inputWeightForCalc(s2BetterSet, assistNorm)!!, 0.001)
        assertEquals(50.0, StatsEngine.inputWeightForCalc(s1Set, assistNorm)!!, 0.001)

        // Raw score (bwContributionActive = false): lower assistance is PR!
        assertTrue(
            StatsEngine.isPotentialPR(
                candidateSet = s2BetterSet,
                previousCompletedSessions = listOf(ses1),
                exerciseId = assistedPullup.id,
                kind = ExerciseKind.ASSISTED_REPS,
                bodyweightContributionActive = false,
            ),
        )
        assertFalse(
            StatsEngine.isPotentialPR(
                candidateSet = s3WorseSet,
                previousCompletedSessions = listOf(ses1, ses2),
                exerciseId = assistedPullup.id,
                kind = ExerciseKind.ASSISTED_REPS,
                bodyweightContributionActive = false,
            ),
        )

        // With bodyweight active (80 - assist): 60kg effective beats 50kg effective even when higher = better
        assertTrue(
            StatsEngine.isPotentialPR(
                candidateSet = s2BetterSet,
                previousCompletedSessions = listOf(ses1),
                exerciseId = assistedPullup.id,
                kind = ExerciseKind.ASSISTED_REPS,
                bodyweightContributionActive = true,
                norm = assistNorm,
            ),
        )
        val bestRaw = StatsEngine.bestRecord(
            sessions = listOf(ses1, ses2),
            exerciseId = assistedPullup.id,
            metric = BestMetric.WEIGHT,
            lowerIsBetter = true,
        )!!
        assertEquals(20.0, bestRaw.value, 0.001)
        assertTrue(
            StatsEngine.isBodyweightContributionActive(
                kind = ExerciseKind.ASSISTED_REPS,
                settings = settings,
                latestBodyweightKg = bwKg,
            ),
        )
    }

    @Test
    fun `assisted without bodyweight and AMRAP do not inflate tonnage volume`() {
        val assistSet = LoggedSet("s1", "ea", 0, weightKg = 25.0, reps = 10, completedAt = 1_000L)
        val assistEntry = SessionEntryWithSets(
            entry = SessionEntry("ea", "sa", "ex-ass", 0, "Assisted Dips", ExerciseKind.ASSISTED_REPS),
            sets = listOf(assistSet),
        )
        // Without bodyweight, machine assistance must NOT count as lifted tonnage
        assertEquals(0.0, StatsEngine.volumeOfEntry(assistEntry, norm = null), 0.001)
        assertEquals(
            0.0,
            StatsEngine.volumeOfEntry(assistEntry, norm = WeightNormalization(isAssisted = true, bodyweightKg = null)),
            0.001,
        )
        // With bodyweight (80 - 25 = 55kg * 10 = 550kg), effective tonnage counts normally
        assertEquals(
            550.0,
            StatsEngine.volumeOfEntry(assistEntry, norm = WeightNormalization(isAssisted = true, bodyweightKg = 80.0)),
            0.001,
        )

        // AMRAP reps field stores rounds, not individual reps -> must not multiply weight * rounds as tonnage
        val amrapSet = LoggedSet("s2", "em", 0, weightKg = 20.0, reps = 8, timeSeconds = 600, completedAt = 2_000L)
        val amrapEntry = SessionEntryWithSets(
            entry = SessionEntry("em", "sa", "ex-amrap", 1, "Kettlebell AMRAP", ExerciseKind.AMRAP),
            sets = listOf(amrapSet),
        )
        assertEquals(0.0, StatsEngine.volumeOfEntry(amrapEntry, norm = null), 0.001)
    }

    @Test
    fun `TABATA suppresses PR badges and AMRAP compares PRs within matching duration`() {
        val tabataSet = LoggedSet("t1", "et", 0, timeSeconds = 160, completedAt = 1_000L)
        assertFalse(
            StatsEngine.isPotentialPR(
                candidateSet = tabataSet,
                previousCompletedSessions = emptyList(),
                exerciseId = "ex-tab",
                kind = ExerciseKind.TABATA,
            ),
        )

        val amrap12MinSession = WorkoutSessionWithDetails(
            session = WorkoutSession(id = "s-12m", status = SessionStatus.COMPLETED, startedAt = 1_000L, endedAt = 2_000L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e-12m", "s-12m", "ex-amrap", 0, "AMRAP", ExerciseKind.AMRAP),
                    sets = listOf(LoggedSet("a1", "e-12m", 0, reps = 12, timeSeconds = 720, completedAt = 1_500L)),
                ),
            ),
        )
        // 8-min AMRAP with 9 rounds is a PR for 8-min duration even though 12-min had 12 rounds
        val amrap8MinCandidate = LoggedSet("a2", "e-8m", 0, reps = 9, timeSeconds = 480, completedAt = 3_000L)
        assertTrue(
            StatsEngine.isPotentialPR(
                candidateSet = amrap8MinCandidate,
                previousCompletedSessions = listOf(amrap12MinSession),
                exerciseId = "ex-amrap",
                kind = ExerciseKind.AMRAP,
            ),
        )
        // 12-min AMRAP with 10 rounds is NOT a PR vs previous 12-min AMRAP with 12 rounds
        val amrap12MinWorse = LoggedSet("a3", "e-12m-2", 0, reps = 10, timeSeconds = 720, completedAt = 4_000L)
        assertFalse(
            StatsEngine.isPotentialPR(
                candidateSet = amrap12MinWorse,
                previousCompletedSessions = listOf(amrap12MinSession),
                exerciseId = "ex-amrap",
                kind = ExerciseKind.AMRAP,
            ),
        )
    }
}
