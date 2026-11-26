package com.forge.workout.ui.exercises

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.forge.workout.R
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.formatRange
import com.forge.workout.domain.util.UnitConverter

@Composable
fun formatExerciseTargetsSummary(
    exercise: Exercise,
    settings: AppSettings,
): String {
    val parts = mutableListOf<String>()
    exercise.defaultSets?.let { parts += pluralStringResource(R.plurals.plural_sets, it, it) }
    if (exercise.kind.requiresReps) {
        val repsStr = formatRange(exercise.defaultReps, exercise.defaultRepsMax)
        if (repsStr.isNotEmpty()) parts += stringResource(R.string.common_reps_value, repsStr)
    }
    if (exercise.kind.requiresWeight || exercise.defaultWeightKg != null) {
        exercise.defaultWeightKg?.let { parts += UnitConverter.formatWeight(it, settings.weightUnit) }
    }
    if (exercise.kind.requiresTime) {
        exercise.defaultTimeSeconds?.let { parts += stringResource(R.string.common_seconds_short, it) }
    }
    if (exercise.kind.requiresDistance) {
        exercise.defaultDistanceMeters?.let { parts += UnitConverter.formatDistanceMeters(it) }
    }
    val rirStr = formatRange(exercise.defaultRir, exercise.defaultRirMax)
    if (rirStr.isNotEmpty()) parts += stringResource(R.string.common_rir_value, rirStr)
    exercise.defaultRestSeconds?.let { parts += stringResource(R.string.common_rest_seconds_short, it) }
    return parts.joinToString(" · ")
}
