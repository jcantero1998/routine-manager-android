package com.forge.workout.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.forge.workout.wear.data.WearAlertPlayer
import com.forge.workout.wear.data.WearConnectionState
import com.forge.workout.wear.data.WearHaptics
import com.forge.workout.wear.data.WearRestAlertScheduler
import com.forge.workout.wear.data.WearRestAlertTracker
import com.forge.workout.wear.protocol.WearCommand
import com.forge.workout.wear.protocol.WearEntrySummary
import com.forge.workout.wear.protocol.WearWorkoutSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

@Composable
fun WearWorkoutScreen(
    snapshot: WearWorkoutSnapshot,
    connectionState: WearConnectionState,
    haptics: WearHaptics,
    alertPlayer: WearAlertPlayer,
    onSendCommand: (WearCommand) -> Unit,
    onRequestSync: () -> Unit,
) {
    val context = LocalContext.current
    val strings = remember(snapshot.languageCode) { WearUiStrings.forLanguage(snapshot.languageCode) }
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val view = LocalView.current
    DisposableEffect(snapshot.hasActiveSession) {
        view.keepScreenOn = snapshot.hasActiveSession
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(
        snapshot.rest.isActive,
        snapshot.rest.isPaused,
        snapshot.rest.targetEndsAtEpochMs,
        snapshot.soundEnabled,
        snapshot.vibrationEnabled,
    ) {
        while (snapshot.rest.isActive && !snapshot.rest.isPaused) {
            val now = System.currentTimeMillis()
            nowEpochMs = now
            val target = snapshot.rest.targetEndsAtEpochMs
            if (target > 0L && now >= target && (now - target) < 10_000L &&
                WearRestAlertTracker.tryMarkAlerted(context, target)
            ) {
                WearRestAlertScheduler.cancel(context)
                alertPlayer.playRestComplete(
                    soundEnabled = snapshot.soundEnabled,
                    vibrationEnabled = snapshot.vibrationEnabled,
                )
            }
            delay(250L)
        }
        nowEpochMs = System.currentTimeMillis()
    }

    ForgeWearTheme(themeColorName = snapshot.themeColorName) {
        val p = LocalWearPalette.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(p.background)
                .background(
                    Brush.radialGradient(
                        colors = listOf(p.accent.copy(alpha = 0.13f), Color.Transparent),
                    ),
                ),
        ) {
            if (!snapshot.hasActiveSession) {
                IdleWatchScreen(
                    strings = strings,
                    connectionState = connectionState,
                    onRefresh = {
                        haptics.tap()
                        onRequestSync()
                    },
                )
            } else {
                val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
                val scope = rememberCoroutineScope()

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    when (page) {
                        0 -> MainWorkoutWatchPage(
                            snapshot = snapshot,
                            strings = strings,
                            nowEpochMs = nowEpochMs,
                            haptics = haptics,
                            onSendCommand = onSendCommand,
                        )
                        1 -> QuickAdjustWatchPage(
                            snapshot = snapshot,
                            strings = strings,
                            haptics = haptics,
                            isPageActive = pagerState.currentPage == 1,
                            onSendCommand = onSendCommand,
                        )
                        else -> OutlineWatchPage(
                            snapshot = snapshot,
                            strings = strings,
                            onSelectEntry = { idx ->
                                haptics.tap()
                                onSendCommand(WearCommand(type = WearCommand.Type.SELECT_EXERCISE, entryIndex = idx))
                                scope.launch { pagerState.animateScrollToPage(0) }
                            },
                        )
                    }
                }

                // Page indicator dots along bottom curve
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(3) { idx ->
                        val active = pagerState.currentPage == idx
                        Box(
                            modifier = Modifier
                                .size(if (active) 5.dp else 3.5.dp)
                                .clip(CircleShape)
                                .background(if (active) p.accent else p.border),
                        )
                    }
                }
            }

            TimeText()
        }
    }
}

