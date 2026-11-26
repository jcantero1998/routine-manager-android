package com.forge.workout.data.repository

import androidx.room.withTransaction
import com.forge.workout.data.local.ForgeDatabase
import com.forge.workout.data.local.WorkoutDao
import com.forge.workout.data.local.toDomain
import com.forge.workout.data.local.toEntity
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.data.sync.SyncMutationHook
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface WorkoutRepository {
    fun observeActiveSession(): Flow<WorkoutSessionWithDetails?>
    suspend fun getActiveSession(): WorkoutSessionWithDetails?
    fun observeCompletedSessions(): Flow<List<WorkoutSessionWithDetails>>
    suspend fun getCompletedSessions(): List<WorkoutSessionWithDetails>
    fun observeSessionById(sessionId: String): Flow<WorkoutSessionWithDetails?>
    suspend fun getSessionById(sessionId: String): WorkoutSessionWithDetails?

    suspend fun saveFullSession(details: WorkoutSessionWithDetails)
    suspend fun updateSession(session: WorkoutSession)
    suspend fun upsertEntry(entry: SessionEntry)
    suspend fun replaceEntryWithSets(entry: SessionEntry, sets: List<LoggedSet>)
    suspend fun upsertEntries(entries: List<SessionEntry>)
    suspend fun getSetById(setId: String): LoggedSet?
    suspend fun upsertSet(set: LoggedSet)
    suspend fun upsertSets(sets: List<LoggedSet>)
    suspend fun deleteSet(setId: String)
    suspend fun deleteEntry(entryId: String)
    suspend fun deleteSession(sessionId: String)
    suspend fun runInTransaction(block: suspend () -> Unit)
}

class RoomWorkoutRepository(
    private val db: ForgeDatabase,
    private val workoutDao: WorkoutDao,
    private val syncHook: SyncMutationHook? = null,
) : WorkoutRepository {

    override fun observeActiveSession(): Flow<WorkoutSessionWithDetails?> =
        workoutDao.observeActiveSession().map { it?.toDomain() }

    override suspend fun getActiveSession(): WorkoutSessionWithDetails? =
        workoutDao.getActiveSession()?.toDomain()

    override fun observeCompletedSessions(): Flow<List<WorkoutSessionWithDetails>> =
        workoutDao.observeCompletedSessions().map { list -> list.map { it.toDomain() } }

    override suspend fun getCompletedSessions(): List<WorkoutSessionWithDetails> =
        workoutDao.getCompletedSessions().map { it.toDomain() }

    override fun observeSessionById(sessionId: String): Flow<WorkoutSessionWithDetails?> =
        workoutDao.observeSessionById(sessionId).map { it?.toDomain() }

    override suspend fun getSessionById(sessionId: String): WorkoutSessionWithDetails? =
        workoutDao.getSessionById(sessionId)?.toDomain()

    override suspend fun saveFullSession(details: WorkoutSessionWithDetails) {
        val entries = details.entries.map { it.entry.toEntity() }
        val sets = details.entries.flatMap { entry -> entry.sets.map { it.toEntity() } }
        workoutDao.saveFullSession(
            session = details.session.toEntity(),
            entries = entries,
            sets = sets,
        )
        if (details.session.status == SessionStatus.COMPLETED) {
            syncHook?.onCompletedSessionUpserted(details)
        }
    }

    override suspend fun updateSession(session: WorkoutSession) {
        workoutDao.upsertSession(session.toEntity())
        if (session.status == SessionStatus.COMPLETED) {
            getSessionById(session.id)?.let { syncHook?.onCompletedSessionUpserted(it) }
        }
    }

    override suspend fun upsertEntry(entry: SessionEntry) {
        workoutDao.upsertEntry(entry.toEntity())
        syncIfCompletedSession(entry.sessionId, touch = true)
    }

    override suspend fun replaceEntryWithSets(entry: SessionEntry, sets: List<LoggedSet>) {
        db.withTransaction {
            workoutDao.replaceEntryWithSets(
                entry = entry.toEntity(),
                sets = sets.map { it.toEntity() },
            )
        }
        syncIfCompletedSession(entry.sessionId, touch = true)
    }

    override suspend fun upsertEntries(entries: List<SessionEntry>) {
        if (entries.isNotEmpty()) {
            workoutDao.upsertEntries(entries.map { it.toEntity() })
            if (syncHook != null) {
                for (sessionId in entries.map { it.sessionId }.distinct()) {
                    syncIfCompletedSession(sessionId, touch = true)
                }
            }
        }
    }

    override suspend fun getSetById(setId: String): LoggedSet? =
        workoutDao.getSetById(setId)?.toDomain()

    override suspend fun upsertSet(set: LoggedSet) {
        workoutDao.upsertSet(set.toEntity())
        if (syncHook != null) {
            workoutDao.getSessionIdForEntry(set.sessionEntryId)?.let { sessionId ->
                syncIfCompletedSession(sessionId, touch = true)
            }
        }
    }

    override suspend fun upsertSets(sets: List<LoggedSet>) {
        if (sets.isNotEmpty()) {
            workoutDao.upsertSets(sets.map { it.toEntity() })
            if (syncHook != null) {
                val sessionIds = sets.mapNotNull { workoutDao.getSessionIdForEntry(it.sessionEntryId) }.distinct()
                for (sessionId in sessionIds) {
                    syncIfCompletedSession(sessionId, touch = true)
                }
            }
        }
    }

    override suspend fun deleteSet(setId: String) {
        val sessionId = if (syncHook != null) workoutDao.getSessionIdForSet(setId) else null
        workoutDao.deleteSetById(setId)
        if (sessionId != null) {
            syncIfCompletedSession(sessionId, touch = true)
        }
    }

    override suspend fun deleteEntry(entryId: String) {
        val sessionId = if (syncHook != null) workoutDao.getSessionIdForEntry(entryId) else null
        workoutDao.deleteEntryById(entryId)
        if (sessionId != null) {
            syncIfCompletedSession(sessionId, touch = true)
        }
    }

    override suspend fun deleteSession(sessionId: String) {
        val existing = if (syncHook != null) getSessionById(sessionId) else null
        workoutDao.deleteSessionById(sessionId)
        if (existing != null && existing.session.status == SessionStatus.COMPLETED) {
            syncHook?.onCompletedSessionDeleted(sessionId, existing)
        }
    }

    override suspend fun runInTransaction(block: suspend () -> Unit) {
        db.withTransaction {
            block()
        }
    }

    private suspend fun syncIfCompletedSession(sessionId: String, touch: Boolean) {
        val hook = syncHook ?: return
        val existing = workoutDao.getSessionById(sessionId) ?: return
        if (existing.session.status != SessionStatus.COMPLETED) return
        if (touch) {
            workoutDao.touchSessionUpdatedAt(sessionId, System.currentTimeMillis())
        }
        getSessionById(sessionId)?.let { hook.onCompletedSessionUpserted(it) }
    }
}
