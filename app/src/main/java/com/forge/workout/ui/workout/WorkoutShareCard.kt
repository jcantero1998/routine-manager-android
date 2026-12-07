package com.forge.workout.ui.workout

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.forge.workout.R
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.stats.StatsEngine
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizeTargetSummary
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedPluralsEffectiveSets
import com.forge.workout.ui.i18n.localizedPluralsSets
import com.forge.workout.ui.i18n.localizedValue
import com.forge.workout.ui.theme.ForgeColors
import com.forge.workout.ui.theme.ForgeThemeTokens
import com.forge.workout.ui.theme.forgeColorsFor
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ShareMetricTile(
    val label: String,
    val value: String,
    val supporting: String? = null,
    val accentValue: Boolean = false,
    val supportingPositive: Boolean = true,
)

data class SharePrRow(
    val exerciseName: String,
    val metricLabel: String,
    val valueText: String,
    val improvementText: String,
)

data class ShareMuscleRow(
    val name: String,
    val setsText: String,
    val share: Float,
)

data class ShareSetRow(
    val indexLabel: String,
    val summary: String,
    val effortText: String?,
    val notes: String?,
    val isPr: Boolean,
)

data class ShareExerciseRow(
    val name: String,
    val targetSummary: String?,
    val setsRatio: String,
    val volumeText: String?,
    val hasPr: Boolean,
    val sets: List<ShareSetRow>,
    val noSetsLabel: String,
    val exerciseNotes: String?,
)

data class WorkoutShareCardData(
    val appName: String,
    val dateLabel: String,
    val sessionContext: String,
    val completedTitle: String,
    val routineName: String,
    val metaLine: String?,
    val metrics: List<ShareMetricTile>,
    val prHighlightsLabel: String,
    val prs: List<SharePrRow>,
    val musclesLabel: String,
    val muscles: List<ShareMuscleRow>,
    val exercisesLabel: String,
    val exercises: List<ShareExerciseRow>,
    val sessionNotesLabel: String,
    val sessionNotes: String?,
    val pageFooterFormat: String,
)

fun computeAverageRpe(details: WorkoutSessionWithDetails): Double? {
    val values = details.entries.flatMap { entry ->
        entry.sets
            .filter { it.isCompleted && it.setType.countsForStats }
            .mapNotNull { it.rpe }
    }
    return if (values.isEmpty()) null else values.average()
}

fun buildShareMetrics(
    durationLabel: String,
    durationValue: String,
    setsLabel: String,
    setsValue: String,
    volumeLabel: String,
    volumeValue: String?,
    volumeDeltaText: String?,
    volumeDeltaPositive: Boolean,
    repsLabel: String,
    totalCompletedReps: Int,
    prsLabel: String,
    prCount: Int,
    avgRpeLabel: String,
    avgRpeText: String?,
    prBadgeLabel: String = "PR",
): List<ShareMetricTile> {
    val list = mutableListOf(
        ShareMetricTile(label = durationLabel, value = durationValue),
        ShareMetricTile(label = setsLabel, value = setsValue),
    )
    if (!volumeValue.isNullOrBlank()) {
        list += ShareMetricTile(
            label = volumeLabel,
            value = volumeValue,
            supporting = volumeDeltaText,
            supportingPositive = volumeDeltaPositive,
        )
    } else if (totalCompletedReps > 0) {
        list += ShareMetricTile(label = repsLabel, value = "$totalCompletedReps")
    }

    when {
        prCount > 0 -> list += ShareMetricTile(label = prsLabel, value = "$prCount $prBadgeLabel", accentValue = true)
        !volumeValue.isNullOrBlank() && totalCompletedReps > 0 -> list += ShareMetricTile(label = repsLabel, value = "$totalCompletedReps")
        !avgRpeText.isNullOrBlank() -> list += ShareMetricTile(label = avgRpeLabel, value = avgRpeText)
        else -> Unit
    }
    return list
}

fun formatLoggedSetSummary(
    set: LoggedSet,
    unit: WeightUnit,
    leftCode: String = "L",
    rightCode: String = "R",
    repsUnit: String = "reps",
    secSuffix: String = "s",
    kind: ExerciseKind? = null,
    roundsUnit: String = "rounds",
    assistSuffix: String = "assist",
): String {
    fun fmtWeight(kg: Double): String {
        val base = UnitConverter.formatWeight(kg, unit)
        return if (kind == ExerciseKind.ASSISTED_REPS) "$base $assistSuffix" else base
    }
    if (set.hasSplitSides) {
        val lw = set.weightKg
        val rw = set.resolvedRightWeightKg()
        val lr = set.reps
        val rr = set.resolvedRightReps()
        val base = when {
            lw != null && rw != null && kotlin.math.abs(lw - rw) < 0.05 -> {
                if (lr != null || rr != null) {
                    "${fmtWeight(lw)} × $leftCode${lr ?: "—"} / $rightCode${rr ?: "—"}"
                } else {
                    "$leftCode ${fmtWeight(lw)} · $rightCode ${fmtWeight(rw)}"
                }
            }
            lw == null && rw == null -> {
                if (lr != null || rr != null) {
                    "$leftCode${lr ?: "—"} / $rightCode${rr ?: "—"} $repsUnit"
                } else {
                    ""
                }
            }
            else -> {
                val leftPart = listOfNotNull(
                    lw?.let(::fmtWeight),
                    lr?.toString(),
                ).joinToString(" × ").ifEmpty { "—" }
                val rightPart = listOfNotNull(
                    rw?.let(::fmtWeight),
                    rr?.toString(),
                ).joinToString(" × ").ifEmpty { "—" }
                "$leftCode $leftPart · $rightCode $rightPart"
            }
        }
        val extra = buildList {
            set.timeSeconds?.let { add("$it$secSuffix") }
            set.distanceMeters?.let { add(UnitConverter.formatDistanceMeters(it)) }
        }
        val all = buildList {
            if (base.isNotEmpty()) add(base)
            addAll(extra)
        }
        return if (all.isNotEmpty()) all.joinToString(" · ") else "—"
    }

    if (kind == ExerciseKind.AMRAP) {
        val amrapParts = buildList {
            set.weightKg?.let { add(fmtWeight(it)) }
            set.reps?.let { add("$it $roundsUnit") }
            set.timeSeconds?.let { add(UnitConverter.formatCountdownSeconds(it)) }
        }
        return if (amrapParts.isNotEmpty()) amrapParts.joinToString(" · ") else "—"
    }
    if (kind == ExerciseKind.EMOM || kind == ExerciseKind.TABATA) {
        val timedParts = buildList {
            set.weightKg?.let { add(fmtWeight(it)) }
            if (kind == ExerciseKind.EMOM) {
                set.reps?.let { add("$it $repsUnit") }
            }
            set.timeSeconds?.let { add(UnitConverter.formatCountdownSeconds(it)) }
        }
        if (timedParts.isNotEmpty()) return timedParts.joinToString(" · ")
    }

    val parts = buildList {
        set.weightKg?.let { add(fmtWeight(it)) }
        set.reps?.let { r ->
            if (set.weightKg != null) add("$r") else add("$r $repsUnit")
        }
        set.timeSeconds?.let { add("$it$secSuffix") }
        set.distanceMeters?.let { add(UnitConverter.formatDistanceMeters(it)) }
    }
    return when {
        set.weightKg != null && set.reps != null && set.timeSeconds == null && set.distanceMeters == null ->
            "${fmtWeight(set.weightKg)} × ${set.reps}"
        parts.isNotEmpty() -> parts.joinToString(" · ")
        else -> "—"
    }
}

