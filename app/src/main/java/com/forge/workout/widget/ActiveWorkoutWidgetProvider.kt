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
import com.forge.workout.service.buildLockScreenNotificationStrings
import com.forge.workout.service.remoteThemeStyleFor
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
        val appScope = (appCtx as? ForgeApplication)?.container?.appScope
            ?: CoroutineScope(SupervisorJob() + Dispatchers.IO)
        appScope.launch {
            try {
                updateWidgets(appCtx, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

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

        internal val WIDGET_ACTIONS = setOf(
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

        internal suspend fun loadOrderedActiveRoutines(app: ForgeApplication): List<RoutineWithExercises> {
            val all = app.container.routineRepository.getAllWithExercises()
                .filterNot { it.routine.isArchived }
            if (all.isEmpty()) return emptyList()
            val todayIso = LocalDate.now().dayOfWeek.value
            val scheduledToday = all.filter { todayIso in it.routine.scheduledDays }
            val rest = all.filterNot { todayIso in it.routine.scheduledDays }
            return scheduledToday + rest
        }

        internal fun getSavedRoutineIndex(context: Context, size: Int): Int {
            if (size <= 0) return 0
            val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_SELECTED_ROUTINE_INDEX, 0)
            return saved.coerceIn(0, size - 1)
        }

        internal fun saveRoutineIndex(context: Context, index: Int) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_SELECTED_ROUTINE_INDEX, index.coerceAtLeast(0))
                .apply()
        }

        internal fun launchApp(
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
            val themeStyle = remoteThemeStyleFor(settings.themeColor)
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

                val strings = buildLockScreenNotificationStrings(lCtx)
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
                    val deltaMs = (content.chronometerTargetEndsAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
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
            val intent = Intent(context, ActiveWorkoutWidgetActionReceiver::class.java).apply {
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
    }
}
