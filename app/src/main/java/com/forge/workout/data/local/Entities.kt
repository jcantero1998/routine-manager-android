package com.forge.workout.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.MesoProgression
import com.forge.workout.domain.model.MesoWeekOverride
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineExerciseDetail
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetTarget
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails

@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: ExerciseKind,
    val muscleGroups: List<MuscleGroup>,
    val equipment: List<Equipment>,
    val unilateral: Boolean,
    val alternativeIds: List<String>,
    val notes: String,
    val imagePaths: List<String>,
    val defaultSets: Int?,
    val defaultWeightKg: Double?,
    val defaultReps: Int?,
    val defaultRepsMax: Int?,
    val defaultTimeSeconds: Int?,
    val defaultDistanceMeters: Double?,
    val defaultRir: Int?,
    val defaultRirMax: Int?,
    val defaultRestSeconds: Int?,
    val defaultSetTargets: List<SetTarget>,
    val weightCountMode: WeightCountMode,
    val weightIncludesBar: Boolean,
    val customBarWeightKg: Double?,
    val isArchived: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val modalityConfig: ModalityConfig? = null,
)

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val folderGroup: String,
    val scheduledDays: List<Int>,
    val isArchived: Boolean,
    val automatic: Boolean = false,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "routine_exercises",
    foreignKeys = [
        ForeignKey(
            entity = RoutineEntity::class,
            parentColumns = ["id"],
            childColumns = ["routineId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["routineId"]),
        Index(value = ["exerciseId"]),
    ],
)
data class RoutineExerciseEntity(
    @PrimaryKey val id: String,
    val routineId: String,
    val exerciseId: String,
    val position: Int,
    val targetSets: Int,
    val targetWeightKg: Double?,
    val targetReps: Int?,
    val targetRepsMax: Int?,
    val targetTimeSeconds: Int?,
    val targetDistanceMeters: Double?,
    val targetRir: Int?,
    val targetRirMax: Int?,
    val restSeconds: Int?,
    val setTargets: List<SetTarget>,
    val supersetGroup: String? = null,
    val tabataWorkSeconds: Int? = null,
    val tabataRestSeconds: Int? = null,
    val tabataRounds: Int? = null,
    val notes: String,
    val kindOverride: ExerciseKind? = null,
    val modalityConfig: ModalityConfig? = null,
)

@Entity(
    tableName = "workout_sessions",
    indices = [
        Index(value = ["routineId"]),
        Index(value = ["status"]),
        Index(value = ["startedAt"]),
        Index(value = ["mesocycleId"]),
    ],
)
data class WorkoutSessionEntity(
    @PrimaryKey val id: String,
    val routineId: String?,
    val routineNameSnapshot: String,
    val status: SessionStatus,
    val startedAt: Long,
    val endedAt: Long?,
    val pausedAt: Long?,
    val totalPausedMs: Long,
    val warmupDurationMs: Long?,
    val warmupNotes: String,
    val cooldownDurationMs: Long?,
    val cooldownNotes: String,
    val notes: String,
    val mesocycleId: String? = null,
    val mesoWeekIndex: Int? = null,
    val mesoDay: Int? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "session_entries",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["exerciseId"]),
    ],
)
data class SessionEntryEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val exerciseId: String,
    val position: Int,
    val exerciseNameSnapshot: String,
    val exerciseKindSnapshot: ExerciseKind,
    val unilateralSnapshot: Boolean,
    val weightCountModeSnapshot: WeightCountMode,
    val weightIncludesBarSnapshot: Boolean,
    val barWeightKgSnapshot: Double?,
    val defaultRestSecondsSnapshot: Int?,
    val targetSummarySnapshot: String,
    val supersetGroup: String? = null,
    val tabataWorkSeconds: Int? = null,
    val tabataRestSeconds: Int? = null,
    val tabataRounds: Int? = null,
    val notes: String,
    val modalityConfig: ModalityConfig? = null,
)

@Entity(
    tableName = "logged_sets",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionEntryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["sessionEntryId"]),
    ],
)
data class LoggedSetEntity(
    @PrimaryKey val id: String,
    val sessionEntryId: String,
    val position: Int,
    val setType: SetType,
    val side: Side,
    val weightKg: Double?,
    val reps: Int?,
    val rightWeightKg: Double? = null,
    val rightReps: Int? = null,
    val timeSeconds: Int?,
    val distanceMeters: Double?,
    val rpe: Double?,
    val rir: Int?,
    val targetWeightKg: Double?,
    val targetReps: Int?,
    val targetRepsMax: Int?,
    val targetTimeSeconds: Int?,
    val targetDistanceMeters: Double?,
    val targetRir: Int?,
    val targetRirMax: Int?,
    val restOverrideSeconds: Int?,
    val firstHalfCompletedAt: Long?,
    val completedAt: Long?,
    val notes: String,
)

