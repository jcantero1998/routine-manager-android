package com.forge.workout.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.forge.workout.ForgeApplication
import com.forge.workout.MainActivity
import com.forge.workout.R
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.workout.LockScreenNotificationStrings
import com.forge.workout.domain.workout.LockScreenWorkoutAction
import com.forge.workout.domain.workout.LockScreenWorkoutNotificationFormatter
import com.forge.workout.service.RestTimerForegroundService
import com.forge.workout.ui.i18n.ForgeLocale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Interactive Warm Monolith home-screen widget.
 * - Idle: mirrors the Home screen hero card with today's/next routine, inline routine switcher,
 *   one-tap Start workout, Free workout, and quick jump to Routines.
 * - Active workout / rest: mirrors the custom notification with live Chronometer, metric tiles,
 *   set completion, exercise switching, and manual rest.
 */
class ActiveWorkoutWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val appCtx = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateWidgets(appCtx, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in WIDGET_ACTIONS) return

        val app = context.applicationContext as? ForgeApplication ?: return
        val container = app.container
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_IDLE_PREV_ROUTINE -> {
                        val ordered = loadOrderedActiveRoutines(app)
                        if (ordered.isNotEmpty()) {
                            val current = getSavedRoutineIndex(app, ordered.size)
                            val next = (current - 1 + ordered.size) % ordered.size
                            saveRoutineIndex(app, next)
                        }
                    }

                    ACTION_IDLE_NEXT_ROUTINE -> {
                        val ordered = loadOrderedActiveRoutines(app)
                        if (ordered.isNotEmpty()) {
                            val current = getSavedRoutineIndex(app, ordered.size)
                            val next = (current + 1) % ordered.size
                            saveRoutineIndex(app, next)
                        }
                    }

                    ACTION_START_SELECTED_ROUTINE -> {
                        val ordered = loadOrderedActiveRoutines(app)
                        val idx = getSavedRoutineIndex(app, ordered.size)
                        val chosen = ordered.getOrNull(idx)
                        if (chosen != null) {
                            container.workoutEngine.startFromRoutine(chosen.routine.id)
                        } else {
                            launchApp(app, openRoutines = true)
                        }
                    }

                    ACTION_START_FREE_WORKOUT -> {
                        container.workoutEngine.startFreeWorkout()
                        launchApp(app, openWorkout = true)
                    }

                    ACTION_COMPLETE_SET -> {
                        val active = container.workoutRepository.getActiveSession() ?: return@launch
                        val curIdx = container.activeWorkoutFocusStore.syncForSession(active)
                        val entryWithSets = active.entries.getOrNull(curIdx) ?: return@launch
                        val targetSet = entryWithSets.sets.firstOrNull { !it.isCompleted } ?: return@launch
                        val hadActiveRest = container.settingsRepository.getRestTimerState().isActive
                        val outcome = container.workoutEngine.toggleSetCompletion(
                            sessionId = active.session.id,
                            entryId = entryWithSets.entry.id,
                            setId = targetSet.id,
                            forceCompleteOnly = true,
                        ) ?: return@launch

                        val settings = container.settingsRepository.getSettings()
                        if (outcome.updatedSet.isCompleted) {
                            val nextIdx = LockScreenWorkoutNotificationFormatter.resolveNextEntryAfterSetCompletion(
                                entries = active.entries,
                                currentIndex = curIdx,
                                completedEntryId = entryWithSets.entry.id,
                                completedSetId = targetSet.id,
                                supersetNextEntryIndex = outcome.nextEntryIndex,
                            )
                            container.activeWorkoutFocusStore.setIndex(nextIdx, active.entries.size)
                        }

                        val restSec = outcome.startRestSeconds
                        if (restSec != null && restSec > 0) {
                            val lCtx = ForgeLocale.localizedContext(app, settings.language)
                            val completedLabel = if (entryWithSets.entry.effectiveKind.isTimedBlock) {
                                lCtx.getString(R.string.workout_block_pill_desc, targetSet.position + 1)
                            } else {
                                lCtx.getString(R.string.workout_set_completed_label, targetSet.position + 1)
                            }
                            container.restTimerController.start(
                                durationSeconds = restSec,
                                exerciseName = entryWithSets.entry.exerciseNameSnapshot,
                                setLabel = completedLabel,
                            )
                        } else if (hadActiveRest) {
                            container.restTimerController.skip()
                        }
                    }

                    ACTION_PREV_EXERCISE -> {
                        val active = container.workoutRepository.getActiveSession()
                        if (active != null) {
                            container.activeWorkoutFocusStore.syncForSession(active)
                            container.activeWorkoutFocusStore.step(-1, active.entries.size)
                        }
                    }

                    ACTION_NEXT_EXERCISE -> {
                        val active = container.workoutRepository.getActiveSession()
                        if (active != null) {
                            container.activeWorkoutFocusStore.syncForSession(active)
                            container.activeWorkoutFocusStore.step(1, active.entries.size)
                        }
                    }

                    ACTION_START_MANUAL_REST -> {
                        val active = container.workoutRepository.getActiveSession()
                        val settings = container.settingsRepository.getSettings()
                        val curIdx = container.activeWorkoutFocusStore.syncForSession(active)
                        val entryWithSets = active?.entries?.getOrNull(curIdx)
                        val durationSec = (entryWithSets?.entry?.defaultRestSecondsSnapshot ?: settings.defaultRestSeconds)
                            .takeIf { it > 0 } ?: 60
                        val lCtx = ForgeLocale.localizedContext(app, settings.language)
                        container.restTimerController.start(
                            durationSeconds = durationSec,
                            exerciseName = entryWithSets?.entry?.exerciseNameSnapshot ?: lCtx.getString(R.string.common_rest),
                            setLabel = lCtx.getString(R.string.workout_manual_timer_label),
                        )
                    }

                    ACTION_EXTEND_15 -> {
                        container.restTimerController.adjustBy(15)
                    }

                    ACTION_PAUSE_REST -> {
                        container.restTimerController.pause()
                    }

                    ACTION_RESUME_REST -> {
                        container.restTimerController.resume()
                    }

                    ACTION_SKIP_REST -> {
                        container.restTimerController.skip()
                    }
                }
                updateAll(app)
                container.activeWorkoutNotificationCoordinator.requestSync()
                container.wearWorkoutSyncBridge.pushCurrentSnapshotNow()
            } finally {
                pendingResult.finish()
            }
        }
    }

    private data class WidgetThemeStyle(
        val accentColorRes: Int,
        val chronoBgRes: Int,
        val chronoFgColorRes: Int,
    )

    companion object {
        const val EXTRA_OPEN_ROUTINES = "com.forge.workout.EXTRA_OPEN_ROUTINES"

        const val ACTION_IDLE_PREV_ROUTINE = "com.forge.workout.widget.ACTION_IDLE_PREV_ROUTINE"
        const val ACTION_IDLE_NEXT_ROUTINE = "com.forge.workout.widget.ACTION_IDLE_NEXT_ROUTINE"
        const val ACTION_START_SELECTED_ROUTINE = "com.forge.workout.widget.ACTION_START_SELECTED_ROUTINE"
        const val ACTION_START_FREE_WORKOUT = "com.forge.workout.widget.ACTION_START_FREE_WORKOUT"

        const val ACTION_COMPLETE_SET = "com.forge.workout.widget.ACTION_COMPLETE_SET"
        const val ACTION_PREV_EXERCISE = "com.forge.workout.widget.ACTION_PREV_EXERCISE"
        const val ACTION_NEXT_EXERCISE = "com.forge.workout.widget.ACTION_NEXT_EXERCISE"
        const val ACTION_START_MANUAL_REST = "com.forge.workout.widget.ACTION_START_MANUAL_REST"
        const val ACTION_EXTEND_15 = "com.forge.workout.widget.ACTION_EXTEND_15"
        const val ACTION_PAUSE_REST = "com.forge.workout.widget.ACTION_PAUSE_REST"
        const val ACTION_RESUME_REST = "com.forge.workout.widget.ACTION_RESUME_REST"
        const val ACTION_SKIP_REST = "com.forge.workout.widget.ACTION_SKIP_REST"

        private const val PREFS_NAME = "forge_widget_prefs"
        private const val KEY_SELECTED_ROUTINE_INDEX = "selected_routine_index"

        private val WIDGET_ACTIONS = setOf(
            ACTION_IDLE_PREV_ROUTINE,
            ACTION_IDLE_NEXT_ROUTINE,
            ACTION_START_SELECTED_ROUTINE,
            ACTION_START_FREE_WORKOUT,
            ACTION_COMPLETE_SET,
            ACTION_PREV_EXERCISE,
            ACTION_NEXT_EXERCISE,
            ACTION_START_MANUAL_REST,
            ACTION_EXTEND_15,
            ACTION_PAUSE_REST,
            ACTION_RESUME_REST,
            ACTION_SKIP_REST,
        )

        suspend fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, ActiveWorkoutWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            updateWidgets(context.applicationContext, manager, ids)
        }

        private suspend fun loadOrderedActiveRoutines(app: ForgeApplication): List<RoutineWithExercises> {
            val all = app.container.routineRepository.getAllWithExercises()
                .filterNot { it.routine.isArchived }
            if (all.isEmpty()) return emptyList()
            val todayIso = LocalDate.now().dayOfWeek.value
            val scheduledToday = all.filter { todayIso in it.routine.scheduledDays }
            val rest = all.filterNot { todayIso in it.routine.scheduledDays }
            return scheduledToday + rest
        }

        private fun getSavedRoutineIndex(context: Context, size: Int): Int {
            if (size <= 0) return 0
            val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_SELECTED_ROUTINE_INDEX, 0)
            return saved.coerceIn(0, size - 1)
        }

        private fun saveRoutineIndex(context: Context, index: Int) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_SELECTED_ROUTINE_INDEX, index.coerceAtLeast(0))
                .apply()
        }

        private fun launchApp(
            context: Context,
            openWorkout: Boolean = false,
            openRoutines: Boolean = false,
        ) {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (openWorkout) putExtra(RestTimerForegroundService.EXTRA_OPEN_WORKOUT, true)
                if (openRoutines) putExtra(EXTRA_OPEN_ROUTINES, true)
            }
            runCatching { context.startActivity(intent) }
        }

        private suspend fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val app = context.applicationContext as? ForgeApplication ?: return
            val container = app.container
            val settings = container.settingsRepository.getSettings()
            val session = container.workoutRepository.getActiveSession()
            val restState = container.settingsRepository.getRestTimerState()
            val focusedIdx = container.activeWorkoutFocusStore.syncForSession(session)

            val lCtx = ForgeLocale.localizedContext(context, settings.language)
            val themeStyle = themeStyleFor(settings.themeColor)
            val accentColor = ContextCompat.getColor(context, themeStyle.accentColorRes)
            val openAppIntent = openAppPendingIntent(context)
            val openRoutinesIntent = openRoutinesPendingIntent(context)

            val rv = RemoteViews(context.packageName, R.layout.widget_active_workout)
            rv.setOnClickPendingIntent(R.id.widget_root, openAppIntent)

            if (session == null) {
                rv.setViewVisibility(R.id.widget_idle_container, View.VISIBLE)
                rv.setViewVisibility(R.id.widget_active_container, View.GONE)

                val orderedRoutines = loadOrderedActiveRoutines(app)
                val todayIso = LocalDate.now().dayOfWeek.value
                rv.setTextColor(R.id.widget_idle_eyebrow, accentColor)
                rv.setTextViewText(R.id.widget_idle_free_label, lCtx.getString(R.string.widget_workout_free_cta))
                rv.setTextViewText(R.id.widget_idle_routines_label, lCtx.getString(R.string.widget_workout_routines_cta))
                rv.setOnClickPendingIntent(
                    R.id.widget_idle_btn_free,
                    broadcastAction(context, ACTION_START_FREE_WORKOUT, 304),
                )
                rv.setOnClickPendingIntent(R.id.widget_idle_btn_routines, openRoutinesIntent)

                if (orderedRoutines.isNotEmpty()) {
                    val idx = getSavedRoutineIndex(context, orderedRoutines.size)
                    val selected = orderedRoutines[idx]
                    val isToday = todayIso in selected.routine.scheduledDays
                    val totalSets = selected.items.sumOf { it.prescription.targetSets.coerceAtLeast(0) }

                    rv.setTextViewText(
                        R.id.widget_idle_eyebrow,
                        lCtx.getString(
                            if (isToday) R.string.widget_workout_eyebrow_today
                            else R.string.widget_workout_eyebrow_next,
                        ),
                    )
                    rv.setTextViewText(R.id.widget_idle_title, selected.routine.name)
                    rv.setTextViewText(
                        R.id.widget_idle_subtitle,
                        lCtx.getString(
                            R.string.widget_workout_routine_meta,
                            selected.items.size,
                            totalSets,
                        ),
                    )
                    rv.setViewVisibility(R.id.widget_idle_cta_icon, View.VISIBLE)
                    rv.setTextViewText(R.id.widget_idle_cta_label, lCtx.getString(R.string.widget_workout_start_routine))
                    rv.setOnClickPendingIntent(
                        R.id.widget_idle_cta,
                        broadcastAction(context, ACTION_START_SELECTED_ROUTINE, 303),
                    )

                    if (orderedRoutines.size > 1) {
                        rv.setViewVisibility(R.id.widget_idle_switcher, View.VISIBLE)
                        rv.setTextViewText(
                            R.id.widget_idle_routine_counter,
                            "${idx + 1}/${orderedRoutines.size}",
                        )
                        rv.setOnClickPendingIntent(
                            R.id.widget_idle_btn_prev_routine,
                            broadcastAction(context, ACTION_IDLE_PREV_ROUTINE, 301),
                        )
                        rv.setOnClickPendingIntent(
                            R.id.widget_idle_btn_next_routine,
                            broadcastAction(context, ACTION_IDLE_NEXT_ROUTINE, 302),
                        )
                    } else {
                        rv.setViewVisibility(R.id.widget_idle_switcher, View.GONE)
                    }
                } else {
                    rv.setViewVisibility(R.id.widget_idle_switcher, View.GONE)
                    rv.setTextViewText(R.id.widget_idle_eyebrow, lCtx.getString(R.string.app_name))
                    rv.setTextViewText(R.id.widget_idle_title, lCtx.getString(R.string.widget_workout_idle_subtitle))
                    rv.setTextViewText(R.id.widget_idle_subtitle, lCtx.getString(R.string.widget_workout_idle_empty_sub))
                    rv.setViewVisibility(R.id.widget_idle_cta_icon, View.GONE)
                    rv.setTextViewText(R.id.widget_idle_cta_label, lCtx.getString(R.string.widget_workout_idle_cta))
                    rv.setOnClickPendingIntent(R.id.widget_idle_cta, openRoutinesIntent)
                }
            } else {
                rv.setViewVisibility(R.id.widget_idle_container, View.GONE)
                rv.setViewVisibility(R.id.widget_active_container, View.VISIBLE)

                val strings = buildNotificationStrings(lCtx)
                val content = LockScreenWorkoutNotificationFormatter.build(
                    session = session,
                    focusedEntryIndex = focusedIdx,
                    restState = restState,
                    settings = settings,
                    strings = strings,
                )

                val eyebrowText = when {
                    content.isResting && restState.isPaused ->
                        "● ${lCtx.getString(R.string.widget_workout_eyebrow_paused)}"
                    content.isResting ->
                        "● ${lCtx.getString(R.string.widget_workout_eyebrow_rest)}"
                    !content.badgeText.isNullOrBlank() ->
                        "● ${lCtx.getString(R.string.widget_workout_eyebrow_active)} · ${content.badgeText}"
                    else ->
                        "● ${lCtx.getString(R.string.widget_workout_eyebrow_active)}"
                }
                rv.setTextColor(R.id.widget_active_eyebrow, accentColor)
                rv.setTextViewText(R.id.widget_active_eyebrow, eyebrowText)

                rv.setTextViewText(R.id.widget_title, content.headerTitle)
                if (content.headerSubtitle.isNotBlank()) {
                    rv.setViewVisibility(R.id.widget_subtitle, View.VISIBLE)
                    rv.setTextViewText(R.id.widget_subtitle, content.headerSubtitle)
                } else {
                    rv.setViewVisibility(R.id.widget_subtitle, View.GONE)
                }

                if (content.chronometerTargetEndsAtMs != null) {
                    val deltaMs = content.chronometerTargetEndsAtMs - System.currentTimeMillis()
                    val base = SystemClock.elapsedRealtime() + deltaMs
                    rv.setViewVisibility(R.id.widget_chronometer, View.VISIBLE)
                    rv.setInt(R.id.widget_chronometer, "setBackgroundResource", themeStyle.chronoBgRes)
                    rv.setTextColor(
                        R.id.widget_chronometer,
                        ContextCompat.getColor(context, themeStyle.chronoFgColorRes),
                    )
                    rv.setChronometerCountDown(R.id.widget_chronometer, true)
                    rv.setChronometer(R.id.widget_chronometer, base, null, true)
                } else {
                    rv.setViewVisibility(R.id.widget_chronometer, View.GONE)
                    rv.setChronometer(R.id.widget_chronometer, SystemClock.elapsedRealtime(), null, false)
                }

                rv.setProgressBar(R.id.widget_progress, 100, content.progressPercent, false)

                if (content.metricTiles.isNotEmpty()) {
                    rv.setViewVisibility(R.id.widget_metrics_row, View.VISIBLE)
                    rv.setViewVisibility(R.id.widget_status_banner, View.GONE)
                    val tileIds = listOf(
                        Triple(R.id.widget_tile_1, R.id.widget_tile_1_value, R.id.widget_tile_1_label),
                        Triple(R.id.widget_tile_2, R.id.widget_tile_2_value, R.id.widget_tile_2_label),
                        Triple(R.id.widget_tile_3, R.id.widget_tile_3_value, R.id.widget_tile_3_label),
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
                    rv.setViewVisibility(R.id.widget_metrics_row, View.GONE)
                    if (!content.statusBanner.isNullOrBlank()) {
                        rv.setViewVisibility(R.id.widget_status_banner, View.VISIBLE)
                        rv.setTextViewText(R.id.widget_status_banner, content.statusBanner)
                    } else {
                        rv.setViewVisibility(R.id.widget_status_banner, View.GONE)
                    }
                }

                rv.setViewVisibility(R.id.widget_actions_exercise, View.GONE)
                rv.setViewVisibility(R.id.widget_actions_ex_done, View.GONE)
                rv.setViewVisibility(R.id.widget_actions_rest, View.GONE)
                rv.setViewVisibility(R.id.widget_actions_finish, View.GONE)

                val completeAction = content.actions.firstOrNull { it.action == LockScreenWorkoutAction.COMPLETE_SET }
                when {
                    content.isResting -> {
                        rv.setViewVisibility(R.id.widget_actions_rest, View.VISIBLE)
                        rv.setTextViewText(R.id.widget_rest_btn_extend, strings.actionExtend15)
                        rv.setOnClickPendingIntent(
                            R.id.widget_rest_btn_extend,
                            broadcastAction(context, ACTION_EXTEND_15, 201),
                        )

                        val isPaused = restState.isPaused
                        rv.setImageViewResource(
                            R.id.widget_rest_btn_pause_resume,
                            if (isPaused) R.drawable.ic_widget_play_ink else R.drawable.ic_widget_pause,
                        )
                        rv.setOnClickPendingIntent(
                            R.id.widget_rest_btn_pause_resume,
                            broadcastAction(
                                context,
                                if (isPaused) ACTION_RESUME_REST else ACTION_PAUSE_REST,
                                202,
                            ),
                        )

                        rv.setTextViewText(R.id.widget_rest_btn_skip, strings.actionSkipRest)
                        rv.setOnClickPendingIntent(
                            R.id.widget_rest_btn_skip,
                            broadcastAction(context, ACTION_SKIP_REST, 203),
                        )
                    }

                    content.isAllDone -> {
                        rv.setViewVisibility(R.id.widget_actions_finish, View.VISIBLE)
                        rv.setTextViewText(R.id.widget_actions_finish, strings.actionOpenToFinish)
                        rv.setOnClickPendingIntent(R.id.widget_actions_finish, openAppIntent)
                    }

                    completeAction != null -> {
                        rv.setViewVisibility(R.id.widget_actions_exercise, View.VISIBLE)
                        if (content.hasPrevExercise) {
                            rv.setViewVisibility(R.id.widget_ex_btn_prev, View.VISIBLE)
                            rv.setOnClickPendingIntent(
                                R.id.widget_ex_btn_prev,
                                broadcastAction(context, ACTION_PREV_EXERCISE, 101),
                            )
                        } else {
                            rv.setViewVisibility(R.id.widget_ex_btn_prev, View.GONE)
                        }

                        rv.setTextViewText(R.id.widget_ex_btn_complete, completeAction.label)
                        rv.setOnClickPendingIntent(
                            R.id.widget_ex_btn_complete,
                            broadcastAction(context, ACTION_COMPLETE_SET, 102),
                        )

                        if (content.hasNextExercise) {
                            rv.setViewVisibility(R.id.widget_ex_btn_next, View.VISIBLE)
                            rv.setOnClickPendingIntent(
                                R.id.widget_ex_btn_next,
                                broadcastAction(context, ACTION_NEXT_EXERCISE, 103),
                            )
                        } else {
                            rv.setViewVisibility(R.id.widget_ex_btn_next, View.GONE)
                        }

                        rv.setOnClickPendingIntent(
                            R.id.widget_ex_btn_rest,
                            broadcastAction(context, ACTION_START_MANUAL_REST, 104),
                        )
                    }

                    else -> {
                        rv.setViewVisibility(R.id.widget_actions_ex_done, View.VISIBLE)
                        if (content.hasPrevExercise) {
                            rv.setViewVisibility(R.id.widget_done_btn_prev, View.VISIBLE)
                            rv.setOnClickPendingIntent(
                                R.id.widget_done_btn_prev,
                                broadcastAction(context, ACTION_PREV_EXERCISE, 111),
                            )
                        } else {
                            rv.setViewVisibility(R.id.widget_done_btn_prev, View.GONE)
                        }
                        if (content.hasNextExercise) {
                            rv.setTextViewText(R.id.widget_done_btn_next, strings.actionNext)
                            rv.setOnClickPendingIntent(
                                R.id.widget_done_btn_next,
                                broadcastAction(context, ACTION_NEXT_EXERCISE, 112),
                            )
                        } else {
                            rv.setTextViewText(R.id.widget_done_btn_next, strings.actionOpenShort)
                            rv.setOnClickPendingIntent(R.id.widget_done_btn_next, openAppIntent)
                        }
                        rv.setOnClickPendingIntent(
                            R.id.widget_done_btn_rest,
                            broadcastAction(context, ACTION_START_MANUAL_REST, 113),
                        )
                    }
                }
            }

            for (appWidgetId in appWidgetIds) {
                manager.updateAppWidget(appWidgetId, rv)
            }
        }

        private fun broadcastAction(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, ActiveWorkoutWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun openAppPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(RestTimerForegroundService.EXTRA_OPEN_WORKOUT, true)
            }
            return PendingIntent.getActivity(
                context,
                300,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun openRoutinesPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_ROUTINES, true)
            }
            return PendingIntent.getActivity(
                context,
                305,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun themeStyleFor(themeColor: ThemeColor): WidgetThemeStyle = when (themeColor) {
            ThemeColor.COBALT -> WidgetThemeStyle(
                accentColorRes = R.color.notif_accent_cobalt,
                chronoBgRes = R.drawable.bg_notif_chrono_cobalt,
                chronoFgColorRes = R.color.notif_chrono_fg_cobalt,
            )
            ThemeColor.VIBRANT -> WidgetThemeStyle(
                accentColorRes = R.color.notif_accent_vibrant,
                chronoBgRes = R.drawable.bg_notif_chrono_vibrant,
                chronoFgColorRes = R.color.notif_chrono_fg_vibrant,
            )
            ThemeColor.CYAN -> WidgetThemeStyle(
                accentColorRes = R.color.notif_accent_cyan,
                chronoBgRes = R.drawable.bg_notif_chrono_cyan,
                chronoFgColorRes = R.color.notif_chrono_fg_cyan,
            )
            ThemeColor.VIOLET -> WidgetThemeStyle(
                accentColorRes = R.color.notif_accent_violet,
                chronoBgRes = R.drawable.bg_notif_chrono_violet,
                chronoFgColorRes = R.color.notif_chrono_fg_violet,
            )
            ThemeColor.ROSE -> WidgetThemeStyle(
                accentColorRes = R.color.notif_accent_rose,
                chronoBgRes = R.drawable.bg_notif_chrono_rose,
                chronoFgColorRes = R.color.notif_chrono_fg_rose,
            )
        }

        private fun buildNotificationStrings(lCtx: Context): LockScreenNotificationStrings =
            LockScreenNotificationStrings(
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
    }
}
