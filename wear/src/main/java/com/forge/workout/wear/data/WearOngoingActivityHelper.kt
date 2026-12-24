package com.forge.workout.wear.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.forge.workout.wear.R
import com.forge.workout.wear.WearMainActivity
import com.forge.workout.wear.protocol.WearWorkoutSnapshot

object WearOngoingActivityHelper {
    private const val TAG = "WearOngoingActivity"
    private const val CHANNEL_ID = "forge_wear_ongoing_workout"
    private const val OPEN_PROMPT_CHANNEL_ID = "forge_wear_open_prompt"
    private const val NOTIFICATION_ID = 7001
    private const val OPEN_PROMPT_NOTIFICATION_ID = 7003

    fun sync(
        context: Context,
        snapshot: WearWorkoutSnapshot,
        clockAnchor: WearClockAnchor? = null,
    ) {
        if (!snapshot.hasActiveSession) {
            cancel(context)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val lctx = WearLocalization.localizedContext(context, snapshot.languageCode)
        ensureChannel(context, lctx)

        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, WearMainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = snapshot.currentEntry?.exerciseName?.ifBlank { null }
            ?: snapshot.routineName.ifBlank { lctx.getString(R.string.wear_app_name) }

        val nowElapsed = SystemClock.elapsedRealtime()
        val effectiveNow = clockAnchor?.effectiveNowEpochMs(nowElapsed, System.currentTimeMillis())
            ?: System.currentTimeMillis()
        val isResting = snapshot.rest.isActive && !snapshot.rest.isPaused && snapshot.rest.targetEndsAtEpochMs > 0L
        val isRestRunning = isResting && snapshot.rest.targetEndsAtEpochMs > effectiveNow
        val isRestOvertime = isResting && snapshot.rest.targetEndsAtEpochMs <= effectiveNow

        val statusText = when {
            isRestRunning -> lctx.getString(R.string.wear_ongoing_status_resting, title)
            isRestOvertime -> lctx.getString(R.string.wear_rest_complete_title)
            else -> lctx.getString(
                R.string.wear_ongoing_status_workout,
                title,
                snapshot.completedSetsTotal,
                snapshot.totalSetsTotal.coerceAtLeast(1),
            )
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wear_dumbbell)
            .setContentTitle(title)
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)

        val ongoingStatus = if (isRestRunning) {
            val targetElapsedMs = nowElapsed + (snapshot.rest.targetEndsAtEpochMs - effectiveNow)
            Status.Builder()
                .addTemplate("#label# #timer#")
                .addPart("label", Status.TextPart(lctx.getString(R.string.wear_rest_complete_channel_name)))
                .addPart("timer", Status.TimerPart(targetElapsedMs))
                .build()
        } else {
            Status.Builder()
                .addTemplate("#status#")
                .addPart("status", Status.TextPart(statusText))
                .build()
        }

        val ongoingActivity = OngoingActivity.Builder(context, NOTIFICATION_ID, builder)
            .setAnimatedIcon(R.drawable.ic_wear_dumbbell)
            .setStaticIcon(R.drawable.ic_wear_dumbbell)
            .setTouchIntent(openIntent)
            .setStatus(ongoingStatus)
            .build()
        ongoingActivity.apply(context)

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (err: Exception) {
            Log.d(TAG, "Failed to update ongoing activity notification", err)
        }
    }

    fun cancel(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } catch (err: Exception) {
            Log.d(TAG, "Failed to cancel ongoing activity notification", err)
        }
    }

    fun showOpenPrompt(context: Context, langCode: String = "") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val lctx = WearLocalization.localizedContext(context, langCode)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm != null && nm.getNotificationChannel(OPEN_PROMPT_CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                OPEN_PROMPT_CHANNEL_ID,
                lctx.getString(R.string.wear_open_prompt_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannel(channel)
        }
        val openIntent = PendingIntent.getActivity(
            context,
            OPEN_PROMPT_NOTIFICATION_ID,
            Intent(context, WearMainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, OPEN_PROMPT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wear_dumbbell)
            .setContentTitle(lctx.getString(R.string.wear_app_name))
            .setContentText(lctx.getString(R.string.wear_open_prompt_body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setSilent(true)
            .setTimeoutAfter(15_000L)
            .setContentIntent(openIntent)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(OPEN_PROMPT_NOTIFICATION_ID, notification)
        } catch (err: Exception) {
            Log.d(TAG, "Failed to post open prompt notification", err)
        }
    }

    fun cancelOpenPrompt(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(OPEN_PROMPT_NOTIFICATION_ID)
        } catch (err: Exception) {
            Log.d(TAG, "Failed to cancel open prompt notification", err)
        }
    }

    private fun ensureChannel(context: Context, lctx: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            lctx.getString(R.string.wear_ongoing_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = lctx.getString(R.string.wear_ongoing_channel_desc)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }
}
