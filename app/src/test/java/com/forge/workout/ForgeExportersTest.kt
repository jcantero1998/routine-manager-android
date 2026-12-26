package com.forge.workout

import com.forge.workout.domain.export.ForgeExporters
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.RoutineExerciseDetail
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ForgeExportersTest {

    @Test
    fun `buildSessionsCsv emits 18 headers sorts chronologically and escapes commas and quotes`() {
        val ex = Exercise(id = "ex-1", name = "Bench Press", kind = ExerciseKind.WEIGHT_REPS)
        val s1 = WorkoutSessionWithDetails(
            session = WorkoutSession(
                id = "ses-1",
                routineId = "rt-1",
                routineNameSnapshot = "Push, \"Heavy\" Day",
                status = SessionStatus.COMPLETED,
                startedAt = 1_700_000_000_000L,
                endedAt = 1_700_003_600_000L,
            ),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e1", "ses-1", ex.id, 0, ex.name, ex.kind),
                    sets = listOf(
                        LoggedSet(
                            id = "set-1",
                            sessionEntryId = "e1",
                            position = 0,
                            setType = SetType.DROPSET,
                            side = Side.LEFT,
                            weightKg = 80.5,
                            reps = 8,
                            rpe = 9.5,
                            rir = 1,
                            completedAt = 1_700_000_500_000L,
                            notes = "Paused, explosive",
                        ),
                    ),
                ),
            ),
        )
        val sOlder = WorkoutSessionWithDetails(
            session = WorkoutSession(
                id = "ses-0",
                routineId = null,
                routineNameSnapshot = "Quick Session",
                status = SessionStatus.COMPLETED,
                startedAt = 1_600_000_000_000L,
                endedAt = 1_600_001_000_000L,
            ),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e0", "ses-0", ex.id, 0, ex.name, ex.kind),
                    sets = listOf(
                        LoggedSet("set-0", "e0", 0, weightKg = 60.0, reps = 10, completedAt = 1_600_000_200_000L),
                    ),
                ),
            ),
        )

        val csv = ForgeExporters.buildSessionsCsv(listOf(s1, sOlder), mapOf(ex.id to ex))
        assertTrue(csv.contains("\r\n"))
        val lines = csv.trimEnd().split("\r\n")
        assertEqualsLineHeader(lines[0])
        assertTrue(lines[1].startsWith("ses-0,"))
        assertTrue(lines[2].startsWith("ses-1,"))
        assertTrue(lines[2].contains("\"Push, \"\"Heavy\"\" Day\""))
        assertTrue(lines[2].contains(",dropset,left,80.5,8,,,9.5,1,"))
        assertTrue(lines[2].contains("\"Paused, explosive\""))
    }

    private fun assertEqualsLineHeader(header: String) {
        val cols = header.split(",")
        assertTrue(cols.size == 18)
        assertTrue(cols.first() == "session_id")
        assertTrue(cols.last() == "set_notes")
    }

    @Test
    fun `buildRoutinesReportTxt and buildScheduleIcs format routines and exclude archived`() {
        val bench = Exercise(id = "ex-1", name = "Bench, Barbell", kind = ExerciseKind.WEIGHT_REPS)
        val activeRoutine = RoutineWithExercises(
            routine = Routine(
                id = "rt-1",
                name = "Push; Day",
                folderGroup = "PPL",
                scheduledDays = listOf(1, 7),
                automatic = true,
            ),
            items = listOf(
                RoutineExerciseDetail(
                    prescription = RoutineExercise(
                        id = "rx-1",
                        routineId = "rt-1",
                        exerciseId = bench.id,
                        position = 0,
                        targetSets = 4,
                        targetWeightKg = 85.0,
                        targetReps = 6,
                        targetRepsMax = 8,
                        targetRir = 2,
                        restSeconds = 120,
                        notes = "2s pause",
                    ),
                    exercise = bench,
                ),
            ),
        )
        val archivedRoutine = RoutineWithExercises(
            routine = Routine(
                id = "rt-arch",
                name = "Old Routine",
                scheduledDays = listOf(2),
                isArchived = true,
            ),
            items = emptyList(),
        )

        val txt = ForgeExporters.buildRoutinesReportTxt(
            routines = listOf(activeRoutine, archivedRoutine),
            settings = AppSettings(),
            nowEpochMs = 1_700_000_000_000L,
        )
        assertTrue(txt.contains("FORGE WORKOUT ROUTINES REPORT"))
        assertTrue(txt.contains("1. Push; Day"))
        assertTrue(txt.contains("Group: PPL"))
        assertTrue(txt.contains("Mode: Hands-Free Enabled"))
        assertTrue(txt.contains("Note: 2s pause"))
        assertTrue(txt.contains("Old Routine [Archived]"))

        val ics = ForgeExporters.buildScheduleIcs(
            routines = listOf(activeRoutine, archivedRoutine),
            nowEpochMs = 1_700_000_000_000L,
        )
        assertTrue(ics.contains("BEGIN:VCALENDAR"))
        assertTrue(ics.contains("SUMMARY:Push\\; Day"))
        assertTrue(ics.contains("DESCRIPTION:Bench\\, Barbell"))
        assertTrue(ics.contains("RRULE:FREQ=WEEKLY;BYDAY=MO,SU"))
        assertFalse(ics.contains("Old Routine"))
        assertTrue(ics.contains("END:VCALENDAR"))
    }

    @Test
    fun `csv uses entry exerciseKindSnapshot and ics uses local first scheduled weekday stripping CR`() {
        // Catalog exercise changed to TIME later, but historical entry recorded WEIGHT_REPS
        val editedEx = Exercise(id = "ex-1", name = "Bench Press", kind = ExerciseKind.TIME)
        val ses = WorkoutSessionWithDetails(
            session = WorkoutSession("s1", null, "Snapshot Day", SessionStatus.COMPLETED, 1_700_000_000_000L, 1_700_001_000_000L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e1", "s1", editedEx.id, 0, editedEx.name, ExerciseKind.WEIGHT_REPS),
                    sets = listOf(LoggedSet("st1", "e1", 0, weightKg = 80.0, reps = 5, completedAt = 1_700_000_200_000L)),
                ),
            ),
        )
        val csv = ForgeExporters.buildSessionsCsv(listOf(ses), mapOf(editedEx.id to editedEx))
        assertTrue(csv.contains(",weight_reps,"))
        assertFalse(csv.contains(",ex-1,Bench Press,time,"))

        // Routine scheduled only Wednesday & Friday on a Monday in America/New_York
        val nyZone = ZoneId.of("America/New_York")
        val nyMonday = LocalDate.of(2026, 11, 16) // Monday
        val nowNyMs = nyMonday.atTime(23, 30).atZone(nyZone).toInstant().toEpochMilli() // Tuesday UTC, still Monday in NY
        val wedFriRoutine = RoutineWithExercises(
            routine = Routine(id = "rt-wf", name = "Wed\r\nFri Split", scheduledDays = listOf(3, 5)),
            items = listOf(
                RoutineExerciseDetail(
                    prescription = RoutineExercise("rx", "rt-wf", editedEx.id, 0),
                    exercise = editedEx,
                ),
            ),
        )
        val ics = ForgeExporters.buildScheduleIcs(listOf(wedFriRoutine), nowEpochMs = nowNyMs, zoneId = nyZone)
        // First scheduled date on/after Monday 2026-11-16 for WE/FR is Wednesday 2026-11-18
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20261118"))
        assertTrue(ics.contains("RRULE:FREQ=WEEKLY;BYDAY=WE,FR"))
        assertTrue(ics.contains("SUMMARY:Wed\\nFri Split"))
        // No stray CR inside lines (only CRLF line separators)
        assertFalse(ics.replace("\r\n", "").contains("\r"))
    }

    @Test
    fun `csv neutralizes spreadsheet formulas while preserving negative numbers`() {
        val ex = Exercise(id = "ex-f", name = "=HYPERLINK(\"https://evil.test\",\"x\")", kind = ExerciseKind.BODYWEIGHT_REPS)
        val ses = WorkoutSessionWithDetails(
            session = WorkoutSession("s-f", null, "+SUM(A1:A2)", SessionStatus.COMPLETED, 1_700_000_000_000L, 1_700_001_000_000L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e-f", "s-f", ex.id, 0, ex.name, ExerciseKind.BODYWEIGHT_REPS),
                    sets = listOf(
                        LoggedSet(
                            id = "st-f",
                            sessionEntryId = "e-f",
                            position = 0,
                            weightKg = -5.0,
                            reps = 8,
                            completedAt = 1_700_000_200_000L,
                            notes = "@cmd",
                        ),
                    ),
                ),
            ),
        )
        val csv = ForgeExporters.buildSessionsCsv(listOf(ses), mapOf(ex.id to ex))
        assertTrue(csv.contains("'+SUM(A1:A2)"))
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"https://evil.test\"\",\"\"x\"\")\""))
        assertTrue(csv.contains("'@cmd"))
        assertTrue(csv.contains(",-5,8,"))
    }
}
