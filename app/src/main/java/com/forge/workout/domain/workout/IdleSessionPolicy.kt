package com.forge.workout.domain.workout

object IdleSessionPolicy {
    const val DEFAULT_IDLE_THRESHOLD_MS = 60L * 60L * 1000L
    const val CHECK_INTERVAL_MS = 60L * 1000L

    fun shouldPrompt(
        hasActiveSession: Boolean,
        lastInteractionMs: Long,
        nowMs: Long,
        thresholdMs: Long = DEFAULT_IDLE_THRESHOLD_MS,
    ): Boolean {
        if (!hasActiveSession || thresholdMs <= 0L) return false
        return (nowMs - lastInteractionMs) >= thresholdMs
    }
}
