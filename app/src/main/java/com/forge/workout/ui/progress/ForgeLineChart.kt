package com.forge.workout.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.stats.SeriesPoint
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.abs

@Composable
fun ForgeLineChart(
    points: List<SeriesPoint>,
    prSessionIds: Set<String>,
    valueFormatter: (Double) -> String,
    modifier: Modifier = Modifier,
    lineColor: Color = ForgeThemeTokens.colors.accent,
    prColor: Color = ForgeThemeTokens.colors.accent,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.chart_not_enough_data),
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkMuted,
            )
        }
        return
    }

    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val activePoint = selectedIndex?.let { points.getOrNull(it) } ?: points.last()
    val isActivePr = activePoint.sessionId in prSessionIds

    val dateFormatter = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
    val axisDateFormat = remember(locale) { SimpleDateFormat("MMM d", locale) }

    val minVal = remember(points) { points.minOf { it.value } }
    val maxVal = remember(points) { points.maxOf { it.value } }

    Column(modifier = modifier.fillMaxWidth()) {
        // Selected / Latest readout bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceSubtle)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = if (selectedIndex != null) stringResource(R.string.chart_selected) else stringResource(R.string.chart_latest),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = dateFormatter.format(Date(activePoint.date)),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isActivePr) {
                    Text(
                        text = stringResource(R.string.common_pr_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = prColor,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = valueFormatter(activePoint.value),
                    style = ForgeNumericStyles.metricMedium,
                    color = c.inkPrimary,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        val chartDescription = "${dateFormatter.format(Date(activePoint.date))}: ${valueFormatter(activePoint.value)}"
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .semantics { contentDescription = chartDescription }
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            val tapped = nearestPointIndex(
                                touchX = offset.x,
                                width = size.width.toFloat(),
                                count = points.size,
                                horizontalPadPx = 12.dp.toPx(),
                            )
                            selectedIndex = if (selectedIndex == tapped) null else tapped
                        }
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                selectedIndex = nearestPointIndex(
                                    touchX = change.position.x,
                                    width = size.width.toFloat(),
                                    count = points.size,
                                    horizontalPadPx = 12.dp.toPx(),
                                )
                            },
                        )
                    },
            ) {
                val padX = 12.dp.toPx()
                val padTop = 14.dp.toPx()
                val padBottom = 14.dp.toPx()
                val plotWidth = (size.width - padX * 2f).coerceAtLeast(1f)
                val plotHeight = (size.height - padTop - padBottom).coerceAtLeast(1f)
                val hairlineStroke = 0.5.dp.toPx()

                // 3 horizontal 0.5dp grid hairlines (top, mid, bottom)
                listOf(0f, 0.5f, 1f).forEach { fraction ->
                    val y = padTop + plotHeight * fraction
                    drawLine(
                        color = c.hairline,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = hairlineStroke,
                    )
                }

                val valueRange = (maxVal - minVal).let { if (it <= 1e-6) 1.0 else it }
                val coords = points.mapIndexed { idx, pt ->
                    val x = if (points.size == 1) {
                        padX + plotWidth / 2f
                    } else {
                        padX + (idx.toFloat() / (points.size - 1).toFloat()) * plotWidth
                    }
                    val normY = if (maxVal - minVal <= 1e-6) {
                        0.5f
                    } else {
                        ((pt.value - minVal) / valueRange).toFloat().coerceIn(0f, 1f)
                    }
                    val y = padTop + plotHeight * (1f - normY)
                    Offset(x, y)
                }

                if (coords.size >= 2) {
                    val linePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 1 until coords.size) {
                            lineTo(coords[i].x, coords[i].y)
                        }
                    }

                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(coords.last().x, padTop + plotHeight)
                        lineTo(coords.first().x, padTop + plotHeight)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                lineColor.copy(alpha = 0.16f),
                                lineColor.copy(alpha = 0.0f),
                            ),
                            startY = padTop,
                            endY = padTop + plotHeight,
                        ),
                    )

                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                // Vertical hairline for scrubbed selection
                selectedIndex?.let { selIdx ->
                    coords.getOrNull(selIdx)?.let { selOffset ->
                        drawLine(
                            color = c.inkMuted.copy(alpha = 0.45f),
                            start = Offset(selOffset.x, padTop),
                            end = Offset(selOffset.x, padTop + plotHeight),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }

                // Data nodes
                coords.forEachIndexed { idx, center ->
                    val isPr = points[idx].sessionId in prSessionIds
                    val isSelected = selectedIndex == idx
                    when {
                        isSelected -> {
                            drawCircle(
                                color = lineColor.copy(alpha = 0.22f),
                                radius = 9.dp.toPx(),
                                center = center,
                            )
                            drawCircle(
                                color = if (isPr) prColor else lineColor,
                                radius = 4.5.dp.toPx(),
                                center = center,
                            )
                        }
                        isPr -> {
                            drawCircle(
                                color = c.canvas,
                                radius = 5.5.dp.toPx(),
                                center = center,
                            )
                            drawCircle(
                                color = prColor,
                                radius = 4.dp.toPx(),
                                center = center,
                            )
                        }
                        else -> {
                            drawCircle(
                                color = lineColor,
                                radius = 2.8.dp.toPx(),
                                center = center,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Quiet X/Y bounds footer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (points.size == 1) {
                Text(
                    text = axisDateFormat.format(Date(points.first().date)),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                )
                Text(
                    text = valueFormatter(minVal),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                )
            } else {
                Text(
                    text = axisDateFormat.format(Date(points.first().date)),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                )
                Text(
                    text = "${valueFormatter(minVal)} – ${valueFormatter(maxVal)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                )
                Text(
                    text = axisDateFormat.format(Date(points.last().date)),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                )
            }
        }
    }
}

private fun nearestPointIndex(
    touchX: Float,
    width: Float,
    count: Int,
    horizontalPadPx: Float,
): Int {
    if (count <= 1) return 0
    val plotWidth = (width - horizontalPadPx * 2f).coerceAtLeast(1f)
    var bestIdx = 0
    var bestDist = Float.MAX_VALUE
    for (i in 0 until count) {
        val x = horizontalPadPx + (i.toFloat() / (count - 1).toFloat()) * plotWidth
        val dist = abs(touchX - x)
        if (dist < bestDist) {
            bestDist = dist
            bestIdx = i
        }
    }
    return bestIdx
}
