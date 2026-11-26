package com.forge.workout.domain.mesocycle

import com.forge.workout.domain.model.MesoProgressionMode
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.isDeloadWeek
import com.forge.workout.domain.model.resolveMesoWeek
import com.forge.workout.domain.util.UnitConverter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

data class MesoWeekProgression(
    val weekIndex: Int,
    val deload: Boolean,
    val multiplier: Double?,
    val addKg: Double,
)

data class MesoWeekAdherence(
    val weekIndex: Int,
    val plannedDays: Int,
    val completedDays: Int,
    val sessionCount: Int,
)

data class MesoAdherence(
    val weeks: List<MesoWeekAdherence>,
    val plannedDays: Int,
    val completedDays: Int,
    val sessionCount: Int,
    val ratio: Double,
)

data class ActiveMesoToday(
    val mesocycle: Mesocycle,
    val weekIndex: Int,
    /** 0 = Monday .. 6 = Sunday */
    val dayIndex: Int,
    val routineId: String?,
)

object MesocycleProgressionEngine {

    /**
     * Rule precedence matches PWA `mesoWeekProgression`:
     * 1. Manual week override `progressionOverridePct` -> `pct / 100.0`
     * 2. Deload week -> `deloadFactorPct / 100.0`
     * 3. Progression mode: `NONE` -> 1.0, `PERCENT` -> `1 + (perWeek/100)*weekIndex`, `ABSOLUTE` -> `+perWeek * weekIndex`
     */
    fun weekProgression(
        meso: Mesocycle,
        weekIndex: Int,
    ): MesoWeekProgression {
        val deload = isDeloadWeek(meso, weekIndex)
        val override = meso.weekOverrides.firstOrNull { it.weekIndex == weekIndex }

        if (override?.progressionOverridePct != null) {
            return MesoWeekProgression(
                weekIndex = weekIndex,
                deload = deload,
                multiplier = override.progressionOverridePct / 100.0,
                addKg = 0.0,
            )
        }

        if (deload) {
            return MesoWeekProgression(
                weekIndex = weekIndex,
                deload = true,
                multiplier = meso.progression.deloadFactorPct / 100.0,
                addKg = 0.0,
            )
        }

        return when (meso.progression.mode) {
            MesoProgressionMode.PERCENT -> MesoWeekProgression(
                weekIndex = weekIndex,
                deload = false,
                multiplier = 1.0 + (meso.progression.perWeek / 100.0) * weekIndex,
                addKg = 0.0,
            )
            MesoProgressionMode.ABSOLUTE -> MesoWeekProgression(
                weekIndex = weekIndex,
                deload = false,
                multiplier = null,
                addKg = meso.progression.perWeek * weekIndex,
            )
            MesoProgressionMode.NONE -> MesoWeekProgression(
                weekIndex = weekIndex,
                deload = false,
                multiplier = 1.0,
                addKg = 0.0,
            )
        }
    }

    fun suggestedWeightKg(
        meso: Mesocycle,
        weekIndex: Int,
        baseWeightKg: Double,
    ): Double {
        val p = weekProgression(meso, weekIndex)
        return if (p.multiplier != null) baseWeightKg * p.multiplier else baseWeightKg + p.addKg
    }

    fun formatProgressionLabel(
        prog: MesoWeekProgression,
        unit: WeightUnit,
    ): String {
        val ovDeloadPrefix = if (prog.deload) "Deload · " else ""
        return when {
            prog.multiplier != null -> {
                val pct = ((prog.multiplier - 1.0) * 100.0).roundToInt()
                when {
                    prog.deload -> "Deload ${((prog.multiplier) * 100.0).roundToInt()}%"
                    pct > 0 -> "+$pct%"
                    pct < 0 -> "$pct%"
                    else -> "Baseline"
                }
            }
            prog.addKg != 0.0 -> {
                val displayAdd = UnitConverter.kgToDisplay(prog.addKg, unit)
                val sign = if (displayAdd > 0) "+" else ""
                "$ovDeloadPrefix$sign${UnitConverter.formatDecimal(displayAdd, 1)} ${unit.symbol}"
            }
            else -> if (prog.deload) "Deload" else "Baseline"
        }
    }

    fun currentWeekIndex(
        meso: Mesocycle,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Int? {
        val startMs = meso.startDate ?: return null
        val startDate = Instant.ofEpochMilli(startMs).atZone(zone).toLocalDate()
        val diffDays = ChronoUnit.DAYS.between(startDate, today)
        if (diffDays < 0L) return null
        val weekIdx = (diffDays / 7L).toInt()
        return if (weekIdx in 0 until meso.weekCount) weekIdx else null
    }

    fun activeMesoToday(
        mesocycles: List<Mesocycle>,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): ActiveMesoToday? {
        val dayIdx = (today.dayOfWeek.value - 1).coerceIn(0, 6)
        for (meso in mesocycles) {
            if (meso.isArchived) continue
            val wk = currentWeekIndex(meso, today, zone) ?: continue
            val days = resolveMesoWeek(meso, wk)
            return ActiveMesoToday(
                mesocycle = meso,
                weekIndex = wk,
                dayIndex = dayIdx,
                routineId = days.getOrNull(dayIdx),
            )
        }
        return null
    }

    fun computeAdherence(
        meso: Mesocycle,
        sessions: List<WorkoutSession>,
    ): MesoAdherence {
        val linked = sessions.filter {
            it.status == SessionStatus.COMPLETED && it.mesocycleId == meso.id
        }
        val doneDaysByWeek = mutableMapOf<Int, MutableSet<Int>>()
        val sessionsByWeek = mutableMapOf<Int, Int>()

        for (s in linked) {
            val wk = s.mesoWeekIndex ?: continue
            sessionsByWeek[wk] = (sessionsByWeek[wk] ?: 0) + 1
            val day = s.mesoDay ?: continue
            doneDaysByWeek.getOrPut(wk) { mutableSetOf() }.add(day)
        }

        val weeks = mutableListOf<MesoWeekAdherence>()
        var totalPlanned = 0
        var totalCompleted = 0
        var totalSessions = 0

        for (wk in 0 until meso.weekCount) {
            val resolved = resolveMesoWeek(meso, wk)
            val planned = resolved.mapIndexedNotNull { idx, rId -> if (rId != null) idx else null }.toSet()
            val done = doneDaysByWeek[wk].orEmpty()
            val completed = planned.count { it in done }
            val sesCount = sessionsByWeek[wk] ?: 0
            weeks += MesoWeekAdherence(
                weekIndex = wk,
                plannedDays = planned.size,
                completedDays = completed,
                sessionCount = sesCount,
            )
            totalPlanned += planned.size
            totalCompleted += completed
            totalSessions += sesCount
        }

        return MesoAdherence(
            weeks = weeks,
            plannedDays = totalPlanned,
            completedDays = totalCompleted,
            sessionCount = totalSessions,
            ratio = if (totalPlanned == 0) 0.0 else totalCompleted.toDouble() / totalPlanned.toDouble(),
        )
    }
}