@Entity(
    tableName = "bodyweight_entries",
    indices = [Index(value = ["takenAt"])],
)
data class BodyweightEntryEntity(
    @PrimaryKey val id: String,
    val takenAt: Long,
    val weightKg: Double,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "body_measurement_entries",
    indices = [Index(value = ["takenAt"])],
)
data class BodyMeasurementEntryEntity(
    @PrimaryKey val id: String,
    val takenAt: Long,
    val neckCm: Double?,
    val chestCm: Double?,
    val waistCm: Double?,
    val hipsCm: Double?,
    val leftArmCm: Double?,
    val rightArmCm: Double?,
    val leftThighCm: Double?,
    val rightThighCm: Double?,
    val leftCalfCm: Double?,
    val rightCalfCm: Double?,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "mesocycles")
data class MesocycleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val notes: String,
    val startDate: Long?,
    val weekCount: Int,
    val baseWeek: List<String?>,
    val weekOverrides: List<MesoWeekOverride>,
    val progression: MesoProgression,
    val isArchived: Boolean,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

// -- Relation projections --

data class RoutineExerciseWithExerciseRow(
    @Embedded val routineExercise: RoutineExerciseEntity,
    @Relation(
        parentColumn = "exerciseId",
        entityColumn = "id",
    )
    val exercise: ExerciseEntity?,
)

data class RoutineWithExercisesRow(
    @Embedded val routine: RoutineEntity,
    @Relation(
        entity = RoutineExerciseEntity::class,
        parentColumn = "id",
        entityColumn = "routineId",
    )
    val items: List<RoutineExerciseWithExerciseRow>,
)

data class SessionEntryWithSetsRow(
    @Embedded val entry: SessionEntryEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "sessionEntryId",
    )
    val sets: List<LoggedSetEntity>,
)

data class WorkoutSessionWithDetailsRow(
    @Embedded val session: WorkoutSessionEntity,
    @Relation(
        entity = SessionEntryEntity::class,
        parentColumn = "id",
        entityColumn = "sessionId",
    )
    val entries: List<SessionEntryWithSetsRow>,
)

// -- Mappers --

fun ExerciseEntity.toDomain() = Exercise(
    id = id,
    name = name,
    kind = kind,
    muscleGroups = muscleGroups,
    equipment = equipment,
    unilateral = unilateral,
    alternativeIds = alternativeIds,
    notes = notes,
    imagePaths = imagePaths,
    defaultSets = defaultSets,
    defaultWeightKg = defaultWeightKg,
    defaultReps = defaultReps,
    defaultRepsMax = defaultRepsMax,
    defaultTimeSeconds = defaultTimeSeconds,
    defaultDistanceMeters = defaultDistanceMeters,
    defaultRir = defaultRir,
    defaultRirMax = defaultRirMax,
    defaultRestSeconds = defaultRestSeconds,
    defaultSetTargets = defaultSetTargets,
    weightCountMode = weightCountMode,
    weightIncludesBar = weightIncludesBar,
    customBarWeightKg = customBarWeightKg,
    isArchived = isArchived,
    createdAt = createdAt,
    updatedAt = updatedAt,
    modalityConfig = modalityConfig,
)

fun Exercise.toEntity() = ExerciseEntity(
    id = id,
    name = name,
    kind = kind,
    muscleGroups = muscleGroups,
    equipment = equipment,
    unilateral = unilateral,
    alternativeIds = alternativeIds,
    notes = notes,
    imagePaths = imagePaths,
    defaultSets = defaultSets,
    defaultWeightKg = defaultWeightKg,
    defaultReps = defaultReps,
    defaultRepsMax = defaultRepsMax,
    defaultTimeSeconds = defaultTimeSeconds,
    defaultDistanceMeters = defaultDistanceMeters,
    defaultRir = defaultRir,
    defaultRirMax = defaultRirMax,
    defaultRestSeconds = defaultRestSeconds,
    defaultSetTargets = defaultSetTargets,
    weightCountMode = weightCountMode,
    weightIncludesBar = weightIncludesBar,
    customBarWeightKg = customBarWeightKg,
    isArchived = isArchived,
    createdAt = createdAt,
    updatedAt = updatedAt,
    modalityConfig = modalityConfig,
)

