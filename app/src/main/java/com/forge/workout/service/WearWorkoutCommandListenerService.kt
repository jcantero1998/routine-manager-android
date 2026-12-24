package com.forge.workout.service

import com.forge.workout.ForgeApplication
import com.forge.workout.wear.protocol.WearProtocolCodec
import com.forge.workout.wear.protocol.WearProtocolPaths
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

/**
 * Receives real-time workout commands from the Wear OS companion app and delegates execution
 * to the application-scoped [WearWorkoutCommandProcessor] so service teardown never cancels
 * in-flight Room writes or snapshot pushes.
 */
class WearWorkoutCommandListenerService : WearableListenerService() {

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != WearProtocolPaths.WORKOUT_COMMAND_PATH) return
        val cmd = WearProtocolCodec.decodeCommand(messageEvent.data) ?: return
        val app = application as? ForgeApplication ?: return
        app.container.wearWorkoutCommandProcessor.enqueue(cmd)
    }
}
