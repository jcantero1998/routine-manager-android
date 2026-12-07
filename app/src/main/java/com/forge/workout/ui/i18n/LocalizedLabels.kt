package com.forge.workout.ui.i18n

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.forge.workout.R
import com.forge.workout.domain.mesocycle.MesoWeekProgression
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.BodyPart
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MesoProgressionMode
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.model.ThemeMode
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.stats.BestMetric
import com.forge.workout.domain.templates.BodyZone
import com.forge.workout.domain.templates.BuilderGoal
import com.forge.workout.domain.templates.ExerciseStyle
import com.forge.workout.domain.templates.RoutineTemplateProgram
import com.forge.workout.domain.templates.TemplateLevel
import com.forge.workout.domain.templates.TrainingLocation
import com.forge.workout.domain.timer.CountdownPhase
import com.forge.workout.domain.timer.StandaloneTimersUiState
import com.forge.workout.domain.timer.StopwatchPhase
import com.forge.workout.domain.timer.TabataPhase
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.exercises.ExerciseSortOrder
import com.forge.workout.ui.navigation.BottomTab
import com.forge.workout.ui.navigation.TrainerBottomTab
import com.forge.workout.ui.progress.ProgressRange
import kotlin.math.roundToInt

@Composable
fun AppLanguage.localizedLabel(): String = when (this) {
    AppLanguage.SYSTEM -> stringResource(R.string.lang_system)
    AppLanguage.EN -> stringResource(R.string.lang_en)
    AppLanguage.ES -> stringResource(R.string.lang_es)
}

@Composable
fun ThemeMode.localizedLabel(): String = when (this) {
    ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
    ThemeMode.DARK -> stringResource(R.string.theme_dark)
    ThemeMode.LIGHT -> stringResource(R.string.theme_light)
}

@Composable
fun ThemeColor.localizedLabel(): String = when (this) {
    ThemeColor.COBALT -> stringResource(R.string.theme_color_cobalt)
    ThemeColor.VIBRANT -> stringResource(R.string.theme_color_vibrant)
    ThemeColor.CYAN -> stringResource(R.string.theme_color_cyan)
    ThemeColor.VIOLET -> stringResource(R.string.theme_color_violet)
    ThemeColor.ROSE -> stringResource(R.string.theme_color_rose)
}

@Composable
fun WeightUnit.localizedLabel(): String = when (this) {
    WeightUnit.KG -> stringResource(R.string.weight_unit_kg)
    WeightUnit.LB -> stringResource(R.string.weight_unit_lb)
}

@Composable
fun ExerciseKind.localizedLabel(): String = when (this) {
    ExerciseKind.WEIGHT_REPS -> stringResource(R.string.exercise_kind_weight_reps)
    ExerciseKind.WEIGHT_TIME -> stringResource(R.string.exercise_kind_weight_time)
    ExerciseKind.WEIGHT_REPS_TIME_DISTANCE -> stringResource(R.string.exercise_kind_hybrid)
    ExerciseKind.TIME -> stringResource(R.string.exercise_kind_time)
    ExerciseKind.DISTANCE -> stringResource(R.string.exercise_kind_distance)
    ExerciseKind.BODYWEIGHT_REPS -> stringResource(R.string.exercise_kind_bw_reps)
    ExerciseKind.BODYWEIGHT_TIME -> stringResource(R.string.exercise_kind_bw_time)
    ExerciseKind.ASSISTED_REPS -> stringResource(R.string.exercise_kind_assisted_reps)
    ExerciseKind.TABATA -> stringResource(R.string.exercise_kind_tabata)
    ExerciseKind.EMOM -> stringResource(R.string.exercise_kind_emom)
    ExerciseKind.AMRAP -> stringResource(R.string.exercise_kind_amrap)
    ExerciseKind.ISOMETRIC_HOLD -> stringResource(R.string.exercise_kind_hold)
    ExerciseKind.REST_PAUSE -> stringResource(R.string.exercise_kind_rest_pause)
    ExerciseKind.TEMPO -> stringResource(R.string.exercise_kind_tempo)
}

