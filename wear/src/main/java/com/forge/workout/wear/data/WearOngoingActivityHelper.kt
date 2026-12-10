package com.forge.workout.wear.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.forge.workout.wear.R
import com.forge.workout.wear.WearMainActivity
import com.forge.workout.wear.protocol.WearWorkoutSnapshot

object WearOngoingActivityHelper {
    private const val CHANNEL_ID = "forge_wear_ongoing_workout"
    private const val OPEN_PROMPT_CHANNEL_ID = "forge_wear_open_prompt"
    private const val NOTIFICATION_ID = 7001
    private const val OPEN_PROMPT_NOTIFICATION_ID = 7003

    fun sync(context: Context, snapshot: WearWorkoutSnapshot) {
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

        ensureChannel(context)

        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, WearMainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = snapshot.currentEntry?.exerciseName?.ifBlank { null }
            ?: snapshot.routineName.ifBlank { context.getString(R.string.wear_app_name) }

        val statusText = if (snapshot.rest.isActive && !snapshot.rest.isPaused) {
            context.getString(R.string.wear_ongoing_status_resting, title)
        } else {
            context.getString(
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

        val ongoingStatus = Status.Builder()
            .addTemplate("#status#")
            .addPart("status", Status.TextPart(statusText))
            .build()

        val ongoingActivity = OngoingActivity.Builder(context, NOTIFICATION_ID, builder)
            .setAnimatedIcon(R.drawable.ic_wear_dumbbell)
            .setStaticIcon(R.drawable.ic_wear_dumbbell)
            .setTouchIntent(openIntent)
            .setStatus(ongoingStatus)
            .build()
        ongoingActivity.apply(context)

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        }
    }

    fun cancel(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }

    fun showOpenPrompt(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm != null && nm.getNotificationChannel(OPEN_PROMPT_CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                OPEN_PROMPT_CHANNEL_ID,
                context.getString(R.string.wear_open_prompt_channel_name),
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
            .setContentTitle(context.getString(R.string.wear_app_name))
            .setContentText(context.getString(R.string.wear_open_prompt_body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setSilent(true)
            .setTimeoutAfter(15_000L)
            .setContentIntent(openIntent)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(OPEN_PROMPT_NOTIFICATION_ID, notification)
        }
    }

    fun cancelOpenPrompt(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(OPEN_PROMPT_NOTIFICATION_ID)
        }
    }

    private fun ensureChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.wear_ongoing_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.wear_ongoing_channel_desc)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }
}
