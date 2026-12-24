package com.forge.workout.data.sync

import com.forge.workout.data.auth.SyncMetadataStorage
import com.forge.workout.domain.workout.RestTimerController

class LocalSyncWiper(
    private val restTimerController: RestTimerController,
    private val metadataStorage: SyncMetadataStorage,
    private val orchestrator: SyncOrchestrator,
    private val realtimeClient: SupabaseRealtimeClient,
    private val networkMonitor: NetworkMonitor,
    private val clearLocalDatabase: suspend () -> Unit,
) {
    /**
     * Stops sync activity, cancels any active rest timer/service notification,
     * wipes all Room domain & sync tables (preserving AppSettings),
     * and clears synced user markers.
     */
    suspend fun wipeAll() {
        networkMonitor.stop()
        realtimeClient.stop()
        orchestrator.stopAndAwait()
        runCatching { restTimerController.skip() }
        clearLocalDatabase()
        metadataStorage.setLastSyncedUserId(null)
        metadataStorage.clearSeededUsers()
    }
}
