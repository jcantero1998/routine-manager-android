package com.forge.workout.wear.data

/**
 * Anchors a received phone snapshot timestamp to the watch's monotonic elapsed-realtime clock
 * so countdowns, overtime, alarms, and ongoing-activity timers are immune to watch↔phone
 * wall-clock skew and NTP/timezone jumps.
 */
data class WearClockAnchor(
    val receivedElapsedMs: Long,
    val snapshotUpdatedAtEpochMs: Long,
) {
    fun effectiveNowEpochMs(nowElapsedMs: Long, fallbackWallMs: Long): Long {
        if (snapshotUpdatedAtEpochMs <= 0L) return fallbackWallMs
        return snapshotUpdatedAtEpochMs + (nowElapsedMs - receivedElapsedMs).coerceAtLeast(0L)
    }

    fun targetElapsedRealtimeMs(targetEndsAtEpochMs: Long): Long? {
        if (snapshotUpdatedAtEpochMs <= 0L || targetEndsAtEpochMs <= 0L) return null
        return receivedElapsedMs + (targetEndsAtEpochMs - snapshotUpdatedAtEpochMs)
    }
}