@Composable
fun ExerciseKind.localizedShortLabel(): String = when (this) {
    ExerciseKind.WEIGHT_REPS -> stringResource(R.string.exercise_kind_weight_reps_short)
    ExerciseKind.WEIGHT_TIME -> stringResource(R.string.exercise_kind_weight_time_short)
    ExerciseKind.WEIGHT_REPS_TIME_DISTANCE -> stringResource(R.string.exercise_kind_hybrid_short)
    ExerciseKind.TIME -> stringResource(R.string.exercise_kind_time_short)
    ExerciseKind.DISTANCE -> stringResource(R.string.exercise_kind_distance_short)
    ExerciseKind.BODYWEIGHT_REPS -> stringResource(R.string.exercise_kind_bw_reps_short)
    ExerciseKind.BODYWEIGHT_TIME -> stringResource(R.string.exercise_kind_bw_time_short)
    ExerciseKind.ASSISTED_REPS -> stringResource(R.string.exercise_kind_assisted_reps_short)
    ExerciseKind.TABATA -> stringResource(R.string.exercise_kind_tabata_short)
    ExerciseKind.EMOM -> stringResource(R.string.exercise_kind_emom_short)
    ExerciseKind.AMRAP -> stringResource(R.string.exercise_kind_amrap_short)
    ExerciseKind.ISOMETRIC_HOLD -> stringResource(R.string.exercise_kind_hold_short)
    ExerciseKind.REST_PAUSE -> stringResource(R.string.exercise_kind_rest_pause_short)
    ExerciseKind.TEMPO -> stringResource(R.string.exercise_kind_tempo_short)
}

@Composable
fun ExerciseKind.localizedDescription(): String = when (this) {
    ExerciseKind.WEIGHT_REPS -> stringResource(R.string.exercise_kind_weight_reps_desc)
    ExerciseKind.WEIGHT_TIME -> stringResource(R.string.exercise_kind_weight_time_desc)
    ExerciseKind.WEIGHT_REPS_TIME_DISTANCE -> stringResource(R.string.exercise_kind_hybrid_desc)
    ExerciseKind.TIME -> stringResource(R.string.exercise_kind_time_desc)
    ExerciseKind.DISTANCE -> stringResource(R.string.exercise_kind_distance_desc)
    ExerciseKind.BODYWEIGHT_REPS -> stringResource(R.string.exercise_kind_bw_reps_desc)
    ExerciseKind.BODYWEIGHT_TIME -> stringResource(R.string.exercise_kind_bw_time_desc)
    ExerciseKind.ASSISTED_REPS -> stringResource(R.string.exercise_kind_assisted_reps_desc)
    ExerciseKind.TABATA -> stringResource(R.string.exercise_kind_tabata_desc)
    ExerciseKind.EMOM -> stringResource(R.string.exercise_kind_emom_desc)
    ExerciseKind.AMRAP -> stringResource(R.string.exercise_kind_amrap_desc)
    ExerciseKind.ISOMETRIC_HOLD -> stringResource(R.string.exercise_kind_hold_desc)
    ExerciseKind.REST_PAUSE -> stringResource(R.string.exercise_kind_rest_pause_desc)
    ExerciseKind.TEMPO -> stringResource(R.string.exercise_kind_tempo_desc)
}