@Composable
fun rememberWorkoutShareCardData(
    details: WorkoutSessionWithDetails,
    allSessions: List<WorkoutSessionWithDetails>,
    exercisesById: Map<String, Exercise>,
    settings: AppSettings,
    latestBodyweightKg: Double?,
    sessionNotesOverride: String? = null,
    cooldownDurationMsOverride: Long? = null,
    completedTitleOverride: String? = null,
): WorkoutShareCardData {
    val locale = LocalAppLocale.current
    val dateLabel = remember(details.session.startedAt, locale) {
        Instant.ofEpochMilli(details.session.startedAt)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
    }
    val prs = remember(details, allSessions, exercisesById, settings, latestBodyweightKg) {
        StatsEngine.prsAchievedInSession(
            target = details,
            allCompletedSessions = allSessions,
            exercisesById = exercisesById,
            settings = settings,
            latestBodyweightKg = latestBodyweightKg,
        )
    }
    val prSetIds = remember(details, allSessions, exercisesById, settings, latestBodyweightKg) {
        StatsEngine.prSetIdsForSession(
            target = details,
            allCompletedSessions = allSessions,
            exercisesById = exercisesById,
            settings = settings,
            latestBodyweightKg = latestBodyweightKg,
        )
    }
    val prsByExerciseId = remember(prs) { prs.associateBy { it.exerciseId } }
    val totalVolumeKg = remember(details, exercisesById, settings, latestBodyweightKg) {
        StatsEngine.volumeOfSession(details) { entry ->
            StatsEngine.normalizationForEntry(entry, exercisesById, settings, latestBodyweightKg)
        }
    }
    val volumeDelta = remember(details, allSessions, exercisesById, settings, latestBodyweightKg) {
        StatsEngine.previousRoutineVolumeDelta(
            target = details,
            allCompletedSessions = allSessions,
            exercisesById = exercisesById,
            settings = settings,
            latestBodyweightKg = latestBodyweightKg,
        )
    }
    val muscleFocus = remember(details, exercisesById) {
        StatsEngine.muscleFocusForSession(details, exercisesById, limit = 6)
    }
    val totalCompletedReps = remember(details) {
        details.entries.sumOf { entry ->
            entry.sets
                .filter { it.isCompleted && it.setType.countsForStats }
                .sumOf { s ->
                    if (s.hasSplitSides) {
                        (s.reps ?: 0) + (s.resolvedRightReps() ?: 0)
                    } else {
                        s.reps ?: 0
                    }
                }
        }
    }
    val sessionNumberAndWeek = remember(details, allSessions, settings.firstDayOfWeek) {
        val uniqueSessions = (allSessions.map { it.session } + details.session)
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.startedAt }, { it.id }))
        val sessionNumber = (uniqueSessions.indexOfFirst { it.id == details.session.id } + 1)
            .coerceAtLeast(1)
        val zone = ZoneId.systemDefault()
        val firstDay = DayOfWeek.of(settings.firstDayOfWeek.coerceIn(1, 7))
        val targetDate = Instant.ofEpochMilli(details.session.startedAt).atZone(zone).toLocalDate()
        val weekStart = targetDate.with(TemporalAdjusters.previousOrSame(firstDay))
        val weekEnd = weekStart.plusDays(6)
        val weekCount = uniqueSessions.count { s ->
            val d = Instant.ofEpochMilli(s.startedAt).atZone(zone).toLocalDate()
            !d.isBefore(weekStart) && !d.isAfter(weekEnd)
        }
        sessionNumber to weekCount.coerceAtLeast(1)
    }

    val emptyWorkoutLabel = stringResource(R.string.common_empty_workout)
    val routineDisplayName = details.session.routineNameSnapshot.ifBlank { emptyWorkoutLabel }
    val durationFormatted = UnitConverter.formatDurationMs(details.session.netDurationMs())

    val vsLastLabel = stringResource(R.string.summary_vs_last)
    val deltaText = volumeDelta?.let { vd ->
        val sign = if (vd.deltaKg >= 0.0) "+" else "-"
        val formattedDelta = UnitConverter.formatVolume(abs(vd.deltaKg), settings.weightUnit)
        val pctText = if (vd.percentChange >= 0) "+${vd.percentChange}%" else "${vd.percentChange}%"
        "$sign$formattedDelta ($pctText) $vsLastLabel"
    }
    val avgRpe = remember(details) { computeAverageRpe(details) }
    val avgRpeText = avgRpe?.let { UnitConverter.formatDecimal(it, 1) }
    val warmupText = details.session.warmupDurationMs?.takeIf { it > 0L }?.let {
        stringResource(R.string.summary_share_warmup_prefix, UnitConverter.formatDurationMs(it))
    }
    val activeCooldownMs = cooldownDurationMsOverride ?: details.session.cooldownDurationMs ?: 0L
    val cooldownText = activeCooldownMs.takeIf { it > 0L }?.let {
        stringResource(R.string.summary_share_cooldown_prefix, UnitConverter.formatDurationMs(it))
    }
    val avgRpeLabel = stringResource(R.string.summary_share_avg_rpe)
    val metaLine = buildList {
        if (warmupText != null) add(warmupText)
        if (cooldownText != null) add(cooldownText)
        if (prs.isNotEmpty() && avgRpeText != null) add("$avgRpeLabel $avgRpeText")
    }.joinToString(" · ").takeIf { it.isNotBlank() }

    val shareMetrics = buildShareMetrics(
        durationLabel = stringResource(R.string.summary_stat_duration),
        durationValue = durationFormatted,
        setsLabel = stringResource(R.string.summary_stat_sets),
        setsValue = "${details.totalCompletedSets}/${details.totalSets}",
        volumeLabel = stringResource(R.string.summary_stat_volume),
        volumeValue = if (totalVolumeKg > 0.0) UnitConverter.formatVolume(totalVolumeKg, settings.weightUnit) else null,
        volumeDeltaText = deltaText,
        volumeDeltaPositive = (volumeDelta?.deltaKg ?: 0.0) >= 0.0,
        repsLabel = stringResource(R.string.summary_stat_reps),
        totalCompletedReps = totalCompletedReps,
        prsLabel = stringResource(R.string.summary_stat_prs),
        prCount = prs.size,
        avgRpeLabel = avgRpeLabel,
        avgRpeText = avgRpeText,
        prBadgeLabel = stringResource(R.string.common_pr_badge),
    )

    val firstPrLabel = stringResource(R.string.summary_first_pr_label)
    val prRows = prs.map { pr ->
        val improvement = pr.previousValue?.let { prev ->
            val diff = (pr.value - prev).coerceAtLeast(0.0)
            if (diff > 0.0) "+${pr.metric.localizedValue(diff, settings.weightUnit)}" else null
        } ?: firstPrLabel
        SharePrRow(
            exerciseName = pr.exerciseName,
            metricLabel = pr.metric.localizedLabel(),
            valueText = pr.metric.localizedValue(pr.value, settings.weightUnit),
            improvementText = improvement,
        )
    }

    val noSetsLabel = stringResource(R.string.summary_no_sets_completed)
    val leftCode = stringResource(R.string.workout_side_left_short)
    val rightCode = stringResource(R.string.workout_side_right_short)
    val repsUnit = stringResource(R.string.common_reps_short)
    val roundsUnit = stringResource(R.string.workout_amrap_rounds_unit)
    val assistSuffix = stringResource(R.string.modality_assistance_short)
    val resources = androidx.compose.ui.platform.LocalResources.current
    val exerciseRows = details.entries.map { entryWithSets ->
        val completedSets = entryWithSets.sets.filter { it.isCompleted }
        val norm = StatsEngine.normalizationForEntry(entryWithSets, exercisesById, settings, latestBodyweightKg)
        val entryVol = StatsEngine.volumeOfEntry(entryWithSets, norm)
        val targetRaw = entryWithSets.entry.targetSummarySnapshot
        val targetLocalized = localizeTargetSummary(targetRaw).takeIf { it.isNotBlank() }
        ShareExerciseRow(
            name = entryWithSets.entry.exerciseNameSnapshot,
            targetSummary = targetLocalized,
            setsRatio = "${completedSets.size}/${entryWithSets.sets.size}",
            volumeText = if (entryVol > 0.0) UnitConverter.formatVolume(entryVol, settings.weightUnit) else null,
            hasPr = prsByExerciseId[entryWithSets.entry.exerciseId] != null,
            sets = entryWithSets.sets.mapIndexedNotNull { idx, set ->
                if (!set.isCompleted) return@mapIndexedNotNull null
                val tagPrefix = if (set.setType != SetType.WORKING) "${set.setType.shortCode} · " else ""
                val effort = buildList {
                    set.rpe?.let { add(resources.getString(R.string.common_rpe_value, it.toString())) }
                    set.rir?.let { add(resources.getString(R.string.common_rir_value, it.toString())) }
                }.joinToString(" · ").takeIf { it.isNotBlank() }
                ShareSetRow(
                    indexLabel = "#${idx + 1}",
                    summary = "$tagPrefix${
                        formatLoggedSetSummary(
                            set = set,
                            unit = settings.weightUnit,
                            leftCode = leftCode,
                            rightCode = rightCode,
                            repsUnit = repsUnit,
                            kind = entryWithSets.entry.effectiveKind,
                            roundsUnit = roundsUnit,
                            assistSuffix = assistSuffix,
                        )
                    }",
                    effortText = effort,
                    notes = set.notes.trim().takeIf { it.isNotBlank() },
                    isPr = set.id in prSetIds,
                )
            },
            noSetsLabel = noSetsLabel,
            exerciseNotes = entryWithSets.entry.notes.trim().takeIf { it.isNotBlank() },
        )
    }

    return WorkoutShareCardData(
        appName = stringResource(R.string.app_name),
        dateLabel = dateLabel,
        sessionContext = stringResource(
            R.string.summary_session_context,
            sessionNumberAndWeek.first,
            sessionNumberAndWeek.second,
        ),
        completedTitle = completedTitleOverride ?: stringResource(R.string.summary_complete_badge),
        routineName = routineDisplayName,
        metaLine = metaLine,
        metrics = shareMetrics,
        prHighlightsLabel = stringResource(R.string.summary_share_pr_highlights),
        prs = prRows,
        musclesLabel = stringResource(R.string.summary_muscles_header),
        muscles = muscleFocus.map { mf ->
            ShareMuscleRow(
                name = mf.muscle.localizedLabel(),
                setsText = localizedPluralsEffectiveSets(mf.effectiveSets),
                share = mf.share,
            )
        },
        exercisesLabel = stringResource(R.string.summary_completed_header, details.entries.size),
        exercises = exerciseRows,
        sessionNotesLabel = stringResource(R.string.summary_share_session_notes),
        sessionNotes = (sessionNotesOverride ?: details.session.notes).trim().takeIf { it.isNotBlank() },
        pageFooterFormat = stringResource(R.string.summary_share_page_footer),
    )
}

