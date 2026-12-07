package com.forge.workout.ui.progress

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.core.content.ContextCompat
import com.forge.workout.R
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedPluralsActiveDays
import com.forge.workout.ui.i18n.localizedPluralsEffectiveSets
import com.forge.workout.ui.i18n.localizedPluralsSessions
import com.forge.workout.ui.i18n.localizedPluralsSets
import com.forge.workout.ui.i18n.localizedValue
import com.forge.workout.ui.theme.ForgeColors
import com.forge.workout.ui.theme.ForgeThemeTokens
import com.forge.workout.ui.theme.forgeColorsFor
import com.forge.workout.ui.workout.ShareMetricTile
import com.forge.workout.ui.workout.ShareMuscleRow
import com.forge.workout.ui.workout.SharePrRow
import com.forge.workout.ui.workout.WorkoutShareCardRenderer
import java.io.File
import java.io.FileOutputStream
import java.text.DateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ProgressExerciseRow(
    val name: String,
    val sessionsText: String,
    val bestMetricLabel: String?,
    val bestValueText: String?,
)

data class ProgressBodyweightRow(
    val dateText: String,
    val valueText: String,
    val deltaText: String?,
    val notes: String?,
)

data class ProgressMeasurementItem(
    val partName: String,
    val valueText: String,
)

data class ProgressShareCardData(
    val appName: String,
    val dateLabel: String,
    val periodBadge: String,
    val title: String,
    val subtitle: String?,
    val metrics: List<ShareMetricTile>,
    val musclesLabel: String,
    val muscles: List<ShareMuscleRow>,
    val prsLabel: String,
    val prs: List<SharePrRow>,
    val exercisesLabel: String,
    val exercises: List<ProgressExerciseRow>,
    val bodyLabel: String,
    val latestBodyweightLabel: String?,
    val latestBodyweightValue: String?,
    val bodyweightDeltaText: String?,
    val bodyweightRows: List<ProgressBodyweightRow>,
    val measurementsLabel: String,
    val latestMeasurementsDate: String?,
    val measurements: List<ProgressMeasurementItem>,
    val moreExercisesInPdfFormat: String,
    val pageFooterFormat: String,
)

fun computeBodyweightDeltaText(entries: List<BodyweightEntry>, unit: WeightUnit): String? {
    if (entries.size < 2) return null
    val latest = entries.first().weightKg
    val oldest = entries.last().weightKg
    val diffKg = latest - oldest
    if (abs(diffKg) < 0.05) return null
    val sign = if (diffKg > 0.0) "+" else "-"
    val disp = UnitConverter.kgToDisplay(abs(diffKg), unit)
    return "$sign${UnitConverter.formatDecimal(disp, 1)} ${unit.symbol}"
}

fun buildProgressShareMetrics(
    workoutsLabel: String,
    totalWorkouts: Int,
    monthlySessionCount: Int,
    thisMonthSupporting: String?,
    streakLabel: String,
    streakValue: String,
    bestStreakSupporting: String?,
    monthVolumeLabel: String,
    monthlyVolumeText: String?,
    activeDaysSupporting: String?,
    activeDaysLabel: String,
    monthlyActiveDays: Int,
    exercisesLabel: String,
    trainedExerciseCount: Int,
    bodyweightLabel: String,
    latestBodyweightText: String?,
    bodyweightDeltaText: String?,
    recentPrsLabel: String,
    recentPrCount: Int,
    prCountValueText: String?,
): List<ShareMetricTile> {
    val list = mutableListOf<ShareMetricTile>()
    list += ShareMetricTile(
        label = workoutsLabel,
        value = totalWorkouts.toString(),
        supporting = if (monthlySessionCount > 0) thisMonthSupporting else null,
    )
    list += ShareMetricTile(
        label = streakLabel,
        value = streakValue,
        supporting = bestStreakSupporting,
        supportingPositive = false,
    )

    var addedExercisesTile = false
    when {
        !monthlyVolumeText.isNullOrBlank() -> list += ShareMetricTile(
            label = monthVolumeLabel,
            value = monthlyVolumeText,
            supporting = activeDaysSupporting,
        )
        monthlyActiveDays > 0 -> list += ShareMetricTile(
            label = activeDaysLabel,
            value = monthlyActiveDays.toString(),
        )
        trainedExerciseCount > 0 -> {
            list += ShareMetricTile(
                label = exercisesLabel,
                value = trainedExerciseCount.toString(),
            )
            addedExercisesTile = true
        }
    }

    when {
        !latestBodyweightText.isNullOrBlank() -> list += ShareMetricTile(
            label = bodyweightLabel,
            value = latestBodyweightText,
            supporting = bodyweightDeltaText,
            supportingPositive = bodyweightDeltaText?.startsWith("-") != true,
        )
        recentPrCount > 0 && !prCountValueText.isNullOrBlank() -> list += ShareMetricTile(
            label = recentPrsLabel,
            value = prCountValueText,
            accentValue = true,
        )
        trainedExerciseCount > 0 && !addedExercisesTile -> list += ShareMetricTile(
            label = exercisesLabel,
            value = trainedExerciseCount.toString(),
        )
    }

    return list
}

