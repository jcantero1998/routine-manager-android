package com.forge.workout.wear.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import com.forge.workout.wear.protocol.WearWorkoutSnapshot

/**
 * Coordinates atomic deduplication of watch rest completion alerts between
 * foreground UI ticking and background AlarmManager delivery.
 */
object WearRestAlertTracker {
    private const val PREFS_NAME = "forge_wear_rest_alerts"
    private const val KEY_LAST_ALERTED_TARGET = "last_alerted_target_ms"

    @Volatile
    private var inMemoryLastTarget: Long = 0L

    @Synchronized
    fun tryMarkAlerted(context: Context, targetEndsAtEpochMs: Long): Boolean {
        if (targetEndsAtEpochMs <= 0L) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val persisted = prefs.getLong(KEY_LAST_ALERTED_TARGET, 0L)
        if (inMemoryLastTarget == targetEndsAtEpochMs || persisted == targetEndsAtEpochMs) {
            inMemoryLastTarget = targetEndsAtEpochMs
            return false
        }
        inMemoryLastTarget = targetEndsAtEpochMs
        prefs.edit().putLong(KEY_LAST_ALERTED_TARGET, targetEndsAtEpochMs).apply()
        return true
    }
}

/**
 * Schedules a wakeup alarm for rest timer completion on the watch so sound and wrist
 * haptics still fire when the watch screen dims or the user lowers their wrist.
 */
object WearRestAlertScheduler {

    private const val ALARM_REQUEST_CODE = 7102

    fun sync(context: Context, snapshot: WearWorkoutSnapshot) {
        val now = System.currentTimeMillis()
        val shouldSchedule = snapshot.hasActiveSession &&
            snapshot.rest.isActive &&
            !snapshot.rest.isPaused &&
            snapshot.rest.targetEndsAtEpochMs > now

        if (!shouldSchedule) {
            cancel(context)
            return
        }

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

        val triggerAtMs = snapshot.rest.targetEndsAtEpochMs
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        runCatching {
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
            }
        }
    }

    fun cancel(context: Context) {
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
        runCatching {
            NotificationManagerCompat.from(context).cancel(WearRestAlertReceiver.COMPLETION_NOTIFICATION_ID)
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
