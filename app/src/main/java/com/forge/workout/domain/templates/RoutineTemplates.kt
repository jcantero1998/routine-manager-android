package com.forge.workout.domain.templates

import com.forge.workout.data.repository.ExerciseRepository
import com.forge.workout.data.repository.RoutineRepository
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.util.ExerciseNameLocalizer
import com.forge.workout.domain.util.UnitConverter
import java.util.UUID

enum class TemplateLevel(val displayName: String) {
    BEGINNER("Beginner"),
    INTERMEDIATE("Intermediate"),
    ADVANCED("Advanced"),
}

data class ExerciseTemplateSpec(
    val name: String,
    val kind: ExerciseKind,
    val muscleGroups: List<MuscleGroup>,
    val equipment: List<Equipment>,
    val unilateral: Boolean = false,
    val perSide: Boolean = false,
    val targetSets: Int = 3,
    val targetReps: Int? = null,
    val targetTimeSeconds: Int? = null,
    val restSeconds: Int = 90,
    val targetRir: Int? = null,
    val notes: String = "",
)

data class RoutineTemplateDaySpec(
    val name: String,
    val scheduledDays: List<Int>,
    val exercises: List<ExerciseTemplateSpec>,
)

data class RoutineTemplateProgram(
    val id: String,
    val name: String,
    val description: String,
    val level: TemplateLevel,
    val daysPerWeek: Int,
    val routines: List<RoutineTemplateDaySpec>,
)

data class TemplateApplyPreview(
    val routineCount: Int,
    val reusedExercises: List<String>,
    val newExercises: List<String>,
)

object RoutineTemplates {