fun MuscleGroup.labelResId(): Int = when (this) {
    MuscleGroup.CHEST -> R.string.muscle_chest
    MuscleGroup.BACK -> R.string.muscle_back
    MuscleGroup.SHOULDERS -> R.string.muscle_shoulders
    MuscleGroup.BICEPS -> R.string.muscle_biceps
    MuscleGroup.TRICEPS -> R.string.muscle_triceps
    MuscleGroup.FOREARMS -> R.string.muscle_forearms
    MuscleGroup.CORE -> R.string.muscle_core
    MuscleGroup.QUADS -> R.string.muscle_quads
    MuscleGroup.HAMSTRINGS -> R.string.muscle_hamstrings
    MuscleGroup.GLUTES -> R.string.muscle_glutes
    MuscleGroup.CALVES -> R.string.muscle_calves
    MuscleGroup.CARDIO -> R.string.muscle_cardio
    MuscleGroup.FULL_BODY -> R.string.muscle_full_body
    MuscleGroup.OTHER -> R.string.muscle_other
    MuscleGroup.UPPER_CHEST -> R.string.muscle_upper_chest
    MuscleGroup.LATS -> R.string.muscle_lats
    MuscleGroup.UPPER_BACK -> R.string.muscle_upper_back
    MuscleGroup.TRAPS -> R.string.muscle_traps
    MuscleGroup.LOWER_BACK -> R.string.muscle_lower_back
    MuscleGroup.FRONT_DELTS -> R.string.muscle_front_delts
    MuscleGroup.SIDE_DELTS -> R.string.muscle_side_delts
    MuscleGroup.REAR_DELTS -> R.string.muscle_rear_delts
    MuscleGroup.ADDUCTORS -> R.string.muscle_adductors
    MuscleGroup.ABDUCTORS -> R.string.muscle_abductors
    MuscleGroup.ABS -> R.string.muscle_abs
    MuscleGroup.OBLIQUES -> R.string.muscle_obliques
}

@Composable
fun MuscleGroup.localizedLabel(): String = stringResource(labelResId())

@Composable
fun Equipment.localizedLabel(): String = when (this) {
    Equipment.BARBELL -> stringResource(R.string.equipment_barbell)
    Equipment.DUMBBELL -> stringResource(R.string.equipment_dumbbell)
    Equipment.MACHINE -> stringResource(R.string.equipment_machine)
    Equipment.SMITH_MACHINE -> stringResource(R.string.equipment_smith)
    Equipment.CABLE -> stringResource(R.string.equipment_cable)
    Equipment.BODYWEIGHT -> stringResource(R.string.equipment_bodyweight)
    Equipment.KETTLEBELL -> stringResource(R.string.equipment_kettlebell)
    Equipment.BAND -> stringResource(R.string.equipment_band)
    Equipment.OTHER -> stringResource(R.string.equipment_other)
}

@Composable
fun WeightCountMode.localizedLabel(): String = when (this) {
    WeightCountMode.TOTAL -> stringResource(R.string.weight_mode_total)
    WeightCountMode.PER_SIDE -> stringResource(R.string.weight_mode_per_side)
}

@Composable
fun SetType.localizedLabel(): String = when (this) {
    SetType.WARMUP -> stringResource(R.string.set_type_warmup)
    SetType.WORKING -> stringResource(R.string.set_type_working)
    SetType.DROPSET -> stringResource(R.string.set_type_dropset)
    SetType.FAILURE -> stringResource(R.string.set_type_failure)
}

@Composable
fun Side.localizedLabel(): String = when (this) {
    Side.BOTH -> stringResource(R.string.side_both)
    Side.LEFT -> stringResource(R.string.side_left)
    Side.RIGHT -> stringResource(R.string.side_right)
}

@Composable
fun BodyPart.localizedLabel(): String = when (this) {
    BodyPart.NECK -> stringResource(R.string.body_part_neck)
    BodyPart.CHEST -> stringResource(R.string.body_part_chest)
    BodyPart.WAIST -> stringResource(R.string.body_part_waist)
    BodyPart.HIPS -> stringResource(R.string.body_part_hips)
    BodyPart.LEFT_ARM -> stringResource(R.string.body_part_left_arm)
    BodyPart.RIGHT_ARM -> stringResource(R.string.body_part_right_arm)
    BodyPart.LEFT_THIGH -> stringResource(R.string.body_part_left_thigh)
    BodyPart.RIGHT_THIGH -> stringResource(R.string.body_part_right_thigh)
    BodyPart.LEFT_CALF -> stringResource(R.string.body_part_left_calf)
    BodyPart.RIGHT_CALF -> stringResource(R.string.body_part_right_calf)
}