@Composable
fun rememberProgressShareCardData(state: ProgressUiState): ProgressShareCardData {
    val locale = LocalAppLocale.current
    val unit = state.settings.weightUnit
    val dateFormat = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
    val dateLabel = remember(locale) {
        LocalDate.now().format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
    }
    val monthTitle = remember(state.displayedMonth, locale) {
        state.displayedMonth.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
            .replaceFirstChar { it.titlecase(locale) }
    }

    val ms = state.monthlySummary
    val monthVolumeText = ms.totalVolumeKg.takeIf { it > 0.0 }?.let {
        UnitConverter.formatVolume(it, unit)
    }
    val latestBw = state.bodyweightEntries.firstOrNull()
    val bwDeltaText = remember(state.bodyweightEntries, unit) {
        computeBodyweightDeltaText(state.bodyweightEntries, unit)
    }

    val metrics = buildProgressShareMetrics(
        workoutsLabel = stringResource(R.string.progress_stat_workouts),
        totalWorkouts = state.totalWorkouts,
        monthlySessionCount = ms.sessionCount,
        thisMonthSupporting = stringResource(R.string.progress_share_this_month, ms.sessionCount),
        streakLabel = stringResource(R.string.progress_stat_streak),
        streakValue = stringResource(R.string.common_days_short, state.currentStreak),
        bestStreakSupporting = if (state.longestStreak > 0) {
            stringResource(
                R.string.progress_share_best_streak,
                stringResource(R.string.common_days_short, state.longestStreak),
            )
        } else null,
        monthVolumeLabel = stringResource(R.string.progress_share_month_volume),
        monthlyVolumeText = monthVolumeText,
        activeDaysSupporting = if (ms.activeDays > 0) {
            stringResource(R.string.progress_share_active_days_short, ms.activeDays)
        } else null,
        activeDaysLabel = stringResource(R.string.progress_share_active_days_label),
        monthlyActiveDays = ms.activeDays,
        exercisesLabel = stringResource(R.string.progress_share_exercises_label),
        trainedExerciseCount = state.trainedExercises.size,
        bodyweightLabel = stringResource(R.string.progress_share_bodyweight_label),
        latestBodyweightText = latestBw?.let { UnitConverter.formatWeight(it.weightKg, unit) },
        bodyweightDeltaText = bwDeltaText,
        recentPrsLabel = stringResource(R.string.progress_share_recent_prs_label),
        recentPrCount = state.recentPrs.size,
        prCountValueText = if (state.recentPrs.isNotEmpty()) {
            stringResource(R.string.progress_share_pr_count_value, state.recentPrs.size)
        } else null,
    )

    val subtitle = if (ms.sessionCount > 0 && ms.totalVolumeKg > 0.0) {
        stringResource(
            R.string.progress_month_summary,
            localizedPluralsSessions(ms.sessionCount),
            localizedPluralsActiveDays(ms.activeDays),
            UnitConverter.formatVolume(ms.totalVolumeKg, unit),
        )
    } else null

    val muscles = state.muscleFocusLast30d.map { mf ->
        ShareMuscleRow(
            name = mf.muscle.localizedLabel(),
            setsText = localizedPluralsEffectiveSets(mf.effectiveSets),
            share = mf.share,
        )
    }

    val prRows = state.recentPrs.map { pr ->
        SharePrRow(
            exerciseName = pr.exerciseName.ifBlank { stringResource(R.string.common_exercise_fallback) },
            metricLabel = pr.metric.localizedLabel(pr.exerciseKind),
            valueText = pr.metric.localizedValue(pr.value, unit, pr.exerciseKind),
            improvementText = dateFormat.format(Date(pr.date)),
        )
    }

    val exRows = state.trainedExercises.map { ex ->
        ProgressExerciseRow(
            name = ex.name.ifBlank { stringResource(R.string.common_exercise_fallback) },
            sessionsText = localizedPluralsSessions(ex.sessionCount),
            bestMetricLabel = ex.bestRecord?.let { ex.bestMetric.localizedLabel(ex.kind) },
            bestValueText = ex.bestRecord?.let { ex.bestMetric.localizedValue(it.value, unit, ex.kind) },
        )
    }

    val bwRows = state.bodyweightEntries.take(12).mapIndexed { idx, bw ->
        val older = state.bodyweightEntries.getOrNull(idx + 1)
        val stepDelta = older?.let { prev ->
            val diffKg = bw.weightKg - prev.weightKg
            if (abs(diffKg) >= 0.05) {
                val sign = if (diffKg > 0.0) "+" else "-"
                val disp = UnitConverter.kgToDisplay(abs(diffKg), unit)
                "$sign${UnitConverter.formatDecimal(disp, 1)} ${unit.symbol}"
            } else null
        }
        ProgressBodyweightRow(
            dateText = dateFormat.format(Date(bw.takenAt)),
            valueText = UnitConverter.formatWeight(bw.weightKg, unit),
            deltaText = stepDelta,
            notes = bw.notes.trim().takeIf { it.isNotBlank() },
        )
    }

    val latestMeas = state.measurementEntries.firstOrNull()
    val measItems = latestMeas?.recordedParts()?.map { (part, cm) ->
        ProgressMeasurementItem(
            partName = part.localizedLabel(),
            valueText = "${UnitConverter.formatDecimal(cm, 1)} cm",
        )
    }.orEmpty()

    return ProgressShareCardData(
        appName = stringResource(R.string.app_name),
        dateLabel = dateLabel,
        periodBadge = stringResource(R.string.progress_share_badge, monthTitle),
        title = stringResource(R.string.progress_share_report_title),
        subtitle = subtitle,
        metrics = metrics,
        musclesLabel = stringResource(R.string.progress_muscle_focus),
        muscles = muscles,
        prsLabel = stringResource(R.string.progress_recent_prs),
        prs = prRows,
        exercisesLabel = stringResource(R.string.progress_trained_exercises),
        exercises = exRows,
        bodyLabel = stringResource(R.string.progress_share_body_section),
        latestBodyweightLabel = if (latestBw != null) stringResource(R.string.progress_latest_weigh_in) else null,
        latestBodyweightValue = latestBw?.let { UnitConverter.formatWeight(it.weightKg, unit) },
        bodyweightDeltaText = bwDeltaText,
        bodyweightRows = bwRows,
        measurementsLabel = stringResource(R.string.progress_share_measurements_section),
        latestMeasurementsDate = latestMeas?.let { dateFormat.format(Date(it.takenAt)) },
        measurements = measItems,
        moreExercisesInPdfFormat = stringResource(R.string.progress_share_more_exercises_pdf),
        pageFooterFormat = stringResource(R.string.summary_share_page_footer),
    )
}

