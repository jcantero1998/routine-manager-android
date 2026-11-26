package com.forge.workout.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["tableName"]),
        Index(value = ["fatal", "enqueuedAt"]),
    ],
)
data class SyncOutboxEntity(
    @PrimaryKey val outboxKey: String,
    val tableName: String,
    val entityId: String,
    val op: String,
    val payloadJson: String,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val enqueuedAt: Long,
    val attempts: Int = 0,
    val lastError: String? = null,
    val fatal: Boolean = false,
)

@Entity(
    tableName = "sync_tombstones",
    indices = [
        Index(value = ["tableName"]),
    ],
)
data class SyncTombstoneEntity(
    @PrimaryKey val tombstoneKey: String,
    val tableName: String,
    val entityId: String,
    val deletedAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "sync_cursors")
data class SyncCursorEntity(
    @PrimaryKey val tableName: String,
    val lastUpdatedAt: Long,
)

@Entity(tableName = "user_profiles")
data class UserProfileEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val locale: String? = null,
    val isTrainer: Boolean = false,
    val trainerBusinessName: String? = null,
    val trainerBio: String? = null,
    val trainerBrandColor: String? = null,
    val trainerCertificationsJson: String? = null,
    val profileCreatedAt: Long = 0L,
    val profileUpdatedAt: Long = 0L,
    val trainerCreatedAt: Long? = null,
    val trainerUpdatedAt: Long? = null,
)
