package com.forge.workout.wear.data

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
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
        try {
            val repo = (application as? WearApplication)?.repository ?: return
            for (event in dataEvents) {
                if (event.dataItem.uri.path != WearProtocolPaths.WORKOUT_STATE_DATA_PATH) continue
                when (event.type) {
                    DataEvent.TYPE_CHANGED -> {
                        val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                        val bytes = dataMap.getByteArray(WearProtocolPaths.KEY_STATE_JSON) ?: continue
                        repo.onSnapshotBytesReceived(bytes, fromLiveEvent = true)
                    }
                    DataEvent.TYPE_DELETED -> repo.onSnapshotDeleted()
                }
            }
        } finally {
            dataEvents.release()
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != WearProtocolPaths.OPEN_APP_PATH) return
        val app = application as? WearApplication
        val snap = app?.repository?.snapshot?.value
        app?.haptics?.tap(enabled = snap?.vibrationEnabled ?: true)

        @Suppress("DEPRECATION")
        val wakeLock = (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "ForgeWear:OpenAppWakeLock",
        )
        try {
            wakeLock?.setReferenceCounted(false)
            // Leave the short timeout to expire naturally so the screen actually wakes up.
            wakeLock?.acquire(2_500L)
        } catch (err: Exception) {
            Log.d("WearDataListenerService", "WakeLock acquire skipped", err)
        }

        val alreadyResumed = app?.isActivityResumed?.get() == true
        if (!alreadyResumed) {
            // Post before startActivity so WearMainActivity.onResume() deterministically cancels it
            // if foreground launch succeeds, while keeping a fallback prompt if OS suppresses launch.
            WearOngoingActivityHelper.showOpenPrompt(this, snap?.languageCode.orEmpty())
        }

        val openIntent = Intent(this, WearMainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
            )
        }
        try {
            startActivity(openIntent)
        } catch (err: Exception) {
            Log.d("WearDataListenerService", "Activity launch blocked", err)
        }
    }
}
