package com.forge.workout.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class ExerciseCatalogTemplate(
    val id: String,
    val nameEn: String,
    val nameEs: String,
    val aliases: List<String> = emptyList(),
    val kind: ExerciseKind = ExerciseKind.WEIGHT_REPS,
    val muscleGroups: List<MuscleGroup> = emptyList(),
    val equipment: List<Equipment> = emptyList(),
    val unilateral: Boolean = false,
    val weightCountMode: WeightCountMode = WeightCountMode.TOTAL,
    val weightIncludesBar: Boolean = true,
    val defaultSets: Int? = 3,
    val defaultReps: Int? = null,
    val defaultRepsMax: Int? = null,
    val defaultTimeSeconds: Int? = null,
    val defaultDistanceMeters: Double? = null,
    val defaultRestSeconds: Int? = 90,
    val defaultRir: Int? = null,
    val notesEn: String = "",
    val notesEs: String = "",
) {
    fun localizedName(isSpanish: Boolean): String = if (isSpanish) nameEs else nameEn

    fun localizedNotes(isSpanish: Boolean): String = if (isSpanish) notesEs else notesEn

    fun toExercise(
        isSpanish: Boolean,
        id: String = UUID.randomUUID().toString(),
        now: Long = System.currentTimeMillis(),
    ): Exercise = Exercise(
        id = id,
        name = localizedName(isSpanish),
        kind = kind,
        muscleGroups = muscleGroups,
        equipment = equipment,
        unilateral = unilateral,
        notes = localizedNotes(isSpanish),
        defaultSets = defaultSets,
        defaultReps = defaultReps,
        defaultRepsMax = defaultRepsMax,
        defaultTimeSeconds = defaultTimeSeconds,
        defaultDistanceMeters = defaultDistanceMeters,
        defaultRestSeconds = defaultRestSeconds,
        defaultRir = defaultRir,
        weightCountMode = weightCountMode,
        weightIncludesBar = weightIncludesBar,
        createdAt = now,
        updatedAt = now,
        modalityConfig = ModalityConfig.defaultFor(kind),
    )
}
