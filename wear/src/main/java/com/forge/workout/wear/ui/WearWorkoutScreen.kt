package com.forge.workout.wear.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.forge.workout.wear.data.WearAlertPlayer
import com.forge.workout.wear.data.WearClockAnchor
import com.forge.workout.wear.data.WearConnectionState
import com.forge.workout.wear.data.WearHaptics
import com.forge.workout.wear.data.WearRestAlertScheduler
import com.forge.workout.wear.data.WearRestAlertTracker
import com.forge.workout.wear.data.WearRestSoundOverride
import com.forge.workout.wear.data.WearRestSoundPolicy
import com.forge.workout.wear.protocol.WearCommand
import com.forge.workout.wear.protocol.WearWorkoutSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun WearWorkoutScreen(
    snapshot: WearWorkoutSnapshot,
    clockAnchor: WearClockAnchor?,
    connectionState: WearConnectionState,
    restSoundOverride: WearRestSoundOverride,
    haptics: WearHaptics,
    alertPlayer: WearAlertPlayer,
    onToggleRestSound: () -> Unit,
    onSendCommand: (WearCommand) -> Unit,
    onRequestSync: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val strings = remember(snapshot.languageCode) { WearUiStrings.forLanguage(snapshot.languageCode) }
    val effectiveRestSoundEnabled = WearRestSoundPolicy.effectiveSoundEnabled(
        phoneSoundEnabled = snapshot.soundEnabled,
        override = restSoundOverride,
    )

    val view = LocalView.current
    DisposableEffect(snapshot.hasActiveSession) {
        view.keepScreenOn = snapshot.hasActiveSession
        onDispose { view.keepScreenOn = false }
    }

    // Foreground completion alert loop only runs while RESUMED so lowering the wrist lets
    // WearRestAlertReceiver deliver the completion notification reliably.
    LaunchedEffect(
        lifecycleOwner,
        snapshot.hasActiveSession,
        snapshot.rest.isActive,
        snapshot.rest.isPaused,
        snapshot.rest.targetEndsAtEpochMs,
        effectiveRestSoundEnabled,
        snapshot.vibrationEnabled,
        clockAnchor,
    ) {
        if (!snapshot.hasActiveSession || !snapshot.rest.isActive || snapshot.rest.isPaused) return@LaunchedEffect
        val target = snapshot.rest.targetEndsAtEpochMs
        if (target <= 0L) return@LaunchedEffect

        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val now = clockAnchor?.effectiveNowEpochMs(
                    SystemClock.elapsedRealtime(),
                    System.currentTimeMillis(),
                ) ?: System.currentTimeMillis()
                val remainingMs = target - now
                if (remainingMs <= 0L) {
                    if ((now - target) < 10_000L) {
                        val claimed = withContext(Dispatchers.IO) {
                            WearRestAlertTracker.tryMarkAlerted(context, target)
                        }
                        if (claimed) {
                            WearRestAlertScheduler.cancelAlarm(context)
                            alertPlayer.playRestComplete(
                                soundEnabled = effectiveRestSoundEnabled,
                                vibrationEnabled = snapshot.vibrationEnabled,
                            )
                        }
                    }
                    break
                }
                delay(minOf(250L, remainingMs))
            }
        }
    }

    ForgeWearTheme(themeColorName = snapshot.themeColorName) {
        val p = LocalWearPalette.current
        val bgGradient = remember(p.accent) {
            Brush.radialGradient(
                colors = listOf(p.accent.copy(alpha = 0.13f), Color.Transparent),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(p.background)
                .background(bgGradient),
        ) {
            if (!snapshot.hasActiveSession) {
                IdleWatchScreen(
                    strings = strings,
                    connectionState = connectionState,
                    restSoundEnabled = effectiveRestSoundEnabled,
                    onToggleRestSound = {
                        haptics.tap(enabled = snapshot.vibrationEnabled)
                        onToggleRestSound()
                    },
                    onRefresh = {
                        haptics.tap(enabled = snapshot.vibrationEnabled)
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
                            clockAnchor = clockAnchor,
                            strings = strings,
                            haptics = haptics,
                            restSoundEnabled = effectiveRestSoundEnabled,
                            onToggleRestSound = onToggleRestSound,
                            onSendCommand = onSendCommand,
                        )
                        1 -> QuickAdjustWatchPage(
                            snapshot = snapshot,
                            strings = strings,
                            haptics = haptics,
                            isPageActive = pagerState.currentPage == 1,
                            onSendCommand = onSendCommand,
                            onCompleteSetAndReturn = { setId ->
                                onSendCommand(WearCommand(type = WearCommand.Type.COMPLETE_SET, setId = setId))
                                scope.launch { pagerState.animateScrollToPage(0) }
                            },
                        )
                        else -> OutlineWatchPage(
                            snapshot = snapshot,
                            strings = strings,
                            isPageActive = pagerState.currentPage == 2,
                            restSoundEnabled = effectiveRestSoundEnabled,
                            onToggleRestSound = {
                                haptics.tap(enabled = snapshot.vibrationEnabled)
                                onToggleRestSound()
                            },
                            onSelectEntry = { idx ->
                                haptics.tap(enabled = snapshot.vibrationEnabled)
                                onSendCommand(WearCommand(type = WearCommand.Type.SELECT_EXERCISE, entryIndex = idx))
                                scope.launch { pagerState.animateScrollToPage(0) }
                            },
                        )
                    }
                }

                if (connectionState == WearConnectionState.PHONE_UNREACHABLE) {
                    DisconnectedPill(
                        label = strings.disconnectedShort,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 15.dp),
                    )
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
private fun MainWorkoutWatchPage(
    snapshot: WearWorkoutSnapshot,
    clockAnchor: WearClockAnchor?,
    strings: WearUiStrings,
    haptics: WearHaptics,
    restSoundEnabled: Boolean,
    onToggleRestSound: () -> Unit,
    onSendCommand: (WearCommand) -> Unit,
) {
    val p = LocalWearPalette.current
    val allDone = snapshot.totalSetsTotal > 0 && snapshot.completedSetsTotal >= snapshot.totalSetsTotal

    if (snapshot.rest.isActive) {
        RestWatchView(
            snapshot = snapshot,
            clockAnchor = clockAnchor,
            strings = strings,
            haptics = haptics,
            restSoundEnabled = restSoundEnabled,
            onToggleRestSound = onToggleRestSound,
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
            restSoundEnabled = restSoundEnabled,
            onToggleRestSound = {
                haptics.tap(enabled = snapshot.vibrationEnabled)
                onToggleRestSound()
            },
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

        // Top section: exercise counter + optional paused/unilateral pills + exercise title
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp, start = 34.dp, end = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = strings.exerciseCounter(
                        snapshot.focusedEntryIndex + 1,
                        snapshot.entryCount.coerceAtLeast(1),
                    ).uppercase(),
                    color = p.onAccentTint,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                )
                if (snapshot.isPaused) {
                    Text(
                        text = strings.pausedBadge,
                        color = p.onAccentTint,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(p.accentTint)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                } else if (entry.isUnilateral) {
                    Text(
                        text = when {
                            entry.useHalfSets && currentSet?.isHalfCompleted == true -> strings.unilateralSecondSideTag
                            entry.useHalfSets -> strings.unilateralFirstSideTag
                            else -> strings.unilateralTag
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

        // Center section: [◀] center metrics [▶]
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleNavButton(
                enabled = hasPrev,
                isNext = false,
                contentDescription = strings.prevExerciseDesc,
                onClick = {
                    haptics.tap(enabled = snapshot.vibrationEnabled)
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
                                fontSize = 25.sp,
                                fontWeight = FontWeight.ExtraBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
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
                                fontSize = 10.5.sp,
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
                                    fontSize = 23.sp,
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
                contentDescription = strings.nextExerciseDesc,
                onClick = {
                    haptics.tap(enabled = snapshot.vibrationEnabled)
                    onSendCommand(WearCommand(type = WearCommand.Type.NEXT_EXERCISE))
                },
            )
        }

        // Bottom controls: Complete Set pill + round Manual Rest button
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (completeLabel != null && currentSet != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(96.dp)
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(p.accent)
                            .clickable(role = Role.Button) {
                                haptics.tap(enabled = snapshot.vibrationEnabled)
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
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(p.surfaceElevated)
                            .border(1.dp, p.border, CircleShape)
                            .clickable(role = Role.Button) {
                                haptics.tap(enabled = snapshot.vibrationEnabled)
                                onSendCommand(WearCommand(type = WearCommand.Type.START_MANUAL_REST))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = strings.startRestBtn,
                            tint = p.inkPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(CircleShape)
                        .background(p.surfaceElevated)
                        .border(1.dp, p.border, CircleShape)
                        .clickable(role = Role.Button) {
                            haptics.tap(enabled = snapshot.vibrationEnabled)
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
