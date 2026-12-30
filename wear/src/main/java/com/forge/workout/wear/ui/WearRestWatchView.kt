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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.forge.workout.wear.data.WearClockAnchor
import com.forge.workout.wear.data.WearHaptics
import com.forge.workout.wear.protocol.WearCommand
import com.forge.workout.wear.protocol.WearWorkoutSnapshot
import kotlinx.coroutines.delay
import kotlin.math.ceil

@Composable
internal fun RestWatchView(
    snapshot: WearWorkoutSnapshot,
    clockAnchor: WearClockAnchor?,
    strings: WearUiStrings,
    haptics: WearHaptics,
    restSoundEnabled: Boolean,
    onToggleRestSound: () -> Unit,
    onSendCommand: (WearCommand) -> Unit,
) {
    val p = LocalWearPalette.current
    val rest = snapshot.rest

    // Isolated 4 Hz clock ticker so only the rest view recomposes during countdowns.
    val nowEpochMs by produceState(
        initialValue = clockAnchor?.effectiveNowEpochMs(
            SystemClock.elapsedRealtime(),
            System.currentTimeMillis(),
        ) ?: System.currentTimeMillis(),
        rest.isActive,
        rest.isPaused,
        rest.targetEndsAtEpochMs,
        clockAnchor,
    ) {
        while (rest.isActive && !rest.isPaused) {
            value = clockAnchor?.effectiveNowEpochMs(
                SystemClock.elapsedRealtime(),
                System.currentTimeMillis(),
            ) ?: System.currentTimeMillis()
            delay(250L)
        }
        value = clockAnchor?.effectiveNowEpochMs(
            SystemClock.elapsedRealtime(),
            System.currentTimeMillis(),
        ) ?: System.currentTimeMillis()
    }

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

        // Top section: rest state label + upcoming/current exercise name
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp, start = 34.dp, end = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = when {
                    expired -> strings.restOverLabel
                    rest.isPaused -> strings.restPausedLabel
                    isTransitioning -> strings.nextExerciseLabel
                    else -> strings.restLabel
                },
                color = if (expired) p.success else p.onAccentTint,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
            )
            if (entry != null) {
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
        }

        // Center cluster: -15s / +15s controls + countdown + bare set summary
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
            ) {
                val minusEnabled = !expired
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(width = 36.dp, height = 34.dp)
                        .clip(CircleShape)
                        .background(if (minusEnabled) p.surfaceElevated else p.surface)
                        .border(
                            1.dp,
                            if (minusEnabled) p.border else p.border.copy(alpha = 0.45f),
                            CircleShape,
                        )
                        .clickable(enabled = minusEnabled, role = Role.Button) {
                            haptics.tap(enabled = snapshot.vibrationEnabled)
                            onSendCommand(
                                WearCommand(
                                    type = WearCommand.Type.EXTEND_REST_15,
                                    deltaInt = -15,
                                ),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "-15s",
                        color = if (minusEnabled) p.inkPrimary else p.inkSecondary.copy(alpha = 0.45f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Text(
                    text = formatSecondsClock(displaySec),
                    color = if (expired) p.success else p.inkPrimary,
                    fontSize = if (displaySec < 0) 31.sp else 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.align(Alignment.Center),
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(width = 36.dp, height = 34.dp)
                        .clip(CircleShape)
                        .background(p.surfaceElevated)
                        .border(1.dp, p.border, CircleShape)
                        .clickable(role = Role.Button) {
                            haptics.tap(enabled = snapshot.vibrationEnabled)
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
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (entry != null && entry.currentSet != null) {
                val summary = formatSetSummary(entry, entry.currentSet!!, strings, includeModeTag = true)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = summary,
                    color = p.inkSecondary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 30.dp),
                )
            }
        }

        // Bottom controls: Done (overtime) or Pause/Stop (active)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (expired) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RestSoundToggleButton(
                        soundEnabled = restSoundEnabled,
                        contentDescription = if (restSoundEnabled) {
                            strings.muteRestBeepDesc
                        } else {
                            strings.unmuteRestBeepDesc
                        },
                        size = 38.dp,
                        iconSize = 18.dp,
                        onClick = {
                            haptics.tap(enabled = snapshot.vibrationEnabled)
                            onToggleRestSound()
                        },
                    )
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(p.success)
                            .clickable(role = Role.Button) {
                                haptics.tap(enabled = snapshot.vibrationEnabled)
                                onSendCommand(WearCommand(type = WearCommand.Type.SKIP_REST))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = strings.skipBtn,
                            tint = p.onSuccess,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RestSoundToggleButton(
                        soundEnabled = restSoundEnabled,
                        contentDescription = if (restSoundEnabled) {
                            strings.muteRestBeepDesc
                        } else {
                            strings.unmuteRestBeepDesc
                        },
                        size = 36.dp,
                        iconSize = 17.dp,
                        onClick = {
                            haptics.tap(enabled = snapshot.vibrationEnabled)
                            onToggleRestSound()
                        },
                    )

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(p.accent)
                            .clickable(role = Role.Button) {
                                haptics.tap(enabled = snapshot.vibrationEnabled)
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
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(p.surfaceElevated)
                            .border(1.dp, p.border, CircleShape)
                            .clickable(role = Role.Button) {
                                haptics.tap(enabled = snapshot.vibrationEnabled)
                                onSendCommand(WearCommand(type = WearCommand.Type.SKIP_REST))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = strings.skipBtn,
                            tint = p.inkPrimary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
    }
}