@Composable
fun BestMetric.localizedLabel(kind: ExerciseKind? = null): String = when (this) {
    BestMetric.E1RM -> stringResource(R.string.metric_e1rm)
    BestMetric.WEIGHT -> stringResource(R.string.metric_weight)
    BestMetric.REPS -> stringResource(if (kind == ExerciseKind.AMRAP) R.string.metric_rounds else R.string.metric_reps)
    BestMetric.TIME -> stringResource(R.string.metric_time)
    BestMetric.DISTANCE -> stringResource(R.string.metric_distance)
    BestMetric.VOLUME -> stringResource(R.string.metric_volume)
}

@Composable
fun BestMetric.localizedValue(value: Double, unit: WeightUnit, kind: ExerciseKind? = null): String = when (this) {
    BestMetric.E1RM, BestMetric.WEIGHT -> UnitConverter.formatWeight(value, unit)
    BestMetric.VOLUME -> UnitConverter.formatVolume(value, unit)
    BestMetric.REPS -> stringResource(
        if (kind == ExerciseKind.AMRAP) R.string.common_rounds_int else R.string.common_reps_int,
        value.toInt(),
    )
    BestMetric.TIME -> stringResource(R.string.common_seconds_short, value.toInt())
    BestMetric.DISTANCE -> UnitConverter.formatDistanceMeters(value)
}

@Composable
fun ExerciseSortOrder.localizedLabel(): String = when (this) {
    ExerciseSortOrder.ALPHABETICAL -> stringResource(R.string.sort_az)
    ExerciseSortOrder.RECENTLY_USED -> stringResource(R.string.sort_recent)
    ExerciseSortOrder.MOST_USED -> stringResource(R.string.sort_most_used)
}

@Composable
fun ProgressRange.localizedLabel(): String = when (this) {
    ProgressRange.ONE_MONTH -> stringResource(R.string.progress_range_1m)
    ProgressRange.THREE_MONTHS -> stringResource(R.string.progress_range_3m)
    ProgressRange.SIX_MONTHS -> stringResource(R.string.progress_range_6m)
    ProgressRange.ALL -> stringResource(R.string.progress_range_all)
}

@Composable
fun MesoProgressionMode.localizedLabel(unit: WeightUnit): String = when (this) {
    MesoProgressionMode.NONE -> stringResource(R.string.meso_prog_none)
    MesoProgressionMode.PERCENT -> stringResource(R.string.meso_prog_percent)
    MesoProgressionMode.ABSOLUTE -> stringResource(R.string.meso_prog_absolute, unit.symbol)
}

@Composable
fun TemplateLevel.localizedLabel(): String = when (this) {
    TemplateLevel.BEGINNER -> stringResource(R.string.template_level_beginner)
    TemplateLevel.INTERMEDIATE -> stringResource(R.string.template_level_intermediate)
    TemplateLevel.ADVANCED -> stringResource(R.string.template_level_advanced)
}

@Composable
fun TrainingLocation.localizedLabel(): String = when (this) {
    TrainingLocation.GYM -> stringResource(R.string.gen_location_gym)
    TrainingLocation.HOME -> stringResource(R.string.gen_location_home)
}

@Composable
fun ExerciseStyle.localizedLabel(): String = when (this) {
    ExerciseStyle.FREE_WEIGHTS -> stringResource(R.string.gen_style_free_weights)
    ExerciseStyle.MACHINES -> stringResource(R.string.gen_style_machines)
    ExerciseStyle.FUNCTIONAL -> stringResource(R.string.gen_style_functional)
}

@Composable
fun BuilderGoal.localizedLabel(): String = when (this) {
    BuilderGoal.STRENGTH -> stringResource(R.string.gen_goal_strength)
    BuilderGoal.HYPERTROPHY -> stringResource(R.string.gen_goal_hypertrophy)
    BuilderGoal.FAT_LOSS -> stringResource(R.string.gen_goal_fat_loss)
    BuilderGoal.MAINTENANCE -> stringResource(R.string.gen_goal_maintenance)
}

