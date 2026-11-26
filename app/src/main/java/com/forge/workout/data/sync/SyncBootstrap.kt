package com.forge.workout.data.sync

import com.forge.workout.data.auth.AuthManager
import com.forge.workout.data.auth.SyncMetadataStorage
import com.forge.workout.data.coaching.CoachingRealtimeClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SyncBootstrap(
    private val authManager: AuthManager,
    private val metadataStorage: SyncMetadataStorage,
    private val wiper: LocalSyncWiper,
    private val seeder: InitialSyncSeeder,
    private val orchestrator: SyncOrchestrator,
    private val realtimeClient: SupabaseRealtimeClient,
    private val networkMonitor: NetworkMonitor,
    private val scope: CoroutineScope,
    private val coachingRealtimeClient: CoachingRealtimeClient? = null,
) {
    private var watchJob: Job? = null

    @Volatile
    private var pausedForTest = false

    fun setPausedForTest(paused: Boolean) {
        pausedForTest = paused
        coachingRealtimeClient?.setPausedForTest(paused)
        if (paused) {
            networkMonitor.stop()
            realtimeClient.stop()
            orchestrator.stop()
        }
    }

    fun start() {
        if (watchJob != null) return
        watchJob = scope.launch {
            authManager.init()
            authManager.currentUser.collectLatest { user ->
                if (user == null || pausedForTest) {
                    networkMonitor.stop()
                    realtimeClient.stop()
                    coachingRealtimeClient?.stop()
                    orchestrator.stop()
                } else {
                    val lastUserId = metadataStorage.getLastSyncedUserId()
                    if (lastUserId != null && lastUserId != user.id) {
                        wiper.wipeAll()
                    }
                    metadataStorage.setLastSyncedUserId(user.id)
                    seeder.seedIfNeeded(user.id)
                    orchestrator.start(triggerInitialSync = true)
                    realtimeClient.start(user.id)
                    coachingRealtimeClient?.start(user.id)
                    networkMonitor.start {
                        orchestrator.onNetworkAvailable()
                        realtimeClient.reconnectIfNeeded()
                        coachingRealtimeClient?.start(user.id)
                    }
                }
            }
        }
    }

    suspend fun forceReuploadAll(): Boolean {
        val userId = authManager.currentUser.value?.id ?: return false
        seeder.forceSeed(userId)
        return orchestrator.syncNow()
    }
}
