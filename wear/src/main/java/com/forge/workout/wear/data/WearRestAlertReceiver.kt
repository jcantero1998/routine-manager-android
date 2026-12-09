package com.forge.workout.wear.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.forge.workout.wear.R
import com.forge.workout.wear.WearMainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale

class WearRestAlertReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_WEAR_REST_EXPIRED) return

        val targetMs = intent.getLongExtra(EXTRA_TARGET_ENDS_AT, 0L)
        if (targetMs <= 0L || !WearRestAlertTracker.tryMarkAlerted(context, targetMs)) {
            return
        }

        val soundEnabled = intent.getBooleanExtra(EXTRA_SOUND_ENABLED, true)
        val vibrationEnabled = intent.getBooleanExtra(EXTRA_VIBRATION_ENABLED, true)
        val exerciseName = intent.getStringExtra(EXTRA_EXERCISE_NAME).orEmpty()
        val langCode = intent.getStringExtra(EXTRA_LANG_CODE).orEmpty()

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ForgeWear:RestAlertWakeLock")?.apply {
            setReferenceCounted(false)
            runCatching { acquire(6_000L) }
        }

        val appCtx = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                WearAlertPlayer(appCtx).playRestCompleteAndWait(
                    soundEnabled = soundEnabled,
                    vibrationEnabled = vibrationEnabled,
                )
                postCompletionNotification(appCtx, exerciseName, langCode)
            } finally {
                wakeLock?.let { wl ->
                    runCatching {
                        if (wl.isHeld) wl.release()
                    }
                }
                pendingResult.finish()
            }
        }
    }

    private fun postCompletionNotification(
        context: Context,
        exerciseName: String,
        langCode: String,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val lctx = localizedContext(context, langCode)
        ensureChannel(context, lctx)

        val openIntent = PendingIntent.getActivity(
            context,
            COMPLETION_NOTIFICATION_ID,
            Intent(context, WearMainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = lctx.getString(R.string.wear_rest_complete_title)
        val body = if (exerciseName.isNotBlank()) {
            lctx.getString(R.string.wear_rest_complete_body, exerciseName)
        } else {
            lctx.getString(R.string.wear_rest_complete_title)
        }

        val notification = NotificationCompat.Builder(context, COMPLETION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wear_dumbbell)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setSilent(true)
            .setTimeoutAfter(25_000L)
            .setContentIntent(openIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(COMPLETION_NOTIFICATION_ID, notification)
        }
    }

    private fun ensureChannel(context: Context, lctx: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(COMPLETION_CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            COMPLETION_CHANNEL_ID,
            lctx.getString(R.string.wear_rest_complete_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = lctx.getString(R.string.wear_rest_complete_channel_desc)
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun localizedContext(context: Context, langCode: String): Context {
        val tag = when (langCode.lowercase()) {
            "es" -> "es"
            "en" -> "en"
            else -> return context
        }
        val config = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(tag))
        }
        return context.createConfigurationContext(config)
    }

    companion object {
        const val ACTION_WEAR_REST_EXPIRED = "com.forge.workout.wear.action.REST_EXPIRED"
        const val EXTRA_TARGET_ENDS_AT = "target_ends_at"
        const val EXTRA_SOUND_ENABLED = "sound_enabled"
        const val EXTRA_VIBRATION_ENABLED = "vibration_enabled"
        const val EXTRA_EXERCISE_NAME = "exercise_name"
        const val EXTRA_LANG_CODE = "lang_code"
        const val COMPLETION_CHANNEL_ID = "forge_wear_rest_complete"
        const val COMPLETION_NOTIFICATION_ID = 7002
    }
}
