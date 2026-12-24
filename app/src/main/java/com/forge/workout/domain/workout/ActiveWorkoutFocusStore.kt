package com.forge.workout.domain.workout

import com.forge.workout.domain.model.WorkoutSessionWithDetails
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared focused exercise index for the active workout session, synchronized across the UI
 * (`ActiveWorkoutViewModel`), foreground notification service, home-screen widget, Wear OS bridge
 * and command processor, and `ActiveWorkoutNotificationCoordinator`.
 */
class ActiveWorkoutFocusStore {
    private val lock = Any()
    private val _focusedEntryIndex = MutableStateFlow(0)
    val focusedEntryIndex: StateFlow<Int> = _focusedEntryIndex.asStateFlow()

    private var boundSessionId: String? = null

    fun syncForSession(session: WorkoutSessionWithDetails?): Int = synchronized(lock) {
        if (session == null) {
            boundSessionId = null
            if (_focusedEntryIndex.value != 0) {
                _focusedEntryIndex.value = 0
            }
            return 0
        }
        val entries = session.entries
        val nextIdx = if (session.session.id != boundSessionId) {
            boundSessionId = session.session.id
            entries.indexOfFirst { entry -> entry.sets.any { !it.isCompleted } }
                .takeIf { it >= 0 }
                ?: 0
        } else {
            if (entries.isEmpty()) 0 else _focusedEntryIndex.value.coerceIn(0, entries.lastIndex)
        }
        if (_focusedEntryIndex.value != nextIdx) {
            _focusedEntryIndex.value = nextIdx
        }
        nextIdx
    }

    fun setIndex(index: Int, entryCount: Int): Int = synchronized(lock) {
        val clamped = if (entryCount <= 0) 0 else index.coerceIn(0, entryCount - 1)
        if (_focusedEntryIndex.value != clamped) {
            _focusedEntryIndex.value = clamped
        }
        clamped
    }

    fun step(delta: Int, entryCount: Int): Int = synchronized(lock) {
        setIndex(_focusedEntryIndex.value + delta, entryCount)
    }

    fun reset() = synchronized(lock) {
        boundSessionId = null
        if (_focusedEntryIndex.value != 0) {
            _focusedEntryIndex.value = 0
        }
    }
}
