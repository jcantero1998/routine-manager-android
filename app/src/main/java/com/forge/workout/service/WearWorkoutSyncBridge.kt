package com.forge.workout.service

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.data.repository.WorkoutRepository
import com.forge.workout.domain.workout.ActiveWorkoutFocusStore
import com.forge.workout.domain.workout.RestTimerController
import com.forge.workout.domain.workout.WearWorkoutSnapshotMapper
import com.forge.workout.ui.i18n.ForgeLocale
import com.forge.workout.wear.protocol.WearProtocolCodec
import com.forge.workout.wear.protocol.WearProtocolPaths
import com.forge.workout.wear.protocol.WearWorkoutSnapshot
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

enum class WearOpenResult {
    OPENED,
    NO_WATCH_CONNECTED,
    FAILED,
}

/**
 * Publishes active workout state snapshots to connected Wear OS devices via Wearable DataClient.
 */
class WearWorkoutSyncBridge(
    private val context: Context,
    private val workoutRepository: WorkoutRepository,
    private val restTimerController: RestTimerController,
    private val settingsRepository: SettingsRepository,
    private val focusStore: ActiveWorkoutFocusStore,
    private val scope: CoroutineScope,
) {
    private val dataClient by lazy { Wearable.getDataClient(context) }
    private val messageClient by lazy { Wearable.getMessageClient(context) }
    private val capabilityClient by lazy { Wearable.getCapabilityClient(context) }
    private val nodeClient by lazy { Wearable.getNodeClient(context) }

    private val pushMutex = Mutex()
    @Volatile
    private var lastPushedComparable: WearWorkoutSnapshot? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        combine(
            workoutRepository.observeActiveSession(),
            restTimerController.stateFlow,
            settingsRepository.settingsFlow,
            focusStore.focusedEntryIndex,
        ) { session, restState, settings, _ ->
            val clamped = focusStore.syncForSession(session)
            WearWorkoutSnapshotMapper.build(
                session = session,
                focusedEntryIndex = clamped,
                restState = restState,
                settings = settings,
                isSpanish = ForgeLocale.isSpanish(settings.language),
            )
        }.onEach { snapshot ->
            pushSnapshot(snapshot, force = false)
        }.launchIn(scope)
    }

    suspend fun pushCurrentSnapshotNow() {
        val session = workoutRepository.getActiveSession()
        val focusedIdx = focusStore.syncForSession(session)
        val restState = settingsRepository.getRestTimerState()
        val settings = settingsRepository.getSettings()
        val snapshot = WearWorkoutSnapshotMapper.build(
            session = session,
            focusedEntryIndex = focusedIdx,
            restState = restState,
            settings = settings,
            isSpanish = ForgeLocale.isSpanish(settings.language),
        )
        pushSnapshot(snapshot, force = true)
    }

    suspend fun openOnWatch(): WearOpenResult {
        pushCurrentSnapshotNow()

        val capNodes = runCatching {
            capabilityClient
                .getCapability(WearProtocolPaths.CAPABILITY_WEAR_APP, CapabilityClient.FILTER_REACHABLE)
                .await()
                .nodes
                .toList()
        }.getOrNull().orEmpty()

        val targetNodes = if (capNodes.isNotEmpty()) {
            capNodes
        } else {
            runCatching { nodeClient.connectedNodes.await() }.getOrNull().orEmpty()
        }

        if (targetNodes.isEmpty()) {
            return WearOpenResult.NO_WATCH_CONNECTED
        }

        var anySent = false
        for (node in targetNodes) {
            val sent = runCatching {
                messageClient.sendMessage(node.id, WearProtocolPaths.OPEN_APP_PATH, ByteArray(0)).await()
                true
            }.onFailure { err ->
                Log.w("WearWorkoutSyncBridge", "openOnWatch sendMessage failed for ${node.id}", err)
            }.getOrDefault(false)
            if (sent) anySent = true
        }
        return if (anySent) WearOpenResult.OPENED else WearOpenResult.FAILED
    }

    suspend fun clearSnapshot() {
        pushMutex.withLock {
            runCatching {
                val uri = "wear://*${WearProtocolPaths.WORKOUT_STATE_DATA_PATH}".toUri()
                dataClient.deleteDataItems(uri).await()
            }.onFailure { err ->
                Log.d("WearWorkoutSyncBridge", "Wear DataItem delete skipped/failed: ${err.message}")
            }
            lastPushedComparable = null
        }
    }

    private suspend fun pushSnapshot(snapshot: WearWorkoutSnapshot, force: Boolean) {
        pushMutex.withLock {
            val comparable = snapshot.withoutTimestamp()
            if (!force && lastPushedComparable == comparable) return@withLock

            runCatching {
                val bytes = WearProtocolCodec.encodeSnapshot(snapshot)
                val request = PutDataMapRequest.create(WearProtocolPaths.WORKOUT_STATE_DATA_PATH).apply {
                    dataMap.putByteArray(WearProtocolPaths.KEY_STATE_JSON, bytes)
                    dataMap.putLong(WearProtocolPaths.KEY_UPDATED_AT, snapshot.updatedAtEpochMs)
                }.asPutDataRequest().setUrgent()
                dataClient.putDataItem(request).await()
            }.onSuccess {
                lastPushedComparable = comparable
            }.onFailure { err ->
                Log.d("WearWorkoutSyncBridge", "Wear DataItem push skipped/failed: ${err.message}")
            }
        }
    }
}
