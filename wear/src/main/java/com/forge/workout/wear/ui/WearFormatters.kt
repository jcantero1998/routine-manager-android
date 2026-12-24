package com.forge.workout.wear.ui

import com.forge.workout.wear.protocol.WearEntrySummary
import com.forge.workout.wear.protocol.WearSetSummary
import java.util.Locale
import kotlin.math.abs

fun resolveWeightModeLabel(
    entry: WearEntrySummary,
    weightDisplayValue: Double?,
    strings: WearUiStrings,
): String? {
    val w = weightDisplayValue ?: return null
    if (entry.usesBodyweight && w == 0.0) return null
    val base = when {
        entry.isAssisted || (entry.usesBodyweight && w < 0.0) -> strings.assistedTag
        entry.usesBodyweight && w > 0.0 -> strings.addedTag
        entry.weightCountMode == "PER_SIDE" -> strings.perSideTag
        else -> strings.totalTag
    }
    return if (!entry.usesBodyweight && !entry.isAssisted && !entry.weightIncludesBar && entry.barWeightDisplay != null) {
        "$base ${strings.plusBarTag(entry.barWeightDisplay!!)}"
    } else {
        base
    }
}

fun formatSetSummary(
    entry: WearEntrySummary,
    set: WearSetSummary,
    strings: WearUiStrings,
    includeModeTag: Boolean = true,
): String {
    val modeTag = if (includeModeTag) {
        resolveWeightModeLabel(entry, set.weightDisplayValue, strings)
    } else {
        null
    }
    return buildList {
        val weightLabel = set.weightFormatted
            ?: if (entry.usesBodyweight) strings.bodyweight else null
        if (weightLabel != null) {
            add(if (modeTag != null) "$weightLabel ($modeTag)" else weightLabel)
        }
        set.repsFormatted?.let { add("$it ${strings.repsUnit}") }
        set.durationFormatted?.let { add(it) }
        set.distanceFormatted?.let { add(it) }
        add(strings.setLabel(set.position + 1, entry.totalSets))
    }.joinToString(" · ")
}

fun formatSecondsClock(totalSeconds: Int): String {
    val prefix = if (totalSeconds < 0) "-" else ""
    val s = abs(totalSeconds)
    return String.format(Locale.US, "%s%02d:%02d", prefix, s / 60, s % 60)
}

/**
 * Accumulates fine-grained rotary crown/bezel scroll events into discrete stepper ticks
 * to avoid flooding Bluetooth commands and haptics from single detents.
 */
class RotaryStepAccumulator(
    private val thresholdPx: Float = 48f,
) {
    private var accumulatedPx: Float = 0f

    fun onScroll(deltaPixels: Float): Int {
        if (deltaPixels == 0f || thresholdPx <= 0f) return 0
        if ((accumulatedPx > 0f && deltaPixels < 0f) || (accumulatedPx < 0f && deltaPixels > 0f)) {
            accumulatedPx = 0f
        }
        accumulatedPx += deltaPixels
        val steps = (accumulatedPx / thresholdPx).toInt()
        if (steps != 0) {
            accumulatedPx -= steps * thresholdPx
        }
        return steps
    }

    fun reset() {
        accumulatedPx = 0f
    }
}
