package com.forge.workout

import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.util.UnitConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class UnitConverterTest {

    @Test
    fun `kg to lb and back roundtrips accurately`() {
        val kg = 100.0
        val lb = UnitConverter.kgToDisplay(kg, WeightUnit.LB)
        assertEquals(220.46, lb, 0.1)
        assertEquals(kg, UnitConverter.displayToKg(lb, WeightUnit.LB), 0.01)
    }

    @Test
    fun `formatWeight renders unit cleanly`() {
        assertEquals("80 kg", UnitConverter.formatWeight(80.0, WeightUnit.KG))
        assertEquals("82.5 kg", UnitConverter.formatWeight(82.5, WeightUnit.KG))
        assertEquals("220.5 lb", UnitConverter.formatWeight(100.0, WeightUnit.LB))
    }

    @Test
    fun `formatDistanceMeters renders 2 decimals below 1 km and km above`() {
        assertEquals("0 m", UnitConverter.formatDistanceMeters(0.0))
        assertEquals("42.5 m", UnitConverter.formatDistanceMeters(42.5))
        assertEquals("125.75 m", UnitConverter.formatDistanceMeters(125.754))
        assertEquals("1.25 km", UnitConverter.formatDistanceMeters(1250.0))
    }

    @Test
    fun `UTC date picker helpers preserve calendar dates across negative zero and positive timezones`() {
        val zones = listOf(
            ZoneId.of("America/New_York"),
            ZoneOffset.UTC,
            ZoneId.of("Asia/Tokyo"),
        )
        val targetDate = LocalDate.of(2026, 6, 15)
        for (zone in zones) {
            val lateEveningLocal = targetDate.atTime(23, 30).atZone(zone).toInstant().toEpochMilli()
            val earlyMorningLocal = targetDate.atTime(0, 30).atZone(zone).toInstant().toEpochMilli()

            val utcPickerFromLate = UnitConverter.localEpochMsToUtcPickerMillis(lateEveningLocal, zone)
            val utcPickerFromEarly = UnitConverter.localEpochMsToUtcPickerMillis(earlyMorningLocal, zone)
            assertEquals(targetDate, Instant.ofEpochMilli(utcPickerFromLate).atZone(ZoneOffset.UTC).toLocalDate())
            assertEquals(targetDate, Instant.ofEpochMilli(utcPickerFromEarly).atZone(ZoneOffset.UTC).toLocalDate())

            val noonMs = UnitConverter.utcPickerMillisToLocalNoonMs(utcPickerFromLate, zone)
            assertEquals(targetDate, Instant.ofEpochMilli(noonMs).atZone(zone).toLocalDate())
            val startDayMs = UnitConverter.utcPickerMillisToLocalStartOfDayMs(utcPickerFromEarly, zone)
            assertEquals(targetDate, Instant.ofEpochMilli(startDayMs).atZone(zone).toLocalDate())
        }
    }

    @Test
    fun `matchesSearch strips accents and ignores case`() {
        assertTrue(UnitConverter.matchesSearch("Press de Banca Inclinado", "banca"))
        assertTrue(UnitConverter.matchesSearch("Extensión de Cuádriceps", "extension cuadriceps".take(9)))
        assertFalse(UnitConverter.matchesSearch("Bench Press", "Squat"))
    }

    @Test
    fun `adaptiveWeightStepDisplay chooses fine step for dumbbells cables and light loads`() {
        assertEquals(1.0, UnitConverter.adaptiveWeightStepDisplay(WeightUnit.KG, 12.5, listOf(Equipment.CABLE)), 0.001)
        assertEquals(1.0, UnitConverter.adaptiveWeightStepDisplay(WeightUnit.KG, 40.0, listOf(Equipment.DUMBBELL)), 0.001)
        assertEquals(1.0, UnitConverter.adaptiveWeightStepDisplay(WeightUnit.KG, 20.0, listOf(Equipment.BARBELL)), 0.001)
        assertEquals(2.5, UnitConverter.adaptiveWeightStepDisplay(WeightUnit.KG, 80.0, listOf(Equipment.BARBELL)), 0.001)
        assertEquals(2.5, UnitConverter.adaptiveWeightStepDisplay(WeightUnit.LB, 90.0, listOf(Equipment.DUMBBELL)), 0.001)
        assertEquals(5.0, UnitConverter.adaptiveWeightStepDisplay(WeightUnit.LB, 185.0, listOf(Equipment.BARBELL)), 0.001)
    }
}
