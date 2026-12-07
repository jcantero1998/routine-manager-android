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
        AppLanguage.ES -> Locale.forLanguageTag("es-ES")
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

    fun emomPrep(es: Boolean, rounds: Int): String =
        if (es) "Prepárate. EMOM $rounds minutos" else "Get ready. EMOM $rounds rounds"

    fun emomIntervalStart(es: Boolean, round: Int, totalRounds: Int, targetReps: Int): String =
        if (es) "Minuto $round de $totalRounds. Haz $targetReps repeticiones" else "Round $round of $totalRounds. Do $targetReps reps"

    fun emomComplete(es: Boolean): String =
        if (es) "EMOM completado" else "EMOM complete"

    fun amrapPrep(es: Boolean, minutes: Int): String =
        if (es) "Prepárate. AMRAP $minutes minutos" else "Get ready. AMRAP $minutes minutes"

    fun amrapHalfway(es: Boolean): String =
        if (es) "Mitad del tiempo" else "Halfway there"

    fun amrapComplete(es: Boolean, rounds: Int): String =
        if (es) "Tiempo. $rounds rondas completadas" else "Time. $rounds rounds completed"

    fun holdPrep(es: Boolean): String =
        if (es) "Prepárate para aguantar" else "Get into position"

    fun holdStart(es: Boolean, seconds: Int): String =
        if (es) "Aguanta $seconds segundos" else "Hold for $seconds seconds"

    fun holdComplete(es: Boolean): String =
        if (es) "Aguante completado" else "Hold complete"

    fun restPauseMiniRest(es: Boolean, seconds: Int): String =
        if (es) "Mini descanso de $seconds segundos" else "Mini rest $seconds seconds"

    fun restPauseNextMiniSet(es: Boolean, miniSetNumber: Int): String =
        if (es) "Mini serie $miniSetNumber. Ya" else "Mini set $miniSetNumber. Go"

    fun tempoEccentric(es: Boolean): String =
        if (es) "Baja" else "Lower"

    fun tempoBottomPause(es: Boolean): String =
        if (es) "Pausa" else "Hold"

    fun tempoConcentric(es: Boolean): String =
        if (es) "Sube" else "Lift"

    fun tempoTopPause(es: Boolean): String =
        if (es) "Arriba" else "Top"

    fun tempoComplete(es: Boolean): String =
        if (es) "Serie con tempo completada" else "Tempo set complete"

    fun circuitTransition(es: Boolean, seconds: Int, nextStationName: String): String =
        if (es) "Pasa a $nextStationName en $seconds segundos" else "Move to $nextStationName in $seconds seconds"

    fun circuitRoundRest(es: Boolean, seconds: Int): String =
        if (es) "Fin de vuelta. Descanso $seconds segundos" else "Round complete. Rest $seconds seconds"

    fun circuitStationStart(es: Boolean, stationName: String): String =
        if (es) "Estación: $stationName. Ya" else "Station: $stationName. Go"
}
