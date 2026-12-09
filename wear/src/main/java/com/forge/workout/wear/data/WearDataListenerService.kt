package com.forge.workout.wear.data

import com.forge.workout.wear.WearApplication
import com.forge.workout.wear.protocol.WearProtocolPaths
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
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
}
