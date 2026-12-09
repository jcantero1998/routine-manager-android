package com.forge.workout.service

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import android.util.Log
import com.forge.workout.ForgeApplication
import com.forge.workout.MainActivity
import com.forge.workout.R
import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.RestServiceBridge
import com.forge.workout.ui.i18n.ForgeLocale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil

class RestTimerForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var countdownJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastState: ActiveRestTimerState? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val lang = (application as ForgeApplication).container.currentLanguage
        ensureChannels(this, lang)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as ForgeApplication
        val controller = app.container.restTimerController
        val settingsRepo = app.container.settingsRepository
        val lang = app.container.currentLanguage
        val action = intent?.action

        if (action == ACTION_STOP) {
            countdownJob?.cancel()
            releaseWakeLock()
            cancelAlarm(this)
            cancelOngoingNotification(this)
            stopTimerForeground()
            return START_NOT_STICKY
        }

        // Satisfy Android's startForeground() contract immediately before any suspend I/O.
        startAsForeground(buildOngoingNotification(this, lastState ?: ActiveRestTimerState(isActive = true), lang))

        when (action) {
            ACTION_START_OR_UPDATE -> {
                serviceScope.launch {
                    val state = settingsRepo.getRestTimerState()
                    if (!state.isActive) {
                        stopTimerForeground()
                        return@launch
                    }
                    lastState = state
                    cancelAlertNotification(this@RestTimerForegroundService)
                    startAsForeground(buildOngoingNotification(this@RestTimerForegroundService, state, app.container.currentLanguage))
                    if (state.isPaused) {
                        countdownJob?.cancel()
                        releaseWakeLock()
                        cancelAlarm(this@RestTimerForegroundService)
                    } else {
                        scheduleCompletionWatch(state)
                    }
                }
            }

            ACTION_PAUSE -> {
                serviceScope.launch {
                    val paused = controller.pause()
                    if (paused != null) {
                        lastState = paused
                        startAsForeground(buildOngoingNotification(this@RestTimerForegroundService, paused, app.container.currentLanguage))
                        countdownJob?.cancel()
                        releaseWakeLock()
                        cancelAlarm(this@RestTimerForegroundService)
                    } else {
                        stopTimerForeground()
                    }
                }
            }

            ACTION_RESUME -> {
                serviceScope.launch {
                    val resumed = controller.resume()
                    if (resumed != null) {
                        lastState = resumed
                        startAsForeground(buildOngoingNotification(this@RestTimerForegroundService, resumed, app.container.currentLanguage))
                        scheduleCompletionWatch(resumed)
                    } else {
                        stopTimerForeground()
                    }
                }
            }

            ACTION_EXTEND_15 -> {
                serviceScope.launch {
                    val updated = controller.adjustBy(15)
                    if (updated != null) {
                        lastState = updated
                        cancelAlertNotification(this@RestTimerForegroundService)
                        startAsForeground(buildOngoingNotification(this@RestTimerForegroundService, updated, app.container.currentLanguage))
                        if (!updated.isPaused) {
                            scheduleCompletionWatch(updated)
                        }
                    } else {
                        stopTimerForeground()
                    }
                }
            }

            ACTION_SKIP -> {
                countdownJob?.cancel()
                releaseWakeLock()
                cancelAlarm(this)
                serviceScope.launch {
                    try {
                        controller.skip()
                    } finally {
                        stopTimerForeground()
                    }
                }
            }

            else -> {
                serviceScope.launch {
                    val state = settingsRepo.getRestTimerState()
                    if (state.isActive && !state.isPaused && !state.isExpired()) {
                        lastState = state
                        startAsForeground(buildOngoingNotification(this@RestTimerForegroundService, state, app.container.currentLanguage))
                        scheduleCompletionWatch(state)
                    } else {
                        stopTimerForeground()
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun scheduleCompletionWatch(state: ActiveRestTimerState) {
        countdownJob?.cancel()
        scheduleAlarm(this, state.targetEndsAtEpochMs)
        acquireWakeLock(state.targetEndsAtEpochMs - System.currentTimeMillis())

        countdownJob = serviceScope.launch {
            try {
                val now = System.currentTimeMillis()
                val remainingMs = state.targetEndsAtEpochMs - now
                if (remainingMs <= 0L) {
                    handleExpired(state)
                    return@launch
                }
                val app = application as ForgeApplication
                val settings = app.container.settingsRepository.getSettings()
                val warnSec = settings.preWarningSeconds.coerceIn(0, 60)
                val warnWindowMs = warnSec * 1000L

                if (warnWindowMs > 0L && remainingMs > warnWindowMs) {
                    delay(remainingMs - warnWindowMs)
                }

                if (warnSec > 5 && state.targetEndsAtEpochMs - System.currentTimeMillis() > 5000L) {
                    val live = app.container.settingsRepository.getSettings()
                    app.container.alertPlayer.playWarningCue(
                        soundEnabled = live.soundEnabled,
                        vibrationEnabled = live.vibrationEnabled,
                    )
                }

                // Final pre-warning ticks in last up to 5 seconds
                var currentLeft = state.targetEndsAtEpochMs - System.currentTimeMillis()
                var lastSec = -1
                val finalTickMax = warnSec.coerceAtMost(5)
                while (currentLeft > 0L) {
                    val sec = ceil(currentLeft / 1000.0).toInt()
                    if (sec in 1..finalTickMax && sec != lastSec) {
                        lastSec = sec
                        val liveSettings = app.container.settingsRepository.getSettings()
                        app.container.alertPlayer.playCountdownTick(
                            soundEnabled = liveSettings.soundEnabled,
                            vibrationEnabled = liveSettings.vibrationEnabled,
                        )
                    }
                    delay(minOf(250L, currentLeft))
                    currentLeft = state.targetEndsAtEpochMs - System.currentTimeMillis()
                }

                handleExpired(state)
            } finally {
                releaseWakeLock()
            }
        }
    }

    private suspend fun handleExpired(state: ActiveRestTimerState) {
        val app = application as ForgeApplication
        val fresh = app.container.settingsRepository.getRestTimerState()
        if (!fresh.isActive || fresh.isPaused) {
            stopTimerForeground()
            return
        }
        if (fresh.lastAlertedTargetEpochMs == fresh.targetEndsAtEpochMs) {
            stopTimerForeground()
            return
        }
        cancelAlarm(this)
        val settings = app.container.settingsRepository.getSettings()
        if (settings.autoCloseRest) {
            app.container.settingsRepository.clearRestTimerState()
        } else {
            app.container.settingsRepository.saveRestTimerState(
                fresh.copy(lastAlertedTargetEpochMs = fresh.targetEndsAtEpochMs),
            )
        }
        app.container.alertPlayer.playRestCompleteAndWait(
            soundEnabled = settings.soundEnabled,
            vibrationEnabled = settings.vibrationEnabled,
        )
        if (settings.notificationsEnabled) {
            showCompletionNotification(this, state, settings.language)
        }
        stopTimerForeground()
    }

    private fun acquireWakeLock(remainingMs: Long) {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val timeoutMs = (remainingMs.coerceAtLeast(5_000L) + 15_000L).coerceAtMost(30 * 60_000L)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Forge:RestTimerWakeLock").apply {
            setReferenceCounted(false)
            runCatching { acquire(timeoutMs) }
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { wl ->
            runCatching {
                if (wl.isHeld) wl.release()
            }
        }
        wakeLock = null
    }

    private fun startAsForeground(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, ONGOING_NOTIFICATION_ID, notification, fgsType)
    }

    private fun stopTimerForeground() {
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        countdownJob?.cancel()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ONGOING = "rest_timer_ongoing_v2"
        private const val LEGACY_CHANNEL_ONGOING = "rest_timer_ongoing"
        const val CHANNEL_ALERT_V2 = "forge_rest_complete_v2"
        private const val LEGACY_CHANNEL_ALERT = "rest_timer_alert"
        const val ONGOING_NOTIFICATION_ID = 4001
        const val ALERT_NOTIFICATION_ID = 4002
        const val ALARM_REQUEST_CODE = 4003

        const val ACTION_START_OR_UPDATE = "com.forge.workout.rest.START_OR_UPDATE"
        const val ACTION_PAUSE = "com.forge.workout.rest.PAUSE"
        const val ACTION_RESUME = "com.forge.workout.rest.RESUME"
        const val ACTION_EXTEND_15 = "com.forge.workout.rest.EXTEND_15"
        const val ACTION_SKIP = "com.forge.workout.rest.SKIP"
        const val ACTION_STOP = "com.forge.workout.rest.STOP"

        const val EXTRA_TARGET_ENDS_AT = "extra_target_ends_at"
        const val EXTRA_OPEN_WORKOUT = "extra_open_workout"

        fun ensureChannels(
            context: Context,
            language: AppLanguage = AppLanguage.SYSTEM,
        ) {
            val lCtx = ForgeLocale.localizedContext(context, language)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.deleteNotificationChannel(LEGACY_CHANNEL_ALERT)
            nm.deleteNotificationChannel(LEGACY_CHANNEL_ONGOING)
            val ongoing = NotificationChannel(
                CHANNEL_ONGOING,
                lCtx.getString(R.string.rest_channel_ongoing_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = lCtx.getString(R.string.rest_channel_ongoing_desc)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            // Silent high-importance channel: AlertPlayer controls sound/vibration strictly by user settings.
            val alert = NotificationChannel(
                CHANNEL_ALERT_V2,
                lCtx.getString(R.string.rest_channel_alert_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = lCtx.getString(R.string.rest_channel_alert_desc)
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannels(listOf(ongoing, alert))
        }

        fun buildOngoingNotification(
            context: Context,
            state: ActiveRestTimerState,
            language: AppLanguage = AppLanguage.SYSTEM,
        ): Notification {
            val lCtx = ForgeLocale.localizedContext(context, language)
            val openAppIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_OPEN_WORKOUT, true)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val pauseOrResumeIntent = PendingIntent.getService(
                context,
                1,
                Intent(context, RestTimerForegroundService::class.java).apply {
                    action = if (state.isPaused) ACTION_RESUME else ACTION_PAUSE
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val extendIntent = PendingIntent.getService(
                context,
                2,
                Intent(context, RestTimerForegroundService::class.java).apply {
                    action = ACTION_EXTEND_15
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val skipIntent = PendingIntent.getService(
                context,
                3,
                Intent(context, RestTimerForegroundService::class.java).apply {
                    action = ACTION_SKIP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val title = if (state.exerciseName.isNotBlank()) {
                lCtx.getString(R.string.notif_rest_title_exercise, state.exerciseName)
            } else {
                lCtx.getString(R.string.notif_rest_title_default)
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING)
                .setSmallIcon(R.drawable.ic_notification_dumbbell)
                .setContentTitle(title)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(openAppIntent)
                .addAction(
                    0,
                    lCtx.getString(if (state.isPaused) R.string.notif_rest_action_resume else R.string.notif_rest_action_pause),
                    pauseOrResumeIntent,
                )
                .addAction(0, lCtx.getString(R.string.notif_rest_action_extend_15), extendIntent)
                .addAction(0, lCtx.getString(R.string.notif_rest_action_skip), skipIntent)

            if (state.isPaused) {
                val remSec = ceil(state.remainingMs() / 1000.0).toInt()
                builder.setContentText(
                    lCtx.getString(R.string.notif_rest_paused_body, UnitConverter.formatCountdownSeconds(remSec)),
                )
            } else if (state.targetEndsAtEpochMs > 0L) {
                builder
                    .setShowWhen(true)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setWhen(state.targetEndsAtEpochMs)
                    .setContentText(state.setLabel.ifBlank { lCtx.getString(R.string.notif_rest_next_set) })
            } else {
                builder.setContentText(lCtx.getString(R.string.notif_rest_starting))
            }
            return builder.build()
        }

        fun showCompletionNotification(
            context: Context,
            state: ActiveRestTimerState,
            language: AppLanguage = AppLanguage.SYSTEM,
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            ensureChannels(context, language)
            val lCtx = ForgeLocale.localizedContext(context, language)
            val openIntent = PendingIntent.getActivity(
                context,
                10,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_OPEN_WORKOUT, true)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val subtitle = if (state.exerciseName.isNotBlank()) {
                lCtx.getString(R.string.notif_rest_complete_exercise, state.exerciseName)
            } else {
                lCtx.getString(R.string.notif_rest_complete_default)
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ALERT_V2)
                .setSmallIcon(R.drawable.ic_notification_dumbbell)
                .setContentTitle(lCtx.getString(R.string.notif_rest_complete_title))
                .setContentText(subtitle)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setSilent(true)
                .setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(openIntent)
                .build()

            runCatching {
                NotificationManagerCompat.from(context).notify(ALERT_NOTIFICATION_ID, notification)
            }
        }

        fun scheduleAlarm(context: Context, targetEndsAtEpochMs: Long) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = alarmPendingIntent(context, targetEndsAtEpochMs)
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (canExact) {
                val scheduledExact = runCatching {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetEndsAtEpochMs, pi)
                }.isSuccess
                if (scheduledExact) return
            }
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetEndsAtEpochMs, pi)
            }
        }

        fun cancelAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            runCatching {
                alarmManager.cancel(alarmPendingIntent(context, 0L))
            }
        }

        fun cancelOngoingNotification(context: Context) {
            runCatching {
                NotificationManagerCompat.from(context).cancel(ONGOING_NOTIFICATION_ID)
            }
        }

        fun cancelAlertNotification(context: Context) {
            runCatching {
                NotificationManagerCompat.from(context).cancel(ALERT_NOTIFICATION_ID)
            }
        }

        private fun alarmPendingIntent(context: Context, targetEndsAtEpochMs: Long): PendingIntent {
            val intent = Intent(context, RestTimerAlarmReceiver::class.java).apply {
                action = RestTimerAlarmReceiver.ACTION_REST_ALARM_EXPIRED
                putExtra(EXTRA_TARGET_ENDS_AT, targetEndsAtEpochMs)
            }
            return PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}

class AndroidRestServiceBridge(
    private val context: Context,
    private val settingsRepo: SettingsRepository,
    private val alertPlayer: AlertPlayer,
    private val scope: CoroutineScope,
) : RestServiceBridge {
    private var dispatchJob: Job? = null
    private var inProcessWatcherJob: Job? = null

    override fun onRestStartedOrUpdated(state: ActiveRestTimerState) {
        RestTimerForegroundService.cancelAlertNotification(context)
        dispatchJob?.cancel()
        dispatchJob = scope.launch {
            val settings = settingsRepo.getSettings()
            if (settings.showRestCountdownNotification) {
                inProcessWatcherJob?.cancel()
                val fgsStarted = dispatch(RestTimerForegroundService.ACTION_START_OR_UPDATE)
                if (!fgsStarted) {
                    RestTimerForegroundService.scheduleAlarm(context, state.targetEndsAtEpochMs)
                    startInProcessWatcher(state)
                }
            } else {
                stopForegroundServiceOnly()
                RestTimerForegroundService.scheduleAlarm(context, state.targetEndsAtEpochMs)
                startInProcessWatcher(state)
            }
        }
    }

    override fun onRestPaused(state: ActiveRestTimerState) {
        dispatchJob?.cancel()
        inProcessWatcherJob?.cancel()
        RestTimerForegroundService.cancelAlarm(context)
        dispatchJob = scope.launch {
            val settings = settingsRepo.getSettings()
            if (settings.showRestCountdownNotification) {
                dispatch(RestTimerForegroundService.ACTION_START_OR_UPDATE)
            } else {
                stopForegroundServiceOnly()
            }
        }
    }

    override fun onRestStopped() {
        dispatchJob?.cancel()
        inProcessWatcherJob?.cancel()
        RestTimerForegroundService.cancelAlarm(context)
        RestTimerForegroundService.cancelOngoingNotification(context)
        RestTimerForegroundService.cancelAlertNotification(context)
        stopForegroundServiceOnly()
    }

    private fun stopForegroundServiceOnly() {
        RestTimerForegroundService.cancelOngoingNotification(context)
        runCatching {
            context.stopService(Intent(context, RestTimerForegroundService::class.java))
        }
    }

    private fun dispatch(action: String): Boolean {
        val intent = Intent(context, RestTimerForegroundService::class.java).apply {
            this.action = action
        }
        return runCatching {
            ContextCompat.startForegroundService(context, intent)
            true
        }.onFailure { err ->
            Log.w("AndroidRestBridge", "startForegroundService failed for $action", err)
        }.getOrDefault(false)
    }

    private fun startInProcessWatcher(state: ActiveRestTimerState) {
        inProcessWatcherJob?.cancel()
        if (!state.isActive || state.isPaused || state.targetEndsAtEpochMs <= 0L) return
        inProcessWatcherJob = scope.launch {
            val remainingMs = state.targetEndsAtEpochMs - System.currentTimeMillis()
            if (remainingMs <= 0L) {
                handleInProcessExpired(state)
                return@launch
            }
            val initialSettings = settingsRepo.getSettings()
            val warnSec = initialSettings.preWarningSeconds.coerceIn(0, 60)
            val warnWindowMs = warnSec * 1000L

            if (warnWindowMs > 0L && remainingMs > warnWindowMs) {
                delay(remainingMs - warnWindowMs)
            }

            if (warnSec > 5 && state.targetEndsAtEpochMs - System.currentTimeMillis() > 5000L) {
                val live = settingsRepo.getSettings()
                alertPlayer.playWarningCue(
                    soundEnabled = live.soundEnabled,
                    vibrationEnabled = live.vibrationEnabled,
                )
            }

            var currentLeft = state.targetEndsAtEpochMs - System.currentTimeMillis()
            var lastSec = -1
            val finalTickMax = warnSec.coerceAtMost(5)
            while (currentLeft > 0L) {
                val sec = ceil(currentLeft / 1000.0).toInt()
                if (sec in 1..finalTickMax && sec != lastSec) {
                    lastSec = sec
                    val liveSettings = settingsRepo.getSettings()
                    alertPlayer.playCountdownTick(
                        soundEnabled = liveSettings.soundEnabled,
                        vibrationEnabled = liveSettings.vibrationEnabled,
                    )
                }
                delay(minOf(250L, currentLeft))
                currentLeft = state.targetEndsAtEpochMs - System.currentTimeMillis()
            }

            handleInProcessExpired(state)
        }
    }

    private suspend fun handleInProcessExpired(state: ActiveRestTimerState) {
        val fresh = settingsRepo.getRestTimerState()
        if (!fresh.isActive || fresh.isPaused) return
        if (fresh.lastAlertedTargetEpochMs == fresh.targetEndsAtEpochMs) return

        RestTimerForegroundService.cancelAlarm(context)
        val settings = settingsRepo.getSettings()
        if (settings.autoCloseRest) {
            settingsRepo.clearRestTimerState()
        } else {
            settingsRepo.saveRestTimerState(
                fresh.copy(lastAlertedTargetEpochMs = fresh.targetEndsAtEpochMs),
            )
        }
        alertPlayer.playRestCompleteAndWait(
            soundEnabled = settings.soundEnabled,
            vibrationEnabled = settings.vibrationEnabled,
        )
        if (settings.notificationsEnabled) {
            RestTimerForegroundService.showCompletionNotification(context, state, settings.language)
        }
    }
}
