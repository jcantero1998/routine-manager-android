package com.forge.workout

import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.workout.ActiveWorkoutFocusStore
import com.forge.workout.domain.workout.LockScreenMetricTile
import com.forge.workout.domain.workout.LockScreenNotificationStrings
import com.forge.workout.domain.workout.LockScreenWorkoutAction
import com.forge.workout.domain.workout.LockScreenWorkoutNotificationFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenWorkoutNotificationTest {

    private val esStrings = LockScreenNotificationStrings(
        defaultWorkoutName = "Entrenamiento activo",
        emptyWorkoutBody = "Añade un ejercicio en la app para empezar",
        exerciseCounter = { i, t -> "Ej. $i/$t" },
        setCounter = { i, t -> "Serie $i/$t" },
        weightPerSide = { w -> "$w/lado" },
        weightTotal = { w -> "$w total" },
        plusBar = { b -> "+ barra $b" },
        bodyweightLabel = "Peso corporal",
        assistedWeight = { w -> "-$w asist." },
        repsLabel = { r -> "$r reps" },
        unilateralTag = "Unilateral",
        firstSideTag = "1er lado",
        secondSideTag = "2º lado",
        warmupTag = "Calent.",
        dropsetTag = "Dropset",
        failureTag = "Fallo",
        nextExerciseHint = { n -> "Sig.: $n" },
        restTitleExercise = { n -> "Descanso · $n" },
        restTitleNextExercise = "Descanso · Siguiente ejercicio",
        restPausedLine = { t -> "Descanso en pausa · $t" },
        upcomingPrefix = { s -> "Próxima: $s" },
        allSetsDoneTitle = { name -> if (!name.isNullOrBlank()) "$name · Completada" else "¡Rutina completada!" },
        allSetsDoneBody = { done, total -> "$done/$total series completadas · Abre la app para finalizar" },
        exerciseDoneBody = { done, total -> "Ejercicio completado ($done/$total)" },
        actionCompleteFirstSide = "✓ 1er lado",
        actionCompleteSecondSide = "✓ 2º lado",
        actionCompleteSet = { n -> "✓ Serie $n" },
        actionPrev = "◀ Ant.",
        actionNext = "Sig. ▶",
        actionExtend15 = "+15s",
        actionSkipRest = "Saltar",
        actionResumeRest = "Reanudar",
        actionOpenToFinish = "Abrir para finalizar",
        metricLabelPerSide = "POR LADO",
        metricLabelPerSideBar = "POR LADO + BARRA",
        metricLabelTotal = "TOTAL",
        metricLabelTotalBar = "TOTAL + BARRA",
        metricLabelAssisted = "ASISTIDO",
        metricLabelAddedWeight = "LASTRE",
        metricLabelLoad = "CARGA",
        metricLabelReps = "REPS",
        metricLabelTime = "TIEMPO",
        metricLabelDistance = "DIST.",
        metricLabelSet = "SERIE",
        restSubtitleSameEx = "Descanso · Próxima serie",
        restSubtitleNextEx = "Descanso · Siguiente ejercicio",
        actionOpenShort = "Abrir",
    )

    private fun makeSet(
        id: String,
        entryId: String,
        pos: Int,
        weightKg: Double? = null,
        reps: Int? = null,
        repsMax: Int? = null,
        completedAt: Long? = null,
        firstHalfAt: Long? = null,
    ) = LoggedSet(
        id = id,
        sessionEntryId = entryId,
        position = pos,
        weightKg = weightKg,
        reps = reps,
        targetWeightKg = weightKg,
        targetReps = reps,
        targetRepsMax = repsMax,
        completedAt = completedAt,
        firstHalfCompletedAt = firstHalfAt,
    )

    private fun makeSession(entries: List<SessionEntryWithSets>, routineName: String = "Tirón"): WorkoutSessionWithDetails {
        return WorkoutSessionWithDetails(
            session = WorkoutSession(
                id = "s1",
                routineNameSnapshot = routineName,
                status = SessionStatus.IN_PROGRESS,
                startedAt = 1_000L,
            ),
            entries = entries,
        )
    }

    @Test
    fun `unilateral cable row per-side shows per-side weight, rep range, and half-set progression`() {
        val rowEntry = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e1",
                sessionId = "s1",
                exerciseId = "ex1",
                position = 0,
                exerciseNameSnapshot = "Remo en polea",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                unilateralSnapshot = true,
                weightCountModeSnapshot = WeightCountMode.PER_SIDE,
            ),
            sets = listOf(
                makeSet("set1", "e1", 0, weightKg = 20.0, reps = 10, repsMax = 12),
                makeSet("set2", "e1", 1, weightKg = 20.0, reps = 10, repsMax = 12),
                makeSet("set3", "e1", 2, weightKg = 20.0, reps = 10, repsMax = 12),
                makeSet("set4", "e1", 3, weightKg = 20.0, reps = 10, repsMax = 12),
            ),
        )
        val pulldownEntry = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e2",
                sessionId = "s1",
                exerciseId = "ex2",
                position = 1,
                exerciseNameSnapshot = "Jalón al pecho",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                unilateralSnapshot = false,
                weightCountModeSnapshot = WeightCountMode.TOTAL,
            ),
            sets = listOf(
                makeSet("set5", "e2", 0, weightKg = 45.0, reps = 8, repsMax = 10),
            ),
        )

        val settings = AppSettings(unilateralHalfSets = true)
        val session = makeSession(listOf(rowEntry, pulldownEntry))

        val firstSide = LockScreenWorkoutNotificationFormatter.build(
            session = session,
            focusedEntryIndex = 0,
            restState = ActiveRestTimerState(),
            settings = settings,
            strings = esStrings,
        )
        assertEquals("Remo en polea · Ej. 1/2", firstSide.title)
        assertEquals("Serie 1/4 · 20 kg/lado · 10–12 reps", firstSide.collapsedBody)
        assertTrue(firstSide.expandedBody.contains("Unilateral (1er lado)"))
        assertTrue(firstSide.expandedBody.contains("Sig.: Jalón al pecho"))
        assertNull(firstSide.chronometerTargetEndsAtMs)
        assertEquals(
            listOf(LockScreenWorkoutAction.COMPLETE_SET, LockScreenWorkoutAction.NEXT_EXERCISE),
            firstSide.actions.map { it.action },
        )
        assertEquals("✓ 1er lado", firstSide.actions.first().label)
        assertEquals("Remo en polea", firstSide.headerTitle)
        assertEquals("Ej. 1/2", firstSide.badgeText)
        assertEquals(0, firstSide.progressPercent)
        assertEquals(
            listOf(
                LockScreenMetricTile("20 kg", "POR LADO"),
                LockScreenMetricTile("10–12", "REPS"),
                LockScreenMetricTile("1 / 4", "1ER LADO"),
            ),
            firstSide.metricTiles,
        )
        assertEquals(LockScreenWorkoutAction.COMPLETE_SET, firstSide.collapsedAction?.action)
        assertEquals(false, firstSide.hasPrevExercise)
        assertEquals(true, firstSide.hasNextExercise)

        // After 1st side marked as half-completed
        val halfDoneSession = makeSession(
            listOf(
                rowEntry.copy(
                    sets = listOf(
                        makeSet("set1", "e1", 0, weightKg = 20.0, reps = 10, repsMax = 12, firstHalfAt = 5_000L),
                        rowEntry.sets[1],
                        rowEntry.sets[2],
                        rowEntry.sets[3],
                    ),
                ),
                pulldownEntry,
            ),
        )
        val secondSide = LockScreenWorkoutNotificationFormatter.build(
            session = halfDoneSession,
            focusedEntryIndex = 0,
            restState = ActiveRestTimerState(),
            settings = settings,
            strings = esStrings,
        )
        assertTrue(secondSide.expandedBody.contains("Unilateral (2º lado)"))
        assertEquals("✓ 2º lado", secondSide.actions.first().label)
        assertEquals(
            LockScreenMetricTile("1 / 4", "2º LADO"),
            secondSide.metricTiles.last(),
        )
    }

    @Test
    fun `bilateral total weight and bar-excluded weight are clearly labeled`() {
        val totalEntry = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e1",
                sessionId = "s1",
                exerciseId = "ex1",
                position = 0,
                exerciseNameSnapshot = "Jalón al pecho",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                weightCountModeSnapshot = WeightCountMode.TOTAL,
                weightIncludesBarSnapshot = true,
            ),
            sets = listOf(makeSet("set1", "e1", 0, weightKg = 40.0, reps = 10)),
        )
        val barExcludedEntry = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e2",
                sessionId = "s1",
                exerciseId = "ex2",
                position = 1,
                exerciseNameSnapshot = "Press banca",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                weightCountModeSnapshot = WeightCountMode.PER_SIDE,
                weightIncludesBarSnapshot = false,
                barWeightKgSnapshot = 20.0,
            ),
            sets = listOf(makeSet("set2", "e2", 0, weightKg = 30.0, reps = 8)),
        )
        val session = makeSession(listOf(totalEntry, barExcludedEntry))

        val first = LockScreenWorkoutNotificationFormatter.build(
            session = session,
            focusedEntryIndex = 0,
            restState = ActiveRestTimerState(),
            settings = AppSettings(),
            strings = esStrings,
        )
        assertEquals("Serie 1/1 · 40 kg total · 10 reps", first.collapsedBody)
        assertEquals(
            listOf(
                LockScreenMetricTile("40 kg", "TOTAL"),
                LockScreenMetricTile("10", "REPS"),
                LockScreenMetricTile("1 / 1", "SERIE"),
            ),
            first.metricTiles,
        )

        val second = LockScreenWorkoutNotificationFormatter.build(
            session = session,
            focusedEntryIndex = 1,
            restState = ActiveRestTimerState(),
            settings = AppSettings(),
            strings = esStrings,
        )
        assertEquals("Serie 1/1 · 30 kg/lado (+ barra 20 kg) · 8 reps", second.collapsedBody)
        assertEquals(
            listOf(
                LockScreenMetricTile("30 kg", "POR LADO + BARRA"),
                LockScreenMetricTile("8", "REPS"),
                LockScreenMetricTile("1 / 1", "SERIE"),
            ),
            second.metricTiles,
        )
        assertEquals(true, second.hasPrevExercise)
        assertEquals(false, second.hasNextExercise)
        assertEquals(
            listOf(LockScreenWorkoutAction.COMPLETE_SET, LockScreenWorkoutAction.PREV_EXERCISE),
            second.actions.map { it.action },
        )
    }

    @Test
    fun `active rest on same exercise and transitioning to next exercise render chronometer and upcoming prep`() {
        val ex1 = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e1",
                sessionId = "s1",
                exerciseId = "ex1",
                position = 0,
                exerciseNameSnapshot = "Remo en polea",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                unilateralSnapshot = true,
                weightCountModeSnapshot = WeightCountMode.PER_SIDE,
            ),
            sets = listOf(
                makeSet("s1_1", "e1", 0, weightKg = 20.0, reps = 10, completedAt = 10_000L),
                makeSet("s1_2", "e1", 1, weightKg = 20.0, reps = 10),
            ),
        )
        val ex2 = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e2",
                sessionId = "s1",
                exerciseId = "ex2",
                position = 1,
                exerciseNameSnapshot = "Jalón al pecho",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                weightCountModeSnapshot = WeightCountMode.TOTAL,
            ),
            sets = listOf(
                makeSet("s2_1", "e2", 0, weightKg = 45.0, reps = 8, repsMax = 10),
            ),
        )
        val session = makeSession(listOf(ex1, ex2))
        val runningRest = ActiveRestTimerState(
            isActive = true,
            startedAtEpochMs = 10_000L,
            targetEndsAtEpochMs = 100_000L,
            totalDurationSeconds = 90,
            exerciseName = "Remo en polea",
            setLabel = "Serie 1 completada",
        )

        // Same exercise rest
        val sameExRest = LockScreenWorkoutNotificationFormatter.build(
            session = session,
            focusedEntryIndex = 0,
            restState = runningRest,
            settings = AppSettings(),
            strings = esStrings,
            nowEpochMs = 20_000L,
        )
        assertEquals("Descanso · Remo en polea", sameExRest.title)
        assertEquals("Próxima: Serie 2/2 · 20 kg/lado · 10 reps", sameExRest.collapsedBody)
        assertEquals(100_000L, sameExRest.chronometerTargetEndsAtMs)
        assertTrue(sameExRest.isResting)
        assertNull(sameExRest.badgeText)
        assertEquals(33, sameExRest.progressPercent)
        assertTrue(sameExRest.headerSubtitle.startsWith("Descanso · Próxima serie"))
        assertEquals(LockScreenWorkoutAction.SKIP_REST, sameExRest.collapsedAction?.action)
        assertEquals(
            listOf(
                LockScreenWorkoutAction.EXTEND_REST_15,
                LockScreenWorkoutAction.SKIP_REST,
                LockScreenWorkoutAction.COMPLETE_SET,
            ),
            sameExRest.actions.map { it.action },
        )

        // Transitioning to next exercise after ex1 finished
        val ex1DoneSession = makeSession(
            listOf(
                ex1.copy(
                    sets = listOf(
                        ex1.sets[0],
                        makeSet("s1_2", "e1", 1, weightKg = 20.0, reps = 10, completedAt = 120_000L),
                    ),
                ),
                ex2,
            ),
        )
        val nextExRest = LockScreenWorkoutNotificationFormatter.build(
            session = ex1DoneSession,
            focusedEntryIndex = 1,
            restState = runningRest.copy(targetEndsAtEpochMs = 210_000L),
            settings = AppSettings(),
            strings = esStrings,
            nowEpochMs = 125_000L,
        )
        assertEquals("Descanso · Siguiente ejercicio", nextExRest.title)
        assertEquals("Próxima: Jalón al pecho · Serie 1/1 · 45 kg total · 8–10 reps", nextExRest.collapsedBody)
        assertEquals(210_000L, nextExRest.chronometerTargetEndsAtMs)
        assertEquals("Jalón al pecho", nextExRest.headerTitle)
        assertTrue(nextExRest.headerSubtitle.contains("Descanso · Siguiente ejercicio"))
        assertEquals(
            listOf(
                LockScreenMetricTile("45 kg", "TOTAL"),
                LockScreenMetricTile("8–10", "REPS"),
                LockScreenMetricTile("1 / 1", "SERIE"),
            ),
            nextExRest.metricTiles,
        )
    }

    @Test
    fun `paused rest and all sets completed render expected states`() {
        val ex1 = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e1",
                sessionId = "s1",
                exerciseId = "ex1",
                position = 0,
                exerciseNameSnapshot = "Press banca",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
            ),
            sets = listOf(
                makeSet("s1_1", "e1", 0, weightKg = 60.0, reps = 8, completedAt = 10_000L),
                makeSet("s1_2", "e1", 1, weightKg = 60.0, reps = 8),
            ),
        )
        val pausedRest = ActiveRestTimerState(
            isActive = true,
            startedAtEpochMs = 10_000L,
            targetEndsAtEpochMs = 100_000L,
            pausedAtEpochMs = 55_000L,
            totalDurationSeconds = 90,
            exerciseName = "Press banca",
        )
        val pausedContent = LockScreenWorkoutNotificationFormatter.build(
            session = makeSession(listOf(ex1)),
            focusedEntryIndex = 0,
            restState = pausedRest,
            settings = AppSettings(),
            strings = esStrings,
            nowEpochMs = 70_000L,
        )
        assertEquals("Descanso en pausa · 0:45", pausedContent.collapsedBody)
        assertNull(pausedContent.chronometerTargetEndsAtMs)
        assertTrue(pausedContent.isRestPaused)
        assertEquals("⏸ 0:45", pausedContent.badgeText)
        assertEquals(LockScreenWorkoutAction.SKIP_REST, pausedContent.collapsedAction?.action)
        assertEquals(
            listOf(
                LockScreenWorkoutAction.RESUME_REST,
                LockScreenWorkoutAction.EXTEND_REST_15,
                LockScreenWorkoutAction.SKIP_REST,
            ),
            pausedContent.actions.map { it.action },
        )

        val doneSession = makeSession(
            listOf(
                ex1.copy(
                    sets = listOf(
                        ex1.sets[0],
                        makeSet("s1_2", "e1", 1, weightKg = 60.0, reps = 8, completedAt = 200_000L),
                    ),
                ),
            ),
            routineName = "Empuje",
        )
        val doneContent = LockScreenWorkoutNotificationFormatter.build(
            session = doneSession,
            focusedEntryIndex = 0,
            restState = ActiveRestTimerState(),
            settings = AppSettings(),
            strings = esStrings,
        )
        assertEquals("Empuje · Completada", doneContent.title)
        assertEquals("2/2 series completadas · Abre la app para finalizar", doneContent.collapsedBody)
        assertEquals(listOf(LockScreenWorkoutAction.OPEN_APP), doneContent.actions.map { it.action })
        assertTrue(doneContent.isAllDone)
        assertEquals(100, doneContent.progressPercent)
        assertTrue(doneContent.metricTiles.isEmpty())
        assertEquals("2/2 series completadas · Abre la app para finalizar", doneContent.statusBanner)
        assertEquals("Abrir", doneContent.collapsedAction?.label)
    }

    @Test
    fun `focus store and next-entry resolution track session changes and exercise completion`() {
        val e1 = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e1",
                sessionId = "s1",
                exerciseId = "ex1",
                position = 0,
                exerciseNameSnapshot = "Ex 1",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
            ),
            sets = listOf(makeSet("a", "e1", 0, completedAt = 1_000L)),
        )
        val e2 = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e2",
                sessionId = "s1",
                exerciseId = "ex2",
                position = 1,
                exerciseNameSnapshot = "Ex 2",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
            ),
            sets = listOf(makeSet("b", "e2", 0)),
        )
        val e3 = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e3",
                sessionId = "s1",
                exerciseId = "ex3",
                position = 2,
                exerciseNameSnapshot = "Ex 3",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
            ),
            sets = listOf(makeSet("c", "e3", 0)),
        )
        val session = makeSession(listOf(e1, e2, e3))

        val store = ActiveWorkoutFocusStore()
        assertEquals(1, store.syncForSession(session))
        assertEquals(2, store.step(1, 3))
        assertEquals(0, store.setIndex(0, 3))
        assertEquals(0, store.syncForSession(session))
        assertEquals(0, store.syncForSession(null))

        // Superset transition wins
        assertEquals(
            2,
            LockScreenWorkoutNotificationFormatter.resolveNextEntryAfterSetCompletion(
                entries = listOf(e1, e2, e3),
                currentIndex = 1,
                completedEntryId = "e2",
                completedSetId = "b",
                supersetNextEntryIndex = 2,
            ),
        )

        // Completing last set of e2 advances to e3
        assertEquals(
            2,
            LockScreenWorkoutNotificationFormatter.resolveNextEntryAfterSetCompletion(
                entries = listOf(e1, e2, e3),
                currentIndex = 1,
                completedEntryId = "e2",
                completedSetId = "b",
                supersetNextEntryIndex = null,
            ),
        )

        // Completing last set of e3 wraps back to earlier pending e2
        assertEquals(
            1,
            LockScreenWorkoutNotificationFormatter.resolveNextEntryAfterSetCompletion(
                entries = listOf(e1, e2, e3),
                currentIndex = 2,
                completedEntryId = "e3",
                completedSetId = "c",
                supersetNextEntryIndex = null,
            ),
        )
    }
}
