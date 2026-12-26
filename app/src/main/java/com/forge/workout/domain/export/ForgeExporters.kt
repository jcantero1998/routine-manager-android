package com.forge.workout.domain.export

import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.model.formatRange
import com.forge.workout.domain.model.weekdayShortLabel
import com.forge.workout.domain.util.UnitConverter
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

object ForgeExporters {

    private val CSV_HEADERS = listOf(
        "session_id",
        "session_started_at",
        "session_ended_at",
        "routine_name",
        "exercise_id",
        "exercise_name",
        "exercise_kind",
        "set_index",
        "set_kind",
        "set_side",
        "weight_kg",
        "reps",
        "time_seconds",
        "distance_meters",
        "rpe",
        "rir",
        "completed_at",
        "set_notes",
    )

    fun buildSessionsCsv(
        sessions: List<WorkoutSessionWithDetails>,
        exercisesById: Map<String, Exercise>,
    ): String {
        val rows = mutableListOf(CSV_HEADERS.joinToString(","))
        val ordered = sessions.sortedBy { it.session.startedAt }

        for (sessionBundle in ordered) {
            val ses = sessionBundle.session
            val startedIso = isoOrEmpty(ses.startedAt)
            val endedIso = ses.endedAt?.let(::isoOrEmpty).orEmpty()
            val routineName = ses.routineNameSnapshot

            for (entryWithSets in sessionBundle.entries) {
                val entry = entryWithSets.entry
                val catalogEx = exercisesById[entry.exerciseId]
                val exName = catalogEx?.name ?: entry.exerciseNameSnapshot
                val exKind = pwaKindCode(entry.exerciseKindSnapshot)

                entryWithSets.sets.forEachIndexed { idx, set ->
                    val fields = listOf(
                        ses.id,
                        startedIso,
                        endedIso,
                        routineName,
                        entry.exerciseId,
                        exName,
                        exKind,
                        (idx + 1).toString(),
                        pwaSetKind(set.setType),
                        pwaSide(set.side),
                        set.weightKg?.let { UnitConverter.formatDecimal(it, 2) }.orEmpty(),
                        set.reps?.toString().orEmpty(),
                        set.timeSeconds?.toString().orEmpty(),
                        set.distanceMeters?.let { UnitConverter.formatDecimal(it, 2) }.orEmpty(),
                        set.rpe?.let { UnitConverter.formatDecimal(it, 1) }.orEmpty(),
                        set.rir?.toString().orEmpty(),
                        set.completedAt?.let(::isoOrEmpty).orEmpty(),
                        set.notes,
                    )
                    rows += fields.joinToString(",") { escapeCsv(it) }
                }
            }
        }
        return rows.joinToString("\r\n") + "\r\n"
    }

    fun buildRoutinesReportTxt(
        routines: List<RoutineWithExercises>,
        settings: AppSettings,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): String {
        val rule = "=".repeat(60)
        val subRule = "-".repeat(60)
        val lines = mutableListOf<String>()
        lines += rule
        lines += "  FORGE WORKOUT ROUTINES REPORT"
        lines += rule
        lines += "Generated: ${Instant.ofEpochMilli(nowEpochMs)}"
        lines += "Routines: ${routines.size}"
        lines += ""

        routines.forEachIndexed { rIdx, rwe ->
            val r = rwe.routine
            val archivedTag = if (r.isArchived) " [Archived]" else ""
            lines += subRule
            lines += "${rIdx + 1}. ${r.name}$archivedTag"
            lines += subRule
            if (r.folderGroup.isNotBlank()) lines += "Group: ${r.folderGroup}"
            val daysLabel = if (r.scheduledDays.isEmpty()) "Unscheduled" else {
                r.scheduledDays.sorted().joinToString(", ") { weekdayShortLabel(it) }
            }
            lines += "Scheduled Days: $daysLabel"
            if (r.automatic) lines += "Mode: Hands-Free Enabled"
            lines += "Exercises: ${rwe.items.size}"
            lines += ""

            rwe.items.forEachIndexed { eIdx, detail ->
                val ex = detail.exercise
                val rx = detail.prescription
                val targetParts = buildList {
                    add("${rx.targetSets} sets")
                    val repsText = formatRange(rx.targetReps, rx.targetRepsMax)
                    if (repsText.isNotEmpty()) add("$repsText reps")
                    rx.targetWeightKg?.let { add(UnitConverter.formatWeight(it, settings.weightUnit)) }
                    rx.targetTimeSeconds?.let { add("${it}s") }
                    rx.targetDistanceMeters?.let { add(UnitConverter.formatDistanceMeters(it)) }
                    val rirText = formatRange(rx.targetRir, rx.targetRirMax)
                    if (rirText.isNotEmpty()) add("RIR $rirText")
                    rx.restSeconds?.let { add("${it}s rest") }
                }
                lines += "  ${eIdx + 1}. ${ex.name} — ${targetParts.joinToString(" · ")}"
                if (rx.notes.isNotBlank()) {
                    lines += "     Note: ${rx.notes}"
                }
            }
            lines += ""
        }
        return lines.joinToString("\n")
    }

