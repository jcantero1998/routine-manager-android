package com.forge.workout.domain.util

import com.forge.workout.domain.model.WeightUnit
import kotlin.math.max

data class PlateLoadResult(
    val targetTotalKg: Double,
    val barWeightKg: Double,
    val achievedTotalKg: Double,
    val platesPerSideKg: List<Double>,
    val remainderPerSideKg: Double,
) {
    val hasRemainder: Boolean get() = remainderPerSideKg > 0.05

    val groupedPlates: List<Pair<Double, Int>>
        get() = platesPerSideKg
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.key }
            .map { it.key to it.value }
}

object PlateCalculator {
    const val MAX_PLATES_PER_SIDE = 30
    val DEFAULT_PLATES_KG = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)
    val DEFAULT_PLATES_LB = listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5)

    fun solveForUnit(
        targetTotalKg: Double,
        barWeightKg: Double,
        unit: WeightUnit,
        configuredPlatesKg: List<Double> = DEFAULT_PLATES_KG,
    ): PlateLoadResult {
        if (unit == WeightUnit.KG) {
            return solve(targetTotalKg, barWeightKg, configuredPlatesKg)
        }
        val usesUntouchedKgDefaults = configuredPlatesKg.size == DEFAULT_PLATES_KG.size &&
            configuredPlatesKg.zip(DEFAULT_PLATES_KG).all { (a, b) -> kotlin.math.abs(a - b) < 1e-4 }
        val platesInLb = if (usesUntouchedKgDefaults) {
            DEFAULT_PLATES_LB
        } else {
            configuredPlatesKg.map { UnitConverter.kgToDisplay(it, WeightUnit.LB) }
        }
        val targetLb = UnitConverter.kgToDisplay(targetTotalKg, WeightUnit.LB)
        val barLb = UnitConverter.kgToDisplay(barWeightKg, WeightUnit.LB)
        val lbResult = solve(
            targetTotalKg = targetLb,
            barWeightKg = barLb,
            availablePlatesKg = platesInLb,
        )
        return PlateLoadResult(
            targetTotalKg = UnitConverter.displayToKg(lbResult.targetTotalKg, WeightUnit.LB),
            barWeightKg = UnitConverter.displayToKg(lbResult.barWeightKg, WeightUnit.LB),
            achievedTotalKg = UnitConverter.displayToKg(lbResult.achievedTotalKg, WeightUnit.LB),
            platesPerSideKg = lbResult.platesPerSideKg.map { UnitConverter.displayToKg(it, WeightUnit.LB) },
            remainderPerSideKg = UnitConverter.displayToKg(lbResult.remainderPerSideKg, WeightUnit.LB),
        )
    }

    fun solve(
        targetTotalKg: Double,
        barWeightKg: Double,
        availablePlatesKg: List<Double> = DEFAULT_PLATES_KG,
    ): PlateLoadResult {
        val safeBar = barWeightKg.coerceAtLeast(0.0)
        val safeTarget = targetTotalKg.coerceAtLeast(0.0)
        val sortedPlates = availablePlatesKg
            .filter { it > 0.0 && it.isFinite() }
            .distinct()
            .sortedDescending()

        if (safeTarget <= safeBar + 1e-6 || sortedPlates.isEmpty()) {
            return PlateLoadResult(
                targetTotalKg = safeTarget,
                barWeightKg = safeBar,
                achievedTotalKg = safeBar,
                platesPerSideKg = emptyList(),
                remainderPerSideKg = max(0.0, (safeTarget - safeBar) / 2.0),
            )
        }

        var remainingPerSide = (safeTarget - safeBar) / 2.0
        val chosen = mutableListOf<Double>()

        for (plate in sortedPlates) {
            while (remainingPerSide + 1e-4 >= plate && chosen.size < MAX_PLATES_PER_SIDE) {
                chosen += plate
                remainingPerSide -= plate
            }
            if (chosen.size >= MAX_PLATES_PER_SIDE) break
        }

        val achieved = safeBar + chosen.sum() * 2.0
        val remainder = max(0.0, (safeTarget - achieved) / 2.0)

        return PlateLoadResult(
            targetTotalKg = safeTarget,
            barWeightKg = safeBar,
            achievedTotalKg = achieved,
            platesPerSideKg = chosen,
            remainderPerSideKg = remainder,
        )
    }
}
