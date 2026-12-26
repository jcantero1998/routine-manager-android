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
    private val clearAuxiliaryUserData: suspend () -> Unit = {},
) {
    /**
     * Stops sync activity, cancels any active rest timer/service notification,
     * wipes all Room domain & sync tables (preserving AppSettings), clears auxiliary
     * user files/keys/Wear snapshot, and clears synced user markers.
     */
    suspend fun wipeAll() {
        networkMonitor.stop()
        realtimeClient.stop()
        orchestrator.stopAndAwait()
        runCatching { restTimerController.skip() }
        clearLocalDatabase()
        runCatching { clearAuxiliaryUserData() }
        metadataStorage.setLastSyncedUserId(null)
        metadataStorage.clearSeededUsers()
    }
}
