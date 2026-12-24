package com.forge.workout.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.forge.workout.domain.model.SessionStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ExerciseEntity>>

    @Query("SELECT COUNT(*) FROM exercises")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM exercises ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE id = :id")
    fun observeById(id: String): Flow<ExerciseEntity?>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getById(id: String): ExerciseEntity?

    @Upsert
    suspend fun upsert(entity: ExerciseEntity)

    @Upsert
    suspend fun upsertAll(entities: List<ExerciseEntity>)

    @Query("UPDATE exercises SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean, updatedAt: Long)

    @Query("DELETE FROM exercises WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM exercises")
    suspend fun deleteAll()
}

@Dao
interface RoutineDao {
    @Transaction
    @Query("SELECT * FROM routines ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    fun observeAllWithExercises(): Flow<List<RoutineWithExercisesRow>>

    @Query("SELECT COUNT(*) FROM routines")
    fun observeCount(): Flow<Int>

    @Transaction
    @Query("SELECT * FROM routines ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    suspend fun getAllWithExercises(): List<RoutineWithExercisesRow>

    @Transaction
    @Query("SELECT * FROM routines WHERE id = :id")
    fun observeWithExercises(id: String): Flow<RoutineWithExercisesRow?>

    @Transaction
    @Query("SELECT * FROM routines WHERE id = :id")
    suspend fun getWithExercises(id: String): RoutineWithExercisesRow?

    @Query("SELECT * FROM routines ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    suspend fun getAllRoutines(): List<RoutineEntity>

    @Query("SELECT * FROM routine_exercises ORDER BY routineId ASC, position ASC")
    suspend fun getAllRoutineExercises(): List<RoutineExerciseEntity>

    @Query("SELECT COUNT(*) FROM routine_exercises WHERE exerciseId = :exerciseId")
    suspend fun countRoutinesUsingExercise(exerciseId: String): Int

    @Upsert
    suspend fun upsertRoutine(entity: RoutineEntity)

    @Upsert
    suspend fun upsertRoutines(entities: List<RoutineEntity>)

    @Upsert
    suspend fun upsertRoutineExercises(items: List<RoutineExerciseEntity>)

    @Query("DELETE FROM routine_exercises WHERE routineId = :routineId")
    suspend fun deleteRoutineExercisesForRoutine(routineId: String)

    @Query("UPDATE routines SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean, updatedAt: Long)

    @Query("DELETE FROM routines WHERE id = :id")
    suspend fun deleteRoutineById(id: String)

    @Query("DELETE FROM routines")
    suspend fun deleteAllRoutines()

    @Transaction
    suspend fun saveRoutineWithExercises(
        routine: RoutineEntity,
        items: List<RoutineExerciseEntity>,
    ) {
        upsertRoutine(routine)
        deleteRoutineExercisesForRoutine(routine.id)
        if (items.isNotEmpty()) {
            upsertRoutineExercises(items)
        }
    }
}

@Dao
interface WorkoutDao {
    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status != :completedStatus ORDER BY startedAt DESC LIMIT 1")
    fun observeActiveSession(completedStatus: SessionStatus = SessionStatus.COMPLETED): Flow<WorkoutSessionWithDetailsRow?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status != :completedStatus ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActiveSession(completedStatus: SessionStatus = SessionStatus.COMPLETED): WorkoutSessionWithDetailsRow?

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status = :completedStatus ORDER BY startedAt DESC")
    fun observeCompletedSessions(completedStatus: SessionStatus = SessionStatus.COMPLETED): Flow<List<WorkoutSessionWithDetailsRow>>

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE status = :completedStatus")
    fun observeCompletedCount(completedStatus: SessionStatus = SessionStatus.COMPLETED): Flow<Int>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status = :completedStatus ORDER BY startedAt DESC")
    suspend fun getCompletedSessions(completedStatus: SessionStatus = SessionStatus.COMPLETED): List<WorkoutSessionWithDetailsRow>

    @Transaction
    @Query("SELECT * FROM workout_sessions ORDER BY startedAt DESC")
    suspend fun getAllSessions(): List<WorkoutSessionWithDetailsRow>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId")
    fun observeSessionById(sessionId: String): Flow<WorkoutSessionWithDetailsRow?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId")
    suspend fun getSessionById(sessionId: String): WorkoutSessionWithDetailsRow?

    @Query("SELECT COUNT(*) FROM session_entries WHERE exerciseId = :exerciseId")
    suspend fun countHistoryEntriesForExercise(exerciseId: String): Int

    @Upsert
    suspend fun upsertSession(session: WorkoutSessionEntity)

    @Upsert
    suspend fun upsertEntries(entries: List<SessionEntryEntity>)

    @Upsert
    suspend fun upsertEntry(entry: SessionEntryEntity)

    @Upsert
    suspend fun upsertSets(sets: List<LoggedSetEntity>)

    @Query("SELECT * FROM logged_sets WHERE id = :setId")
    suspend fun getSetById(setId: String): LoggedSetEntity?

    @Upsert
    suspend fun upsertSet(set: LoggedSetEntity)

    @Query("DELETE FROM logged_sets WHERE id = :setId")
    suspend fun deleteSetById(setId: String)

    @Query("DELETE FROM session_entries WHERE id = :entryId")
    suspend fun deleteEntryById(entryId: String)

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: String)

    @Query("DELETE FROM workout_sessions")
    suspend fun deleteAllSessions()

    @Transaction
    suspend fun saveFullSession(
        session: WorkoutSessionEntity,
        entries: List<SessionEntryEntity>,
        sets: List<LoggedSetEntity>,
    ) {
        upsertSession(session)
        if (entries.isNotEmpty()) {
            upsertEntries(entries)
        }
        if (sets.isNotEmpty()) {
            upsertSets(sets)
        }
    }

    @Transaction
    suspend fun replaceEntryWithSets(
        entry: SessionEntryEntity,
        sets: List<LoggedSetEntity>,
    ) {
        upsertEntry(entry)
        deleteSetsForEntry(entry.id)
        if (sets.isNotEmpty()) {
            upsertSets(sets)
        }
    }

    @Query("DELETE FROM logged_sets WHERE sessionEntryId = :entryId")
    suspend fun deleteSetsForEntry(entryId: String)

    @Query("SELECT sessionId FROM session_entries WHERE id = :entryId")
    suspend fun getSessionIdForEntry(entryId: String): String?

    @Query("SELECT e.sessionId FROM logged_sets s INNER JOIN session_entries e ON s.sessionEntryId = e.id WHERE s.id = :setId")
    suspend fun getSessionIdForSet(setId: String): String?

    @Query("UPDATE workout_sessions SET updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun touchSessionUpdatedAt(sessionId: String, updatedAt: Long)
}

@Dao
interface MetricsDao {
    @Query("SELECT * FROM bodyweight_entries ORDER BY takenAt DESC")
    fun observeBodyweight(): Flow<List<BodyweightEntryEntity>>

    @Query("SELECT * FROM bodyweight_entries ORDER BY takenAt DESC")
    suspend fun getAllBodyweight(): List<BodyweightEntryEntity>

    @Query("SELECT * FROM bodyweight_entries WHERE id = :id")
    suspend fun getBodyweightById(id: String): BodyweightEntryEntity?

    @Upsert
    suspend fun upsertBodyweight(entry: BodyweightEntryEntity)

    @Upsert
    suspend fun upsertAllBodyweight(entries: List<BodyweightEntryEntity>)

    @Query("DELETE FROM bodyweight_entries WHERE id = :id")
    suspend fun deleteBodyweightById(id: String)

    @Query("DELETE FROM bodyweight_entries")
    suspend fun deleteAllBodyweight()

    @Query("SELECT * FROM body_measurement_entries ORDER BY takenAt DESC")
    fun observeMeasurements(): Flow<List<BodyMeasurementEntryEntity>>

    @Query("SELECT * FROM body_measurement_entries ORDER BY takenAt DESC")
    suspend fun getAllMeasurements(): List<BodyMeasurementEntryEntity>

    @Query("SELECT * FROM body_measurement_entries WHERE id = :id")
    suspend fun getMeasurementById(id: String): BodyMeasurementEntryEntity?

    @Upsert
    suspend fun upsertMeasurement(entry: BodyMeasurementEntryEntity)

    @Upsert
    suspend fun upsertAllMeasurements(entries: List<BodyMeasurementEntryEntity>)

    @Query("DELETE FROM body_measurement_entries WHERE id = :id")
    suspend fun deleteMeasurementById(id: String)

    @Query("DELETE FROM body_measurement_entries")
    suspend fun deleteAllMeasurements()
}

@Dao
interface MesocycleDao {
    @Query("SELECT * FROM mesocycles ORDER BY sortOrder ASC, createdAt DESC")
    fun observeAll(): Flow<List<MesocycleEntity>>

    @Query("SELECT * FROM mesocycles ORDER BY sortOrder ASC, createdAt DESC")
    suspend fun getAll(): List<MesocycleEntity>

    @Query("SELECT * FROM mesocycles WHERE id = :id")
    fun observeById(id: String): Flow<MesocycleEntity?>

    @Query("SELECT * FROM mesocycles WHERE id = :id")
    suspend fun getById(id: String): MesocycleEntity?

    @Upsert
    suspend fun upsert(entity: MesocycleEntity)

    @Upsert
    suspend fun upsertAll(entities: List<MesocycleEntity>)

    @Query("UPDATE mesocycles SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean, updatedAt: Long)

    @Query("DELETE FROM mesocycles WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM mesocycles")
    suspend fun deleteAll()
}