@Composable
fun BuilderGoal.localizedSummary(): String = when (this) {
    BuilderGoal.STRENGTH -> stringResource(R.string.gen_goal_strength_desc)
    BuilderGoal.HYPERTROPHY -> stringResource(R.string.gen_goal_hypertrophy_desc)
    BuilderGoal.FAT_LOSS -> stringResource(R.string.gen_goal_fat_loss_desc)
    BuilderGoal.MAINTENANCE -> stringResource(R.string.gen_goal_maintenance_desc)
}

@Composable
fun BodyZone.localizedLabel(): String = when (this) {
    BodyZone.KNEE -> stringResource(R.string.gen_zone_knee)
    BodyZone.SHOULDER -> stringResource(R.string.gen_zone_shoulder)
    BodyZone.LOWER_BACK -> stringResource(R.string.gen_zone_lower_back)
    BodyZone.ELBOW -> stringResource(R.string.gen_zone_elbow)
    BodyZone.WRIST -> stringResource(R.string.gen_zone_wrist)
}

@Composable
fun BottomTab.localizedLabel(): String = when (this) {
    BottomTab.HOME -> stringResource(R.string.nav_home)
    BottomTab.ROUTINES -> stringResource(R.string.nav_routines)
    BottomTab.EXERCISES -> stringResource(R.string.nav_exercises)
    BottomTab.PROGRESS -> stringResource(R.string.nav_progress)
}

@Composable
fun TrainerBottomTab.localizedLabel(): String = when (this) {
    TrainerBottomTab.CLIENTS -> stringResource(R.string.nav_coach_clients)
    TrainerBottomTab.INVITATIONS -> stringResource(R.string.nav_coach_invitations)
}

@Composable
fun localizedWeekdayShort(isoDay: Int): String = when (isoDay) {
    1 -> stringResource(R.string.weekday_short_mon)
    2 -> stringResource(R.string.weekday_short_tue)
    3 -> stringResource(R.string.weekday_short_wed)
    4 -> stringResource(R.string.weekday_short_thu)
    5 -> stringResource(R.string.weekday_short_fri)
    6 -> stringResource(R.string.weekday_short_sat)
    7 -> stringResource(R.string.weekday_short_sun)
    else -> "?"
}

fun Context.getWeekdayShort(isoDay: Int): String = when (isoDay) {
    1 -> getString(R.string.weekday_short_mon)
    2 -> getString(R.string.weekday_short_tue)
    3 -> getString(R.string.weekday_short_wed)
    4 -> getString(R.string.weekday_short_thu)
    5 -> getString(R.string.weekday_short_fri)
    6 -> getString(R.string.weekday_short_sat)
    7 -> getString(R.string.weekday_short_sun)
    else -> "?"
}

@Composable
fun localizedWeekdaySingle(isoDay: Int): String = when (isoDay) {
    1 -> stringResource(R.string.weekday_single_mon)
    2 -> stringResource(R.string.weekday_single_tue)
    3 -> stringResource(R.string.weekday_single_wed)
    4 -> stringResource(R.string.weekday_single_thu)
    5 -> stringResource(R.string.weekday_single_fri)
    6 -> stringResource(R.string.weekday_single_sat)
    7 -> stringResource(R.string.weekday_single_sun)
    else -> "?"
}

@Composable
fun localizedProgressionLabel(
    prog: MesoWeekProgression,
    unit: WeightUnit,
): String {
    val ovDeloadPrefix = if (prog.deload) stringResource(R.string.meso_prog_deload_prefix) else ""
    return when {
        prog.multiplier != null -> {
            val pct = ((prog.multiplier - 1.0) * 100.0).roundToInt()
            when {
                prog.deload -> stringResource(R.string.meso_prog_deload_pct, (prog.multiplier * 100.0).roundToInt())
                pct > 0 -> "+$pct%"
                pct < 0 -> "$pct%"
                else -> stringResource(R.string.meso_prog_baseline)
            }
        }
        prog.addKg != 0.0 -> {
            val displayAdd = UnitConverter.kgToDisplay(prog.addKg, unit)
            val sign = if (displayAdd > 0) "+" else ""
            "$ovDeloadPrefix$sign${UnitConverter.formatDecimal(displayAdd, 1)} ${unit.symbol}"
        }
        else -> if (prog.deload) {
            stringResource(R.string.meso_prog_deload)
        } else {
            stringResource(R.string.meso_prog_baseline)
        }
    }
}

