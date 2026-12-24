package com.forge.workout.wear.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.forge.workout.wear.protocol.WearWorkoutSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Coordinates atomic deduplication of watch rest completion alerts between
 * foreground UI ticking and background AlarmManager delivery.
 */
object WearRestAlertTracker {
    private const val PREFS_NAME = "forge_wear_rest_alerts"
    private const val KEY_LAST_ALERTED_TARGET = "last_alerted_target_ms"
    private val preloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var inMemoryLastTarget: Long = 0L

    @Volatile
    private var preloaded: Boolean = false

    fun preloadAsync(context: Context) {
        if (preloaded) return
        val appCtx = context.applicationContext
        preloadScope.launch {
            synchronized(this@WearRestAlertTracker) {
                if (preloaded) return@synchronized
                val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val persisted = prefs.getLong(KEY_LAST_ALERTED_TARGET, 0L)
                if (persisted > inMemoryLastTarget) {
                    inMemoryLastTarget = persisted
                }
                preloaded = true
            }
        }
    }

    @Synchronized
    fun tryMarkAlerted(context: Context, targetEndsAtEpochMs: Long): Boolean {
        if (targetEndsAtEpochMs <= 0L) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!preloaded) {
            val persisted = prefs.getLong(KEY_LAST_ALERTED_TARGET, 0L)
            if (persisted > inMemoryLastTarget) {
                inMemoryLastTarget = persisted
            }
            preloaded = true
        }
        if (inMemoryLastTarget == targetEndsAtEpochMs) {
            return false
        }
        inMemoryLastTarget = targetEndsAtEpochMs
        prefs.edit { putLong(KEY_LAST_ALERTED_TARGET, targetEndsAtEpochMs) }
        return true
    }
}

/**
 * Schedules a wakeup alarm for rest timer completion on the watch using the monotonic
 * ELAPSED_REALTIME_WAKEUP clock so sound and wrist haptics stay accurate despite watch↔phone
 * wall-clock skew or NTP adjustments.
 */
object WearRestAlertScheduler {

    private const val ALARM_REQUEST_CODE = 7102
    private const val TAG = "WearRestAlertScheduler"

    fun sync(
        context: Context,
        snapshot: WearWorkoutSnapshot,
        clockAnchor: WearClockAnchor? = null,
    ) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val effectiveNow = clockAnchor?.effectiveNowEpochMs(nowElapsed, System.currentTimeMillis())
            ?: System.currentTimeMillis()
        val hasFutureTarget = snapshot.hasActiveSession &&
            snapshot.rest.isActive &&
            !snapshot.rest.isPaused &&
            snapshot.rest.targetEndsAtEpochMs > 0L &&
            snapshot.rest.targetEndsAtEpochMs > effectiveNow

        if (!hasFutureTarget) {
            cancelAlarm(context)
            // Keep the completion notification visible while an active rest is in overtime.
            if (!snapshot.hasActiveSession || !snapshot.rest.isActive) {
                cancelCompletionNotification(context)
            }
            return
        }

        // User started or extended rest back into the future: clear any stale completion banner.
        cancelCompletionNotification(context)

        val remainingMs = (snapshot.rest.targetEndsAtEpochMs - effectiveNow).coerceAtLeast(0L)
        val triggerAtElapsedMs = nowElapsed + remainingMs

        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = buildAlarmPendingIntent(
            context = context,
            targetEndsAtEpochMs = snapshot.rest.targetEndsAtEpochMs,
            soundEnabled = snapshot.soundEnabled,
            vibrationEnabled = snapshot.vibrationEnabled,
            exerciseName = snapshot.currentEntry?.exerciseName
                ?: snapshot.rest.completedExerciseName,
            langCode = snapshot.languageCode,
        )

        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAtElapsedMs, pending)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAtElapsedMs, pending)
            }
        } catch (err: Exception) {
            Log.w(TAG, "Failed to schedule rest alarm", err)
        }
    }

    fun cancelAlarm(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val intent = Intent(context, WearRestAlertReceiver::class.java).apply {
            action = WearRestAlertReceiver.ACTION_WEAR_REST_EXPIRED
        }
        val existing = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (existing != null) {
            am?.cancel(existing)
            existing.cancel()
        }
    }

    fun cancelCompletionNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(WearRestAlertReceiver.COMPLETION_NOTIFICATION_ID)
        } catch (err: Exception) {
            Log.d(TAG, "Failed to cancel completion notification", err)
        }
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        targetEndsAtEpochMs: Long,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        exerciseName: String,
        langCode: String,
    ): PendingIntent {
        val intent = Intent(context, WearRestAlertReceiver::class.java).apply {
            action = WearRestAlertReceiver.ACTION_WEAR_REST_EXPIRED
            putExtra(WearRestAlertReceiver.EXTRA_TARGET_ENDS_AT, targetEndsAtEpochMs)
            putExtra(WearRestAlertReceiver.EXTRA_SOUND_ENABLED, soundEnabled)
            putExtra(WearRestAlertReceiver.EXTRA_VIBRATION_ENABLED, vibrationEnabled)
            putExtra(WearRestAlertReceiver.EXTRA_EXERCISE_NAME, exerciseName)
            putExtra(WearRestAlertReceiver.EXTRA_LANG_CODE, langCode)
        }
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