    fun buildScheduleIcs(
        routines: List<RoutineWithExercises>,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val dtstamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.US)
            .withZone(ZoneOffset.UTC)
            .format(Instant.ofEpochMilli(nowEpochMs))
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()

        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//Forge Workout//Routine Schedule//EN",
            "CALSCALE:GREGORIAN",
            "METHOD:PUBLISH",
        )

        routines.forEach { rwe ->
            val r = rwe.routine
            if (r.isArchived || r.scheduledDays.isEmpty()) return@forEach
            val isoDays = r.scheduledDays.distinct().filter { it in 1..7 }.sorted()
            if (isoDays.isEmpty()) return@forEach
            val byDay = isoDays.mapNotNull { isoDay ->
                when (isoDay) {
                    1 -> "MO"
                    2 -> "TU"
                    3 -> "WE"
                    4 -> "TH"
                    5 -> "FR"
                    6 -> "SA"
                    7 -> "SU"
                    else -> null
                }
            }.joinToString(",")
            if (byDay.isEmpty()) return@forEach

            val firstScheduledDate = (0L..6L).asSequence()
                .map { today.plusDays(it) }
                .first { it.dayOfWeek.value in isoDays }
            val dtstart = firstScheduledDate.format(DateTimeFormatter.BASIC_ISO_DATE)

            lines += "BEGIN:VEVENT"
            lines += "UID:forge-routine-${r.id}@app.local"
            lines += "DTSTAMP:$dtstamp"
            lines += "DTSTART;VALUE=DATE:$dtstart"
            lines += "SUMMARY:${escapeIcsText(r.name)}"
            val desc = rwe.items.joinToString(", ") { it.exercise.name }.ifBlank { "Scheduled workout" }
            lines += "DESCRIPTION:${escapeIcsText(desc)}"
            lines += "RRULE:FREQ=WEEKLY;BYDAY=$byDay"
            lines += "TRANSP:TRANSPARENT"
            lines += "END:VEVENT"
        }

        lines += "END:VCALENDAR"
        return lines.joinToString("\r\n") + "\r\n"
    }

    private val PURE_NUMBER_REGEX = Regex("^-?\\d+(?:\\.\\d+)?$")

    private fun escapeCsv(raw: String): String {
        val safe = if (raw.isNotEmpty() && !PURE_NUMBER_REGEX.matches(raw)) {
            val first = raw[0]
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                "'$raw"
            } else {
                raw
            }
        } else {
            raw
        }
        return if (safe.contains(',') || safe.contains('"') || safe.contains('\n') || safe.contains('\r')) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }

    private fun escapeIcsText(value: String): String = value
        .replace("\r\n", "\n")
        .replace("\r", "")
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\n", "\\n")

    private fun isoOrEmpty(ms: Long): String = Instant.ofEpochMilli(ms).toString()

    private fun pwaKindCode(kind: ExerciseKind): String = when (kind) {
        ExerciseKind.WEIGHT_REPS -> "weight_reps"
        ExerciseKind.WEIGHT_TIME -> "weight_time"
        ExerciseKind.WEIGHT_REPS_TIME_DISTANCE -> "weight_reps_time_distance"
        ExerciseKind.TIME -> "time"
        ExerciseKind.DISTANCE -> "distance"
        ExerciseKind.BODYWEIGHT_REPS -> "bodyweight_reps"
        ExerciseKind.BODYWEIGHT_TIME -> "bodyweight_time"
        ExerciseKind.ASSISTED_REPS -> "assisted_reps"
        ExerciseKind.TABATA -> "tabata"
        ExerciseKind.EMOM -> "emom"
        ExerciseKind.AMRAP -> "amrap"
        ExerciseKind.ISOMETRIC_HOLD -> "isometric_hold"
        ExerciseKind.REST_PAUSE -> "rest_pause"
        ExerciseKind.TEMPO -> "tempo"
    }

    private fun pwaSetKind(type: SetType): String = when (type) {
        SetType.WARMUP -> "warmup"
        SetType.WORKING -> "normal"
        SetType.DROPSET -> "dropset"
        SetType.FAILURE -> "failure"
    }

    private fun pwaSide(side: Side): String = when (side) {
        Side.LEFT -> "left"
        Side.RIGHT -> "right"
        Side.BOTH -> "both"
    }
}