@Composable
fun localizedActiveTimerSummary(state: StandaloneTimersUiState): String? = when {
    state.stopwatch.phase == StopwatchPhase.RUNNING ||
        state.stopwatch.phase == StopwatchPhase.PREP ||
        state.stopwatch.phase == StopwatchPhase.PAUSED ->
        stringResource(
            R.string.timers_summary_stopwatch,
            UnitConverter.formatDurationMs(state.stopwatch.elapsedMs),
        )
    state.countdown.phase == CountdownPhase.RUNNING ||
        state.countdown.phase == CountdownPhase.PREP ||
        state.countdown.phase == CountdownPhase.PAUSED ->
        stringResource(
            R.string.timers_summary_countdown,
            UnitConverter.formatCountdownSeconds(((state.countdown.remainingMs + 999L) / 1000L).toInt()),
        )
    state.tabata.phase != TabataPhase.IDLE && state.tabata.phase != TabataPhase.DONE ->
        stringResource(
            R.string.timers_summary_tabata,
            state.tabata.currentRound,
            state.tabata.totalRounds,
        )
    else -> null
}

@Composable
fun localizedTemplateName(program: RoutineTemplateProgram): String = when (program.id) {
    "full-body-3" -> stringResource(R.string.tpl_full_body_3_name)
    "strength-5x5" -> stringResource(R.string.tpl_strength_5x5_name)
    "upper-lower-4" -> stringResource(R.string.tpl_upper_lower_4_name)
    "arnold-5" -> stringResource(R.string.tpl_arnold_5_name)
    "ppl-6" -> stringResource(R.string.tpl_ppl_6_name)
    else -> program.name
}

@Composable
fun localizedTemplateDescription(program: RoutineTemplateProgram): String = when (program.id) {
    "full-body-3" -> stringResource(R.string.tpl_full_body_3_desc)
    "strength-5x5" -> stringResource(R.string.tpl_strength_5x5_desc)
    "upper-lower-4" -> stringResource(R.string.tpl_upper_lower_4_desc)
    "arnold-5" -> stringResource(R.string.tpl_arnold_5_desc)
    "ppl-6" -> stringResource(R.string.tpl_ppl_6_desc)
    else -> program.description
}

@Composable
fun localizedPluralsExercises(count: Int): String =
    pluralStringResource(R.plurals.plural_exercises, count, count)

@Composable
fun localizedPluralsSets(count: Int): String =
    pluralStringResource(R.plurals.plural_sets, count, count)

@Composable
fun localizedPluralsEffectiveSets(effectiveSets: Double): String {
    val rounded = kotlin.math.round(effectiveSets * 10.0) / 10.0
    return if (kotlin.math.abs(rounded - rounded.toInt()) < 0.001) {
        localizedPluralsSets(rounded.toInt())
    } else {
        stringResource(R.string.plural_sets_decimal, UnitConverter.formatDecimal(rounded, 1))
    }
}

@Composable
fun localizedPluralsSessions(count: Int): String =
    pluralStringResource(R.plurals.plural_sessions, count, count)

@Composable
fun localizedPluralsActiveDays(count: Int): String =
    pluralStringResource(R.plurals.plural_active_days, count, count)

@Composable
fun localizedPluralsWeeks(count: Int): String =
    pluralStringResource(R.plurals.plural_weeks, count, count)

private val LEADING_SETS_REGEX = Regex("""^(\d+)\s+sets?\b""")

@Composable
fun localizeTargetSummary(summary: String): String {
    if (summary.isBlank()) return summary
    val m = LEADING_SETS_REGEX.find(summary) ?: return summary
    val count = m.groupValues[1].toIntOrNull() ?: return summary
    val localizedSets = localizedPluralsSets(count)
    return localizedSets + summary.substring(m.range.last + 1)
}
