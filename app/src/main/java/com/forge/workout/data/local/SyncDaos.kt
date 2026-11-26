package com.forge.workout.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncOutboxDao {
    @Query("SELECT * FROM sync_outbox ORDER BY enqueuedAt ASC")
    fun observeAll(): Flow<List<SyncOutboxEntity>>

    @Query("SELECT COUNT(*) FROM sync_outbox")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM sync_outbox WHERE fatal = 1 ORDER BY enqueuedAt ASC")
    fun observeFatals(): Flow<List<SyncOutboxEntity>>

    @Query("SELECT * FROM sync_outbox ORDER BY enqueuedAt ASC")
    suspend fun getAll(): List<SyncOutboxEntity>

    @Query("SELECT * FROM sync_outbox WHERE outboxKey = :key")
    suspend fun getByKey(key: String): SyncOutboxEntity?

    @Query("SELECT * FROM sync_outbox WHERE fatal = 0 ORDER BY enqueuedAt ASC LIMIT :limit")
    suspend fun peekPushable(limit: Int): List<SyncOutboxEntity>

    @Upsert
    suspend fun upsert(entity: SyncOutboxEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SyncOutboxEntity>)

    @Query("DELETE FROM sync_outbox WHERE outboxKey = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM sync_outbox WHERE outboxKey IN (:keys)")
    suspend fun deleteByKeys(keys: List<String>)

    @Query("DELETE FROM sync_outbox WHERE fatal = 1")
    suspend fun deleteFatals(): Int

    @Query("DELETE FROM sync_outbox WHERE fatal = 1 AND lastError = :conflictError")
    suspend fun deleteConflicts(conflictError: String = "conflict_remote_newer"): Int

    @Query("DELETE FROM sync_outbox")
    suspend fun deleteAll()
}

@Dao
interface SyncTombstoneDao {
    @Query("SELECT * FROM sync_tombstones")
    suspend fun getAll(): List<SyncTombstoneEntity>

    @Query("SELECT * FROM sync_tombstones WHERE tableName = :tableName")
    suspend fun getByTable(tableName: String): List<SyncTombstoneEntity>

    @Query("SELECT * FROM sync_tombstones WHERE tombstoneKey = :key")
    suspend fun getByKey(key: String): SyncTombstoneEntity?

    @Upsert
    suspend fun upsert(entity: SyncTombstoneEntity)

    @Query("DELETE FROM sync_tombstones WHERE tombstoneKey = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM sync_tombstones")
    suspend fun deleteAll()
}

@Dao
interface SyncCursorDao {
    @Query("SELECT * FROM sync_cursors ORDER BY tableName ASC")
    fun observeAll(): Flow<List<SyncCursorEntity>>

    @Query("SELECT * FROM sync_cursors ORDER BY tableName ASC")
    suspend fun getAll(): List<SyncCursorEntity>

    @Query("SELECT * FROM sync_cursors WHERE tableName = :tableName")
    suspend fun get(tableName: String): SyncCursorEntity?

    @Upsert
    suspend fun upsert(entity: SyncCursorEntity)

    @Query("DELETE FROM sync_cursors")
    suspend fun deleteAll()
}

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profiles WHERE id = :id")
    fun observeById(id: String): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profiles WHERE id = :id")
    suspend fun getById(id: String): UserProfileEntity?

    @Upsert
    suspend fun upsert(entity: UserProfileEntity)

    @Query("DELETE FROM user_profiles WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM user_profiles")
    suspend fun deleteAll()
}