object WorkoutShareCardRenderer {
    const val WIDTH = 1080
    private const val MIN_HEIGHT = 1350
    private const val MAX_HEIGHT = 4200
    private const val PDF_WIDTH = 595
    private const val PDF_HEIGHT = 842

    fun renderBitmap(
        context: Context,
        data: WorkoutShareCardData,
        colors: ForgeColors,
        darkMode: Boolean,
    ): Bitmap {
        val padX = 68f
        val contentW = WIDTH - padX * 2f

        val boldTf = Typeface.create("sans-serif", Typeface.BOLD)
        val semiTf = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val regTf = Typeface.create("sans-serif", Typeface.NORMAL)

        val exNotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 23f
            typeface = regTf
        }
        val sessionNotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 25f
            typeface = regTf
        }

        // First pass: measure exact dynamic height cleanly
        val measuredHeight = measureBitmapHeight(data, contentW, exNotePaint, sessionNotePaint)
            .coerceIn(MIN_HEIGHT, MAX_HEIGHT)

        val bitmap = Bitmap.createBitmap(WIDTH, measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val canvasInt = colors.canvas.toArgb()
        val surfaceInt = colors.surfaceSubtle.toArgb()
        val hairlineInt = colors.hairline.toArgb()
        val inkPrimaryInt = colors.inkPrimary.toArgb()
        val inkSecondaryInt = colors.inkSecondary.toArgb()
        val inkMutedInt = colors.inkMuted.toArgb()
        val accentInt = colors.accent.toArgb()
        val accentTintInt = colors.accentTint.toArgb()
        val onAccentTintInt = colors.onAccentTint.toArgb()

        exNotePaint.color = inkSecondaryInt
        sessionNotePaint.color = inkPrimaryInt

        canvas.drawColor(canvasInt)
        val glowAlpha = if (darkMode) 0x26 else 0x16
        val glowCenter = (accentInt and 0x00FFFFFF) or (glowAlpha shl 24)
        val glowEdge = accentInt and 0x00FFFFFF
        canvas.drawRect(
            0f,
            0f,
            WIDTH.toFloat(),
            HEIGHT_GLOW_CAP(measuredHeight),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(WIDTH * 0.88f, 110f, 640f, glowCenter, glowEdge, Shader.TileMode.CLAMP)
            },
        )

        val contentRight = WIDTH - padX
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hairlineInt; strokeWidth = 2f }
        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceInt }
        val accentBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentTintInt }

        // 1. Top Bar
        var topIconRight = padX
        ContextCompat.getDrawable(context, R.drawable.ic_brand_dumbbell)?.mutate()?.let { d ->
            d.setTint(accentInt)
            val iconSize = 40
            d.setBounds(padX.toInt(), 70, padX.toInt() + iconSize, 70 + iconSize)
            d.draw(canvas)
            topIconRight = padX + iconSize + 14f
        }
        canvas.drawText(
            data.appName.uppercase(),
            topIconRight,
            98f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkSecondaryInt; textSize = 23f; typeface = semiTf; letterSpacing = 0.08f
            },
        )
        canvas.drawText(
            data.dateLabel.uppercase(),
            contentRight,
            98f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkMutedInt; textSize = 22f; typeface = semiTf; letterSpacing = 0.06f; textAlign = Paint.Align.RIGHT
            },
        )

        // 2. Hero Title Block
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onAccentTintInt; textSize = 21f; typeface = boldTf; letterSpacing = 0.06f
        }
        val badgeStr = data.sessionContext.uppercase()
        val badgeW = badgePaint.measureText(badgeStr)
        canvas.drawRoundRect(
            RectF(padX, 158f, (padX + badgeW + 40f).coerceAtMost(contentRight), 206f),
            24f,
            24f,
            accentBgPaint,
        )
        canvas.drawText(badgeStr, padX + 20f, 190f, badgePaint)

        val titleSize = if (data.routineName.length > 20) 52f else 64f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimaryInt; textSize = titleSize; typeface = boldTf; letterSpacing = -0.02f
        }
        canvas.drawText(
            TextUtils.ellipsize(data.routineName, titlePaint, contentW, TextUtils.TruncateAt.END).toString(),
            padX,
            278f,
            titlePaint,
        )
        canvas.drawText(
            data.completedTitle,
            padX,
            322f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkSecondaryInt; textSize = 28f; typeface = semiTf
            },
        )

        var y = 354f
        if (!data.metaLine.isNullOrBlank()) {
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkMutedInt; textSize = 22f; typeface = semiTf
            }
            canvas.drawText(
                TextUtils.ellipsize(data.metaLine, metaPaint, contentW, TextUtils.TruncateAt.END).toString(),
                padX,
                y,
                metaPaint,
            )
            y += 28f
        } else {
            y += 12f
        }

        // 3. KPI Metric Grid Card
        val metricRows = ceil(data.metrics.size / 2.0).toInt().coerceAtLeast(1)
        val kpiCardHeight = metricRows * 140f + 16f
        val kpiTop = y
        val kpiBottom = kpiTop + kpiCardHeight
        canvas.drawRoundRect(RectF(padX, kpiTop, contentRight, kpiBottom), 32f, 32f, cardBgPaint)
        if (metricRows > 1) {
            canvas.drawLine(padX + 34f, kpiTop + 148f, contentRight - 34f, kpiTop + 148f, linePaint)
        }

        val kpiLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMutedInt; textSize = 20f; typeface = boldTf; letterSpacing = 0.08f
        }
        val kpiValPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 46f; typeface = boldTf; fontFeatureSettings = "tnum"
        }
        val kpiSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 20f; typeface = semiTf
        }
        val col1X = padX + 36f
        val col2X = padX + contentW * 0.52f

        data.metrics.forEachIndexed { idx, tile ->
            val r = idx / 2
            val cIdx = idx % 2
            val tx = if (cIdx == 0) col1X else col2X
            val baseRowY = kpiTop + 46f + r * 144f
            canvas.drawText(tile.label, tx, baseRowY, kpiLabelPaint)
            kpiValPaint.color = if (tile.accentValue) accentInt else inkPrimaryInt
            canvas.drawText(tile.value, tx, baseRowY + 54f, kpiValPaint)
            if (!tile.supporting.isNullOrBlank()) {
                kpiSubPaint.color = if (tile.supportingPositive) accentInt else inkSecondaryInt
                canvas.drawText(
                    TextUtils.ellipsize(tile.supporting, kpiSubPaint, contentW * 0.44f, TextUtils.TruncateAt.END).toString(),
                    tx,
                    baseRowY + 84f,
                    kpiSubPaint,
                )
            }
        }
        y = kpiBottom + 42f

        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMutedInt; textSize = 21f; typeface = boldTf; letterSpacing = 0.08f
        }

        // 4. Personal Records Block
        if (data.prs.isNotEmpty()) {
            canvas.drawText(data.prHighlightsLabel.uppercase(), padX, y, sectionPaint)
            y += 22f
            val prGap = 16f
            val prColW = (contentW - prGap) / 2f
            val prExPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 24f; typeface = semiTf }
            val prValPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt; textSize = 26f; typeface = boldTf; fontFeatureSettings = "tnum" }
            val prMetaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 20f; typeface = regTf }

            data.prs.chunked(2).forEach { pair ->
                pair.forEachIndexed { col, pr ->
                    val px = padX + col * (prColW + prGap)
                    val box = RectF(px, y, px + prColW, y + 104f)
                    canvas.drawRoundRect(box, 20f, 20f, accentBgPaint)
                    canvas.drawText(
                        TextUtils.ellipsize(pr.exerciseName, prExPaint, prColW - 28f, TextUtils.TruncateAt.END).toString(),
                        px + 16f,
                        y + 34f,
                        prExPaint,
                    )
                    canvas.drawText(pr.valueText, px + 16f, y + 66f, prValPaint)
                    canvas.drawText(
                        TextUtils.ellipsize("${pr.metricLabel} · ${pr.improvementText}", prMetaPaint, prColW - 28f, TextUtils.TruncateAt.END).toString(),
                        px + 16f,
                        y + 92f,
                        prMetaPaint,
                    )
                }
                y += 120f
            }
            y += 24f
        }

        // 5. Muscles Worked Block (2-column grid)
        if (data.muscles.isNotEmpty()) {
            canvas.drawText(data.musclesLabel.uppercase(), padX, y, sectionPaint)
            y += 28f
            val gap = 28f
            val colW = (contentW - gap) / 2f
            val mNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 24f; typeface = semiTf }
            val mSetPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 21f; typeface = regTf; textAlign = Paint.Align.RIGHT }
            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hairlineInt }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt }

            data.muscles.chunked(2).forEach { pair ->
                pair.forEachIndexed { col, m ->
                    val mx = padX + col * (colW + gap)
                    val setsW = mSetPaint.measureText(m.setsText)
                    val mName = TextUtils.ellipsize(m.name, mNamePaint, (colW - setsW - 10f).coerceAtLeast(40f), TextUtils.TruncateAt.END).toString()
                    canvas.drawText(mName, mx, y + 8f, mNamePaint)
                    canvas.drawText(m.setsText, mx + colW, y + 8f, mSetPaint)
                    val barY = y + 20f
                    canvas.drawRoundRect(RectF(mx, barY, mx + colW, barY + 8f), 4f, 4f, trackPaint)
                    canvas.drawRoundRect(RectF(mx, barY, mx + colW * m.share.coerceIn(0.10f, 1f), barY + 8f), 4f, 4f, fillPaint)
                }
                y += 54f
            }
            y += 28f
        }

        // 6. Full Exercise-by-Exercise Breakdown
        val footerLimitY = measuredHeight - 86f
        if (data.exercises.isNotEmpty() && y + 60f < footerLimitY) {
            canvas.drawText(data.exercisesLabel.uppercase(), padX, y, sectionPaint)
            y += 30f

            val exTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 28f; typeface = boldTf }
            val exRightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 24f; typeface = semiTf; textAlign = Paint.Align.RIGHT; fontFeatureSettings = "tnum" }
            val exTargetPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 21f; typeface = regTf }
            val setLeftPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 24f; typeface = regTf; fontFeatureSettings = "tnum" }
            val setRightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 22f; typeface = regTf; textAlign = Paint.Align.RIGHT }
            val prPillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt; textSize = 18f; typeface = boldTf }
            val mutedNotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 22f; typeface = regTf }

            for (idx in data.exercises.indices) {
                val ex = data.exercises[idx]
                if (y + 80f > footerLimitY) break

                val rightSummary = if (!ex.volumeText.isNullOrBlank()) "${ex.volumeText} · ${ex.setsRatio}" else ex.setsRatio
                val rightW = exRightPaint.measureText(rightSummary)
                val prW = if (ex.hasPr) 58f else 0f
                val maxNameW = (contentW - rightW - prW - 24f).coerceAtLeast(160f)
                val nameStr = TextUtils.ellipsize(ex.name, exTitlePaint, maxNameW, TextUtils.TruncateAt.END).toString()
                val titleBaseline = y + 26f
                canvas.drawText(nameStr, padX, titleBaseline, exTitlePaint)
                if (ex.hasPr) {
                    val prLeft = padX + exTitlePaint.measureText(nameStr) + 12f
                    canvas.drawRoundRect(RectF(prLeft, titleBaseline - 22f, prLeft + 48f, titleBaseline + 6f), 9f, 9f, accentBgPaint)
                    canvas.drawText("PR", prLeft + 10f, titleBaseline - 2f, prPillPaint)
                }
                canvas.drawText(rightSummary, contentRight, titleBaseline, exRightPaint)
                y += 40f

                if (!ex.targetSummary.isNullOrBlank() && y + 28f < footerLimitY) {
                    canvas.drawText(
                        TextUtils.ellipsize(ex.targetSummary, exTargetPaint, contentW, TextUtils.TruncateAt.END).toString(),
                        padX,
                        y + 18f,
                        exTargetPaint,
                    )
                    y += 28f
                }

                if (ex.sets.isEmpty()) {
                    if (y + 30f < footerLimitY) {
                        canvas.drawText(ex.noSetsLabel, padX + 12f, y + 22f, mutedNotePaint)
                        y += 32f
                    }
                } else {
                    for (set in ex.sets) {
                        if (y + 34f > footerLimitY) break
                        val setBaseline = y + 24f
                        val leftStr = "${set.indexLabel}   ${set.summary}"
                        val rightParts = listOfNotNull(set.effortText, if (set.isPr) "PR" else null).joinToString(" · ")
                        canvas.drawText(
                            TextUtils.ellipsize(leftStr, setLeftPaint, contentW * 0.64f, TextUtils.TruncateAt.END).toString(),
                            padX + 12f,
                            setBaseline,
                            setLeftPaint,
                        )
                        if (rightParts.isNotEmpty()) {
                            setRightPaint.color = if (set.isPr) accentInt else inkSecondaryInt
                            canvas.drawText(rightParts, contentRight, setBaseline, setRightPaint)
                        }
                        y += 34f
                        if (!set.notes.isNullOrBlank() && y + 26f < footerLimitY) {
                            canvas.drawText(
                                TextUtils.ellipsize("\"${set.notes}\"", exTargetPaint, contentW - 24f, TextUtils.TruncateAt.END).toString(),
                                padX + 24f,
                                y + 16f,
                                exTargetPaint,
                            )
                            y += 26f
                        }
                    }
                }

                if (!ex.exerciseNotes.isNullOrBlank() && y + 40f < footerLimitY) {
                    val sl = StaticLayout.Builder.obtain(ex.exerciseNotes, 0, ex.exerciseNotes.length, exNotePaint, contentW.toInt() - 12)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setMaxLines(3)
                        .setEllipsize(TextUtils.TruncateAt.END)
                        .build()
                    if (y + sl.height + 10f < footerLimitY) {
                        canvas.save()
                        canvas.translate(padX + 12f, y + 6f)
                        sl.draw(canvas)
                        canvas.restore()
                        y += sl.height + 12f
                    }
                }

                y += 14f
                if (idx < data.exercises.lastIndex && y + 16f < footerLimitY) {
                    canvas.drawLine(padX, y, contentRight, y, linePaint)
                    y += 16f
                }
            }
        }

        // 7. Session Notes block
        if (!data.sessionNotes.isNullOrBlank() && y + 80f < footerLimitY) {
            y += 12f
            canvas.drawText(data.sessionNotesLabel.uppercase(), padX, y, sectionPaint)
            y += 16f
            val sl = StaticLayout.Builder.obtain(data.sessionNotes, 0, data.sessionNotes.length, sessionNotePaint, (contentW - 48f).toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(6)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            val noteBoxH = sl.height + 36f
            if (y + noteBoxH < footerLimitY) {
                canvas.drawRoundRect(RectF(padX, y, contentRight, y + noteBoxH), 20f, 20f, cardBgPaint)
                canvas.save()
                canvas.translate(padX + 24f, y + 18f)
                sl.draw(canvas)
                canvas.restore()
            }
        }

        // 8. Footer
        val footerLineY = measuredHeight - 72f
        canvas.drawLine(padX, footerLineY, contentRight, footerLineY, linePaint)
        canvas.drawText(
            data.appName,
            padX,
            measuredHeight - 30f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 22f; typeface = semiTf },
        )
        canvas.drawCircle(contentRight - 8f, measuredHeight - 37f, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt })

        return bitmap
    }

    private fun HEIGHT_GLOW_CAP(measuredHeight: Int): Float = measuredHeight.coerceAtMost(900).toFloat()

    private fun measureBitmapHeight(
        data: WorkoutShareCardData,
        contentW: Float,
        exNotePaint: TextPaint,
        sessionNotePaint: TextPaint,
    ): Int {
        var h = 366f
        if (!data.metaLine.isNullOrBlank()) h += 28f
        val metricRows = ceil(data.metrics.size / 2.0).toInt().coerceAtLeast(1)
        h += metricRows * 140f + 16f + 42f
        if (data.prs.isNotEmpty()) {
            val prRows = ceil(data.prs.size / 2.0).toInt()
            h += 22f + prRows * 120f + 24f
        }
        if (data.muscles.isNotEmpty()) {
            val mRows = ceil(data.muscles.size / 2.0).toInt()
            h += 28f + mRows * 54f + 28f
        }
        if (data.exercises.isNotEmpty()) {
            h += 30f
            data.exercises.forEachIndexed { idx, ex ->
                h += 40f
                if (!ex.targetSummary.isNullOrBlank()) h += 28f
                if (ex.sets.isEmpty()) {
                    h += 32f
                } else {
                    ex.sets.forEach { set ->
                        h += 34f
                        if (!set.notes.isNullOrBlank()) h += 26f
                    }
                }
                if (!ex.exerciseNotes.isNullOrBlank()) {
                    val sl = StaticLayout.Builder.obtain(ex.exerciseNotes, 0, ex.exerciseNotes.length, exNotePaint, contentW.toInt() - 12)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setMaxLines(3)
                        .setEllipsize(TextUtils.TruncateAt.END)
                        .build()
                    h += sl.height + 12f
                }
                h += 14f
                if (idx < data.exercises.lastIndex) h += 16f
            }
        }
        if (!data.sessionNotes.isNullOrBlank()) {
            val sl = StaticLayout.Builder.obtain(data.sessionNotes, 0, data.sessionNotes.length, sessionNotePaint, (contentW - 48f).toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(6)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            h += 28f + sl.height + 44f
        }
        h += 96f
        return ceil(h).toInt()
    }

    fun savePngToShareCache(context: Context, bitmap: Bitmap): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "workout-summary.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.flush()
        }
        return file
    }

    fun savePdfToShareCache(
        context: Context,
        data: WorkoutShareCardData,
        themeColor: ThemeColor,
    ): File {
        val colors = forgeColorsFor(darkTheme = false, themeColor = themeColor)
        val inkPrimaryInt = colors.inkPrimary.toArgb()
        val inkSecondaryInt = colors.inkSecondary.toArgb()
        val inkMutedInt = colors.inkMuted.toArgb()
        val accentInt = colors.accent.toArgb()
        val accentTintInt = colors.accentTint.toArgb()
        val onAccentTintInt = colors.onAccentTint.toArgb()
        val surfaceInt = colors.surfaceSubtle.toArgb()
        val hairlineInt = colors.hairline.toArgb()

        val boldTf = Typeface.create("sans-serif", Typeface.BOLD)
        val semiTf = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val regTf = Typeface.create("sans-serif", Typeface.NORMAL)

        val padX = 36f
        val contentRight = PDF_WIDTH - padX
        val contentW = contentRight - padX
        val pageBottomLimit = PDF_HEIGHT - 48f

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hairlineInt; strokeWidth = 0.9f }
        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceInt }
        val accentBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentTintInt }
        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMutedInt; textSize = 9.5f; typeface = boldTf; letterSpacing = 0.08f
        }

        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PDF_WIDTH, PDF_HEIGHT, pageNum).create())
        var canvas = page.canvas
        canvas.drawColor(AndroidColor.WHITE)

        fun drawFooter(targetCanvas: Canvas, pNum: Int) {
            val fy = PDF_HEIGHT - 28f
            targetCanvas.drawLine(padX, fy - 12f, contentRight, fy - 12f, linePaint)
            targetCanvas.drawText(
                data.appName,
                padX,
                fy,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 9f; typeface = semiTf },
            )
            val footerRight = try {
                String.format(data.pageFooterFormat, pNum)
            } catch (_: Throwable) {
                "Page $pNum"
            }
            targetCanvas.drawText(
                footerRight,
                contentRight,
                fy,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = inkMutedInt; textSize = 9f; typeface = semiTf; textAlign = Paint.Align.RIGHT
                },
            )
        }

        fun nextPage(): Float {
            drawFooter(canvas, pageNum)
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PDF_WIDTH, PDF_HEIGHT, pageNum).create())
            canvas = page.canvas
            canvas.drawColor(AndroidColor.WHITE)
            // Slim running header on continuation pages
            canvas.drawText(
                "${data.routineName} · ${data.dateLabel}",
                padX,
                34f,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 9.5f; typeface = semiTf },
            )
            canvas.drawText(
                data.appName.uppercase(),
                contentRight,
                34f,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentInt; textSize = 9f; typeface = boldTf; textAlign = Paint.Align.RIGHT
                },
            )
            canvas.drawLine(padX, 42f, contentRight, 42f, linePaint)
            return 64f
        }

        // Page 1 Header
        var topIconRight = padX
        ContextCompat.getDrawable(context, R.drawable.ic_brand_dumbbell)?.mutate()?.let { d ->
            d.setTint(accentInt)
            d.setBounds(padX.toInt(), 32, padX.toInt() + 18, 50)
            d.draw(canvas)
            topIconRight = padX + 24f
        }
        canvas.drawText(
            data.appName.uppercase(),
            topIconRight,
            45f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 10f; typeface = boldTf; letterSpacing = 0.08f },
        )
        canvas.drawText(
            data.dateLabel.uppercase(),
            contentRight,
            45f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 10f; typeface = semiTf; textAlign = Paint.Align.RIGHT },
        )

        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = onAccentTintInt; textSize = 9.5f; typeface = boldTf }
        val badgeStr = data.sessionContext.uppercase()
        val badgeW = badgePaint.measureText(badgeStr)
        canvas.drawRoundRect(RectF(padX, 68f, (padX + badgeW + 18f).coerceAtMost(contentRight), 88f), 10f, 10f, accentBgPaint)
        canvas.drawText(badgeStr, padX + 9f, 81f, badgePaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimaryInt; textSize = 24f; typeface = boldTf
        }
        canvas.drawText(
            TextUtils.ellipsize(data.routineName, titlePaint, contentW, TextUtils.TruncateAt.END).toString(),
            padX,
            116f,
            titlePaint,
        )
        canvas.drawText(
            data.completedTitle,
            padX,
            134f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 12f; typeface = semiTf },
        )

        var y = 148f
        if (!data.metaLine.isNullOrBlank()) {
            canvas.drawText(
                data.metaLine,
                padX,
                y,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 10f; typeface = regTf },
            )
            y += 14f
        } else {
            y += 4f
        }

        // KPI Box
        val metricRows = ceil(data.metrics.size / 2.0).toInt().coerceAtLeast(1)
        val kpiH = metricRows * 60f + 8f
        canvas.drawRoundRect(RectF(padX, y, contentRight, y + kpiH), 14f, 14f, cardBgPaint)
        if (metricRows > 1) {
            canvas.drawLine(padX + 16f, y + 63f, contentRight - 16f, y + 63f, linePaint)
        }
        val kLabelP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 8.5f; typeface = boldTf; letterSpacing = 0.06f }
        val kValP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 19f; typeface = boldTf; fontFeatureSettings = "tnum" }
        val kSubP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; typeface = semiTf }
        val c1X = padX + 16f
        val c2X = padX + contentW * 0.52f
        data.metrics.forEachIndexed { idx, tile ->
            val r = idx / 2
            val cx = if (idx % 2 == 0) c1X else c2X
            val ry = y + 20f + r * 62f
            canvas.drawText(tile.label, cx, ry, kLabelP)
            kValP.color = if (tile.accentValue) accentInt else inkPrimaryInt
            canvas.drawText(tile.value, cx, ry + 22f, kValP)
            if (!tile.supporting.isNullOrBlank()) {
                kSubP.color = if (tile.supportingPositive) accentInt else inkSecondaryInt
                canvas.drawText(tile.supporting, cx, ry + 34f, kSubP)
            }
        }
        y += kpiH + 22f

        // PR Highlights
        if (data.prs.isNotEmpty()) {
            if (y + 70f > pageBottomLimit) y = nextPage()
            canvas.drawText(data.prHighlightsLabel.uppercase(), padX, y, sectionPaint)
            y += 10f
            val prGap = 8f
            val prColW = (contentW - prGap) / 2f
            val prExP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 10.5f; typeface = semiTf }
            val prValP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt; textSize = 12f; typeface = boldTf }
            val prSubP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 9f; typeface = regTf }
            data.prs.chunked(2).forEach { pair ->
                if (y + 52f > pageBottomLimit) y = nextPage()
                pair.forEachIndexed { col, pr ->
                    val px = padX + col * (prColW + prGap)
                    canvas.drawRoundRect(RectF(px, y, px + prColW, y + 46f), 9f, 9f, accentBgPaint)
                    canvas.drawText(
                        TextUtils.ellipsize(pr.exerciseName, prExP, prColW - 14f, TextUtils.TruncateAt.END).toString(),
                        px + 8f,
                        y + 15f,
                        prExP,
                    )
                    canvas.drawText(pr.valueText, px + 8f, y + 30f, prValP)
                    canvas.drawText("${pr.metricLabel} · ${pr.improvementText}", px + 8f, y + 41f, prSubP)
                }
                y += 52f
            }
            y += 14f
        }

        // Muscles Worked
        if (data.muscles.isNotEmpty()) {
            if (y + 50f > pageBottomLimit) y = nextPage()
            canvas.drawText(data.musclesLabel.uppercase(), padX, y, sectionPaint)
            y += 14f
            val gap = 14f
            val colW = (contentW - gap) / 2f
            val mNameP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 10.5f; typeface = semiTf }
            val mSetP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 9.5f; typeface = regTf; textAlign = Paint.Align.RIGHT }
            val trackP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hairlineInt }
            val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt }
            data.muscles.chunked(2).forEach { pair ->
                if (y + 28f > pageBottomLimit) y = nextPage()
                pair.forEachIndexed { col, m ->
                    val mx = padX + col * (colW + gap)
                    canvas.drawText(m.name, mx, y + 4f, mNameP)
                    canvas.drawText(m.setsText, mx + colW, y + 4f, mSetP)
                    canvas.drawRoundRect(RectF(mx, y + 9f, mx + colW, y + 13f), 2f, 2f, trackP)
                    canvas.drawRoundRect(RectF(mx, y + 9f, mx + colW * m.share.coerceIn(0.10f, 1f), y + 13f), 2f, 2f, fillP)
                }
                y += 26f
            }
            y += 14f
        }

        // All Exercises (paginated safely)
        if (data.exercises.isNotEmpty()) {
            if (y + 44f > pageBottomLimit) y = nextPage()
            canvas.drawText(data.exercisesLabel.uppercase(), padX, y, sectionPaint)
            y += 16f

            val exTitleP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 12.5f; typeface = boldTf }
            val exRightP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 11f; typeface = semiTf; textAlign = Paint.Align.RIGHT; fontFeatureSettings = "tnum" }
            val exSubP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 9.5f; typeface = regTf }
            val setLeftP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 10.5f; typeface = regTf; fontFeatureSettings = "tnum" }
            val setRightP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 10f; typeface = regTf; textAlign = Paint.Align.RIGHT }
            val prP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt; textSize = 8.5f; typeface = boldTf }
            val exNoteP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 10f; typeface = regTf }

            data.exercises.forEachIndexed { idx, ex ->
                val noteLayout = ex.exerciseNotes?.let {
                    StaticLayout.Builder.obtain(it, 0, it.length, exNoteP, contentW.toInt() - 8)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .build()
                }
                val estimatedBlockH = 24f +
                    (if (!ex.targetSummary.isNullOrBlank()) 14f else 0f) +
                    (ex.sets.size.coerceAtLeast(1) * 16f) +
                    (noteLayout?.height?.toFloat()?.plus(6f) ?: 0f) + 16f
                if (y + estimatedBlockH > pageBottomLimit) {
                    y = nextPage()
                }

                val rightSummary = if (!ex.volumeText.isNullOrBlank()) "${ex.volumeText} · ${ex.setsRatio}" else ex.setsRatio
                val rightW = exRightP.measureText(rightSummary)
                val prW = if (ex.hasPr) 28f else 0f
                val maxW = (contentW - rightW - prW - 12f).coerceAtLeast(80f)
                val nameStr = TextUtils.ellipsize(ex.name, exTitleP, maxW, TextUtils.TruncateAt.END).toString()
                val titleBase = y + 12f
                canvas.drawText(nameStr, padX, titleBase, exTitleP)
                if (ex.hasPr) {
                    val prL = padX + exTitleP.measureText(nameStr) + 6f
                    canvas.drawRoundRect(RectF(prL, titleBase - 10f, prL + 22f, titleBase + 2f), 4f, 4f, accentBgPaint)
                    canvas.drawText("PR", prL + 4.5f, titleBase - 1f, prP)
                }
                canvas.drawText(rightSummary, contentRight, titleBase, exRightP)
                y += 18f

                if (!ex.targetSummary.isNullOrBlank()) {
                    canvas.drawText(
                        TextUtils.ellipsize(ex.targetSummary, exSubP, contentW, TextUtils.TruncateAt.END).toString(),
                        padX,
                        y + 9f,
                        exSubP,
                    )
                    y += 13f
                }

                if (ex.sets.isEmpty()) {
                    canvas.drawText(ex.noSetsLabel, padX + 6f, y + 11f, exSubP)
                    y += 15f
                } else {
                    for (set in ex.sets) {
                        if (y + 18f > pageBottomLimit) y = nextPage()
                        val sb = y + 11f
                        val rightParts = listOfNotNull(set.effortText, if (set.isPr) "PR" else null).joinToString(" · ")
                        val rightPartW = if (rightParts.isNotEmpty()) setRightP.measureText(rightParts) + 12f else 0f
                        val setText = TextUtils.ellipsize(
                            "${set.indexLabel}   ${set.summary}",
                            setLeftP,
                            (contentW - 6f - rightPartW).coerceAtLeast(80f),
                            TextUtils.TruncateAt.END,
                        ).toString()
                        canvas.drawText(setText, padX + 6f, sb, setLeftP)
                        if (rightParts.isNotEmpty()) {
                            setRightP.color = if (set.isPr) accentInt else inkSecondaryInt
                            canvas.drawText(rightParts, contentRight, sb, setRightP)
                        }
                        y += 15f
                        if (!set.notes.isNullOrBlank()) {
                            canvas.drawText(
                                TextUtils.ellipsize("\"${set.notes}\"", exSubP, contentW - 14f, TextUtils.TruncateAt.END).toString(),
                                padX + 14f,
                                y + 9f,
                                exSubP,
                            )
                            y += 12f
                        }
                    }
                }

                if (noteLayout != null) {
                    if (y + noteLayout.height + 6f > pageBottomLimit) y = nextPage()
                    canvas.save()
                    canvas.translate(padX + 6f, y + 4f)
                    noteLayout.draw(canvas)
                    canvas.restore()
                    y += noteLayout.height + 6f
                }

                y += 8f
                if (idx < data.exercises.lastIndex) {
                    canvas.drawLine(padX, y, contentRight, y, linePaint)
                    y += 10f
                }
            }
        }

        // Session Notes
        if (!data.sessionNotes.isNullOrBlank()) {
            val sNoteP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 11f; typeface = regTf }
            val sl = StaticLayout.Builder.obtain(data.sessionNotes, 0, data.sessionNotes.length, sNoteP, (contentW - 20f).toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
            if (y + sl.height + 40f > pageBottomLimit) y = nextPage()
            y += 10f
            canvas.drawText(data.sessionNotesLabel.uppercase(), padX, y, sectionPaint)
            y += 8f
            val boxH = sl.height + 16f
            canvas.drawRoundRect(RectF(padX, y, contentRight, y + boxH), 10f, 10f, cardBgPaint)
            canvas.save()
            canvas.translate(padX + 10f, y + 8f)
            sl.draw(canvas)
            canvas.restore()
        }

        drawFooter(canvas, pageNum)
        doc.finishPage(page)

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "workout-report.pdf")
        FileOutputStream(file).use { out ->
            doc.writeTo(out)
            out.flush()
        }
        doc.close()
        return file
    }

    fun shareFile(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String,
        subject: String,
    ) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            clipData = ClipData.newUri(context.contentResolver, subject, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutSharePreviewSheet(
    data: WorkoutShareCardData,
    themeColor: ThemeColor,
    initialDarkMode: Boolean,
    shareSubject: String,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = ForgeThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var cardDarkMode by remember { mutableStateOf(initialDarkMode) }
    var isSharing by remember { mutableStateOf(false) }

    val cardColors = remember(cardDarkMode, themeColor) {
        forgeColorsFor(darkTheme = cardDarkMode, themeColor = themeColor)
    }
    val previewBitmap by produceState<Bitmap?>(initialValue = null, data, cardDarkMode, themeColor) {
        value = withContext(Dispatchers.Default) {
            WorkoutShareCardRenderer.renderBitmap(context, data, cardColors, cardDarkMode)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.summary_share_preview_title),
                style = MaterialTheme.typography.titleLarge,
                color = c.inkPrimary,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))

            // Scrollable preview viewport so multi-exercise cards can be inspected end-to-end
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 380.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, c.hairline, RoundedCornerShape(18.dp))
                    .background(cardColors.canvas)
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter,
            ) {
                val bmp = previewBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = stringResource(R.string.summary_share_preview_title),
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = c.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ForgeTonalChip(
                    label = stringResource(R.string.summary_share_card_dark),
                    selected = cardDarkMode,
                    onClick = { cardDarkMode = true },
                )
                ForgeTonalChip(
                    label = stringResource(R.string.summary_share_card_light),
                    selected = !cardDarkMode,
                    onClick = { cardDarkMode = false },
                )
            }

            Spacer(Modifier.height(14.dp))

            val chooserTitle = stringResource(R.string.summary_share_chooser)
            ForgePrimaryButton(
                text = stringResource(R.string.summary_share_as_image),
                icon = Icons.Default.Share,
                enabled = previewBitmap != null && !isSharing,
                loading = isSharing,
                onClick = {
                    val bmp = previewBitmap ?: return@ForgePrimaryButton
                    isSharing = true
                    scope.launch {
                        try {
                            val file = withContext(Dispatchers.IO) {
                                WorkoutShareCardRenderer.savePngToShareCache(context, bmp)
                            }
                            withContext(Dispatchers.Main.immediate) {
                                WorkoutShareCardRenderer.shareFile(
                                    context = context,
                                    file = file,
                                    mimeType = "image/png",
                                    chooserTitle = chooserTitle,
                                    subject = shareSubject,
                                )
                                onDismiss()
                            }
                        } finally {
                            isSharing = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(8.dp))

            ForgeTonalButton(
                text = stringResource(R.string.summary_share_as_pdf),
                icon = Icons.Outlined.Description,
                enabled = !isSharing,
                onClick = {
                    isSharing = true
                    scope.launch {
                        try {
                            val file = withContext(Dispatchers.IO) {
                                WorkoutShareCardRenderer.savePdfToShareCache(context, data, themeColor)
                            }
                            withContext(Dispatchers.Main.immediate) {
                                WorkoutShareCardRenderer.shareFile(
                                    context = context,
                                    file = file,
                                    mimeType = "application/pdf",
                                    chooserTitle = chooserTitle,
                                    subject = shareSubject,
                                )
                                onDismiss()
                            }
                        } finally {
                            isSharing = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
