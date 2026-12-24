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
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.forge.workout.ForgeApplication
import com.forge.workout.MainActivity
import com.forge.workout.R
import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.LockScreenNotificationStrings
import com.forge.workout.domain.workout.LockScreenWorkoutAction
import com.forge.workout.domain.workout.LockScreenWorkoutNotificationContent
import com.forge.workout.domain.workout.LockScreenWorkoutNotificationFormatter
import com.forge.workout.domain.workout.RestServiceBridge
import com.forge.workout.domain.workout.RestTimerCompletionClaimer
import com.forge.workout.ui.i18n.ForgeLocale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.ceil

class RestTimerForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val actionMutex = Mutex()
    private var countdownJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastState: ActiveRestTimerState? = null
    private var watchedRestTargetEpochMs: Long? = null
    private var lastPostedNotification: Notification? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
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
            watchedRestTargetEpochMs = null
            releaseWakeLock()
            cancelAlarm(this)
            cancelOngoingNotification(this)
            stopTimerForeground()
            return START_NOT_STICKY
        }

        isRunning = true

        // Satisfy Android's startForeground() contract immediately before any suspend I/O.
        val bootstrapNotification = lastPostedNotification
            ?: buildOngoingNotification(this, lastState ?: ActiveRestTimerState(isActive = true), lang)
        startAsForeground(bootstrapNotification)

        serviceScope.launch {
            actionMutex.withLock {
                when (action) {
                    ACTION_START_OR_UPDATE, ACTION_SYNC_WORKOUT, null -> {
                        syncStateAndNotification()
                    }

                    ACTION_COMPLETE_SET -> {
                        handleCompleteSetAction()
                    }

                    ACTION_PREV_EXERCISE -> {
                        handleStepExercise(-1)
                    }

                    ACTION_NEXT_EXERCISE -> {
                        handleStepExercise(1)
                    }

                    ACTION_PAUSE -> {
                        controller.pause()
                        syncStateAndNotification()
                    }

                    ACTION_RESUME -> {
                        controller.resume()
                        syncStateAndNotification()
                    }

                    ACTION_EXTEND_15 -> {
                        controller.adjustBy(15)
                        cancelAlertNotification(this@RestTimerForegroundService)
                        syncStateAndNotification()
                    }

                    ACTION_SKIP -> {
                        countdownJob?.cancel()
                        watchedRestTargetEpochMs = null
                        releaseWakeLock()
                        cancelAlarm(this@RestTimerForegroundService)
                        controller.skip()
                        syncStateAndNotification()
                    }

                    else -> {
                        syncStateAndNotification()
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    private suspend fun handleCompleteSetAction() {
        val app = application as ForgeApplication
        val controller = app.container.restTimerController
        val settingsRepo = app.container.settingsRepository

        val active = app.container.workoutRepository.getActiveSession()
        if (active == null) {
            syncStateAndNotification()
            return
        }
        val curIdx = app.container.activeWorkoutFocusStore.syncForSession(active)
        val entryWithSets = active.entries.getOrNull(curIdx)
        val targetSet = entryWithSets?.sets?.firstOrNull { !it.isCompleted }
        if (entryWithSets == null || targetSet == null) {
            syncStateAndNotification()
            return
        }

        val hadActiveRest = settingsRepo.getRestTimerState().isActive
        val outcome = app.container.workoutEngine.toggleSetCompletion(
            sessionId = active.session.id,
            entryId = entryWithSets.entry.id,
            setId = targetSet.id,
            forceCompleteOnly = true,
        )
        if (outcome == null) {
            syncStateAndNotification()
            return
        }

        val settings = settingsRepo.getSettings()
        app.container.alertPlayer.playTapHaptic(settings.vibrationEnabled)

        if (outcome.updatedSet.isCompleted) {
            val nextIdx = LockScreenWorkoutNotificationFormatter.resolveNextEntryAfterSetCompletion(
                entries = active.entries,
                currentIndex = curIdx,
                completedEntryId = entryWithSets.entry.id,
                completedSetId = targetSet.id,
                supersetNextEntryIndex = outcome.nextEntryIndex,
            )
            app.container.activeWorkoutFocusStore.setIndex(nextIdx, active.entries.size)
        }

        cancelAlertNotification(this)
        val restSec = outcome.startRestSeconds
        if (restSec != null && restSec > 0) {
            val lctx = ForgeLocale.localizedContext(this, settings.language)
            val completedLabel = if (entryWithSets.entry.effectiveKind.isTimedBlock) {
                lctx.getString(R.string.workout_block_pill_desc, targetSet.position + 1)
            } else {
                lctx.getString(R.string.workout_set_completed_label, targetSet.position + 1)
            }
            controller.start(
                durationSeconds = restSec,
                exerciseName = entryWithSets.entry.exerciseNameSnapshot,
                setLabel = completedLabel,
            )
        } else if (hadActiveRest) {
            controller.skip()
        }

        syncStateAndNotification()
    }

    private suspend fun handleStepExercise(delta: Int) {
        val app = application as ForgeApplication
        val active = app.container.workoutRepository.getActiveSession()
        if (active != null) {
            app.container.activeWorkoutFocusStore.syncForSession(active)
            app.container.activeWorkoutFocusStore.step(delta, active.entries.size)
        }
        syncStateAndNotification()
    }

    private suspend fun syncStateAndNotification() {
        val app = application as ForgeApplication
        val settingsRepo = app.container.settingsRepository
        val activeSession = app.container.workoutRepository.getActiveSession()
        val restState = settingsRepo.getRestTimerState()
        val settings = settingsRepo.getSettings()
        lastState = restState

        val focusedIdx = app.container.activeWorkoutFocusStore.syncForSession(activeSession)
        val showWorkout = activeSession != null &&
            settings.showActiveWorkoutNotification &&
            hasNotificationPermission(this)
        val hasLiveRest = restState.isActive && (restState.isPaused || !restState.isExpired())
        val showRestOnly = !showWorkout && hasLiveRest && settings.showRestCountdownNotification

        if (!showWorkout && !showRestOnly) {
            countdownJob?.cancel()
            watchedRestTargetEpochMs = null
            releaseWakeLock()
            cancelAlarm(this)
            cancelOngoingNotification(this)
            stopTimerForeground()
            return
        }

        val notification = if (showWorkout) {
            buildActiveWorkoutNotification(
                context = this,
                session = activeSession,
                focusedEntryIndex = focusedIdx,
                restState = restState,
                settings = settings,
            )
        } else {
            buildOngoingNotification(this, restState, settings.language)
        }
        lastPostedNotification = notification
        startAsForeground(notification)

        if (restState.isActive && !restState.isPaused && !restState.isExpired() && restState.targetEndsAtEpochMs > 0L) {
            if (watchedRestTargetEpochMs != restState.targetEndsAtEpochMs || countdownJob?.isActive != true) {
                watchedRestTargetEpochMs = restState.targetEndsAtEpochMs
                scheduleCompletionWatch(restState)
            }
        } else {
            countdownJob?.cancel()
            watchedRestTargetEpochMs = null
            releaseWakeLock()
            cancelAlarm(this)
        }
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
                val finalTickMax = settings.finalCountdownTickSeconds.coerceIn(0, 10)
                val warnWindowMs = warnSec * 1000L

                if (warnSec > 0 && remainingMs > warnWindowMs) {
                    delay(remainingMs - warnWindowMs)
                }

                if (warnSec > finalTickMax && state.targetEndsAtEpochMs - System.currentTimeMillis() > finalTickMax * 1000L) {
                    val live = app.container.settingsRepository.getSettings()
                    app.container.alertPlayer.playWarningCue(
                        soundEnabled = live.soundEnabled,
                        vibrationEnabled = live.vibrationEnabled,
                    )
                }

                // Final countdown ticks in the last configured seconds (default 3)
                var currentLeft = state.targetEndsAtEpochMs - System.currentTimeMillis()
                if (finalTickMax > 0) {
                    val tickWindowMs = finalTickMax * 1000L
                    if (currentLeft > tickWindowMs) {
                        delay(currentLeft - tickWindowMs)
                        currentLeft = state.targetEndsAtEpochMs - System.currentTimeMillis()
                    }
                    var lastSec = -1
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
                } else if (currentLeft > 0L) {
                    delay(currentLeft)
                }

                handleExpired(state)
            } finally {
                releaseWakeLock()
            }
        }
    }

    private suspend fun handleExpired(state: ActiveRestTimerState) {
        val app = application as ForgeApplication
        val claimed = app.container.restTimerCompletionClaimer.claimIfUnalerted(
            expectedTargetEpochMs = state.targetEndsAtEpochMs,
            toleranceMs = 1000L,
            earlyAllowanceMs = 500L,
        )
        if (claimed == null) {
            watchedRestTargetEpochMs = null
            releaseWakeLock()
            actionMutex.withLock { syncStateAndNotification() }
            return
        }
        cancelAlarm(this)
        val settings = claimed.settings
        app.container.alertPlayer.playRestCompleteAndWait(
            soundEnabled = settings.soundEnabled,
            vibrationEnabled = settings.vibrationEnabled,
        )
        if (settings.notificationsEnabled) {
            showCompletionNotification(this, claimed.state, settings.language)
        }
        watchedRestTargetEpochMs = null
        releaseWakeLock()
        actionMutex.withLock {
            syncStateAndNotification()
        }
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
        isRunning = false
        lastPostedNotification = null
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isRunning = false
        countdownJob?.cancel()
        watchedRestTargetEpochMs = null
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isRunning: Boolean = false
            private set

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

        const val ACTION_SYNC_WORKOUT = "com.forge.workout.workout.SYNC"
        const val ACTION_COMPLETE_SET = "com.forge.workout.workout.COMPLETE_SET"
        const val ACTION_PREV_EXERCISE = "com.forge.workout.workout.PREV_EXERCISE"
        const val ACTION_NEXT_EXERCISE = "com.forge.workout.workout.NEXT_EXERCISE"

        const val EXTRA_TARGET_ENDS_AT = "extra_target_ends_at"
        const val EXTRA_OPEN_WORKOUT = "extra_open_workout"

        fun hasNotificationPermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        }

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

        fun buildActiveWorkoutNotification(
            context: Context,
            session: WorkoutSessionWithDetails,
            focusedEntryIndex: Int,
            restState: ActiveRestTimerState,
            settings: AppSettings,
        ): Notification {
            ensureChannels(context, settings.language)
            val lCtx = ForgeLocale.localizedContext(context, settings.language)
            val strings = LockScreenNotificationStrings(
                defaultWorkoutName = lCtx.getString(R.string.notif_workout_default_name),
                emptyWorkoutBody = lCtx.getString(R.string.notif_workout_empty_body),
                exerciseCounter = { i, t -> lCtx.getString(R.string.notif_workout_ex_counter, i, t) },
                setCounter = { i, t -> lCtx.getString(R.string.notif_workout_set_counter, i, t) },
                weightPerSide = { w -> lCtx.getString(R.string.notif_workout_weight_per_side, w) },
                weightTotal = { w -> lCtx.getString(R.string.notif_workout_weight_total, w) },
                plusBar = { b -> lCtx.getString(R.string.notif_workout_plus_bar, b) },
                bodyweightLabel = lCtx.getString(R.string.notif_workout_bodyweight),
                assistedWeight = { w -> lCtx.getString(R.string.notif_workout_assisted_weight, w) },
                repsLabel = { r -> lCtx.getString(R.string.notif_workout_reps, r) },
                unilateralTag = lCtx.getString(R.string.notif_workout_unilateral),
                firstSideTag = lCtx.getString(R.string.notif_workout_first_side),
                secondSideTag = lCtx.getString(R.string.notif_workout_second_side),
                warmupTag = lCtx.getString(R.string.notif_workout_set_warmup),
                dropsetTag = lCtx.getString(R.string.notif_workout_set_dropset),
                failureTag = lCtx.getString(R.string.notif_workout_set_failure),
                nextExerciseHint = { n -> lCtx.getString(R.string.notif_workout_next_ex_hint, n) },
                restTitleExercise = { n -> lCtx.getString(R.string.notif_rest_title_exercise, n) },
                restTitleNextExercise = lCtx.getString(R.string.notif_workout_rest_next_ex_title),
                restPausedLine = { t -> lCtx.getString(R.string.notif_workout_rest_paused, t) },
                upcomingPrefix = { s -> lCtx.getString(R.string.notif_workout_upcoming_prefix, s) },
                allSetsDoneTitle = { name ->
                    if (!name.isNullOrBlank()) {
                        lCtx.getString(R.string.notif_workout_all_done_named_title, name)
                    } else {
                        lCtx.getString(R.string.notif_workout_all_done_title)
                    }
                },
                allSetsDoneBody = { done, total -> lCtx.getString(R.string.notif_workout_all_done_body, done, total) },
                exerciseDoneBody = { done, total -> lCtx.getString(R.string.notif_workout_ex_done, done, total) },
                actionCompleteFirstSide = lCtx.getString(R.string.notif_workout_action_first_side),
                actionCompleteSecondSide = lCtx.getString(R.string.notif_workout_action_second_side),
                actionCompleteSet = { n -> lCtx.getString(R.string.notif_workout_action_complete_set, n) },
                actionPrev = lCtx.getString(R.string.notif_workout_action_prev),
                actionNext = lCtx.getString(R.string.notif_workout_action_next),
                actionExtend15 = lCtx.getString(R.string.notif_rest_action_extend_15),
                actionSkipRest = lCtx.getString(R.string.notif_rest_action_skip),
                actionResumeRest = lCtx.getString(R.string.notif_rest_action_resume),
                actionOpenToFinish = lCtx.getString(R.string.notif_workout_action_open_finish),
                metricLabelPerSide = lCtx.getString(R.string.notif_workout_metric_per_side),
                metricLabelPerSideBar = lCtx.getString(R.string.notif_workout_metric_per_side_bar),
                metricLabelTotal = lCtx.getString(R.string.notif_workout_metric_total),
                metricLabelTotalBar = lCtx.getString(R.string.notif_workout_metric_total_bar),
                metricLabelAssisted = lCtx.getString(R.string.notif_workout_metric_assisted),
                metricLabelAddedWeight = lCtx.getString(R.string.notif_workout_metric_added_weight),
                metricLabelLoad = lCtx.getString(R.string.notif_workout_metric_load),
                metricLabelReps = lCtx.getString(R.string.notif_workout_metric_reps),
                metricLabelTime = lCtx.getString(R.string.notif_workout_metric_time),
                metricLabelDistance = lCtx.getString(R.string.notif_workout_metric_distance),
                metricLabelSet = lCtx.getString(R.string.notif_workout_metric_set),
                restSubtitleSameEx = lCtx.getString(R.string.notif_workout_rest_sub_same_ex),
                restSubtitleNextEx = lCtx.getString(R.string.notif_workout_rest_sub_next_ex),
                actionOpenShort = lCtx.getString(R.string.notif_workout_action_open_short),
            )

            val content = LockScreenWorkoutNotificationFormatter.build(
                session = session,
                focusedEntryIndex = focusedEntryIndex,
                restState = restState,
                settings = settings,
                strings = strings,
            )

            val openAppIntent = openWorkoutPendingIntent(context, requestCode = 0)
            val themeStyle = notifThemeStyleFor(settings.themeColor)
            val collapsedViews = buildCollapsedRemoteViews(
                context = context,
                content = content,
                themeStyle = themeStyle,
                openAppIntent = openAppIntent,
            )
            val expandedViews = buildExpandedRemoteViews(
                context = context,
                content = content,
                strings = strings,
                themeStyle = themeStyle,
                openAppIntent = openAppIntent,
            )

            return NotificationCompat.Builder(context, CHANNEL_ONGOING)
                .setSmallIcon(R.drawable.ic_notification_dumbbell)
                .setContentTitle(content.title)
                .setContentText(content.collapsedBody)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(collapsedViews)
                .setCustomBigContentView(expandedViews)
                .setCustomHeadsUpContentView(collapsedViews)
                .setColor(ContextCompat.getColor(context, themeStyle.accentColorRes))
                .setShowWhen(false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(openAppIntent)
                .build()
        }

        private data class NotifThemeStyle(
            val primaryBtnBgRes: Int,
            val chronoBgRes: Int,
            val chronoFgColorRes: Int,
            val accentColorRes: Int,
        )

        private fun notifThemeStyleFor(themeColor: ThemeColor): NotifThemeStyle = when (themeColor) {
            ThemeColor.COBALT -> NotifThemeStyle(
                primaryBtnBgRes = R.drawable.bg_notif_btn_primary_cobalt,
                chronoBgRes = R.drawable.bg_notif_chrono_cobalt,
                chronoFgColorRes = R.color.notif_chrono_fg_cobalt,
                accentColorRes = R.color.notif_accent_cobalt,
            )
            ThemeColor.VIBRANT -> NotifThemeStyle(
                primaryBtnBgRes = R.drawable.bg_notif_btn_primary_vibrant,
                chronoBgRes = R.drawable.bg_notif_chrono_vibrant,
                chronoFgColorRes = R.color.notif_chrono_fg_vibrant,
                accentColorRes = R.color.notif_accent_vibrant,
            )
            ThemeColor.CYAN -> NotifThemeStyle(
                primaryBtnBgRes = R.drawable.bg_notif_btn_primary_cyan,
                chronoBgRes = R.drawable.bg_notif_chrono_cyan,
                chronoFgColorRes = R.color.notif_chrono_fg_cyan,
                accentColorRes = R.color.notif_accent_cyan,
            )
            ThemeColor.VIOLET -> NotifThemeStyle(
                primaryBtnBgRes = R.drawable.bg_notif_btn_primary_violet,
                chronoBgRes = R.drawable.bg_notif_chrono_violet,
                chronoFgColorRes = R.color.notif_chrono_fg_violet,
                accentColorRes = R.color.notif_accent_violet,
            )
            ThemeColor.ROSE -> NotifThemeStyle(
                primaryBtnBgRes = R.drawable.bg_notif_btn_primary_rose,
                chronoBgRes = R.drawable.bg_notif_chrono_rose,
                chronoFgColorRes = R.color.notif_chrono_fg_rose,
                accentColorRes = R.color.notif_accent_rose,
            )
        }

        private fun buildCollapsedRemoteViews(
            context: Context,
            content: LockScreenWorkoutNotificationContent,
            themeStyle: NotifThemeStyle,
            openAppIntent: PendingIntent,
        ): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.notification_workout_collapsed)
            rv.setTextViewText(R.id.notif_collapsed_title, content.headerTitle)
            rv.setTextViewText(R.id.notif_collapsed_subtitle, content.collapsedBody)

            bindChronometer(
                context = context,
                rv = rv,
                viewId = R.id.notif_collapsed_chronometer,
                targetEndsAtMs = content.chronometerTargetEndsAtMs,
                themeStyle = themeStyle,
            )

            val quickAction = content.collapsedAction
            if (quickAction != null) {
                rv.setViewVisibility(R.id.notif_collapsed_action_btn, View.VISIBLE)
                rv.setTextViewText(R.id.notif_collapsed_action_btn, quickAction.label)
                rv.setOnClickPendingIntent(
                    R.id.notif_collapsed_action_btn,
                    pendingIntentForAction(context, quickAction.action, openAppIntent),
                )
                styleActionButton(context, rv, R.id.notif_collapsed_action_btn, quickAction.action, themeStyle)
            } else {
                rv.setViewVisibility(R.id.notif_collapsed_action_btn, View.GONE)
            }
            return rv
        }

        private fun buildExpandedRemoteViews(
            context: Context,
            content: LockScreenWorkoutNotificationContent,
            strings: LockScreenNotificationStrings,
            themeStyle: NotifThemeStyle,
            openAppIntent: PendingIntent,
        ): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.notification_workout_expanded)
            rv.setTextViewText(R.id.notif_exp_title, content.headerTitle)
            if (content.headerSubtitle.isNotBlank()) {
                rv.setViewVisibility(R.id.notif_exp_subtitle, View.VISIBLE)
                rv.setTextViewText(R.id.notif_exp_subtitle, content.headerSubtitle)
            } else {
                rv.setViewVisibility(R.id.notif_exp_subtitle, View.GONE)
            }

            if (content.chronometerTargetEndsAtMs == null && !content.badgeText.isNullOrBlank()) {
                rv.setViewVisibility(R.id.notif_exp_badge, View.VISIBLE)
                rv.setTextViewText(R.id.notif_exp_badge, content.badgeText)
            } else {
                rv.setViewVisibility(R.id.notif_exp_badge, View.GONE)
            }

            bindChronometer(
                context = context,
                rv = rv,
                viewId = R.id.notif_exp_chronometer,
                targetEndsAtMs = content.chronometerTargetEndsAtMs,
                themeStyle = themeStyle,
            )

            rv.setProgressBar(R.id.notif_exp_progress, 100, content.progressPercent, false)

            if (content.metricTiles.isNotEmpty()) {
                rv.setViewVisibility(R.id.notif_exp_metrics_row, View.VISIBLE)
                rv.setViewVisibility(R.id.notif_exp_status_banner, View.GONE)
                val tileIds = listOf(
                    Triple(R.id.notif_tile_1, R.id.notif_tile_1_value, R.id.notif_tile_1_label),
                    Triple(R.id.notif_tile_2, R.id.notif_tile_2_value, R.id.notif_tile_2_label),
                    Triple(R.id.notif_tile_3, R.id.notif_tile_3_value, R.id.notif_tile_3_label),
                )
                tileIds.forEachIndexed { idx, (containerId, valueId, labelId) ->
                    val tile = content.metricTiles.getOrNull(idx)
                    if (tile != null) {
                        rv.setViewVisibility(containerId, View.VISIBLE)
                        rv.setTextViewText(valueId, tile.value)
                        rv.setTextViewText(labelId, tile.label)
                    } else {
                        rv.setViewVisibility(containerId, View.GONE)
                    }
                }
            } else {
                rv.setViewVisibility(R.id.notif_exp_metrics_row, View.GONE)
                if (!content.statusBanner.isNullOrBlank()) {
                    rv.setViewVisibility(R.id.notif_exp_status_banner, View.VISIBLE)
                    rv.setTextViewText(R.id.notif_exp_status_banner, content.statusBanner)
                } else {
                    rv.setViewVisibility(R.id.notif_exp_status_banner, View.GONE)
                }
            }

            rv.setViewVisibility(R.id.notif_actions_exercise, View.GONE)
            rv.setViewVisibility(R.id.notif_actions_rest, View.GONE)
            rv.setViewVisibility(R.id.notif_actions_nav_only, View.GONE)
            rv.setViewVisibility(R.id.notif_actions_done, View.GONE)

            val completeAction = content.actions.firstOrNull { it.action == LockScreenWorkoutAction.COMPLETE_SET }
            when {
                content.isResting -> {
                    rv.setViewVisibility(R.id.notif_actions_rest, View.VISIBLE)
                    val restSlots = listOf(R.id.notif_rest_btn_1, R.id.notif_rest_btn_2, R.id.notif_rest_btn_3)
                    restSlots.forEachIndexed { idx, btnId ->
                        val item = content.actions.getOrNull(idx)
                        if (item != null) {
                            rv.setViewVisibility(btnId, View.VISIBLE)
                            rv.setTextViewText(btnId, item.label)
                            rv.setOnClickPendingIntent(btnId, pendingIntentForAction(context, item.action, openAppIntent))
                            styleActionButton(context, rv, btnId, item.action, themeStyle)
                        } else {
                            rv.setViewVisibility(btnId, View.GONE)
                        }
                    }
                }

                content.isAllDone -> {
                    rv.setViewVisibility(R.id.notif_actions_done, View.VISIBLE)
                    val openLabel = content.actions.firstOrNull()?.label ?: strings.actionOpenToFinish
                    rv.setTextViewText(R.id.notif_done_btn_open, openLabel)
                    rv.setOnClickPendingIntent(R.id.notif_done_btn_open, openAppIntent)
                }

                completeAction != null -> {
                    rv.setViewVisibility(R.id.notif_actions_exercise, View.VISIBLE)
                    if (content.hasPrevExercise) {
                        rv.setViewVisibility(R.id.notif_ex_btn_prev, View.VISIBLE)
                        rv.setOnClickPendingIntent(
                            R.id.notif_ex_btn_prev,
                            pendingIntentForAction(context, LockScreenWorkoutAction.PREV_EXERCISE, openAppIntent),
                        )
                    } else {
                        rv.setViewVisibility(R.id.notif_ex_btn_prev, View.GONE)
                    }
                    rv.setTextViewText(R.id.notif_ex_btn_complete, completeAction.label)
                    rv.setInt(R.id.notif_ex_btn_complete, "setBackgroundResource", themeStyle.primaryBtnBgRes)
                    rv.setOnClickPendingIntent(
                        R.id.notif_ex_btn_complete,
                        pendingIntentForAction(context, LockScreenWorkoutAction.COMPLETE_SET, openAppIntent),
                    )
                    if (content.hasNextExercise) {
                        rv.setViewVisibility(R.id.notif_ex_btn_next, View.VISIBLE)
                        rv.setOnClickPendingIntent(
                            R.id.notif_ex_btn_next,
                            pendingIntentForAction(context, LockScreenWorkoutAction.NEXT_EXERCISE, openAppIntent),
                        )
                    } else {
                        rv.setViewVisibility(R.id.notif_ex_btn_next, View.GONE)
                    }
                }

                content.hasPrevExercise || content.hasNextExercise -> {
                    rv.setViewVisibility(R.id.notif_actions_nav_only, View.VISIBLE)
                    if (content.hasPrevExercise) {
                        rv.setViewVisibility(R.id.notif_nav_btn_prev, View.VISIBLE)
                        rv.setTextViewText(R.id.notif_nav_btn_prev, strings.actionPrev)
                        rv.setOnClickPendingIntent(
                            R.id.notif_nav_btn_prev,
                            pendingIntentForAction(context, LockScreenWorkoutAction.PREV_EXERCISE, openAppIntent),
                        )
                    } else {
                        rv.setViewVisibility(R.id.notif_nav_btn_prev, View.GONE)
                    }
                    if (content.hasNextExercise) {
                        rv.setViewVisibility(R.id.notif_nav_btn_next, View.VISIBLE)
                        rv.setTextViewText(R.id.notif_nav_btn_next, strings.actionNext)
                        rv.setOnClickPendingIntent(
                            R.id.notif_nav_btn_next,
                            pendingIntentForAction(context, LockScreenWorkoutAction.NEXT_EXERCISE, openAppIntent),
                        )
                    } else {
                        rv.setViewVisibility(R.id.notif_nav_btn_next, View.GONE)
                    }
                }
            }
            return rv
        }

        private fun bindChronometer(
            context: Context,
            rv: RemoteViews,
            viewId: Int,
            targetEndsAtMs: Long?,
            themeStyle: NotifThemeStyle,
        ) {
            if (targetEndsAtMs != null) {
                val remainingMs = (targetEndsAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
                val baseElapsed = SystemClock.elapsedRealtime() + remainingMs
                rv.setViewVisibility(viewId, View.VISIBLE)
                rv.setInt(viewId, "setBackgroundResource", themeStyle.chronoBgRes)
                rv.setTextColor(viewId, ContextCompat.getColor(context, themeStyle.chronoFgColorRes))
                rv.setChronometer(viewId, baseElapsed, null, true)
                rv.setChronometerCountDown(viewId, true)
            } else {
                rv.setChronometer(viewId, SystemClock.elapsedRealtime(), null, false)
                rv.setViewVisibility(viewId, View.GONE)
            }
        }

        private fun styleActionButton(
            context: Context,
            rv: RemoteViews,
            viewId: Int,
            action: LockScreenWorkoutAction,
            themeStyle: NotifThemeStyle,
        ) {
            when (action) {
                LockScreenWorkoutAction.COMPLETE_SET,
                LockScreenWorkoutAction.RESUME_REST,
                -> {
                    rv.setInt(viewId, "setBackgroundResource", themeStyle.primaryBtnBgRes)
                    rv.setTextColor(viewId, 0xFFFFFFFF.toInt())
                }
                LockScreenWorkoutAction.OPEN_APP -> {
                    rv.setInt(viewId, "setBackgroundResource", R.drawable.bg_notif_btn_success)
                    rv.setTextColor(viewId, 0xFFFFFFFF.toInt())
                }
                else -> {
                    rv.setInt(viewId, "setBackgroundResource", R.drawable.bg_notif_btn_secondary)
                    rv.setTextColor(viewId, ContextCompat.getColor(context, R.color.notif_ink_primary))
                }
            }
        }

        private fun pendingIntentForAction(
            context: Context,
            action: LockScreenWorkoutAction,
            openAppIntent: PendingIntent,
        ): PendingIntent = when (action) {
            LockScreenWorkoutAction.COMPLETE_SET -> servicePendingIntent(context, 4, ACTION_COMPLETE_SET)
            LockScreenWorkoutAction.PREV_EXERCISE -> servicePendingIntent(context, 5, ACTION_PREV_EXERCISE)
            LockScreenWorkoutAction.NEXT_EXERCISE -> servicePendingIntent(context, 6, ACTION_NEXT_EXERCISE)
            LockScreenWorkoutAction.EXTEND_REST_15 -> servicePendingIntent(context, 2, ACTION_EXTEND_15)
            LockScreenWorkoutAction.SKIP_REST -> servicePendingIntent(context, 3, ACTION_SKIP)
            LockScreenWorkoutAction.PAUSE_REST -> servicePendingIntent(context, 7, ACTION_PAUSE)
            LockScreenWorkoutAction.RESUME_REST -> servicePendingIntent(context, 8, ACTION_RESUME)
            LockScreenWorkoutAction.OPEN_APP -> openAppIntent
        }

        fun buildOngoingNotification(
            context: Context,
            state: ActiveRestTimerState,
            language: AppLanguage = AppLanguage.SYSTEM,
        ): Notification {
            val lCtx = ForgeLocale.localizedContext(context, language)
            val openAppIntent = openWorkoutPendingIntent(context, requestCode = 0)
            val pauseOrResumeIntent = servicePendingIntent(
                context,
                1,
                if (state.isPaused) ACTION_RESUME else ACTION_PAUSE,
            )
            val extendIntent = servicePendingIntent(context, 2, ACTION_EXTEND_15)
            val skipIntent = servicePendingIntent(context, 3, ACTION_SKIP)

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

        private fun openWorkoutPendingIntent(context: Context, requestCode: Int): PendingIntent =
            PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_OPEN_WORKOUT, true)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private fun servicePendingIntent(context: Context, requestCode: Int, action: String): PendingIntent =
            PendingIntent.getService(
                context,
                requestCode,
                Intent(context, RestTimerForegroundService::class.java).apply {
                    this.action = action
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        fun showCompletionNotification(
            context: Context,
            state: ActiveRestTimerState,
            language: AppLanguage = AppLanguage.SYSTEM,
        ) {
            if (!hasNotificationPermission(context)) return

            ensureChannels(context, language)
            val lCtx = ForgeLocale.localizedContext(context, language)
            val openIntent = openWorkoutPendingIntent(context, requestCode = 10)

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

            try {
                NotificationManagerCompat.from(context).notify(ALERT_NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
                // Permission revoked concurrently after check
            } catch (_: Throwable) {
                // Ignore transient notification manager failures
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
    private val completionClaimer: RestTimerCompletionClaimer,
    private val hasActiveWorkoutNotification: suspend () -> Boolean,
    private val isAppInForeground: () -> Boolean,
    private val scope: CoroutineScope,
) : RestServiceBridge {
    private var dispatchJob: Job? = null
    private var inProcessWatcherJob: Job? = null

    override fun onRestStartedOrUpdated(state: ActiveRestTimerState) {
        RestTimerForegroundService.cancelAlertNotification(context)
        dispatchJob?.cancel()
        dispatchJob = scope.launch {
            val settings = settingsRepo.getSettings()
            val showService = settings.showRestCountdownNotification || hasActiveWorkoutNotification()
            if (showService) {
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
            val showService = settings.showRestCountdownNotification || hasActiveWorkoutNotification()
            if (showService) {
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
        RestTimerForegroundService.cancelAlertNotification(context)
        dispatchJob = scope.launch {
            if (hasActiveWorkoutNotification()) {
                val intent = Intent(context, RestTimerForegroundService::class.java).apply {
                    action = RestTimerForegroundService.ACTION_SYNC_WORKOUT
                }
                if (RestTimerForegroundService.isRunning) {
                    runCatching { context.startService(intent) }
                } else if (isAppInForeground()) {
                    dispatch(RestTimerForegroundService.ACTION_SYNC_WORKOUT)
                }
            } else {
                stopForegroundServiceOnly()
            }
        }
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
            val finalTickMax = initialSettings.finalCountdownTickSeconds.coerceIn(0, 10)
            val warnWindowMs = warnSec * 1000L

            if (warnSec > 0 && remainingMs > warnWindowMs) {
                delay(remainingMs - warnWindowMs)
            }

            if (warnSec > finalTickMax && state.targetEndsAtEpochMs - System.currentTimeMillis() > finalTickMax * 1000L) {
                val live = settingsRepo.getSettings()
                alertPlayer.playWarningCue(
                    soundEnabled = live.soundEnabled,
                    vibrationEnabled = live.vibrationEnabled,
                )
            }

            var currentLeft = state.targetEndsAtEpochMs - System.currentTimeMillis()
            if (finalTickMax > 0) {
                val tickWindowMs = finalTickMax * 1000L
                if (currentLeft > tickWindowMs) {
                    delay(currentLeft - tickWindowMs)
                    currentLeft = state.targetEndsAtEpochMs - System.currentTimeMillis()
                }
                var lastSec = -1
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
            } else if (currentLeft > 0L) {
                delay(currentLeft)
            }

            handleInProcessExpired(state)
        }
    }

    private suspend fun handleInProcessExpired(state: ActiveRestTimerState) {
        val claimed = completionClaimer.claimIfUnalerted(
            expectedTargetEpochMs = state.targetEndsAtEpochMs,
            toleranceMs = 1000L,
            earlyAllowanceMs = 500L,
        ) ?: return

        RestTimerForegroundService.cancelAlarm(context)
        val settings = claimed.settings
        alertPlayer.playRestCompleteAndWait(
            soundEnabled = settings.soundEnabled,
            vibrationEnabled = settings.vibrationEnabled,
        )
        if (settings.notificationsEnabled) {
            RestTimerForegroundService.showCompletionNotification(context, claimed.state, settings.language)
        }
    }
}
