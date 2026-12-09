package com.forge.workout.domain.templates

import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.util.ExerciseNameLocalizer
import com.forge.workout.domain.util.UnitConverter

enum class TrainingLocation(val displayName: String) {
    GYM("Commercial Gym"),
    HOME("Home / Minimal"),
}

enum class ExerciseStyle(val displayName: String) {
    FREE_WEIGHTS("Free Weights"),
    MACHINES("Machines & Cables"),
    FUNCTIONAL("Bodyweight & Functional"),
}

enum class BuilderGoal(val displayName: String, val summary: String) {
    STRENGTH("Strength", "Heavy compounds, lower reps, longer rest"),
    HYPERTROPHY("Hypertrophy", "Muscle growth focus, moderate-high volume"),
    FAT_LOSS("Conditioning & Fat Loss", "Higher density, shorter rest periods"),
    MAINTENANCE("General Fitness", "Balanced joint-friendly sustainable volume"),
}

enum class BodyZone(val displayName: String) {
    KNEE("Knee"),
    SHOULDER("Shoulder"),
    LOWER_BACK("Lower Back"),
    ELBOW("Elbow"),
    WRIST("Wrist"),
}

data class GeneratorAnswers(
    val location: TrainingLocation = TrainingLocation.GYM,
    val equipment: Set<Equipment> = setOf(Equipment.BARBELL, Equipment.DUMBBELL, Equipment.MACHINE, Equipment.CABLE, Equipment.BODYWEIGHT),
    val styles: Set<ExerciseStyle> = setOf(ExerciseStyle.FREE_WEIGHTS, ExerciseStyle.MACHINES),
    val level: TemplateLevel = TemplateLevel.INTERMEDIATE,
    val daysPerWeek: Int = 4,
    val goal: BuilderGoal = BuilderGoal.HYPERTROPHY,
    val sessionMinutes: Int = 60,
    val focusMuscles: List<MuscleGroup> = emptyList(),
    val avoidZones: Set<BodyZone> = emptySet(),
    val age: Int? = null,
)

private enum class SlotRole { COMPOUND, ACCESSORY }

private data class SlotSpec(
    val role: SlotRole,
    val muscle: MuscleGroup,
)

private data class DaySpec(
    val name: String,
    val scheduledDays: List<Int>,
    val slots: List<SlotSpec>,
)

private data class BuilderExercise(
    val name: String,
    val kind: ExerciseKind,
    val muscleGroups: List<MuscleGroup>,
    val equipment: List<Equipment>,
    val unilateral: Boolean = false,
    val perSide: Boolean = false,
    val styles: List<ExerciseStyle>,
    val locations: List<TrainingLocation>,
    val isCompound: Boolean,
    val primaryMuscle: MuscleGroup,
    val minLevel: TemplateLevel = TemplateLevel.BEGINNER,
    val avoidZones: Set<BodyZone> = emptySet(),
    val highImpact: Boolean = false,
)

object RoutineGeneratorEngine {

    private fun c(m: MuscleGroup) = SlotSpec(SlotRole.COMPOUND, m)
    private fun a(m: MuscleGroup) = SlotSpec(SlotRole.ACCESSORY, m)