fun RoutineEntity.toDomain() = Routine(
    id = id,
    name = name,
    description = description,
    folderGroup = folderGroup,
    scheduledDays = scheduledDays,
    isArchived = isArchived,
    automatic = automatic,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun Routine.toEntity() = RoutineEntity(
    id = id,
    name = name,
    description = description,
    folderGroup = folderGroup,
    scheduledDays = scheduledDays,
    isArchived = isArchived,
    automatic = automatic,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun RoutineExerciseEntity.toDomain() = RoutineExercise(
    id = id,
    routineId = routineId,
    exerciseId = exerciseId,
    position = position,
    targetSets = targetSets,
    targetWeightKg = targetWeightKg,
    targetReps = targetReps,
    targetRepsMax = targetRepsMax,
    targetTimeSeconds = targetTimeSeconds,
    targetDistanceMeters = targetDistanceMeters,
    targetRir = targetRir,
    targetRirMax = targetRirMax,
    restSeconds = restSeconds,
    setTargets = setTargets,
    supersetGroup = supersetGroup,
    tabataWorkSeconds = tabataWorkSeconds,
    tabataRestSeconds = tabataRestSeconds,
    tabataRounds = tabataRounds,
    notes = notes,
    kindOverride = kindOverride,
    modalityConfig = modalityConfig,
)

fun RoutineExercise.toEntity() = RoutineExerciseEntity(
    id = id,
    routineId = routineId,
    exerciseId = exerciseId,
    position = position,
    targetSets = targetSets,
    targetWeightKg = targetWeightKg,
    targetReps = targetReps,
    targetRepsMax = targetRepsMax,
    targetTimeSeconds = targetTimeSeconds,
    targetDistanceMeters = targetDistanceMeters,
    targetRir = targetRir,
    targetRirMax = targetRirMax,
    restSeconds = restSeconds,
    setTargets = setTargets,
    supersetGroup = supersetGroup,
    tabataWorkSeconds = tabataWorkSeconds,
    tabataRestSeconds = tabataRestSeconds,
    tabataRounds = tabataRounds,
    notes = notes,
    kindOverride = kindOverride,
    modalityConfig = modalityConfig,
)

fun RoutineWithExercisesRow.toDomain(): RoutineWithExercises {
    val mapped = items
        .sortedBy { it.routineExercise.position }
        .mapNotNull { item ->
            item.exercise?.let { ex ->
                RoutineExerciseDetail(
                    prescription = item.routineExercise.toDomain(),
                    exercise = ex.toDomain(),
                )
            }
        }
    return RoutineWithExercises(
        routine = routine.toDomain(),
        items = mapped,
    )
}

fun WorkoutSessionEntity.toDomain() = WorkoutSession(
    id = id,
    routineId = routineId,
    routineNameSnapshot = routineNameSnapshot,
    status = status,
    startedAt = startedAt,
    endedAt = endedAt,
    pausedAt = pausedAt,
    totalPausedMs = totalPausedMs,
    warmupDurationMs = warmupDurationMs,
    warmupNotes = warmupNotes,
    cooldownDurationMs = cooldownDurationMs,
    cooldownNotes = cooldownNotes,
    notes = notes,
    mesocycleId = mesocycleId,
    mesoWeekIndex = mesoWeekIndex,
    mesoDay = mesoDay,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun WorkoutSession.toEntity() = WorkoutSessionEntity(
    id = id,
    routineId = routineId,
    routineNameSnapshot = routineNameSnapshot,
    status = status,
    startedAt = startedAt,
    endedAt = endedAt,
    pausedAt = pausedAt,
    totalPausedMs = totalPausedMs,
    warmupDurationMs = warmupDurationMs,
    warmupNotes = warmupNotes,
    cooldownDurationMs = cooldownDurationMs,
    cooldownNotes = cooldownNotes,
    notes = notes,
    mesocycleId = mesocycleId,
    mesoWeekIndex = mesoWeekIndex,
    mesoDay = mesoDay,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun SessionEntryEntity.toDomain() = SessionEntry(
    id = id,
    sessionId = sessionId,
    exerciseId = exerciseId,
    position = position,
    exerciseNameSnapshot = exerciseNameSnapshot,
    exerciseKindSnapshot = exerciseKindSnapshot,
    unilateralSnapshot = unilateralSnapshot,
    weightCountModeSnapshot = weightCountModeSnapshot,
    weightIncludesBarSnapshot = weightIncludesBarSnapshot,
    barWeightKgSnapshot = barWeightKgSnapshot,
    defaultRestSecondsSnapshot = defaultRestSecondsSnapshot,
    targetSummarySnapshot = targetSummarySnapshot,
    supersetGroup = supersetGroup,
    tabataWorkSeconds = tabataWorkSeconds,
    tabataRestSeconds = tabataRestSeconds,
    tabataRounds = tabataRounds,
    notes = notes,
    modalityConfig = modalityConfig,
)

fun SessionEntry.toEntity() = SessionEntryEntity(
    id = id,
    sessionId = sessionId,
    exerciseId = exerciseId,
    position = position,
    exerciseNameSnapshot = exerciseNameSnapshot,
    exerciseKindSnapshot = exerciseKindSnapshot,
    unilateralSnapshot = unilateralSnapshot,
    weightCountModeSnapshot = weightCountModeSnapshot,
    weightIncludesBarSnapshot = weightIncludesBarSnapshot,
    barWeightKgSnapshot = barWeightKgSnapshot,
    defaultRestSecondsSnapshot = defaultRestSecondsSnapshot,
    targetSummarySnapshot = targetSummarySnapshot,
    supersetGroup = supersetGroup,
    tabataWorkSeconds = tabataWorkSeconds,
    tabataRestSeconds = tabataRestSeconds,
    tabataRounds = tabataRounds,
    notes = notes,
    modalityConfig = modalityConfig,
)

fun LoggedSetEntity.toDomain() = LoggedSet(
    id = id,
    sessionEntryId = sessionEntryId,
    position = position,
    setType = setType,
    side = side,
    weightKg = weightKg,
    reps = reps,
    rightWeightKg = rightWeightKg,
    rightReps = rightReps,
    timeSeconds = timeSeconds,
    distanceMeters = distanceMeters,
    rpe = rpe,
    rir = rir,
    targetWeightKg = targetWeightKg,
    targetReps = targetReps,
    targetRepsMax = targetRepsMax,
    targetTimeSeconds = targetTimeSeconds,
    targetDistanceMeters = targetDistanceMeters,
    targetRir = targetRir,
    targetRirMax = targetRirMax,
    restOverrideSeconds = restOverrideSeconds,
    firstHalfCompletedAt = firstHalfCompletedAt,
    completedAt = completedAt,
    notes = notes,
)

fun LoggedSet.toEntity() = LoggedSetEntity(
    id = id,
    sessionEntryId = sessionEntryId,
    position = position,
    setType = setType,
    side = side,
    weightKg = weightKg,
    reps = reps,
    rightWeightKg = rightWeightKg,
    rightReps = rightReps,
    timeSeconds = timeSeconds,
    distanceMeters = distanceMeters,
    rpe = rpe,
    rir = rir,
    targetWeightKg = targetWeightKg,
    targetReps = targetReps,
    targetRepsMax = targetRepsMax,
    targetTimeSeconds = targetTimeSeconds,
    targetDistanceMeters = targetDistanceMeters,
    targetRir = targetRir,
    targetRirMax = targetRirMax,
    restOverrideSeconds = restOverrideSeconds,
    firstHalfCompletedAt = firstHalfCompletedAt,
    completedAt = completedAt,
    notes = notes,
)

fun WorkoutSessionWithDetailsRow.toDomain() = WorkoutSessionWithDetails(
    session = session.toDomain(),
    entries = entries
        .sortedBy { it.entry.position }
        .map { entryRow ->
            SessionEntryWithSets(
                entry = entryRow.entry.toDomain(),
                sets = entryRow.sets.sortedBy { it.position }.map { it.toDomain() },
            )
        },
)

fun BodyweightEntryEntity.toDomain() = BodyweightEntry(
    id = id,
    takenAt = takenAt,
    weightKg = weightKg,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun BodyweightEntry.toEntity() = BodyweightEntryEntity(
    id = id,
    takenAt = takenAt,
    weightKg = weightKg,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun BodyMeasurementEntryEntity.toDomain() = BodyMeasurementEntry(
    id = id,
    takenAt = takenAt,
    neckCm = neckCm,
    chestCm = chestCm,
    waistCm = waistCm,
    hipsCm = hipsCm,
    leftArmCm = leftArmCm,
    rightArmCm = rightArmCm,
    leftThighCm = leftThighCm,
    rightThighCm = rightThighCm,
    leftCalfCm = leftCalfCm,
    rightCalfCm = rightCalfCm,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun BodyMeasurementEntry.toEntity() = BodyMeasurementEntryEntity(
    id = id,
    takenAt = takenAt,
    neckCm = neckCm,
    chestCm = chestCm,
    waistCm = waistCm,
    hipsCm = hipsCm,
    leftArmCm = leftArmCm,
    rightArmCm = rightArmCm,
    leftThighCm = leftThighCm,
    rightThighCm = rightThighCm,
    leftCalfCm = leftCalfCm,
    rightCalfCm = rightCalfCm,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun MesocycleEntity.toDomain() = Mesocycle(
    id = id,
    name = name,
    notes = notes,
    startDate = startDate,
    weekCount = weekCount,
    baseWeek = baseWeek,
    weekOverrides = weekOverrides,
    progression = progression,
    isArchived = isArchived,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun Mesocycle.toEntity() = MesocycleEntity(
    id = id,
    name = name,
    notes = notes,
    startDate = startDate,
    weekCount = weekCount,
    baseWeek = baseWeek,
    weekOverrides = weekOverrides,
    progression = progression,
    isArchived = isArchived,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
