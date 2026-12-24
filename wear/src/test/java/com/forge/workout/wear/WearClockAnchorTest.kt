package com.forge.workout.wear

import com.forge.workout.wear.data.WearClockAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WearClockAnchorTest {

    @Test
    fun `effectiveNowEpochMs ignores watch wall-clock skew and advances monotonically`() {
        val phoneSnapshotMs = 1_700_000_000_000L
        val anchor = WearClockAnchor(
            receivedElapsedMs = 50_000L,
            snapshotUpdatedAtEpochMs = phoneSnapshotMs,
        )

        // Watch wall clock is 45s ahead of phone, yet anchored time advances only 5s.
        assertEquals(
            phoneSnapshotMs + 5_000L,
            anchor.effectiveNowEpochMs(nowElapsedMs = 55_000L, fallbackWallMs = phoneSnapshotMs + 45_000L),
        )
        // Watch wall clock is 2m behind phone, yet anchored time advances only 12s.
        assertEquals(
            phoneSnapshotMs + 12_000L,
            anchor.effectiveNowEpochMs(nowElapsedMs = 62_000L, fallbackWallMs = phoneSnapshotMs - 120_000L),
        )
        // Never goes backward relative to receivedElapsedMs.
        assertEquals(
            phoneSnapshotMs,
            anchor.effectiveNowEpochMs(nowElapsedMs = 49_000L, fallbackWallMs = 0L),
        )
    }

    @Test
    fun `targetElapsedRealtimeMs maps phone rest target into watch monotonic domain`() {
        val anchor = WearClockAnchor(
            receivedElapsedMs = 100_000L,
            snapshotUpdatedAtEpochMs = 1_700_000_000_000L,
        )
        assertEquals(190_000L, anchor.targetElapsedRealtimeMs(1_700_000_090_000L))
        assertNull(anchor.targetElapsedRealtimeMs(0L))
        assertNull(WearClockAnchor(100_000L, 0L).targetElapsedRealtimeMs(1_700_000_090_000L))
    }
}
