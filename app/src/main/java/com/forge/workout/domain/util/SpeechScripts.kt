package com.forge.workout.domain.util

import com.forge.workout.domain.model.AppLanguage
import java.util.Locale

object SpeechScripts {

    fun targetLocale(
        language: AppLanguage,
        systemLocale: Locale = Locale.getDefault(),
    ): Locale = when (language) {
        AppLanguage.SYSTEM -> systemLocale
        AppLanguage.EN -> Locale.ENGLISH
        AppLanguage.ES -> Locale("es", "ES")
    }

    fun isSpanish(
        language: AppLanguage,
        systemLocale: Locale = Locale.getDefault(),
    ): Boolean = targetLocale(language, systemLocale).language.equals("es", ignoreCase = true)

    fun workoutComplete(es: Boolean): String =
        if (es) "Entrenamiento completado" else "Workout complete"

    fun nextExerciseSet(es: Boolean, exerciseName: String, setNumber: Int, targetSpeech: String): String =
        if (es) {
            if (targetSpeech.isBlank()) {
                "Siguiente: $exerciseName. Serie $setNumber."
            } else {
                "Siguiente: $exerciseName. Serie $setNumber. $targetSpeech"
            }
        } else {
            if (targetSpeech.isBlank()) {
                "Next: $exerciseName. Set $setNumber."
            } else {
                "Next: $exerciseName. Set $setNumber. $targetSpeech"
            }
        }

    fun exerciseSet(es: Boolean, exerciseName: String, setNumber: Int): String =
        if (es) "$exerciseName. Serie $setNumber" else "$exerciseName. Set $setNumber"

    fun go(es: Boolean): String = if (es) "Empieza" else "Go"

    fun restSecondsNext(es: Boolean, seconds: Int, nextLabel: String): String =
        if (es) {
            "Descanso $seconds segundos. Siguiente: $nextLabel"
        } else {
            "Rest $seconds seconds. Next: $nextLabel"
        }

    fun sideSuffix(es: Boolean, secondSide: Boolean): String = when {
        es && secondSide -> " · 2.º lado"
        es -> " · 1.er lado"
        secondSide -> " · 2nd Side"
        else -> " · 1st Side"
    }

    fun nextSetLabel(es: Boolean, exerciseName: String, setNumber: Int): String =
        if (es) "$exerciseName · Serie $setNumber" else "$exerciseName · Set $setNumber"

    fun workoutFinish(es: Boolean): String =
        if (es) "Fin del entreno" else "Workout finish"

    fun defaultWorkoutTitle(es: Boolean): String =
        if (es) "Entrenamiento" else "Workout"

    fun restLabel(es: Boolean): String =
        if (es) "Descanso" else "Rest"

    fun workingSetLabel(es: Boolean): String =
        if (es) "Serie de trabajo" else "Working set"

    fun repsTargetLabel(es: Boolean, reps: Int): String =
        if (es) "$reps reps" else "$reps reps"

    fun secondsSpeech(es: Boolean, seconds: Int): String =
        if (es) "$seconds segundos" else "$seconds seconds"

    fun tabataPrep(es: Boolean, rounds: Int): String =
        if (es) "Prepárate. Tabata $rounds rondas" else "Get ready. Tabata $rounds rounds"

    fun tabataRoundWork(es: Boolean, round: Int, totalRounds: Int): String =
        if (es) "Ronda $round de $totalRounds. Trabajo" else "Round $round of $totalRounds. Work"

    fun tabataRest(es: Boolean): String =
        if (es) "Descanso" else "Rest"

    fun tabataComplete(es: Boolean): String =
        if (es) "Tabata completado" else "Tabata complete"
}
