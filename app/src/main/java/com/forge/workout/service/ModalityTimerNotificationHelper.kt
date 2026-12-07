package com.forge.workout.service

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.forge.workout.MainActivity
import com.forge.workout.R
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.ModalityNotificationBridge
import com.forge.workout.ui.i18n.ForgeLocale

object ModalityTimerNotificationHelper {
    const val MODALITY_NOTIFICATION_ID = 4103
    private const val OPEN_REQUEST_CODE = 14

    fun showRunning(
        context: Context,
        title: String,
        subtitle: String,
        phaseEndsAtEpochMs: Long,
        language: AppLanguage,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        RestTimerForegroundService.ensureChannels(context, language)
        val openIntent = buildOpenWorkoutIntent(context)
        val builder = NotificationCompat.Builder(context, RestTimerForegroundService.CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_notification_dumbbell)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)
        if (phaseEndsAtEpochMs > 0L) {
            builder
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(phaseEndsAtEpochMs)
        }
        runCatching {
            NotificationManagerCompat.from(context).notify(MODALITY_NOTIFICATION_ID, builder.build())
        }
    }

    fun showPaused(
        context: Context,
        title: String,
        remainingSeconds: Int,
        language: AppLanguage,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        RestTimerForegroundService.ensureChannels(context, language)
        val lCtx = ForgeLocale.localizedContext(context, language)
        val body = lCtx.getString(
            R.string.notif_modality_paused,
            UnitConverter.formatCountdownSeconds(remainingSeconds.coerceAtLeast(0)),
        )
        val notification = NotificationCompat.Builder(context, RestTimerForegroundService.CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_notification_dumbbell)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(buildOpenWorkoutIntent(context))
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(MODALITY_NOTIFICATION_ID, notification)
        }
    }

    fun cancel(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(MODALITY_NOTIFICATION_ID)
        }
    }

    private fun buildOpenWorkoutIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            OPEN_REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(RestTimerForegroundService.EXTRA_OPEN_WORKOUT, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

class AndroidModalityNotificationBridge(
    private val context: Context,
) : ModalityNotificationBridge {
    override fun showRunning(
        title: String,
        subtitle: String,
        phaseEndsAtEpochMs: Long,
        language: AppLanguage,
    ) {
        ModalityTimerNotificationHelper.showRunning(
            context = context,
            title = title,
            subtitle = subtitle,
            phaseEndsAtEpochMs = phaseEndsAtEpochMs,
            language = language,
        )
    }

    override fun showPaused(
        title: String,
        remainingSeconds: Int,
        language: AppLanguage,
    ) {
        ModalityTimerNotificationHelper.showPaused(
            context = context,
            title = title,
            remainingSeconds = remainingSeconds,
            language = language,
        )
    }

    override fun cancel() {
        ModalityTimerNotificationHelper.cancel(context)
    }
}
