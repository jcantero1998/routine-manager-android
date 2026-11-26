package com.forge.workout

import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.util.PlateCalculator
import com.forge.workout.domain.util.UnitConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlateCalculatorTest {

    @Test
    fun `solves standard barbell load greedily with zero remainder`() {
        val result = PlateCalculator.solve(
            targetTotalKg = 100.0,
            barWeightKg = 20.0,
        )
        assertEquals(100.0, result.achievedTotalKg, 0.001)
        assertEquals(listOf(25.0, 15.0), result.platesPerSideKg)
        assertEquals(0.0, result.remainderPerSideKg, 0.001)
        assertFalse(result.hasRemainder)
    }

    @Test
    fun `groups duplicate plates per side in descending order`() {
        val result = PlateCalculator.solve(
            targetTotalKg = 145.0,
            barWeightKg = 20.0,
        )
        // 125 / 2 = 62.5 kg per side -> 25 + 25 + 10 + 2.5
        assertEquals(145.0, result.achievedTotalKg, 0.001)
        assertEquals(
            listOf(25.0 to 2, 10.0 to 1, 2.5 to 1),
            result.groupedPlates,
        )
        assertFalse(result.hasRemainder)
    }

    @Test
    fun `reports remainder when exact target cannot be matched with available plates`() {
        val result = PlateCalculator.solve(
            targetTotalKg = 62.5,
            barWeightKg = 20.0,
            availablePlatesKg = listOf(20.0, 10.0, 5.0, 2.5),
        )
        // 42.5 / 2 = 21.25 kg per side -> max achievable is 20.0 per side (total 60.0), remainder 1.25 kg
        assertEquals(60.0, result.achievedTotalKg, 0.001)
        assertEquals(listOf(20.0), result.platesPerSideKg)
        assertEquals(1.25, result.remainderPerSideKg, 0.001)
        assertTrue(result.hasRemainder)
    }

    @Test
    fun `target at or below bar weight yields zero plates per side`() {
        val result = PlateCalculator.solve(
            targetTotalKg = 15.0,
            barWeightKg = 20.0,
        )
        assertTrue(result.platesPerSideKg.isEmpty())
        assertEquals(20.0, result.achievedTotalKg, 0.001)
        assertEquals(0.0, result.remainderPerSideKg, 0.001)
        assertFalse(result.hasRemainder)
    }

    @Test
    fun `enforces max plates per side cap on extreme target`() {
        val result = PlateCalculator.solve(
            targetTotalKg = 1000.0,
            barWeightKg = 20.0,
            availablePlatesKg = listOf(1.25),
        )
        assertEquals(30, result.platesPerSideKg.size)
        assertTrue(result.hasRemainder)
        assertTrue(result.achievedTotalKg < 1000.0)
    }

    @Test
    fun `solveForUnit solves native LB plates around 45 lb barbell`() {
        val targetKg = UnitConverter.displayToKg(135.0, WeightUnit.LB)
        val barKg = UnitConverter.displayToKg(45.0, WeightUnit.LB)
        val result = PlateCalculator.solveForUnit(
            targetTotalKg = targetKg,
            barWeightKg = barKg,
            unit = WeightUnit.LB,
        )
        assertEquals(135.0, UnitConverter.kgToDisplay(result.achievedTotalKg, WeightUnit.LB), 0.1)
        assertEquals(1, result.platesPerSideKg.size)
        assertEquals(45.0, UnitConverter.kgToDisplay(result.platesPerSideKg.single(), WeightUnit.LB), 0.1)
        assertFalse(result.hasRemainder)
    }
}
