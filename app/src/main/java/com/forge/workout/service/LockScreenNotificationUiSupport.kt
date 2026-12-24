package com.forge.workout.service

import android.content.Context
import com.forge.workout.R
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.workout.LockScreenNotificationStrings

internal data class RemoteThemeStyle(
    val primaryBtnBgRes: Int,
    val chronoBgRes: Int,
    val chronoFgColorRes: Int,
    val accentColorRes: Int,
)

internal fun remoteThemeStyleFor(themeColor: ThemeColor): RemoteThemeStyle = when (themeColor) {
    ThemeColor.COBALT -> RemoteThemeStyle(
        primaryBtnBgRes = R.drawable.bg_notif_btn_primary_cobalt,
        chronoBgRes = R.drawable.bg_notif_chrono_cobalt,
        chronoFgColorRes = R.color.notif_chrono_fg_cobalt,
        accentColorRes = R.color.notif_accent_cobalt,
    )
    ThemeColor.VIBRANT -> RemoteThemeStyle(
        primaryBtnBgRes = R.drawable.bg_notif_btn_primary_vibrant,
        chronoBgRes = R.drawable.bg_notif_chrono_vibrant,
        chronoFgColorRes = R.color.notif_chrono_fg_vibrant,
        accentColorRes = R.color.notif_accent_vibrant,
    )
    ThemeColor.CYAN -> RemoteThemeStyle(
        primaryBtnBgRes = R.drawable.bg_notif_btn_primary_cyan,
        chronoBgRes = R.drawable.bg_notif_chrono_cyan,
        chronoFgColorRes = R.color.notif_chrono_fg_cyan,
        accentColorRes = R.color.notif_accent_cyan,
    )
    ThemeColor.VIOLET -> RemoteThemeStyle(
        primaryBtnBgRes = R.drawable.bg_notif_btn_primary_violet,
        chronoBgRes = R.drawable.bg_notif_chrono_violet,
        chronoFgColorRes = R.color.notif_chrono_fg_violet,
        accentColorRes = R.color.notif_accent_violet,
    )
    ThemeColor.ROSE -> RemoteThemeStyle(
        primaryBtnBgRes = R.drawable.bg_notif_btn_primary_rose,
        chronoBgRes = R.drawable.bg_notif_chrono_rose,
        chronoFgColorRes = R.color.notif_chrono_fg_rose,
        accentColorRes = R.color.notif_accent_rose,
    )
}

internal fun buildLockScreenNotificationStrings(lCtx: Context): LockScreenNotificationStrings =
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
