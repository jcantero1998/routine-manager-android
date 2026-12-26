package com.forge.workout.wear

import android.content.ComponentName
import android.content.pm.ApplicationInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forge.workout.wear.data.WearRestAlertReceiver
import com.forge.workout.wear.protocol.WearProtocolCodec
import com.forge.workout.wear.protocol.WearWorkoutSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WearSecurityInstrumentedTest {

    @Test
    fun wearRepository_rejectsOversizedPayloadsAndClearsStateOnSnapshotDeleted() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = (ctx.applicationContext as WearApplication).repository

        val validSnapshot = WearWorkoutSnapshot(
            updatedAtEpochMs = System.currentTimeMillis(),
            hasActiveSession = true,
            sessionId = "sess-wear-inst-1",
            routineName = "Upper",
        )
        repo.onSnapshotBytesReceived(
            WearProtocolCodec.encodeSnapshot(validSnapshot),
            fromLiveEvent = true,
        )

        assertTrue(repo.snapshot.value.hasActiveSession)
        assertEquals("sess-wear-inst-1", repo.snapshot.value.sessionId)
        assertNotNull(repo.clockAnchor.value)

        // Oversized payload and malformed JSON must be ignored without altering current state.
        val oversized = ByteArray(WearProtocolCodec.MAX_PAYLOAD_BYTES + 1) { ' '.code.toByte() }
        repo.onSnapshotBytesReceived(oversized, fromLiveEvent = true)
        repo.onSnapshotBytesReceived("{malformed".encodeToByteArray(), fromLiveEvent = true)
        assertEquals("sess-wear-inst-1", repo.snapshot.value.sessionId)

        // Deleted snapshot must clear in-memory state and clock anchor.
        repo.onSnapshotDeleted()
        assertFalse(repo.snapshot.value.hasActiveSession)
        assertNull(repo.snapshot.value.sessionId)
        assertNull(repo.clockAnchor.value)
    }

    @Test
    fun wearManifest_disablesBackupAndProtectsInternalReceiver() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(0, ctx.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)

        @Suppress("DEPRECATION")
        val receiverInfo = ctx.packageManager.getReceiverInfo(
            ComponentName(ctx, WearRestAlertReceiver::class.java),
            0,
        )
        assertFalse(receiverInfo.exported)
    }
}
