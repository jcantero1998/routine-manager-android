package com.forge.workout.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import com.forge.workout.wear.data.WearHaptics
import com.forge.workout.wear.protocol.WearCommand
import com.forge.workout.wear.protocol.WearWorkoutSnapshot

@Composable
internal fun QuickAdjustWatchPage(
    snapshot: WearWorkoutSnapshot,
    strings: WearUiStrings,
    haptics: WearHaptics,
    isPageActive: Boolean,
    onSendCommand: (WearCommand) -> Unit,
    onCompleteSetAndReturn: (String) -> Unit,
) {
    val p = LocalWearPalette.current
    val entry = snapshot.currentEntry
    val set = entry?.currentSet
    var selectedTarget by remember { mutableStateOf("weight") }
    val focusRequester = remember { FocusRequester() }
    val rotaryAccumulator = remember { RotaryStepAccumulator(thresholdPx = 48f) }

    LaunchedEffect(isPageActive, entry?.entryId, set?.setId) {
        rotaryAccumulator.reset()
        if (isPageActive && entry != null && set != null) {
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
                // Ignore if focus host is detaching during pager animation.
            }
        }
    }

    LaunchedEffect(selectedTarget) {
        rotaryAccumulator.reset()
    }

    if (entry == null || set == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = strings.exerciseDone, color = p.inkSecondary, fontSize = 13.sp)
        }
        return
    }

    val weightStep = snapshot.weightStepDisplay.takeIf { it > 0.0 } ?: 2.5
    val hasAdjustableMetric = entry.tracksWeight || entry.tracksReps

    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onRotaryScrollEvent { event ->
                if (!hasAdjustableMetric) return@onRotaryScrollEvent false
                val steps = rotaryAccumulator.onScroll(event.verticalScrollPixels)
                if (steps != 0) {
                    haptics.tap(enabled = snapshot.vibrationEnabled)
                    if (selectedTarget == "weight" && entry.tracksWeight) {
                        onSendCommand(
                            WearCommand(
                                type = WearCommand.Type.ADJUST_WEIGHT,
                                setId = set.setId,
                                deltaDouble = steps * weightStep,
                            ),
                        )
                    } else if (entry.tracksReps) {
                        onSendCommand(
                            WearCommand(
                                type = WearCommand.Type.ADJUST_REPS,
                                setId = set.setId,
                                deltaInt = steps,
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
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (!hasAdjustableMetric) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = formatSetSummary(entry, set, strings, includeModeTag = false),
                        color = p.inkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = strings.noAdjustableMetrics,
                        color = p.inkSecondary,
                        fontSize = 10.5.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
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
                            decreaseDescription = strings.decreaseLabel(strings.weightHeader),
                            increaseDescription = strings.increaseLabel(strings.weightHeader),
                            onSelect = { selectedTarget = "weight" },
                            onDecrement = {
                                selectedTarget = "weight"
                                haptics.tap(enabled = snapshot.vibrationEnabled)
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
                                haptics.tap(enabled = snapshot.vibrationEnabled)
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
                            decreaseDescription = strings.decreaseLabel(strings.repsHeader),
                            increaseDescription = strings.increaseLabel(strings.repsHeader),
                            onSelect = { selectedTarget = "reps" },
                            onDecrement = {
                                selectedTarget = "reps"
                                haptics.tap(enabled = snapshot.vibrationEnabled)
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
                                haptics.tap(enabled = snapshot.vibrationEnabled)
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
        }

        val completeLabel = when {
            entry.useHalfSets && set.isHalfCompleted -> strings.secondSideBtn
            entry.useHalfSets -> strings.firstSideBtn
            else -> strings.completeSetBtn(set.position + 1)
        }
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(38.dp)
                .clip(CircleShape)
                .background(p.accent)
                .clickable(role = Role.Button) {
                    haptics.tap(enabled = snapshot.vibrationEnabled)
                    onCompleteSetAndReturn(set.setId)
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
