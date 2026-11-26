package com.forge.workout.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class MesoProgressionMode(val displayName: String) {
    NONE("No Progression"),
    PERCENT("Weekly %"),
    ABSOLUTE("Weekly Weight (+kg)"),
}

@Serializable
data class MesoProgression(
    val mode: MesoProgressionMode = MesoProgressionMode.NONE,
    val perWeek: Double = 0.0,
    val deloadWeeks: List<Int> = emptyList(),
    val deloadFactorPct: Int = 60,
)

@Serializable
data class MesoWeekOverride(
    val weekIndex: Int,
    val label: String = "",
    val deload: Boolean = false,
    /** Length 7 list of routineId or null (0 = Monday .. 6 = Sunday). Null means inherit baseWeek. */
    val days: List<String?>? = null,
    val progressionOverridePct: Int? = null,
)

@Serializable
data class Mesocycle(
    val id: String,
    val name: String,
    val notes: String = "",
    val startDate: Long? = null,
    val weekCount: Int = 4,
    /** Length 7 list of routineId or null (0 = Monday .. 6 = Sunday). */
    val baseWeek: List<String?> = emptyBaseWeek(),
    val weekOverrides: List<MesoWeekOverride> = emptyList(),
    val progression: MesoProgression = MesoProgression(),
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

fun emptyBaseWeek(): List<String?> = List(7) { null }

fun normalizeWeekDays(days: List<String?>?): List<String?> =
    List(7) { idx -> days?.getOrNull(idx) }

fun resolveMesoWeek(meso: Mesocycle, weekIndex: Int): List<String?> {
    val overrideDays = meso.weekOverrides.firstOrNull { it.weekIndex == weekIndex }?.days
    return normalizeWeekDays(overrideDays ?: meso.baseWeek)
}

fun isDeloadWeek(meso: Mesocycle, weekIndex: Int): Boolean {
    val ov = meso.weekOverrides.firstOrNull { it.weekIndex == weekIndex }
    return (ov?.deload == true) || (weekIndex in meso.progression.deloadWeeks)
}

fun scrubRoutineFromMesocycle(meso: Mesocycle, deletedRoutineId: String): Mesocycle? {
    var changed = false
    val cleanedBase = meso.baseWeek.map {
        if (it == deletedRoutineId) {
            changed = true
            null
        } else it
    }
    val cleanedOverrides = meso.weekOverrides.map { ov ->
        val days = ov.days
        if (days != null && days.any { it == deletedRoutineId }) {
            changed = true
            ov.copy(days = days.map { if (it == deletedRoutineId) null else it })
        } else {
            ov
        }
    }
    if (!changed) return null
    return meso.copy(
        baseWeek = cleanedBase,
        weekOverrides = cleanedOverrides,
        updatedAt = System.currentTimeMillis(),
    )
}
