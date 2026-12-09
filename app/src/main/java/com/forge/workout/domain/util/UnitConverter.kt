package com.forge.workout.domain.util

import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.WeightUnit
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object UnitConverter {
    private const val KG_TO_LB = 2.20462262185

    fun kgToDisplay(kg: Double, unit: WeightUnit): Double = when (unit) {
        WeightUnit.KG -> kg
        WeightUnit.LB -> kg * KG_TO_LB
    }

    fun displayToKg(displayValue: Double, unit: WeightUnit): Double = when (unit) {
        WeightUnit.KG -> displayValue
        WeightUnit.LB -> displayValue / KG_TO_LB
    }

    fun weightStepDisplay(unit: WeightUnit): Double = when (unit) {
        WeightUnit.KG -> 2.5
        WeightUnit.LB -> 5.0
    }

    fun weightStepOptionsDisplay(unit: WeightUnit): List<Double> = when (unit) {
        WeightUnit.KG -> listOf(0.5, 1.0, 2.5)
        WeightUnit.LB -> listOf(1.0, 2.5, 5.0)
    }

    fun adaptiveWeightStepDisplay(
        unit: WeightUnit,
        currentDisplayWeight: Double,
        equipment: List<Equipment> = emptyList(),
    ): Double {
        val isPrecision = equipment.isNotEmpty() &&
            equipment.any {
                it == Equipment.DUMBBELL ||
                    it == Equipment.CABLE ||
                    it == Equipment.KETTLEBELL ||
                    it == Equipment.BAND
            } &&
            equipment.none { it == Equipment.BARBELL }
        return when (unit) {
            WeightUnit.KG -> if (isPrecision || (currentDisplayWeight > 0.0 && currentDisplayWeight < 30.0)) 1.0 else 2.5
            WeightUnit.LB -> if (isPrecision || (currentDisplayWeight > 0.0 && currentDisplayWeight < 65.0)) 2.5 else 5.0
        }
    }

    fun formatDecimal(value: Double, maxDecimals: Int = 1): String {
        val factor = when (maxDecimals) {
            0 -> 1.0
            1 -> 10.0
            else -> 100.0
        }
        val rounded = (value * factor).roundToLong() / factor
        return if (abs(rounded - rounded.toLong().toDouble()) < 1e-6) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.${maxDecimals}f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    fun formatWeight(kg: Double, unit: WeightUnit, includeUnit: Boolean = true): String {
        val display = kgToDisplay(kg, unit)
        val formatted = formatDecimal(display, 1)
        return if (includeUnit) "$formatted ${unit.symbol}" else formatted
    }

    fun formatVolume(volumeKg: Double, unit: WeightUnit): String {
        val display = kgToDisplay(volumeKg, unit)
        return if (display >= 10_000) {
            val k = display / 1000.0
            "${formatDecimal(k, 1)}k ${unit.symbol}"
        } else {
            "${formatDecimal(display, 0)} ${unit.symbol}"
        }
    }

    fun formatDurationMs(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatCountdownSeconds(totalSeconds: Int): String {
        val absSec = abs(totalSeconds)
        val mins = absSec / 60
        val secs = absSec % 60
        val prefix = if (totalSeconds < 0) "-" else ""
        return String.format(Locale.US, "%s%d:%02d", prefix, mins, secs)
    }

    fun formatDistanceMeters(meters: Double): String {
        return if (meters >= 1000.0) {
            "${formatDecimal(meters / 1000.0, 2)} km"
        } else {
            "${formatDecimal(meters, 2)} m"
        }
    }

    /**
     * Converts a local epoch-ms timestamp to UTC midnight of the same calendar date
     * as expected by Material 3 `DatePickerDialog` (`initialSelectedDateMillis`).
     */
    fun localEpochMsToUtcPickerMillis(
        localEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val localDate = Instant.ofEpochMilli(localEpochMs).atZone(zoneId).toLocalDate()
        return localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }

    /**
     * Converts a UTC midnight millis selected by Material 3 `DatePickerDialog`
     * into local noon (12:00) of that exact calendar date in [zoneId].
     */
    fun utcPickerMillisToLocalNoonMs(
        utcPickerMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val date = Instant.ofEpochMilli(utcPickerMillis).atZone(ZoneOffset.UTC).toLocalDate()
        return date.atTime(12, 0).atZone(zoneId).toInstant().toEpochMilli()
    }

    /**
     * Converts a UTC midnight millis selected by Material 3 `DatePickerDialog`
     * into local start-of-day (00:00) of that exact calendar date in [zoneId].
     */
    fun utcPickerMillisToLocalStartOfDayMs(
        utcPickerMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val date = Instant.ofEpochMilli(utcPickerMillis).atZone(ZoneOffset.UTC).toLocalDate()
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

    fun normalizeSearch(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""
        var isAscii = true
        for (i in 0 until trimmed.length) {
            if (trimmed[i].code >= 128) {
                isAscii = false
                break
            }
        }
        if (isAscii) {
            return trimmed.lowercase(Locale.ROOT)
        }
        val decomposed = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
        return decomposed.replace(DIACRITICS_REGEX, "")
            .lowercase(Locale.ROOT)
    }

    fun matchesSearch(candidate: String, query: String): Boolean {
        val q = normalizeSearch(query)
        if (q.isEmpty()) return true
        return normalizeSearch(candidate).contains(q)
    }
}
