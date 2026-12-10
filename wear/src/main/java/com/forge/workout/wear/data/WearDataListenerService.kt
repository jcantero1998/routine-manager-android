package com.forge.workout.wear.data

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.forge.workout.wear.WearApplication
import com.forge.workout.wear.WearMainActivity
import com.forge.workout.wear.protocol.WearProtocolPaths
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class WearDataListenerService : WearableListenerService() {

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val repo = (application as? WearApplication)?.repository ?: return
        try {
            for (event in dataEvents) {
                if (event.type == DataEvent.TYPE_CHANGED &&
                    event.dataItem.uri.path == WearProtocolPaths.WORKOUT_STATE_DATA_PATH
                ) {
                    val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                    val bytes = dataMap.getByteArray(WearProtocolPaths.KEY_STATE_JSON) ?: continue
                    repo.onSnapshotBytesReceived(bytes)
                }
            }
        } finally {
            dataEvents.release()
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != WearProtocolPaths.OPEN_APP_PATH) return
        val app = application as? WearApplication
        app?.repository?.requestSync()
        app?.haptics?.tap()

        @Suppress("DEPRECATION")
        val wakeLock = (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "ForgeWear:OpenAppWakeLock",
        )?.apply {
            setReferenceCounted(false)
            runCatching { acquire(2_500L) }
        }

        val openIntent = Intent(this, WearMainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
            )
        }
        val launched = runCatching {
            startActivity(openIntent)
            true
        }.getOrDefault(false)

        // Post a short fallback tap-to-open notification in case Wear OS suppressed background launch.
        // WearMainActivity.onResume() cancels it immediately if the activity opened directly.
        if (!launched) {
            WearOngoingActivityHelper.showOpenPrompt(this)
        } else {
            WearOngoingActivityHelper.showOpenPrompt(this)
        }

        wakeLock?.let { wl ->
            runCatching { if (wl.isHeld) wl.release() }
        }
    }
}