    // Chest
    val BENCH_PRESS = ExerciseTemplateSpec(
        name = "Barbell Bench Press",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS),
        equipment = listOf(Equipment.BARBELL),
        targetSets = 4, targetReps = 6, restSeconds = 150, targetRir = 2,
        notes = "Control the eccentric and touch lower chest lightly.",
    )
    val INCLINE_BENCH_BB = ExerciseTemplateSpec(
        name = "Incline Barbell Bench",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
        equipment = listOf(Equipment.BARBELL),
        targetSets = 4, targetReps = 8, restSeconds = 120, targetRir = 2,
    )
    val INCLINE_DB_PRESS = ExerciseTemplateSpec(
        name = "Incline Dumbbell Press",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
        equipment = listOf(Equipment.DUMBBELL),
        perSide = true,
        targetSets = 3, targetReps = 10, restSeconds = 90, targetRir = 2,
    )
    val DB_FLY = ExerciseTemplateSpec(
        name = "Dumbbell Chest Fly",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.CHEST),
        equipment = listOf(Equipment.DUMBBELL),
        perSide = true,
        targetSets = 3, targetReps = 12, restSeconds = 75, targetRir = 1,
    )
    val CABLE_CROSSOVER = ExerciseTemplateSpec(
        name = "Cable Crossover",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.CHEST),
        equipment = listOf(Equipment.CABLE),
        targetSets = 3, targetReps = 15, restSeconds = 60, targetRir = 1,
    )
    val DIPS = ExerciseTemplateSpec(
        name = "Chest Dips",
        kind = ExerciseKind.BODYWEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS),
        equipment = listOf(Equipment.BODYWEIGHT),
        targetSets = 3, targetReps = 8, restSeconds = 120, targetRir = 2,
    )

    // Back
    val DEADLIFT = ExerciseTemplateSpec(
        name = "Deadlift",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.BACK, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES),
        equipment = listOf(Equipment.BARBELL),
        targetSets = 3, targetReps = 5, restSeconds = 180, targetRir = 2,
        notes = "Brace core, keep bar close to shins.",
    )
    val ROMANIAN_DEADLIFT = ExerciseTemplateSpec(
        name = "Romanian Deadlift",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.BACK),
        equipment = listOf(Equipment.BARBELL),
        targetSets = 3, targetReps = 8, restSeconds = 120, targetRir = 2,
    )
    val PULL_UP = ExerciseTemplateSpec(
        name = "Pull-Up",
        kind = ExerciseKind.BODYWEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.BACK, MuscleGroup.BICEPS),
        equipment = listOf(Equipment.BODYWEIGHT),
        targetSets = 4, targetReps = 8, restSeconds = 120, targetRir = 2,
    )
    val LAT_PULLDOWN = ExerciseTemplateSpec(
        name = "Lat Pulldown",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.BACK, MuscleGroup.BICEPS),
        equipment = listOf(Equipment.CABLE),
        targetSets = 3, targetReps = 10, restSeconds = 90, targetRir = 1,
    )
    val BARBELL_ROW = ExerciseTemplateSpec(
        name = "Barbell Row",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.BACK, MuscleGroup.BICEPS),
        equipment = listOf(Equipment.BARBELL),
        targetSets = 4, targetReps = 8, restSeconds = 120, targetRir = 2,
    )
    val ONE_ARM_DB_ROW = ExerciseTemplateSpec(
        name = "One-Arm Dumbbell Row",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.BACK, MuscleGroup.BICEPS),
        equipment = listOf(Equipment.DUMBBELL),
        unilateral = true,
        targetSets = 3, targetReps = 10, restSeconds = 90, targetRir = 1,
    )
    val SEATED_CABLE_ROW = ExerciseTemplateSpec(
        name = "Seated Cable Row",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.BACK, MuscleGroup.BICEPS),
        equipment = listOf(Equipment.CABLE),
        targetSets = 3, targetReps = 12, restSeconds = 90, targetRir = 1,
    )
    val FACE_PULL = ExerciseTemplateSpec(
        name = "Face Pull",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.SHOULDERS, MuscleGroup.BACK),
        equipment = listOf(Equipment.CABLE),
        targetSets = 3, targetReps = 15, restSeconds = 60, targetRir = 1,
    )

    // Shoulders
    val OHP = ExerciseTemplateSpec(
        name = "Overhead Barbell Press",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS),
        equipment = listOf(Equipment.BARBELL),
        targetSets = 4, targetReps = 6, restSeconds = 120, targetRir = 2,
    )
    val DB_SHOULDER_PRESS = ExerciseTemplateSpec(
        name = "Dumbbell Shoulder Press",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS),
        equipment = listOf(Equipment.DUMBBELL),
        perSide = true,
        targetSets = 3, targetReps = 10, restSeconds = 90, targetRir = 2,
    )
    val LATERAL_RAISE = ExerciseTemplateSpec(
        name = "Dumbbell Lateral Raise",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.SHOULDERS),
        equipment = listOf(Equipment.DUMBBELL),
        perSide = true,
        targetSets = 4, targetReps = 15, restSeconds = 45, targetRir = 1,
    )
    val FRONT_RAISE = ExerciseTemplateSpec(
        name = "Dumbbell Front Raise",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.SHOULDERS),
        equipment = listOf(Equipment.DUMBBELL),
        perSide = true,
        targetSets = 3, targetReps = 12, restSeconds = 45, targetRir = 1,
    )
    val REAR_DELT_FLY = ExerciseTemplateSpec(
        name = "Rear Delt Fly",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.SHOULDERS),
        equipment = listOf(Equipment.DUMBBELL),
        perSide = true,
        targetSets = 3, targetReps = 15, restSeconds = 45, targetRir = 1,
    )

    // Arms
    val BARBELL_CURL = ExerciseTemplateSpec(
        name = "Barbell Curl",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.BICEPS),
        equipment = listOf(Equipment.BARBELL),
        targetSets = 3, targetReps = 10, restSeconds = 75, targetRir = 1,
    )
    val DB_CURL = ExerciseTemplateSpec(
        name = "Dumbbell Curl",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.BICEPS),
        equipment = listOf(Equipment.DUMBBELL),
        perSide = true,
        targetSets = 3, targetReps = 12, restSeconds = 60, targetRir = 1,
    )
    val HAMMER_CURL = ExerciseTemplateSpec(
        name = "Hammer Curl",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
        equipment = listOf(Equipment.DUMBBELL),
        perSide = true,
        targetSets = 3, targetReps = 12, restSeconds = 60, targetRir = 1,
    )
    val PREACHER_CURL = ExerciseTemplateSpec(
        name = "Preacher Curl Machine",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.BICEPS),
        equipment = listOf(Equipment.MACHINE),
        targetSets = 3, targetReps = 12, restSeconds = 60, targetRir = 0,
    )
    val TRICEPS_PUSHDOWN = ExerciseTemplateSpec(
        name = "Triceps Pushdown",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.TRICEPS),
        equipment = listOf(Equipment.CABLE),
        targetSets = 3, targetReps = 12, restSeconds = 60, targetRir = 1,
    )
    val SKULLCRUSHER = ExerciseTemplateSpec(
        name = "Skullcrusher",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.TRICEPS),
        equipment = listOf(Equipment.BARBELL),
        targetSets = 3, targetReps = 10, restSeconds = 75, targetRir = 1,
    )
    val BENCH_DIPS = ExerciseTemplateSpec(
        name = "Bench Dips",
        kind = ExerciseKind.BODYWEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.TRICEPS),
        equipment = listOf(Equipment.BODYWEIGHT),
        targetSets = 3, targetReps = 12, restSeconds = 60, targetRir = 1,
    )
    val CLOSE_GRIP_BENCH = ExerciseTemplateSpec(
        name = "Close-Grip Bench Press",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.TRICEPS, MuscleGroup.CHEST),
        equipment = listOf(Equipment.BARBELL),
        targetSets = 3, targetReps = 8, restSeconds = 120, targetRir = 2,
    )

    // Legs & Core
    val SQUAT = ExerciseTemplateSpec(
        name = "Barbell Back Squat",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES),
        equipment = listOf(Equipment.BARBELL),
        targetSets = 4, targetReps = 6, restSeconds = 150, targetRir = 2,
    )
    val FRONT_SQUAT = ExerciseTemplateSpec(
        name = "Front Squat",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES),
        equipment = listOf(Equipment.BARBELL),
        targetSets = 3, targetReps = 6, restSeconds = 150, targetRir = 2,
    )
    val LEG_PRESS = ExerciseTemplateSpec(
        name = "Leg Press",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES),
        equipment = listOf(Equipment.MACHINE),
        targetSets = 3, targetReps = 12, restSeconds = 120, targetRir = 1,
    )
    val LUNGES = ExerciseTemplateSpec(
        name = "Walking Lunges",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES),
        equipment = listOf(Equipment.DUMBBELL),
        unilateral = true,
        perSide = true,
        targetSets = 3, targetReps = 12, restSeconds = 90, targetRir = 1,
    )
    val LEG_EXTENSION = ExerciseTemplateSpec(
        name = "Leg Extension",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.QUADS),
        equipment = listOf(Equipment.MACHINE),
        targetSets = 3, targetReps = 15, restSeconds = 60, targetRir = 1,
    )
    val BULGARIAN_SPLIT_SQUAT = ExerciseTemplateSpec(
        name = "Bulgarian Split Squat",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES),
        equipment = listOf(Equipment.DUMBBELL),
        unilateral = true,
        perSide = true,
        targetSets = 3, targetReps = 10, restSeconds = 90, targetRir = 1,
    )
    val LEG_CURL = ExerciseTemplateSpec(
        name = "Lying Leg Curl",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.HAMSTRINGS),
        equipment = listOf(Equipment.MACHINE),
        targetSets = 3, targetReps = 12, restSeconds = 60, targetRir = 1,
    )
    val HIP_THRUST = ExerciseTemplateSpec(
        name = "Barbell Hip Thrust",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
        equipment = listOf(Equipment.BARBELL),
        targetSets = 3, targetReps = 10, restSeconds = 90, targetRir = 2,
    )
    val STANDING_CALF_RAISE = ExerciseTemplateSpec(
        name = "Standing Calf Raise",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.CALVES),
        equipment = listOf(Equipment.MACHINE),
        targetSets = 4, targetReps = 15, restSeconds = 45, targetRir = 1,
    )
    val SEATED_CALF_RAISE = ExerciseTemplateSpec(
        name = "Seated Calf Raise",
        kind = ExerciseKind.WEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.CALVES),
        equipment = listOf(Equipment.MACHINE),
        targetSets = 4, targetReps = 20, restSeconds = 45, targetRir = 1,
    )
    val PLANK = ExerciseTemplateSpec(
        name = "Plank",
        kind = ExerciseKind.BODYWEIGHT_TIME,
        muscleGroups = listOf(MuscleGroup.CORE),
        equipment = listOf(Equipment.BODYWEIGHT),
        targetSets = 3, targetTimeSeconds = 45, restSeconds = 45,
    )
    val HANGING_LEG_RAISE = ExerciseTemplateSpec(
        name = "Hanging Leg Raise",
        kind = ExerciseKind.BODYWEIGHT_REPS,
        muscleGroups = listOf(MuscleGroup.CORE),
        equipment = listOf(Equipment.BODYWEIGHT),
        targetSets = 3, targetReps = 12, restSeconds = 60,
    )

    val ALL_PROGRAMS: List<RoutineTemplateProgram> = listOf(
        RoutineTemplateProgram(
            id = "full-body-3",
            name = "Full Body 3-Day",
            description = "Balanced compound A/B rotation hitting every muscle group three times weekly.",
            level = TemplateLevel.BEGINNER,
            daysPerWeek = 3,
            routines = listOf(
                RoutineTemplateDaySpec(
                    name = "Full Body A",
                    scheduledDays = listOf(1, 5),
                    exercises = listOf(SQUAT, BENCH_PRESS, BARBELL_ROW, OHP, BARBELL_CURL, PLANK),
                ),
                RoutineTemplateDaySpec(
                    name = "Full Body B",
                    scheduledDays = listOf(3),
                    exercises = listOf(DEADLIFT, INCLINE_DB_PRESS, LAT_PULLDOWN, LATERAL_RAISE, TRICEPS_PUSHDOWN, STANDING_CALF_RAISE),
                ),
            ),
        ),
        RoutineTemplateProgram(
            id = "strength-5x5",
            name = "Strength 5×5 Foundation",
            description = "Linear strength focus built around heavy barbell staples and targeted accessories.",
            level = TemplateLevel.INTERMEDIATE,
            daysPerWeek = 3,
            routines = listOf(
                RoutineTemplateDaySpec(
                    name = "Strength A",
                    scheduledDays = listOf(1, 5),
                    exercises = listOf(
                        SQUAT.copy(targetSets = 5, targetReps = 5, restSeconds = 180),
                        BENCH_PRESS.copy(targetSets = 5, targetReps = 5, restSeconds = 180),
                        BARBELL_ROW.copy(targetSets = 5, targetReps = 5, restSeconds = 150),
                        PREACHER_CURL,
                        HANGING_LEG_RAISE,
                    ),
                ),
                RoutineTemplateDaySpec(
                    name = "Strength B",
                    scheduledDays = listOf(3),
                    exercises = listOf(
                        FRONT_SQUAT.copy(targetSets = 5, targetReps = 5, restSeconds = 180),
                        OHP.copy(targetSets = 5, targetReps = 5, restSeconds = 180),
                        DEADLIFT.copy(targetSets = 1, targetReps = 5, restSeconds = 180),
                        PULL_UP,
                        SEATED_CALF_RAISE,
                    ),
                ),
            ),
        ),
        RoutineTemplateProgram(
            id = "upper-lower-4",
            name = "Upper / Lower 4-Day",
            description = "Twice-weekly upper and lower frequency blending strength compounds and hypertrophy work.",
            level = TemplateLevel.INTERMEDIATE,
            daysPerWeek = 4,
            routines = listOf(
                RoutineTemplateDaySpec(
                    name = "Upper Body",
                    scheduledDays = listOf(1, 4),
                    exercises = listOf(BENCH_PRESS, BARBELL_ROW, DB_SHOULDER_PRESS, LAT_PULLDOWN, DB_CURL, SKULLCRUSHER, LATERAL_RAISE),
                ),
                RoutineTemplateDaySpec(
                    name = "Lower Body",
                    scheduledDays = listOf(2, 5),
                    exercises = listOf(SQUAT, ROMANIAN_DEADLIFT, LEG_PRESS, LEG_CURL, LEG_EXTENSION, STANDING_CALF_RAISE, PLANK),
                ),
            ),
        ),
        RoutineTemplateProgram(
            id = "arnold-5",
            name = "Arnold Split 5-Day",
            description = "High-volume bodybuilding split pairing chest/back, shoulders/arms, and legs.",
            level = TemplateLevel.ADVANCED,
            daysPerWeek = 5,
            routines = listOf(
                RoutineTemplateDaySpec(
                    name = "Chest & Back",
                    scheduledDays = listOf(1, 4),
                    exercises = listOf(BENCH_PRESS, INCLINE_BENCH_BB, DB_FLY, PULL_UP, ONE_ARM_DB_ROW, SEATED_CABLE_ROW),
                ),
                RoutineTemplateDaySpec(
                    name = "Shoulders & Arms",
                    scheduledDays = listOf(2, 5),
                    exercises = listOf(OHP, LATERAL_RAISE, REAR_DELT_FLY, FRONT_RAISE, BARBELL_CURL, HAMMER_CURL, CLOSE_GRIP_BENCH, BENCH_DIPS),
                ),
                RoutineTemplateDaySpec(
                    name = "Legs",
                    scheduledDays = listOf(3),
                    exercises = listOf(SQUAT, LEG_PRESS, LUNGES, BULGARIAN_SPLIT_SQUAT, HIP_THRUST, SEATED_CALF_RAISE),
                ),
            ),
        ),
        RoutineTemplateProgram(
            id = "ppl-6",
            name = "Push / Pull / Legs 6-Day",
            description = "High-frequency Push/Pull/Legs rotation maximizing weekly hypertrophy volume.",
            level = TemplateLevel.ADVANCED,
            daysPerWeek = 6,
            routines = listOf(
                RoutineTemplateDaySpec(
                    name = "Push",
                    scheduledDays = listOf(1, 4),
                    exercises = listOf(BENCH_PRESS, INCLINE_DB_PRESS, DIPS, OHP, LATERAL_RAISE, CABLE_CROSSOVER, TRICEPS_PUSHDOWN, FACE_PULL),
                ),
                RoutineTemplateDaySpec(
                    name = "Pull",
                    scheduledDays = listOf(2, 5),
                    exercises = listOf(PULL_UP, BARBELL_ROW, LAT_PULLDOWN, SEATED_CABLE_ROW, BARBELL_CURL, HAMMER_CURL, FACE_PULL),
                ),
                RoutineTemplateDaySpec(
                    name = "Legs",
                    scheduledDays = listOf(3, 6),
                    exercises = listOf(SQUAT, ROMANIAN_DEADLIFT, LEG_PRESS, LEG_CURL, LEG_EXTENSION, STANDING_CALF_RAISE, PLANK),
                ),
            ),
        ),
    )

    fun previewProgram(
        program: RoutineTemplateProgram,
        existingExercises: List<Exercise>,
        isSpanish: Boolean = false,
        catalog: List<ExerciseCatalogTemplate> = emptyList(),
    ): TemplateApplyPreview {
        val existingNorms = existingExercises
            .filterNot { it.isArchived }
            .flatMap { ExerciseNameLocalizer.equivalentNormalizedNames(it.name, catalog) }
            .toSet()
        val seen = linkedMapOf<String, ExerciseTemplateSpec>()
        program.routines.forEach { day ->
            day.exercises.forEach { ex ->
                seen.putIfAbsent(UnitConverter.normalizeSearch(ex.name), ex)
            }
        }
        val reused = mutableListOf<String>()
        val created = mutableListOf<String>()
        seen.forEach { (_, spec) ->
            val localized = ExerciseNameLocalizer.localizeName(spec.name, isSpanish, catalog)
            val isExisting = ExerciseNameLocalizer.equivalentNormalizedNames(spec.name, catalog)
                .any { it in existingNorms }
            if (isExisting) reused += localized else created += localized
        }
        return TemplateApplyPreview(
            routineCount = program.routines.size,
            reusedExercises = reused,
            newExercises = created,
        )
    }

    suspend fun applyProgram(
        program: RoutineTemplateProgram,
        exerciseRepo: ExerciseRepository,
        routineRepo: RoutineRepository,
        folderGroup: String = program.name,
        now: Long = System.currentTimeMillis(),
        isSpanish: Boolean = false,
        catalog: List<ExerciseCatalogTemplate> = emptyList(),
    ): List<String> {
        val existing = exerciseRepo.getAll()
        val byNorm = mutableMapOf<String, Exercise>()
        existing.filterNot { it.isArchived }.forEach { ex ->
            ExerciseNameLocalizer.equivalentNormalizedNames(ex.name, catalog).forEach { eqNorm ->
                byNorm.putIfAbsent(eqNorm, ex)
            }
        }

        val newExercises = mutableListOf<Exercise>()
        program.routines.forEach { day ->
            day.exercises.forEach { spec ->
                val equivs = ExerciseNameLocalizer.equivalentNormalizedNames(spec.name, catalog)
                if (equivs.none { it in byNorm }) {
                    val localizedName = ExerciseNameLocalizer.localizeName(spec.name, isSpanish, catalog)
                    val localizedNotes = ExerciseNameLocalizer.localizeNotes(
                        rawNotes = spec.notes,
                        rawName = spec.name,
                        isSpanish = isSpanish,
                        catalog = catalog,
                    )
                    val created = Exercise(
                        id = UUID.randomUUID().toString(),
                        name = localizedName,
                        kind = spec.kind,
                        muscleGroups = spec.muscleGroups,
                        equipment = spec.equipment,
                        unilateral = spec.unilateral,
                        weightCountMode = if (spec.perSide) WeightCountMode.PER_SIDE else WeightCountMode.TOTAL,
                        defaultSets = spec.targetSets,
                        defaultReps = spec.targetReps,
                        defaultTimeSeconds = spec.targetTimeSeconds,
                        defaultRestSeconds = spec.restSeconds,
                        defaultRir = spec.targetRir,
                        notes = localizedNotes,
                        createdAt = now,
                        updatedAt = now,
                    )
                    equivs.forEach { eqNorm -> byNorm[eqNorm] = created }
                    byNorm[UnitConverter.normalizeSearch(localizedName)] = created
                    newExercises += created
                }
            }
        }
        if (newExercises.isNotEmpty()) {
            exerciseRepo.upsertAll(newExercises)
        }

        val allExistingRoutines = routineRepo.getAllWithExercises()
        var nextSort = (allExistingRoutines.maxOfOrNull { it.routine.sortOrder } ?: -1) + 1
        val usedRoutineNames = allExistingRoutines
            .map { UnitConverter.normalizeSearch(it.routine.name) }
            .toMutableSet()
        val createdRoutineIds = mutableListOf<String>()
        program.routines.forEach { day ->
            val routineId = UUID.randomUUID().toString()
            val localizedDayName = ExerciseNameLocalizer.localizeDayName(day.name, isSpanish)
            val uniqueName = generateUniqueRoutineName(localizedDayName, usedRoutineNames)
            usedRoutineNames += UnitConverter.normalizeSearch(uniqueName)
            val routine = Routine(
                id = routineId,
                name = uniqueName,
                description = program.description,
                folderGroup = folderGroup.take(40),
                scheduledDays = day.scheduledDays,
                sortOrder = nextSort++,
                createdAt = now,
                updatedAt = now,
            )
            val rxList = day.exercises.mapIndexed { pos, spec ->
                val ex = ExerciseNameLocalizer.equivalentNormalizedNames(spec.name, catalog)
                    .firstNotNullOfOrNull { byNorm[it] }
                    ?: byNorm.getValue(UnitConverter.normalizeSearch(spec.name))
                val localizedNotes = ExerciseNameLocalizer.localizeNotes(
                    rawNotes = spec.notes,
                    rawName = spec.name,
                    isSpanish = isSpanish,
                    catalog = catalog,
                )
                RoutineExercise(
                    id = UUID.randomUUID().toString(),
                    routineId = routineId,
                    exerciseId = ex.id,
                    position = pos,
                    targetSets = spec.targetSets,
                    targetReps = spec.targetReps,
                    targetTimeSeconds = spec.targetTimeSeconds,
                    targetRir = spec.targetRir,
                    restSeconds = spec.restSeconds,
                    notes = localizedNotes,
                )
            }
            routineRepo.saveRoutineWithExercises(routine, rxList)
            createdRoutineIds += routineId
        }
        return createdRoutineIds
    }

    private fun generateUniqueRoutineName(baseName: String, usedNormalizedNames: Set<String>): String {
        val baseNorm = UnitConverter.normalizeSearch(baseName)
        if (baseNorm !in usedNormalizedNames) return baseName
        var suffix = 2
        while (true) {
            val candidate = "$baseName ($suffix)"
            if (UnitConverter.normalizeSearch(candidate) !in usedNormalizedNames) return candidate
            suffix++
        }
    }
}