    private val CATALOG: List<BuilderExercise> = listOf(
        // Chest
        BuilderExercise(
            "Barbell Bench Press", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS), listOf(Equipment.BARBELL),
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM),
            isCompound = true, primaryMuscle = MuscleGroup.CHEST, avoidZones = setOf(BodyZone.SHOULDER),
        ),
        BuilderExercise(
            "Incline Dumbbell Press", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS), listOf(Equipment.DUMBBELL), perSide = true,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.CHEST, avoidZones = setOf(BodyZone.SHOULDER),
        ),
        BuilderExercise(
            "Chest Press Machine", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS), listOf(Equipment.MACHINE),
            styles = listOf(ExerciseStyle.MACHINES), locations = listOf(TrainingLocation.GYM),
            isCompound = true, primaryMuscle = MuscleGroup.CHEST,
        ),
        BuilderExercise(
            "Dumbbell Chest Fly", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.CHEST), listOf(Equipment.DUMBBELL), perSide = true,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.CHEST,
        ),
        BuilderExercise(
            "Kettlebell Floor Press", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS), listOf(Equipment.KETTLEBELL), perSide = true,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS, ExerciseStyle.FUNCTIONAL),
            locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.CHEST,
        ),
        BuilderExercise(
            "Plyometric Push-Ups", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.CHEST, minLevel = TemplateLevel.INTERMEDIATE,
            avoidZones = setOf(BodyZone.WRIST, BodyZone.SHOULDER), highImpact = true,
        ),
        BuilderExercise(
            "Cable Crossover", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.CHEST), listOf(Equipment.CABLE),
            styles = listOf(ExerciseStyle.MACHINES), locations = listOf(TrainingLocation.GYM),
            isCompound = false, primaryMuscle = MuscleGroup.CHEST,
        ),
        BuilderExercise(
            "Push-Ups", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.CHEST, avoidZones = setOf(BodyZone.WRIST),
        ),
        BuilderExercise(
            "Chest Dips", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.CHEST, minLevel = TemplateLevel.INTERMEDIATE,
            avoidZones = setOf(BodyZone.SHOULDER, BodyZone.ELBOW),
        ),

        // Back
        BuilderExercise(
            "Barbell Row", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.BACK, MuscleGroup.BICEPS), listOf(Equipment.BARBELL),
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM),
            isCompound = true, primaryMuscle = MuscleGroup.BACK, avoidZones = setOf(BodyZone.LOWER_BACK),
        ),
        BuilderExercise(
            "One-Arm Dumbbell Row", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.BACK, MuscleGroup.BICEPS), listOf(Equipment.DUMBBELL), unilateral = true,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.BACK,
        ),
        BuilderExercise(
            "Lat Pulldown", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.BACK, MuscleGroup.BICEPS), listOf(Equipment.CABLE),
            styles = listOf(ExerciseStyle.MACHINES), locations = listOf(TrainingLocation.GYM),
            isCompound = true, primaryMuscle = MuscleGroup.BACK,
        ),
        BuilderExercise(
            "Seated Cable Row", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.BACK, MuscleGroup.BICEPS), listOf(Equipment.CABLE),
            styles = listOf(ExerciseStyle.MACHINES), locations = listOf(TrainingLocation.GYM),
            isCompound = false, primaryMuscle = MuscleGroup.BACK,
        ),
        BuilderExercise(
            "Pull-Up", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.BACK, MuscleGroup.BICEPS), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.BACK, minLevel = TemplateLevel.INTERMEDIATE,
            avoidZones = setOf(BodyZone.SHOULDER, BodyZone.ELBOW),
        ),
        BuilderExercise(
            "Band Row", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.BACK, MuscleGroup.BICEPS), listOf(Equipment.BAND),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.BACK,
        ),
        BuilderExercise(
            "One-Arm Kettlebell Row", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.BACK, MuscleGroup.BICEPS), listOf(Equipment.KETTLEBELL), unilateral = true,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS, ExerciseStyle.FUNCTIONAL),
            locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.BACK,
        ),
        BuilderExercise(
            "Superman Hold", ExerciseKind.BODYWEIGHT_TIME,
            listOf(MuscleGroup.BACK, MuscleGroup.GLUTES), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.BACK,
        ),

        // Shoulders
        BuilderExercise(
            "Overhead Barbell Press", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS), listOf(Equipment.BARBELL),
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM),
            isCompound = true, primaryMuscle = MuscleGroup.SHOULDERS, avoidZones = setOf(BodyZone.SHOULDER, BodyZone.LOWER_BACK),
        ),
        BuilderExercise(
            "Dumbbell Shoulder Press", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS), listOf(Equipment.DUMBBELL), perSide = true,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.SHOULDERS, avoidZones = setOf(BodyZone.SHOULDER),
        ),
        BuilderExercise(
            "Dumbbell Lateral Raise", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.SHOULDERS), listOf(Equipment.DUMBBELL), perSide = true,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.SHOULDERS,
        ),
        BuilderExercise(
            "Kettlebell Overhead Press", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS), listOf(Equipment.KETTLEBELL), unilateral = true,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS, ExerciseStyle.FUNCTIONAL),
            locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.SHOULDERS, avoidZones = setOf(BodyZone.SHOULDER),
        ),
        BuilderExercise(
            "Kettlebell Halo", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.SHOULDERS, MuscleGroup.CORE), listOf(Equipment.KETTLEBELL),
            styles = listOf(ExerciseStyle.FUNCTIONAL, ExerciseStyle.FREE_WEIGHTS),
            locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.SHOULDERS, avoidZones = setOf(BodyZone.SHOULDER),
        ),
        BuilderExercise(
            "Face Pull", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.SHOULDERS, MuscleGroup.BACK), listOf(Equipment.CABLE),
            styles = listOf(ExerciseStyle.MACHINES), locations = listOf(TrainingLocation.GYM),
            isCompound = false, primaryMuscle = MuscleGroup.SHOULDERS,
        ),
        BuilderExercise(
            "Pike Push-Ups", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.SHOULDERS, avoidZones = setOf(BodyZone.SHOULDER, BodyZone.WRIST),
        ),

        // Biceps
        BuilderExercise(
            "Barbell Curl", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.BICEPS), listOf(Equipment.BARBELL),
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM),
            isCompound = false, primaryMuscle = MuscleGroup.BICEPS, avoidZones = setOf(BodyZone.ELBOW, BodyZone.WRIST),
        ),
        BuilderExercise(
            "Dumbbell Curl", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.BICEPS), listOf(Equipment.DUMBBELL), perSide = true,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.BICEPS,
        ),
        BuilderExercise(
            "Hammer Curl", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.BICEPS, MuscleGroup.FOREARMS), listOf(Equipment.DUMBBELL), perSide = true,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.BICEPS,
        ),
        BuilderExercise(
            "Preacher Curl Machine", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.BICEPS), listOf(Equipment.MACHINE),
            styles = listOf(ExerciseStyle.MACHINES), locations = listOf(TrainingLocation.GYM),
            isCompound = false, primaryMuscle = MuscleGroup.BICEPS, avoidZones = setOf(BodyZone.ELBOW),
        ),
        BuilderExercise(
            "Band Biceps Curl", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.BICEPS), listOf(Equipment.BAND),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.BICEPS,
        ),

        // Triceps
        BuilderExercise(
            "Triceps Pushdown", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.TRICEPS), listOf(Equipment.CABLE),
            styles = listOf(ExerciseStyle.MACHINES), locations = listOf(TrainingLocation.GYM),
            isCompound = false, primaryMuscle = MuscleGroup.TRICEPS, avoidZones = setOf(BodyZone.ELBOW),
        ),
        BuilderExercise(
            "Overhead Dumbbell Extension", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.TRICEPS), listOf(Equipment.DUMBBELL),
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.TRICEPS, avoidZones = setOf(BodyZone.ELBOW),
        ),
        BuilderExercise(
            "Skullcrusher", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.TRICEPS), listOf(Equipment.BARBELL),
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM),
            isCompound = false, primaryMuscle = MuscleGroup.TRICEPS, avoidZones = setOf(BodyZone.ELBOW),
        ),
        BuilderExercise(
            "Diamond Push-Ups", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.TRICEPS, MuscleGroup.CHEST), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.TRICEPS, avoidZones = setOf(BodyZone.WRIST, BodyZone.ELBOW),
        ),

        // Quads / Glutes / Hamstrings / Calves
        BuilderExercise(
            "Barbell Back Squat", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES), listOf(Equipment.BARBELL),
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM),
            isCompound = true, primaryMuscle = MuscleGroup.QUADS, avoidZones = setOf(BodyZone.KNEE, BodyZone.LOWER_BACK),
        ),
        BuilderExercise(
            "Goblet Squat", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES), listOf(Equipment.DUMBBELL), perSide = false,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS, ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.QUADS, avoidZones = setOf(BodyZone.KNEE),
        ),
        BuilderExercise(
            "Kettlebell Goblet Squat", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES), listOf(Equipment.KETTLEBELL), perSide = false,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS, ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.QUADS, avoidZones = setOf(BodyZone.KNEE),
        ),
        BuilderExercise(
            "Leg Press", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES), listOf(Equipment.MACHINE),
            styles = listOf(ExerciseStyle.MACHINES), locations = listOf(TrainingLocation.GYM),
            isCompound = true, primaryMuscle = MuscleGroup.QUADS, avoidZones = setOf(BodyZone.KNEE),
        ),
        BuilderExercise(
            "Leg Extension", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.QUADS), listOf(Equipment.MACHINE),
            styles = listOf(ExerciseStyle.MACHINES), locations = listOf(TrainingLocation.GYM),
            isCompound = false, primaryMuscle = MuscleGroup.QUADS, avoidZones = setOf(BodyZone.KNEE),
        ),
        BuilderExercise(
            "Walking Lunges", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES), listOf(Equipment.DUMBBELL), unilateral = true, perSide = true,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS, ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.QUADS, avoidZones = setOf(BodyZone.KNEE),
        ),
        BuilderExercise(
            "Bodyweight Squat", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.QUADS, avoidZones = setOf(BodyZone.KNEE),
        ),
        BuilderExercise(
            "Jump Squat", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.QUADS,
            avoidZones = setOf(BodyZone.KNEE), highImpact = true,
        ),
        BuilderExercise(
            "Straight-Leg Quad Raise", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.QUADS), listOf(Equipment.BODYWEIGHT), unilateral = true,
            styles = listOf(ExerciseStyle.FUNCTIONAL, ExerciseStyle.FREE_WEIGHTS),
            locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.QUADS,
        ),
        BuilderExercise(
            "Resistance Band TKE", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.QUADS), listOf(Equipment.BAND), unilateral = true,
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.QUADS,
        ),
        BuilderExercise(
            "Romanian Deadlift", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES), listOf(Equipment.BARBELL),
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM),
            isCompound = true, primaryMuscle = MuscleGroup.HAMSTRINGS, avoidZones = setOf(BodyZone.LOWER_BACK),
        ),
        BuilderExercise(
            "Dumbbell Romanian Deadlift", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES), listOf(Equipment.DUMBBELL), perSide = true,
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.HAMSTRINGS, avoidZones = setOf(BodyZone.LOWER_BACK),
        ),
        BuilderExercise(
            "Kettlebell Swing", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES), listOf(Equipment.KETTLEBELL),
            styles = listOf(ExerciseStyle.FREE_WEIGHTS, ExerciseStyle.FUNCTIONAL),
            locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = true, primaryMuscle = MuscleGroup.HAMSTRINGS, avoidZones = setOf(BodyZone.LOWER_BACK),
        ),
        BuilderExercise(
            "Lying Leg Curl", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.HAMSTRINGS), listOf(Equipment.MACHINE),
            styles = listOf(ExerciseStyle.MACHINES), locations = listOf(TrainingLocation.GYM),
            isCompound = false, primaryMuscle = MuscleGroup.HAMSTRINGS,
        ),
        BuilderExercise(
            "Barbell Hip Thrust", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS), listOf(Equipment.BARBELL),
            styles = listOf(ExerciseStyle.FREE_WEIGHTS), locations = listOf(TrainingLocation.GYM),
            isCompound = true, primaryMuscle = MuscleGroup.GLUTES,
        ),
        BuilderExercise(
            "Glute Bridge", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.GLUTES,
        ),
        BuilderExercise(
            "Standing Calf Raise", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.CALVES), listOf(Equipment.MACHINE),
            styles = listOf(ExerciseStyle.MACHINES), locations = listOf(TrainingLocation.GYM),
            isCompound = false, primaryMuscle = MuscleGroup.CALVES,
        ),
        BuilderExercise(
            "Bodyweight Calf Raise", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.CALVES), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.CALVES,
        ),

        // Core
        BuilderExercise(
            "Plank", ExerciseKind.BODYWEIGHT_TIME,
            listOf(MuscleGroup.CORE), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.CORE,
        ),
        BuilderExercise(
            "Hanging Leg Raise", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.CORE), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.CORE, minLevel = TemplateLevel.INTERMEDIATE,
        ),
        BuilderExercise(
            "Cable Crunch", ExerciseKind.WEIGHT_REPS,
            listOf(MuscleGroup.CORE), listOf(Equipment.CABLE),
            styles = listOf(ExerciseStyle.MACHINES), locations = listOf(TrainingLocation.GYM),
            isCompound = false, primaryMuscle = MuscleGroup.CORE,
        ),
        BuilderExercise(
            "Dead Bug", ExerciseKind.BODYWEIGHT_REPS,
            listOf(MuscleGroup.CORE), listOf(Equipment.BODYWEIGHT),
            styles = listOf(ExerciseStyle.FUNCTIONAL), locations = listOf(TrainingLocation.GYM, TrainingLocation.HOME),
            isCompound = false, primaryMuscle = MuscleGroup.CORE,
        ),
    )

    private fun chooseSplit(daysPerWeek: Int): List<DaySpec> = when (daysPerWeek) {
        2 -> listOf(
            DaySpec(
                "Full Body A",
                listOf(1),
                listOf(c(MuscleGroup.QUADS), c(MuscleGroup.CHEST), c(MuscleGroup.BACK), a(MuscleGroup.SHOULDERS), a(MuscleGroup.BICEPS), a(MuscleGroup.CORE)),
            ),
            DaySpec(
                "Full Body B",
                listOf(4),
                listOf(c(MuscleGroup.HAMSTRINGS), c(MuscleGroup.BACK), c(MuscleGroup.CHEST), a(MuscleGroup.SHOULDERS), a(MuscleGroup.TRICEPS), a(MuscleGroup.CALVES)),
            ),
        )
        4 -> listOf(
            DaySpec(
                "Upper Body",
                listOf(1, 4),
                listOf(c(MuscleGroup.CHEST), c(MuscleGroup.BACK), c(MuscleGroup.SHOULDERS), a(MuscleGroup.BACK), a(MuscleGroup.BICEPS), a(MuscleGroup.TRICEPS), a(MuscleGroup.SHOULDERS)),
            ),
            DaySpec(
                "Lower Body",
                listOf(2, 5),
                listOf(c(MuscleGroup.QUADS), c(MuscleGroup.HAMSTRINGS), a(MuscleGroup.QUADS), a(MuscleGroup.GLUTES), a(MuscleGroup.CALVES), a(MuscleGroup.CORE)),
            ),
        )
        5 -> listOf(
            DaySpec(
                "Chest & Back",
                listOf(1, 4),
                listOf(c(MuscleGroup.CHEST), c(MuscleGroup.BACK), c(MuscleGroup.CHEST), c(MuscleGroup.BACK), a(MuscleGroup.CHEST), a(MuscleGroup.BACK)),
            ),
            DaySpec(
                "Shoulders & Arms",
                listOf(2, 5),
                listOf(c(MuscleGroup.SHOULDERS), a(MuscleGroup.SHOULDERS), a(MuscleGroup.SHOULDERS), a(MuscleGroup.BICEPS), a(MuscleGroup.TRICEPS), a(MuscleGroup.BICEPS), a(MuscleGroup.TRICEPS)),
            ),
            DaySpec(
                "Legs",
                listOf(3),
                listOf(c(MuscleGroup.QUADS), c(MuscleGroup.HAMSTRINGS), a(MuscleGroup.QUADS), a(MuscleGroup.GLUTES), a(MuscleGroup.CALVES), a(MuscleGroup.CORE)),
            ),
        )
        6 -> listOf(
            DaySpec(
                "Push",
                listOf(1, 4),
                listOf(c(MuscleGroup.CHEST), c(MuscleGroup.CHEST), c(MuscleGroup.SHOULDERS), a(MuscleGroup.SHOULDERS), a(MuscleGroup.TRICEPS), a(MuscleGroup.TRICEPS)),
            ),
            DaySpec(
                "Pull",
                listOf(2, 5),
                listOf(c(MuscleGroup.BACK), c(MuscleGroup.BACK), a(MuscleGroup.BACK), a(MuscleGroup.SHOULDERS), a(MuscleGroup.BICEPS), a(MuscleGroup.BICEPS)),
            ),
            DaySpec(
                "Legs",
                listOf(3, 6),
                listOf(c(MuscleGroup.QUADS), c(MuscleGroup.HAMSTRINGS), a(MuscleGroup.QUADS), a(MuscleGroup.GLUTES), a(MuscleGroup.CALVES), a(MuscleGroup.CORE)),
            ),
        )
        else -> listOf(
            DaySpec(
                "Full Body A",
                listOf(1, 5),
                listOf(c(MuscleGroup.QUADS), c(MuscleGroup.CHEST), c(MuscleGroup.BACK), a(MuscleGroup.SHOULDERS), a(MuscleGroup.BICEPS), a(MuscleGroup.CORE)),
            ),
            DaySpec(
                "Full Body B",
                listOf(3),
                listOf(c(MuscleGroup.HAMSTRINGS), c(MuscleGroup.BACK), c(MuscleGroup.CHEST), a(MuscleGroup.SHOULDERS), a(MuscleGroup.TRICEPS), a(MuscleGroup.CALVES)),
            ),
        )
    }

    private val SUPPORTED_CATALOG_KINDS: Set<ExerciseKind> = setOf(
        ExerciseKind.WEIGHT_REPS,
        ExerciseKind.BODYWEIGHT_REPS,
        ExerciseKind.BODYWEIGHT_TIME,
        ExerciseKind.WEIGHT_TIME,
        ExerciseKind.ASSISTED_REPS,
    )

    @Volatile
    private var cachedCatalogPool: Pair<List<ExerciseCatalogTemplate>, List<BuilderExercise>>? = null

    private fun buildEffectivePool(catalog: List<ExerciseCatalogTemplate>): List<BuilderExercise> {
        if (catalog.isEmpty()) return CATALOG
        cachedCatalogPool?.let { (ref, pool) ->
            if (ref === catalog) return pool
        }
        val knownNormNames = CATALOG
            .flatMap { ExerciseNameLocalizer.equivalentNormalizedNames(it.name, catalog) }
            .toSet()

        val extras = catalog.mapNotNull { tpl ->
            if (tpl.kind !in SUPPORTED_CATALOG_KINDS) return@mapNotNull null
            if (tpl.muscleGroups.isEmpty() || tpl.equipment.isEmpty()) return@mapNotNull null
            if (Equipment.OTHER in tpl.equipment && tpl.equipment.size == 1) return@mapNotNull null
            val normEn = UnitConverter.normalizeSearch(tpl.nameEn)
            val normEs = UnitConverter.normalizeSearch(tpl.nameEs)
            if (normEn in knownNormNames || normEs in knownNormNames) return@mapNotNull null

            val styles = buildList {
                if (tpl.equipment.any { it == Equipment.BARBELL || it == Equipment.DUMBBELL || it == Equipment.KETTLEBELL }) {
                    add(ExerciseStyle.FREE_WEIGHTS)
                }
                if (tpl.equipment.any { it == Equipment.MACHINE || it == Equipment.SMITH_MACHINE || it == Equipment.CABLE }) {
                    add(ExerciseStyle.MACHINES)
                }
                if (tpl.equipment.any { it == Equipment.BODYWEIGHT || it == Equipment.BAND || it == Equipment.KETTLEBELL }) {
                    add(ExerciseStyle.FUNCTIONAL)
                }
            }.distinct().ifEmpty { listOf(ExerciseStyle.FREE_WEIGHTS) }

            val needsGym = tpl.equipment.any {
                it == Equipment.MACHINE || it == Equipment.SMITH_MACHINE || it == Equipment.CABLE || it == Equipment.BARBELL
            }
            val locations = if (needsGym) {
                listOf(TrainingLocation.GYM)
            } else {
                listOf(TrainingLocation.GYM, TrainingLocation.HOME)
            }

            val lowerName = tpl.nameEn.lowercase()
            val broadCount = tpl.muscleGroups.map { it.broadGroup }.distinct().size
            val isCompound = broadCount >= 2 || listOf(
                "squat", "deadlift", "press", "row", "pull-up", "chin-up",
                "pulldown", "lunge", "dip", "thrust", "clean", "thruster", "step-up",
            ).any { it in lowerName }

            val avoidZones = buildSet {
                if (listOf("squat", "lunge", "leg extension", "step-up", "jump", "sissy").any { it in lowerName }) {
                    add(BodyZone.KNEE)
                }
                if (listOf("overhead", "press", "dip", "upright", "arnold", "raise").any { it in lowerName }) {
                    add(BodyZone.SHOULDER)
                }
                if (listOf("deadlift", "good morning", "bent-over", "back squat", "hyperextension", "rdl").any { it in lowerName }) {
                    add(BodyZone.LOWER_BACK)
                }
                if (listOf("skullcrusher", "french", "dip", "preacher", "extension").any { it in lowerName } &&
                    (MuscleGroup.BICEPS in tpl.muscleGroups || MuscleGroup.TRICEPS in tpl.muscleGroups)
                ) {
                    add(BodyZone.ELBOW)
                }
                if (listOf("push-up", "pushup", "wrist", "plank").any { it in lowerName }) {
                    add(BodyZone.WRIST)
                }
            }

            val highImpact = listOf("jump", "plyo", "burpee", "sprint", "snatch").any { it in lowerName }

            BuilderExercise(
                name = tpl.nameEn,
                kind = tpl.kind,
                muscleGroups = tpl.muscleGroups,
                equipment = tpl.equipment,
                unilateral = tpl.unilateral,
                perSide = tpl.weightCountMode == WeightCountMode.PER_SIDE,
                styles = styles,
                locations = locations,
                isCompound = isCompound,
                primaryMuscle = tpl.muscleGroups.first(),
                minLevel = TemplateLevel.BEGINNER,
                avoidZones = avoidZones,
                highImpact = highImpact,
            )
        }

        val pool = CATALOG + extras
        cachedCatalogPool = catalog to pool
        return pool
    }

    fun maxExercisesFor(minutes: Int, age: Int?): Int {
        val base = when {
            minutes <= 30 -> 4
            minutes <= 45 -> 5
            minutes <= 60 -> 7
            else -> 8
        }
        return if (age != null && age >= 55) maxOf(3, base - 1) else base
    }

    fun generate(
        answers: GeneratorAnswers,
        isSpanish: Boolean = false,
        catalog: List<ExerciseCatalogTemplate> = emptyList(),
        variantSeed: Int = 0,
    ): RoutineTemplateProgram {
        val pool = buildEffectivePool(catalog)
        val split = chooseSplit(answers.daysPerWeek.coerceIn(2, 6))
        val maxPerDay = maxExercisesFor(answers.sessionMinutes, answers.age)
        val effectiveFocus = answers.focusMuscles.distinct()
        val usedAcrossProgram = mutableSetOf<String>()

        val routines = split.mapIndexed { dayIndex, day ->
            val used = mutableSetOf<String>()
            val chosen = mutableListOf<ExerciseTemplateSpec>()
            val trainedMuscles = day.slots.map { it.muscle }.toSet()
            val focusSet = effectiveFocus.toSet()
            val extraSlots = effectiveFocus.filter { it in trainedMuscles }.map { a(it) }
            val orderedSlots = if (focusSet.isEmpty()) {
                day.slots
            } else {
                val firstCompound = day.slots.firstOrNull { it.role == SlotRole.COMPOUND && it.muscle in focusSet }
                    ?: day.slots.firstOrNull { it.role == SlotRole.COMPOUND }
                val remaining = day.slots.filter { it !== firstCompound }
                val focusDaySlots = remaining.filter { it.muscle in focusSet }
                val nonFocusCompounds = remaining.filter { it.muscle !in focusSet && it.role == SlotRole.COMPOUND }
                val nonFocusAccessories = remaining.filter { it.muscle !in focusSet && it.role == SlotRole.ACCESSORY }
                buildList {
                    if (firstCompound != null) add(firstCompound)
                    addAll(focusDaySlots)
                    addAll(nonFocusCompounds)
                    addAll(extraSlots)
                    addAll(nonFocusAccessories)
                }
            }

            orderedSlots.forEachIndexed { slotIndex, slot ->
                if (chosen.size >= maxPerDay) return@forEachIndexed
                val picked = pickForSlot(
                    pool = pool,
                    slot = slot,
                    answers = answers,
                    used = used,
                    usedAcrossProgram = usedAcrossProgram,
                    variantSeed = variantSeed,
                    dayIndex = dayIndex,
                    slotIndex = slotIndex,
                ) ?: return@forEachIndexed
                used += picked.name
                usedAcrossProgram += picked.name
                chosen += toSpec(picked, slot.role, answers.goal, isSpanish, catalog)
            }
            RoutineTemplateDaySpec(
                name = ExerciseNameLocalizer.localizeDayName(day.name, isSpanish),
                scheduledDays = day.scheduledDays,
                exercises = chosen,
            )
        }

        val localizedGoal = if (isSpanish) {
            when (answers.goal) {
                BuilderGoal.STRENGTH -> "Fuerza"
                BuilderGoal.HYPERTROPHY -> "Hipertrofia"
                BuilderGoal.FAT_LOSS -> "Acondicionamiento"
                BuilderGoal.MAINTENANCE -> "Fitness general"
            }
        } else {
            answers.goal.displayName
        }
        val localizedLevel = if (isSpanish) {
            when (answers.level) {
                TemplateLevel.BEGINNER -> "principiante"
                TemplateLevel.INTERMEDIATE -> "intermedio"
                TemplateLevel.ADVANCED -> "avanzado"
            }
        } else {
            answers.level.displayName
        }

        return RoutineTemplateProgram(
            id = "generated-${answers.goal.name.lowercase()}-${answers.daysPerWeek}d",
            name = if (isSpanish) {
                "$localizedGoal personalizado (${answers.daysPerWeek}d)"
            } else {
                "Custom ${answers.goal.displayName} (${answers.daysPerWeek}d)"
            },
            description = if (isSpanish) {
                "Programa $localizedLevel de ${answers.daysPerWeek} días para ${localizedGoal.lowercase()} (~${answers.sessionMinutes} min)."
            } else {
                "${answers.level.displayName} ${answers.daysPerWeek}-day program generated for ${answers.goal.displayName.lowercase()} (~${answers.sessionMinutes}m)."
            },
            level = answers.level,
            daysPerWeek = answers.daysPerWeek,
            routines = routines,
        )
    }

    fun alternativesFor(
        current: ExerciseTemplateSpec,
        answers: GeneratorAnswers,
        excludeNormalizedNames: Set<String>,
        isSpanish: Boolean,
        catalog: List<ExerciseCatalogTemplate>,
        limit: Int = 20,
    ): List<ExerciseTemplateSpec> {
        val pool = buildEffectivePool(catalog)
        val targetMuscle = current.muscleGroups.firstOrNull() ?: MuscleGroup.FULL_BODY
        val excludeHighImpact = answers.age != null && answers.age >= 60

        val baseMatches = pool.filter { ex ->
            val equivs = ExerciseNameLocalizer.equivalentNormalizedNames(ex.name, catalog)
            equivs.none { it in excludeNormalizedNames } &&
                ex.muscleGroups.any { it.matchesFilter(targetMuscle) || targetMuscle.matchesFilter(it) } &&
                ex.avoidZones.none { it in answers.avoidZones } &&
                !(excludeHighImpact && ex.highImpact)
        }

        val equipFiltered = baseMatches.filter { ex ->
            answers.location in ex.locations &&
                ex.equipment.all { it == Equipment.BODYWEIGHT || it in answers.equipment }
        }.ifEmpty {
            baseMatches.filter { ex ->
                ex.equipment.all { it == Equipment.BODYWEIGHT || it in answers.equipment }
            }.ifEmpty { baseMatches }
        }

        val scored = equipFiltered.sortedWith(
            compareByDescending<BuilderExercise> { ex ->
                var s = 0
                if (ex.primaryMuscle.matchesFilter(targetMuscle)) s += 4
                if (ex.styles.any { it in answers.styles }) s += 2
                if (ex.kind == current.kind) s += 1
                s
            }.thenBy { ExerciseNameLocalizer.localizeName(it.name, isSpanish, catalog).lowercase() },
        )

        return scored.take(limit).map { ex ->
            val isTime = ex.kind.requiresTime && !ex.kind.requiresReps
            ExerciseTemplateSpec(
                name = ExerciseNameLocalizer.localizeName(ex.name, isSpanish, catalog),
                kind = ex.kind,
                muscleGroups = ex.muscleGroups,
                equipment = ex.equipment,
                unilateral = ex.unilateral,
                perSide = ex.perSide,
                targetSets = current.targetSets,
                targetReps = if (isTime) null else (current.targetReps ?: 10),
                targetTimeSeconds = if (isTime) (current.targetTimeSeconds ?: 45) else null,
                restSeconds = current.restSeconds,
                targetRir = if (isTime) null else current.targetRir,
                notes = current.notes,
            )
        }
    }

    private fun pickForSlot(
        pool: List<BuilderExercise>,
        slot: SlotSpec,
        answers: GeneratorAnswers,
        used: Set<String>,
        usedAcrossProgram: Set<String>,
        variantSeed: Int,
        dayIndex: Int,
        slotIndex: Int,
    ): BuilderExercise? {
        val excludeHighImpact = answers.age != null && answers.age >= 60
        fun filterCandidates(requireCompoundForCompoundSlot: Boolean): List<BuilderExercise> = pool.filter { ex ->
            ex.name !in used &&
                answers.location in ex.locations &&
                ex.avoidZones.none { it in answers.avoidZones } &&
                ex.minLevel.ordinal <= answers.level.ordinal &&
                !(excludeHighImpact && ex.highImpact) &&
                if (slot.role == SlotRole.COMPOUND && requireCompoundForCompoundSlot) {
                    ex.isCompound && (ex.primaryMuscle.matchesFilter(slot.muscle) || ex.muscleGroups.any { it.matchesFilter(slot.muscle) })
                } else {
                    ex.muscleGroups.any { it.matchesFilter(slot.muscle) }
                }
        }
        val candidates = filterCandidates(requireCompoundForCompoundSlot = true)
            .ifEmpty { filterCandidates(requireCompoundForCompoundSlot = false) }

        fun score(ex: BuilderExercise): Int {
            var s = 0
            if (ex.primaryMuscle.matchesFilter(slot.muscle)) s += 4
            if (slot.role == SlotRole.COMPOUND && ex.isCompound) s += 2
            if (ex.styles.any { it in answers.styles }) s += 2
            if (ex.name in usedAcrossProgram) s -= 3
            if (ex.highImpact) {
                s += if (answers.goal == BuilderGoal.FAT_LOSS) 1 else -4
            }
            return s
        }

        fun pickBest(tierPool: List<BuilderExercise>): BuilderExercise? {
            if (tierPool.isEmpty()) return null
            if (variantSeed <= 0) {
                return tierPool.maxByOrNull { score(it) }
            }
            val bestScore = tierPool.maxOf { score(it) }
            val top = tierPool.filter { score(it) >= bestScore - 2 }
            val idx = ((variantSeed - 1) + dayIndex * 3 + slotIndex) % top.size
            return top[idx]
        }

        val full = candidates.filter { ex ->
            ex.equipment.all { it == Equipment.BODYWEIGHT || it in answers.equipment } &&
                (answers.styles.isEmpty() || ex.styles.any { it in answers.styles })
        }
        pickBest(full)?.let { return it }

        val noStyle = candidates.filter { ex ->
            ex.equipment.all { it == Equipment.BODYWEIGHT || it in answers.equipment }
        }
        pickBest(noStyle)?.let { return it }

        val bwOnly = candidates.filter { it.equipment == listOf(Equipment.BODYWEIGHT) }
        return pickBest(bwOnly)
    }

    private data class Targets(val sets: Int, val reps: Int, val rest: Int, val rir: Int)

    private fun targetsFor(role: SlotRole, goal: BuilderGoal): Targets = when (goal) {
        BuilderGoal.STRENGTH -> if (role == SlotRole.COMPOUND) {
            Targets(5, 5, 180, 1)
        } else {
            Targets(3, 8, 120, 1)
        }
        BuilderGoal.HYPERTROPHY -> if (role == SlotRole.COMPOUND) {
            Targets(4, 8, 120, 2)
        } else {
            Targets(3, 12, 75, 1)
        }
        BuilderGoal.FAT_LOSS -> if (role == SlotRole.COMPOUND) {
            Targets(3, 12, 60, 1)
        } else {
            Targets(3, 15, 45, 0)
        }
        BuilderGoal.MAINTENANCE -> if (role == SlotRole.COMPOUND) {
            Targets(3, 8, 120, 2)
        } else {
            Targets(3, 12, 90, 2)
        }
    }

    private fun toSpec(
        ex: BuilderExercise,
        role: SlotRole,
        goal: BuilderGoal,
        isSpanish: Boolean,
        catalog: List<ExerciseCatalogTemplate>,
    ): ExerciseTemplateSpec {
        val t = targetsFor(role, goal)
        val isTime = ex.kind.requiresTime && !ex.kind.requiresReps
        return ExerciseTemplateSpec(
            name = ExerciseNameLocalizer.localizeName(ex.name, isSpanish, catalog),
            kind = ex.kind,
            muscleGroups = ex.muscleGroups,
            equipment = ex.equipment,
            unilateral = ex.unilateral,
            perSide = ex.perSide,
            targetSets = t.sets,
            targetReps = if (isTime) null else t.reps,
            targetTimeSeconds = if (isTime) 45 else null,
            restSeconds = t.rest,
            targetRir = if (isTime) null else t.rir,
        )
    }
}