object ProgressShareReportRenderer {
    const val WIDTH = 1080
    private const val MIN_HEIGHT = 1160
    private const val MAX_HEIGHT = 4200
    private const val PDF_WIDTH = 595
    private const val PDF_HEIGHT = 842

    fun renderBitmap(
        context: Context,
        data: ProgressShareCardData,
        colors: ForgeColors,
        darkMode: Boolean,
    ): Bitmap {
        val padX = 68f
        val contentW = WIDTH - padX * 2f
        val measuredHeight = measureBitmapHeight(data).coerceIn(MIN_HEIGHT, MAX_HEIGHT)

        val bitmap = Bitmap.createBitmap(WIDTH, measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val boldTf = Typeface.create("sans-serif", Typeface.BOLD)
        val semiTf = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val regTf = Typeface.create("sans-serif", Typeface.NORMAL)

        val canvasInt = colors.canvas.toArgb()
        val surfaceInt = colors.surfaceSubtle.toArgb()
        val hairlineInt = colors.hairline.toArgb()
        val inkPrimaryInt = colors.inkPrimary.toArgb()
        val inkSecondaryInt = colors.inkSecondary.toArgb()
        val inkMutedInt = colors.inkMuted.toArgb()
        val accentInt = colors.accent.toArgb()
        val accentTintInt = colors.accentTint.toArgb()
        val onAccentTintInt = colors.onAccentTint.toArgb()

        canvas.drawColor(canvasInt)
        val glowAlpha = if (darkMode) 0x26 else 0x16
        val glowCenter = (accentInt and 0x00FFFFFF) or (glowAlpha shl 24)
        val glowEdge = accentInt and 0x00FFFFFF
        canvas.drawRect(
            0f,
            0f,
            WIDTH.toFloat(),
            measuredHeight.coerceAtMost(900).toFloat(),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(WIDTH * 0.88f, 110f, 640f, glowCenter, glowEdge, Shader.TileMode.CLAMP)
            },
        )

        val contentRight = WIDTH - padX
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hairlineInt; strokeWidth = 2f }
        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceInt }
        val accentBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentTintInt }

        // 1. Top Brand Bar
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

        // 2. Hero Block
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onAccentTintInt; textSize = 21f; typeface = boldTf; letterSpacing = 0.06f
        }
        val badgeStr = data.periodBadge.uppercase()
        val badgeW = badgePaint.measureText(badgeStr)
        canvas.drawRoundRect(
            RectF(padX, 158f, (padX + badgeW + 40f).coerceAtMost(contentRight), 206f),
            24f,
            24f,
            accentBgPaint,
        )
        canvas.drawText(badgeStr, padX + 20f, 190f, badgePaint)

        val titleSize = if (data.title.length > 22) 50f else 60f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimaryInt; textSize = titleSize; typeface = boldTf; letterSpacing = -0.02f
        }
        canvas.drawText(
            TextUtils.ellipsize(data.title, titlePaint, contentW, TextUtils.TruncateAt.END).toString(),
            padX,
            278f,
            titlePaint,
        )
        var y = 314f
        if (!data.subtitle.isNullOrBlank()) {
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkSecondaryInt; textSize = 24f; typeface = semiTf
            }
            canvas.drawText(
                TextUtils.ellipsize(data.subtitle, subPaint, contentW, TextUtils.TruncateAt.END).toString(),
                padX,
                y,
                subPaint,
            )
            y += 34f
        } else {
            y += 10f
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
            textSize = 44f; typeface = boldTf; fontFeatureSettings = "tnum"
        }
        val kpiSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 20f; typeface = semiTf
        }
        val col1X = padX + 36f
        val col2X = padX + contentW * 0.52f

        data.metrics.forEachIndexed { idx, tile ->
            val r = idx / 2
            val isLonelyThird = data.metrics.size == 3 && idx == 2
            val tx = if (idx % 2 == 0) col1X else col2X
            val maxTileW = if (isLonelyThird) contentW - 72f else contentW * 0.44f
            val baseRowY = kpiTop + 46f + r * 144f
            canvas.drawText(tile.label, tx, baseRowY, kpiLabelPaint)
            kpiValPaint.color = if (tile.accentValue) accentInt else inkPrimaryInt
            canvas.drawText(
                TextUtils.ellipsize(tile.value, kpiValPaint, maxTileW, TextUtils.TruncateAt.END).toString(),
                tx,
                baseRowY + 54f,
                kpiValPaint,
            )
            if (!tile.supporting.isNullOrBlank()) {
                kpiSubPaint.color = if (tile.supportingPositive) accentInt else inkSecondaryInt
                canvas.drawText(
                    TextUtils.ellipsize(tile.supporting, kpiSubPaint, maxTileW, TextUtils.TruncateAt.END).toString(),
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
        val footerLimitY = measuredHeight - 88f

        // 4. Muscle Focus (Last 30 days)
        if (data.muscles.isNotEmpty() && y + 80f < footerLimitY) {
            canvas.drawText(data.musclesLabel.uppercase(), padX, y, sectionPaint)
            y += 28f
            val gap = 28f
            val colW = (contentW - gap) / 2f
            val mNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 24f; typeface = semiTf }
            val mSetPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 21f; typeface = regTf; textAlign = Paint.Align.RIGHT }
            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hairlineInt }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt }

            data.muscles.chunked(2).forEach { pair ->
                if (y + 54f > footerLimitY) return@forEach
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

        // 5. Recent PRs (2-column highlights)
        if (data.prs.isNotEmpty() && y + 120f < footerLimitY) {
            canvas.drawText(data.prsLabel.uppercase(), padX, y, sectionPaint)
            y += 22f
            val prGap = 16f
            val prColW = (contentW - prGap) / 2f
            val prExPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 24f; typeface = semiTf }
            val prValPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt; textSize = 26f; typeface = boldTf; fontFeatureSettings = "tnum" }
            val prMetaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 20f; typeface = regTf }

            data.prs.take(6).chunked(2).forEach { pair ->
                if (y + 120f > footerLimitY) return@forEach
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

        // 6. Trained Exercises Progression
        if (data.exercises.isNotEmpty() && y + 80f < footerLimitY) {
            canvas.drawText(data.exercisesLabel.uppercase(), padX, y, sectionPaint)
            y += 26f
            val exNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 25f; typeface = semiTf }
            val exSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 21f; typeface = regTf }
            val exBestPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 26f; typeface = boldTf; textAlign = Paint.Align.RIGHT; fontFeatureSettings = "tnum" }
            val exMetricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 19f; typeface = regTf; textAlign = Paint.Align.RIGHT }
            val morePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt; textSize = 21f; typeface = semiTf }

            var drawnCount = 0
            val reserveForBody = if (data.latestBodyweightValue != null || data.measurements.isNotEmpty()) 220f else 0f
            val exerciseLimitY = (footerLimitY - reserveForBody).coerceAtLeast(y + 160f)

            for (idx in data.exercises.indices) {
                val ex = data.exercises[idx]
                val hasMoreAfter = idx < data.exercises.lastIndex
                val needed = 76f + if (hasMoreAfter) 36f else 0f
                if (y + needed > exerciseLimitY && drawnCount > 0) {
                    val remaining = data.exercises.size - drawnCount
                    val moreText = try {
                        String.format(data.moreExercisesInPdfFormat, remaining)
                    } catch (_: Throwable) {
                        "+$remaining more"
                    }
                    canvas.drawText(moreText, padX, y + 26f, morePaint)
                    y += 46f
                    break
                }
                val rightW = ex.bestValueText?.let { exBestPaint.measureText(it) } ?: 0f
                val maxNameW = (contentW - rightW - 24f).coerceAtLeast(160f)
                canvas.drawText(
                    TextUtils.ellipsize(ex.name, exNamePaint, maxNameW, TextUtils.TruncateAt.END).toString(),
                    padX,
                    y + 24f,
                    exNamePaint,
                )
                canvas.drawText(ex.sessionsText, padX, y + 52f, exSubPaint)
                if (!ex.bestValueText.isNullOrBlank()) {
                    canvas.drawText(ex.bestValueText, contentRight, y + 26f, exBestPaint)
                    if (!ex.bestMetricLabel.isNullOrBlank()) {
                        canvas.drawText(ex.bestMetricLabel, contentRight, y + 50f, exMetricPaint)
                    }
                }
                y += 66f
                if (idx < data.exercises.lastIndex && y + 18f < exerciseLimitY) {
                    canvas.drawLine(padX, y, contentRight, y, linePaint)
                    y += 14f
                }
                drawnCount++
            }
            y += 22f
        }

        // 7. Body Metrics & Latest Measurements
        if ((data.latestBodyweightValue != null || data.measurements.isNotEmpty()) && y + 110f < footerLimitY) {
            canvas.drawText(data.bodyLabel.uppercase(), padX, y, sectionPaint)
            y += 20f

            val bwTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 21f; typeface = semiTf }
            val bwValPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 36f; typeface = boldTf; fontFeatureSettings = "tnum" }
            val bwDeltaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt; textSize = 22f; typeface = semiTf }
            val rowDatePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 21f; typeface = regTf }
            val rowValPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 22f; typeface = semiTf; textAlign = Paint.Align.RIGHT; fontFeatureSettings = "tnum" }

            if (data.latestBodyweightValue != null && y + 100f < footerLimitY) {
                val boxTop = y
                val visibleBwRows = data.bodyweightRows.drop(1).take(3)
                val boxH = 96f + visibleBwRows.size * 34f
                if (boxTop + boxH < footerLimitY) {
                    canvas.drawRoundRect(RectF(padX, boxTop, contentRight, boxTop + boxH), 24f, 24f, cardBgPaint)
                    canvas.drawText(data.latestBodyweightLabel.orEmpty(), padX + 28f, boxTop + 34f, bwTitlePaint)
                    canvas.drawText(data.latestBodyweightValue, padX + 28f, boxTop + 76f, bwValPaint)
                    if (!data.bodyweightDeltaText.isNullOrBlank()) {
                        canvas.drawText(
                            data.bodyweightDeltaText,
                            contentRight - 28f,
                            boxTop + 74f,
                            bwDeltaPaint.apply { textAlign = Paint.Align.RIGHT },
                        )
                    }
                    var ry = boxTop + 108f
                    visibleBwRows.forEach { row ->
                        canvas.drawText(row.dateText, padX + 28f, ry, rowDatePaint)
                        val rightTxt = listOfNotNull(row.valueText, row.deltaText).joinToString(" · ")
                        canvas.drawText(rightTxt, contentRight - 28f, ry, rowValPaint)
                        ry += 34f
                    }
                    y = boxTop + boxH + 22f
                }
            }

            if (data.measurements.isNotEmpty() && y + 90f < footerLimitY) {
                val measHeader = if (!data.latestMeasurementsDate.isNullOrBlank()) {
                    "${data.measurementsLabel} · ${data.latestMeasurementsDate}"
                } else {
                    data.measurementsLabel
                }
                canvas.drawText(measHeader.uppercase(), padX, y + 6f, sectionPaint)
                y += 28f
                val mPartPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 20f; typeface = regTf }
                val mValPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 25f; typeface = boldTf; fontFeatureSettings = "tnum" }
                val colW = contentW / 3f
                data.measurements.chunked(3).forEach { triplet ->
                    if (y + 56f > footerLimitY) return@forEach
                    triplet.forEachIndexed { col, item ->
                        val mx = padX + col * colW
                        canvas.drawText(
                            TextUtils.ellipsize(item.partName, mPartPaint, colW - 12f, TextUtils.TruncateAt.END).toString(),
                            mx,
                            y + 18f,
                            mPartPaint,
                        )
                        canvas.drawText(item.valueText, mx, y + 46f, mValPaint)
                    }
                    y += 62f
                }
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

    private fun measureBitmapHeight(data: ProgressShareCardData): Int {
        var h = 340f
        if (!data.subtitle.isNullOrBlank()) h += 24f
        val metricRows = ceil(data.metrics.size / 2.0).toInt().coerceAtLeast(1)
        h += metricRows * 140f + 16f + 42f
        if (data.muscles.isNotEmpty()) {
            h += 28f + ceil(data.muscles.size / 2.0).toInt() * 54f + 28f
        }
        if (data.prs.isNotEmpty()) {
            val prCount = data.prs.size.coerceAtMost(6)
            h += 22f + ceil(prCount / 2.0).toInt() * 120f + 24f
        }
        if (data.exercises.isNotEmpty()) {
            h += 26f + data.exercises.size * 80f + 22f
        }
        if (data.latestBodyweightValue != null) {
            val bwExtraRows = (data.bodyweightRows.size - 1).coerceIn(0, 3)
            h += 20f + 96f + bwExtraRows * 34f + 22f
        }
        if (data.measurements.isNotEmpty()) {
            if (data.latestBodyweightValue == null) h += 20f
            h += 28f + ceil(data.measurements.size / 3.0).toInt() * 62f
        }
        h += 100f
        return ceil(h).toInt()
    }

    fun savePngToShareCache(context: Context, bitmap: Bitmap): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "progress-report.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.flush()
        }
        return file
    }

    fun savePdfToShareCache(
        context: Context,
        data: ProgressShareCardData,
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
            canvas.drawText(
                "${data.title} · ${data.dateLabel}",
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
        val badgeStr = data.periodBadge.uppercase()
        val badgeW = badgePaint.measureText(badgeStr)
        canvas.drawRoundRect(RectF(padX, 68f, (padX + badgeW + 18f).coerceAtMost(contentRight), 88f), 10f, 10f, accentBgPaint)
        canvas.drawText(badgeStr, padX + 9f, 81f, badgePaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 23f; typeface = boldTf }
        canvas.drawText(
            TextUtils.ellipsize(data.title, titlePaint, contentW, TextUtils.TruncateAt.END).toString(),
            padX,
            116f,
            titlePaint,
        )
        var y = 132f
        if (!data.subtitle.isNullOrBlank()) {
            canvas.drawText(
                data.subtitle,
                padX,
                y,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 10.5f; typeface = regTf },
            )
            y += 14f
        }

        // KPI Box
        val metricRows = ceil(data.metrics.size / 2.0).toInt().coerceAtLeast(1)
        val kpiH = metricRows * 60f + 8f
        canvas.drawRoundRect(RectF(padX, y, contentRight, y + kpiH), 14f, 14f, cardBgPaint)
        if (metricRows > 1) {
            canvas.drawLine(padX + 16f, y + 63f, contentRight - 16f, y + 63f, linePaint)
        }
        val kLabelP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 8.5f; typeface = boldTf; letterSpacing = 0.06f }
        val kValP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 18.5f; typeface = boldTf; fontFeatureSettings = "tnum" }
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

        // Muscle Focus (Last 30d)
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

        // Recent PRs
        if (data.prs.isNotEmpty()) {
            if (y + 70f > pageBottomLimit) y = nextPage()
            canvas.drawText(data.prsLabel.uppercase(), padX, y, sectionPaint)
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
                    canvas.drawText(
                        TextUtils.ellipsize("${pr.metricLabel} · ${pr.improvementText}", prSubP, prColW - 14f, TextUtils.TruncateAt.END).toString(),
                        px + 8f,
                        y + 41f,
                        prSubP,
                    )
                }
                y += 52f
            }
            y += 14f
        }

        // All Trained Exercises (paginated)
        if (data.exercises.isNotEmpty()) {
            if (y + 44f > pageBottomLimit) y = nextPage()
            canvas.drawText(data.exercisesLabel.uppercase(), padX, y, sectionPaint)
            y += 14f
            val exNameP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 11.5f; typeface = semiTf }
            val exSubP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 9.5f; typeface = regTf }
            val exBestP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 11.5f; typeface = boldTf; textAlign = Paint.Align.RIGHT; fontFeatureSettings = "tnum" }
            val exMetricP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 8.5f; typeface = regTf; textAlign = Paint.Align.RIGHT }

            data.exercises.forEachIndexed { idx, ex ->
                if (y + 34f > pageBottomLimit) y = nextPage()
                val rightW = ex.bestValueText?.let { exBestP.measureText(it) } ?: 0f
                val maxW = (contentW - rightW - 14f).coerceAtLeast(80f)
                canvas.drawText(
                    TextUtils.ellipsize(ex.name, exNameP, maxW, TextUtils.TruncateAt.END).toString(),
                    padX,
                    y + 11f,
                    exNameP,
                )
                canvas.drawText(ex.sessionsText, padX, y + 23f, exSubP)
                if (!ex.bestValueText.isNullOrBlank()) {
                    canvas.drawText(ex.bestValueText, contentRight, y + 11f, exBestP)
                    if (!ex.bestMetricLabel.isNullOrBlank()) {
                        canvas.drawText(ex.bestMetricLabel, contentRight, y + 22f, exMetricP)
                    }
                }
                y += 28f
                if (idx < data.exercises.lastIndex) {
                    canvas.drawLine(padX, y, contentRight, y, linePaint)
                    y += 7f
                }
            }
            y += 14f
        }

        // Body Metrics & Measurements
        if (data.bodyweightRows.isNotEmpty() || data.measurements.isNotEmpty()) {
            if (y + 60f > pageBottomLimit) y = nextPage()
            canvas.drawText(data.bodyLabel.uppercase(), padX, y, sectionPaint)
            y += 12f

            if (data.bodyweightRows.isNotEmpty()) {
                val bwDateP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondaryInt; textSize = 10f; typeface = regTf }
                val bwValP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 10.5f; typeface = boldTf; textAlign = Paint.Align.RIGHT; fontFeatureSettings = "tnum" }
                val bwDeltaP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt; textSize = 9.5f; typeface = semiTf; textAlign = Paint.Align.RIGHT }
                data.bodyweightRows.forEachIndexed { idx, row ->
                    if (y + 22f > pageBottomLimit) y = nextPage()
                    val leftTxt = buildString {
                        append(row.dateText)
                        if (!row.notes.isNullOrBlank()) {
                            append(" · ")
                            append(row.notes)
                        }
                    }
                    canvas.drawText(
                        TextUtils.ellipsize(leftTxt, bwDateP, contentW * 0.65f, TextUtils.TruncateAt.END).toString(),
                        padX,
                        y + 10f,
                        bwDateP,
                    )
                    if (!row.deltaText.isNullOrBlank()) {
                        val valW = bwValP.measureText(row.valueText)
                        canvas.drawText(row.deltaText, contentRight - valW - 10f, y + 10f, bwDeltaP)
                    }
                    canvas.drawText(row.valueText, contentRight, y + 10f, bwValP)
                    y += 16f
                    if (idx < data.bodyweightRows.lastIndex) {
                        canvas.drawLine(padX, y, contentRight, y, linePaint)
                        y += 5f
                    }
                }
                y += 14f
            }

            if (data.measurements.isNotEmpty()) {
                if (y + 50f > pageBottomLimit) y = nextPage()
                val measHeader = if (!data.latestMeasurementsDate.isNullOrBlank()) {
                    "${data.measurementsLabel} · ${data.latestMeasurementsDate}"
                } else {
                    data.measurementsLabel
                }
                canvas.drawText(measHeader.uppercase(), padX, y, sectionPaint)
                y += 14f
                val mPartP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedInt; textSize = 9f; typeface = regTf }
                val mValP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimaryInt; textSize = 11.5f; typeface = boldTf; fontFeatureSettings = "tnum" }
                val colW = contentW / 3f
                data.measurements.chunked(3).forEach { triplet ->
                    if (y + 28f > pageBottomLimit) y = nextPage()
                    triplet.forEachIndexed { col, item ->
                        val mx = padX + col * colW
                        canvas.drawText(item.partName, mx, y + 8f, mPartP)
                        canvas.drawText(item.valueText, mx, y + 21f, mValP)
                    }
                    y += 28f
                }
            }
        }

        drawFooter(canvas, pageNum)
        doc.finishPage(page)

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "progress-report.pdf")
        FileOutputStream(file).use { out ->
            doc.writeTo(out)
            out.flush()
        }
        doc.close()
        return file
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressSharePreviewSheet(
    data: ProgressShareCardData,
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
            ProgressShareReportRenderer.renderBitmap(context, data, cardColors, cardDarkMode)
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.progress_share_preview_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = c.inkPrimary,
                    modifier = Modifier.weight(1f),
                )
                com.forge.workout.ui.components.ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_close),
                    onClick = onDismiss,
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), tint = c.inkSecondary)
                }
            }
            Spacer(Modifier.height(12.dp))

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
                        contentDescription = stringResource(R.string.progress_share_preview_title),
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

            val chooserTitle = stringResource(R.string.progress_share_chooser)
            ForgePrimaryButton(
                text = stringResource(R.string.summary_share_as_image),
                icon = Icons.Default.Share,
                enabled = previewBitmap != null && !isSharing,
                loading = isSharing,
                tooltip = stringResource(R.string.tooltip_progress_share_image),
                onClick = {
                    val bmp = previewBitmap ?: return@ForgePrimaryButton
                    isSharing = true
                    scope.launch {
                        try {
                            val file = withContext(Dispatchers.IO) {
                                ProgressShareReportRenderer.savePngToShareCache(context, bmp)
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
                tooltip = stringResource(R.string.tooltip_progress_share_pdf),
                onClick = {
                    isSharing = true
                    scope.launch {
                        try {
                            val file = withContext(Dispatchers.IO) {
                                ProgressShareReportRenderer.savePdfToShareCache(context, data, themeColor)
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
