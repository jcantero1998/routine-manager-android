package com.forge.workout.wear.ui

import java.util.Locale

data class WearUiStrings(
    val idleTitle: String,
    val idleSubtitle: String,
    val phoneUnreachable: String,
    val refresh: String,
    val restLabel: String,
    val restPausedLabel: String,
    val restOverLabel: String,
    val nextExerciseLabel: String,
    val upNextPrefix: String,
    val perSideTag: String,
    val totalTag: String,
    val plusBarTag: (String) -> String,
    val assistedTag: String,
    val addedTag: String,
    val bodyweight: String,
    val repsUnit: String,
    val setLabel: (Int, Int) -> String,
    val exerciseCounter: (Int, Int) -> String,
    val firstSideBtn: String,
    val secondSideBtn: String,
    val completeSetBtn: (Int) -> String,
    val skipBtn: String,
    val resumeBtn: String,
    val pauseBtn: String,
    val startRestBtn: String,
    val allDoneTitle: String,
    val allDoneSubtitle: String,
    val exerciseDone: String,
    val adjustTitle: String,
    val weightHeader: String,
    val repsHeader: String,
    val outlineTitle: String,
) {
    companion object {
        fun forLanguage(languageCode: String): WearUiStrings {
            val isEs = when (languageCode.lowercase()) {
                "es" -> true
                "en" -> false
                else -> Locale.getDefault().language == "es"
            }
            return if (isEs) ES else EN
        }

        private val ES = WearUiStrings(
            idleTitle = "Sin rutina activa",
            idleSubtitle = "Inicia un entrenamiento en tu móvil",
            phoneUnreachable = "Móvil no conectado",
            refresh = "Actualizar",
            restLabel = "DESCANSO",
            restPausedLabel = "PAUSADO",
            restOverLabel = "¡LISTO!",
            nextExerciseLabel = "SIG. EJERCICIO",
            upNextPrefix = "Próx.:",
            perSideTag = "POR LADO",
            totalTag = "TOTAL",
            plusBarTag = { bar -> "+ barra $bar" },
            assistedTag = "ASISTIDO",
            addedTag = "LASTRE",
            bodyweight = "Peso corp.",
            repsUnit = "reps",
            setLabel = { cur, total -> "Serie $cur/$total" },
            exerciseCounter = { cur, total -> "Ej. $cur/$total" },
            firstSideBtn = "✓ 1er lado",
            secondSideBtn = "✓ 2º lado",
            completeSetBtn = { n -> "✓ Serie $n" },
            skipBtn = "Saltar",
            resumeBtn = "Reanudar",
            pauseBtn = "Pausar",
            startRestBtn = "Descanso",
            allDoneTitle = "¡Completada!",
            allDoneSubtitle = "Finaliza en el móvil",
            exerciseDone = "Ejercicio completado",
            adjustTitle = "Ajustar serie",
            weightHeader = "PESO",
            repsHeader = "REPS",
            outlineTitle = "Ejercicios",
        )

        private val EN = WearUiStrings(
            idleTitle = "No active workout",
            idleSubtitle = "Start a workout on your phone",
            phoneUnreachable = "Phone unreachable",
            refresh = "Refresh",
            restLabel = "REST",
            restPausedLabel = "PAUSED",
            restOverLabel = "READY!",
            nextExerciseLabel = "NEXT EXERCISE",
            upNextPrefix = "Next:",
            perSideTag = "PER SIDE",
            totalTag = "TOTAL",
            plusBarTag = { bar -> "+ $bar bar" },
            assistedTag = "ASSISTED",
            addedTag = "ADDED",
            bodyweight = "Bodyweight",
            repsUnit = "reps",
            setLabel = { cur, total -> "Set $cur/$total" },
            exerciseCounter = { cur, total -> "Ex. $cur/$total" },
            firstSideBtn = "✓ 1st side",
            secondSideBtn = "✓ 2nd side",
            completeSetBtn = { n -> "✓ Set $n" },
            skipBtn = "Skip",
            resumeBtn = "Resume",
            pauseBtn = "Pause",
            startRestBtn = "Rest",
            allDoneTitle = "Complete!",
            allDoneSubtitle = "Finish on your phone",
            exerciseDone = "Exercise complete",
            adjustTitle = "Adjust set",
            weightHeader = "WEIGHT",
            repsHeader = "REPS",
            outlineTitle = "Exercises",
        )
    }
}
