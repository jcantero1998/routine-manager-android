package com.forge.workout.data.sync

/**
 * Remote Supabase public tables in strict foreign-key-safe pull order:
 * 1. EXERCISES must be pulled before ROUTINES (routine_exercises.exerciseId -> exercises.id)
 * 2. ROUTINES next
 * 3. Remaining independent/history tables afterwards
 */
enum class SyncTable(val wireName: String) {
    EXERCISES("exercises"),
    ROUTINES("routines"),
    MESOCYCLES("mesocycles"),
    SESSIONS("sessions"),
    BODYWEIGHT("bodyweight"),
    MEASUREMENTS("measurements"),
    PROFILES("profiles"),
    TRAINER_PROFILES("trainer_profiles");

    companion object {
        fun fromWireName(name: String): SyncTable? =
            entries.firstOrNull { it.wireName == name }
    }
}

const val CONFLICT_REMOTE_NEWER = "conflict_remote_newer"

fun outboxKey(table: SyncTable, entityId: String): String = "${table.wireName}:$entityId"