@Composable
private fun IdleWatchScreen(
    strings: WearUiStrings,
    connectionState: WearConnectionState,
    onRefresh: () -> Unit,
) {
    val p = LocalWearPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(p.accentTint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.FitnessCenter,
                contentDescription = null,
                tint = p.accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = strings.idleTitle,
            color = p.inkPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (connectionState == WearConnectionState.PHONE_UNREACHABLE) {
                strings.phoneUnreachable
            } else {
                strings.idleSubtitle
            },
            color = p.inkSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(p.surfaceElevated)
                .border(1.dp, p.border, CircleShape)
                .clickable(onClick = onRefresh)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = p.inkPrimary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = strings.refresh,
                color = p.inkPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun MainWorkoutWatchPage(
    snapshot: WearWorkoutSnapshot,
    strings: WearUiStrings,
    nowEpochMs: Long,
    haptics: WearHaptics,
    onSendCommand: (WearCommand) -> Unit,
) {
    val p = LocalWearPalette.current
    val allDone = snapshot.totalSetsTotal > 0 && snapshot.completedSetsTotal >= snapshot.totalSetsTotal
    val isRestLive = snapshot.rest.isActive

    if (isRestLive) {
        RestWatchView(
            snapshot = snapshot,
            strings = strings,
            nowEpochMs = nowEpochMs,
            haptics = haptics,
            onSendCommand = onSendCommand,
        )
        return
    }

    if (allDone) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(p.successTint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = p.success,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = strings.allDoneTitle,
                color = p.inkPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${snapshot.completedSetsTotal}/${snapshot.totalSetsTotal} · ${strings.allDoneSubtitle}",
                color = p.inkSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val entry = snapshot.currentEntry
    if (entry == null) {
        IdleWatchScreen(
            strings = strings,
            connectionState = WearConnectionState.CONNECTED,
            onRefresh = { onSendCommand(WearCommand(type = WearCommand.Type.REQUEST_SYNC)) },
        )
        return
    }

    val currentSet = entry.currentSet
    val completeLabel = when {
        currentSet == null -> null
        entry.useHalfSets && currentSet.isHalfCompleted -> strings.secondSideBtn
        entry.useHalfSets -> strings.firstSideBtn
        else -> strings.completeSetBtn(currentSet.position + 1)
    }

    val hasPrev = snapshot.focusedEntryIndex > 0
    val hasNext = snapshot.focusedEntryIndex < snapshot.entryCount - 1

    Box(modifier = Modifier.fillMaxSize()) {
        // Open-top symmetric session progress arc (leaves clean 70 deg gap for TimeText)
        val sessionFraction = if (snapshot.totalSetsTotal > 0) {
            (snapshot.completedSetsTotal.toFloat() / snapshot.totalSetsTotal.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
        ) {
            val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = p.border.copy(alpha = 0.45f),
                startAngle = -55f,
                sweepAngle = 290f,
                useCenter = false,
                style = stroke,
            )
            if (sessionFraction > 0f) {
                drawArc(
                    color = p.accent.copy(alpha = 0.75f),
                    startAngle = -55f,
                    sweepAngle = 290f * sessionFraction,
                    useCenter = false,
                    style = stroke,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 25.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top section (narrow top chord): exercise counter + unilateral pill + exercise title
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 34.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = strings.exerciseCounter(
                            snapshot.focusedEntryIndex + 1,
                            snapshot.entryCount.coerceAtLeast(1),
                        ),
                        color = p.inkSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (entry.isUnilateral) {
                        Text(
                            text = if (entry.useHalfSets && currentSet?.isHalfCompleted == true) {
                                "UNILAT. · 2º"
                            } else if (entry.useHalfSets) {
                                "UNILAT. · 1º"
                            } else {
                                "UNILAT."
                            },
                            color = p.onAccentTint,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(p.accentTint)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = entry.exerciseName,
                    color = p.inkPrimary,
                    fontSize = 13.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            // Equator section (true vertical center, widest part of circle): [◀]  center metrics  [▶]
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleNavButton(
                        enabled = hasPrev,
                        isNext = false,
                        onClick = {
                            haptics.tap()
                            onSendCommand(WearCommand(type = WearCommand.Type.PREV_EXERCISE))
                        },
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (currentSet == null) {
                            Text(
                                text = strings.exerciseDone,
                                color = p.success,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val weightText = currentSet.weightFormatted
                                    ?: if (entry.usesBodyweight) strings.bodyweight else null
                                val modeTag = resolveWeightModeLabel(entry, currentSet.weightDisplayValue, strings)

                                if (weightText != null) {
                                    Text(
                                        text = weightText,
                                        color = p.inkPrimary,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                    )
                                    if (modeTag != null) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = modeTag,
                                            color = p.onAccentTint,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(p.accentTint)
                                                .padding(horizontal = 6.dp, vertical = 1.dp),
                                        )
                                    }
                                    val targetParts = buildList {
                                        currentSet.repsFormatted?.let { add("$it ${strings.repsUnit}") }
                                        currentSet.durationFormatted?.let { add(it) }
                                        currentSet.distanceFormatted?.let { add(it) }
                                        add(strings.setLabel(currentSet.position + 1, entry.totalSets))
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = targetParts.joinToString(" · "),
                                        color = p.inkSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                } else {
                                    val primaryTarget = buildList {
                                        currentSet.repsFormatted?.let { add("$it ${strings.repsUnit}") }
                                        currentSet.durationFormatted?.let { add(it) }
                                        currentSet.distanceFormatted?.let { add(it) }
                                    }.joinToString(" · ")
                                    if (primaryTarget.isNotEmpty()) {
                                        Text(
                                            text = primaryTarget,
                                            color = p.inkPrimary,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            style = TextStyle(fontFeatureSettings = "tnum"),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                    }
                                    Text(
                                        text = strings.setLabel(currentSet.position + 1, entry.totalSets),
                                        color = p.inkSecondary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(p.surfaceElevated)
                                            .border(1.dp, p.border, CircleShape)
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }

                    CircleNavButton(
                        enabled = hasNext,
                        isNext = true,
                        onClick = {
                            haptics.tap()
                            onSendCommand(WearCommand(type = WearCommand.Type.NEXT_EXERCISE))
                        },
                    )
                }
            }

            // Bottom section (narrow bottom chord): Complete Set pill + round Manual Rest button
            if (completeLabel != null && currentSet != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(88.dp)
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(p.accent)
                            .clickable {
                                haptics.tap()
                                onSendCommand(
                                    WearCommand(
                                        type = WearCommand.Type.COMPLETE_SET,
                                        setId = currentSet.setId,
                                    ),
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = completeLabel,
                            color = p.onAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(p.surfaceElevated)
                            .border(1.dp, p.border, CircleShape)
                            .clickable {
                                haptics.tap()
                                onSendCommand(WearCommand(type = WearCommand.Type.START_MANUAL_REST))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = strings.startRestBtn,
                            tint = p.inkPrimary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(p.surfaceElevated)
                        .border(1.dp, p.border, CircleShape)
                        .clickable {
                            haptics.tap()
                            onSendCommand(WearCommand(type = WearCommand.Type.START_MANUAL_REST))
                        }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = p.inkPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = strings.startRestBtn,
                        color = p.inkPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun RestWatchView(
    snapshot: WearWorkoutSnapshot,
    strings: WearUiStrings,
    nowEpochMs: Long,
    haptics: WearHaptics,
    onSendCommand: (WearCommand) -> Unit,
) {
    val p = LocalWearPalette.current
    val rest = snapshot.rest
    val expired = rest.isExpired(nowEpochMs)
    val remMs = rest.remainingMs(nowEpochMs)
    val displaySec = if (expired) {
        -(rest.overtimeMs(nowEpochMs) / 1000L).toInt()
    } else {
        ceil(remMs / 1000.0).toInt().coerceAtLeast(0)
    }
    val totalMs = (rest.totalDurationSeconds.coerceAtLeast(1) * 1000L).toFloat()
    val progress = if (expired) 1f else (remMs.toFloat() / totalMs).coerceIn(0f, 1f)

    val entry = snapshot.currentEntry
    val isTransitioning = entry != null &&
        rest.completedExerciseName.isNotBlank() &&
        rest.completedExerciseName != entry.exerciseName

    Box(modifier = Modifier.fillMaxSize()) {
        // Open-top symmetric countdown arc (clean 70 deg gap at 12 o'clock for TimeText)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
        ) {
            val stroke = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
            if (expired) {
                drawArc(
                    color = p.success,
                    startAngle = -55f,
                    sweepAngle = 290f,
                    useCenter = false,
                    style = stroke,
                )
            } else {
                drawArc(
                    color = p.accent.copy(alpha = 0.18f),
                    startAngle = -55f,
                    sweepAngle = 290f,
                    useCenter = false,
                    style = stroke,
                )
                drawArc(
                    color = p.accent,
                    startAngle = -55f,
                    sweepAngle = 290f * progress,
                    useCenter = false,
                    style = stroke,
                )
            }
        }

        Text(
            text = when {
                expired -> strings.restOverLabel
                rest.isPaused -> strings.restPausedLabel
                isTransitioning -> strings.nextExerciseLabel
                else -> strings.restLabel
            },
            color = if (expired) p.success else p.onAccentTint,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 26.dp, start = 36.dp, end = 36.dp),
        )

        // Exact geometric center (50%, 50%): symmetric -15s / +15s controls + dead-center countdown
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
        ) {
            val minusEnabled = !expired
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(width = 36.dp, height = 30.dp)
                    .clip(CircleShape)
                    .background(if (minusEnabled) p.surfaceElevated else p.surface)
                    .border(
                        1.dp,
                        if (minusEnabled) p.border else p.border.copy(alpha = 0.45f),
                        CircleShape,
                    )
                    .then(
                        if (minusEnabled) {
                            Modifier.clickable {
                                haptics.tap()
                                onSendCommand(
                                    WearCommand(
                                        type = WearCommand.Type.EXTEND_REST_15,
                                        deltaInt = -15,
                                    ),
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "-15s",
                    color = if (minusEnabled) p.inkPrimary else p.inkSecondary.copy(alpha = 0.45f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Text(
                text = formatSecondsClock(displaySec),
                color = if (expired) p.success else p.inkPrimary,
                fontSize = if (displaySec < 0) 27.sp else 30.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.align(Alignment.Center),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = 36.dp, height = 30.dp)
                    .clip(CircleShape)
                    .background(p.surfaceElevated)
                    .border(1.dp, p.border, CircleShape)
                    .clickable {
                        haptics.tap()
                        onSendCommand(
                            WearCommand(
                                type = WearCommand.Type.EXTEND_REST_15,
                                deltaInt = 15,
                            ),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+15s",
                    color = p.inkPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Lower cluster: optional upcoming prep chip + Done (overtime) or Pause/Stop (active)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (entry != null && entry.currentSet != null) {
                val s = entry.currentSet!!
                val modeTag = resolveWeightModeLabel(entry, s.weightDisplayValue, strings)
                val summary = buildList {
                    if (isTransitioning) add(entry.exerciseName)
                    s.weightFormatted?.let { w ->
                        add(if (modeTag != null) "$w ($modeTag)" else w)
                    }
                    s.repsFormatted?.let { add("$it ${strings.repsUnit}") }
                    add(strings.setLabel(s.position + 1, entry.totalSets))
                }.joinToString(" · ")
                Text(
                    text = "${strings.upNextPrefix} $summary",
                    color = p.inkSecondary,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 26.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.surface)
                        .border(1.dp, p.border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
                Spacer(Modifier.height(6.dp))
            }

            if (expired) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(p.success)
                        .clickable {
                            haptics.tap()
                            onSendCommand(WearCommand(type = WearCommand.Type.SKIP_REST))
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = strings.skipBtn,
                        tint = p.onAccent,
                        modifier = Modifier.size(21.dp),
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(p.accent)
                            .clickable {
                                haptics.tap()
                                onSendCommand(
                                    WearCommand(
                                        type = if (rest.isPaused) {
                                            WearCommand.Type.RESUME_REST
                                        } else {
                                            WearCommand.Type.PAUSE_REST
                                        },
                                    ),
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (rest.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (rest.isPaused) strings.resumeBtn else strings.pauseBtn,
                            tint = p.onAccent,
                            modifier = Modifier.size(19.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(p.surfaceElevated)
                            .border(1.dp, p.border, CircleShape)
                            .clickable {
                                haptics.tap()
                                onSendCommand(WearCommand(type = WearCommand.Type.SKIP_REST))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = strings.skipBtn,
                            tint = p.inkPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAdjustWatchPage(
    snapshot: WearWorkoutSnapshot,
    strings: WearUiStrings,
    haptics: WearHaptics,
    isPageActive: Boolean,
    onSendCommand: (WearCommand) -> Unit,
) {
    val p = LocalWearPalette.current
    val entry = snapshot.currentEntry
    val set = entry?.currentSet
    var selectedTarget by remember { mutableStateOf("weight") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isPageActive) {
        if (isPageActive) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    if (entry == null || set == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = strings.exerciseDone, color = p.inkSecondary, fontSize = 13.sp)
        }
        return
    }

    val weightStep = snapshot.weightStepDisplay.takeIf { it > 0.0 } ?: 2.5

    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onRotaryScrollEvent { event ->
                val dir = if (event.verticalScrollPixels > 0f) 1 else if (event.verticalScrollPixels < 0f) -1 else 0
                if (dir != 0) {
                    haptics.tap()
                    if (selectedTarget == "weight" && entry.tracksWeight) {
                        onSendCommand(
                            WearCommand(
                                type = WearCommand.Type.ADJUST_WEIGHT,
                                setId = set.setId,
                                deltaDouble = dir * weightStep,
                            ),
                        )
                    } else if (entry.tracksReps) {
                        onSendCommand(
                            WearCommand(
                                type = WearCommand.Type.ADJUST_REPS,
                                setId = set.setId,
                                deltaInt = dir,
                            ),
                        )
                    }
                }
                true
            }
            .padding(top = 26.dp, bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = strings.adjustTitle,
            color = p.inkSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (entry.tracksWeight) {
                    val selected = selectedTarget == "weight"
                    AdjustStepperCard(
                        header = strings.weightHeader,
                        value = set.weightFormatted ?: "0 ${snapshot.weightUnitSymbol}",
                        selected = selected,
                        onSelect = { selectedTarget = "weight" },
                        onDecrement = {
                            selectedTarget = "weight"
                            haptics.tap()
                            onSendCommand(
                                WearCommand(
                                    type = WearCommand.Type.ADJUST_WEIGHT,
                                    setId = set.setId,
                                    deltaDouble = -weightStep,
                                ),
                            )
                        },
                        onIncrement = {
                            selectedTarget = "weight"
                            haptics.tap()
                            onSendCommand(
                                WearCommand(
                                    type = WearCommand.Type.ADJUST_WEIGHT,
                                    setId = set.setId,
                                    deltaDouble = weightStep,
                                ),
                            )
                        },
                    )
                }

                if (entry.tracksReps) {
                    val selected = selectedTarget == "reps" || !entry.tracksWeight
                    AdjustStepperCard(
                        header = strings.repsHeader,
                        value = set.reps?.toString() ?: set.repsFormatted ?: "0",
                        selected = selected,
                        onSelect = { selectedTarget = "reps" },
                        onDecrement = {
                            selectedTarget = "reps"
                            haptics.tap()
                            onSendCommand(
                                WearCommand(
                                    type = WearCommand.Type.ADJUST_REPS,
                                    setId = set.setId,
                                    deltaInt = -1,
                                ),
                            )
                        },
                        onIncrement = {
                            selectedTarget = "reps"
                            haptics.tap()
                            onSendCommand(
                                WearCommand(
                                    type = WearCommand.Type.ADJUST_REPS,
                                    setId = set.setId,
                                    deltaInt = 1,
                                ),
                            )
                        },
                    )
                }
            }
        }

        val completeLabel = when {
            entry.useHalfSets && set.isHalfCompleted -> strings.secondSideBtn
            entry.useHalfSets -> strings.firstSideBtn
            else -> strings.completeSetBtn(set.position + 1)
        }
        Box(
            modifier = Modifier
                .width(114.dp)
                .height(32.dp)
                .clip(CircleShape)
                .background(p.accent)
                .clickable {
                    haptics.tap()
                    onSendCommand(WearCommand(type = WearCommand.Type.COMPLETE_SET, setId = set.setId))
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = completeLabel,
                color = p.onAccent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun AdjustStepperCard(
    header: String,
    value: String,
    selected: Boolean,
    onSelect: () -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    val p = LocalWearPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(p.surface)
            .border(1.dp, if (selected) p.accent else p.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(p.surfaceElevated)
                .clickable(onClick = onDecrement),
            contentAlignment = Alignment.Center,
        ) {
            Text("−", color = p.inkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = header,
                color = p.inkSecondary,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = value,
                color = p.inkPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }

        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(p.surfaceElevated)
                .clickable(onClick = onIncrement),
            contentAlignment = Alignment.Center,
        ) {
            Text("+", color = p.inkPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun OutlineWatchPage(
    snapshot: WearWorkoutSnapshot,
    strings: WearUiStrings,
    onSelectEntry: (Int) -> Unit,
) {
    val p = LocalWearPalette.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 36.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            Text(
                text = snapshot.routineName.ifBlank { strings.outlineTitle },
                color = p.inkSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
            )
        }
        itemsIndexed(snapshot.entriesOutline, key = { _, item -> item.entryId }) { idx, item ->
            val isFocused = idx == snapshot.focusedEntryIndex
            val isDone = item.totalSets > 0 && item.completedSets >= item.totalSets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isFocused) p.accentTint else p.surface)
                    .border(
                        1.dp,
                        if (isFocused) p.accent else p.border,
                        RoundedCornerShape(14.dp),
                    )
                    .clickable { onSelectEntry(idx) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = item.exerciseName,
                    color = if (isFocused) p.onAccentTint else p.inkPrimary,
                    fontSize = 12.sp,
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isDone) "✓ ${item.completedSets}/${item.totalSets}" else "${item.completedSets}/${item.totalSets}",
                    color = if (isDone) p.success else p.inkSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

@Composable
private fun CircleNavButton(
    enabled: Boolean,
    isNext: Boolean,
    onClick: () -> Unit,
) {
    val p = LocalWearPalette.current
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(if (enabled) p.surfaceElevated else p.surface)
            .border(1.dp, if (enabled) p.border else p.surface, CircleShape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isNext) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft,
            contentDescription = null,
            tint = if (enabled) p.inkPrimary else p.border,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun resolveWeightModeLabel(
    entry: WearEntrySummary,
    weightDisplayValue: Double?,
    strings: WearUiStrings,
): String? {
    val w = weightDisplayValue ?: return null
    val base = when {
        entry.isAssisted || (entry.usesBodyweight && w < 0.0) -> strings.assistedTag
        entry.usesBodyweight && w > 0.0 -> strings.addedTag
        entry.weightCountMode == "PER_SIDE" -> strings.perSideTag
        else -> strings.totalTag
    }
    return if (!entry.weightIncludesBar && entry.barWeightDisplay != null) {
        "$base ${strings.plusBarTag(entry.barWeightDisplay!!)}"
    } else {
        base
    }
}

private fun formatSecondsClock(totalSeconds: Int): String {
    val prefix = if (totalSeconds < 0) "-" else ""
    val s = abs(totalSeconds)
    return String.format(Locale.US, "%s%02d:%02d", prefix, s / 60, s % 60)
}
