package com.forge.workout.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.ui.components.ForgeNumericStepper
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.forgeSwitchColors
import com.forge.workout.ui.i18n.localizedDescription
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedShortLabel
import com.forge.workout.ui.theme.ForgeThemeTokens

/**
 * Sober, scannable exercise modality selector:
 * displays the 4 core metrics inline, reveals any extended modality chip if currently chosen,
 * and exposes all 14 modalities cleanly via a categorized "More…" bottom sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseKindSelector(
    selected: ExerciseKind,
    onSelect: (ExerciseKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    var showPickerSheet by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        val visibleKinds = remember(selected) {
            if (selected.isCorePrimary) {
                ExerciseKind.corePrimaryKinds
            } else {
                ExerciseKind.corePrimaryKinds + selected
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            visibleKinds.forEach { kind ->
                ForgeTonalChip(
                    label = kind.localizedShortLabel(),
                    selected = selected == kind,
                    onClick = { onSelect(kind) },
                    tooltip = kind.localizedDescription(),
                )
            }
            ForgeTonalChip(
                label = stringResource(R.string.modality_more_chip),
                selected = false,
                onClick = { showPickerSheet = true },
                tooltip = stringResource(R.string.tooltip_modality_more),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = selected.localizedDescription(),
            style = MaterialTheme.typography.bodySmall,
            color = c.inkSecondary,
        )
    }

    if (showPickerSheet) {
        ExerciseKindPickerSheet(
            selected = selected,
            onSelect = { kind ->
                showPickerSheet = false
                onSelect(kind)
            },
            onDismiss = { showPickerSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseKindPickerSheet(
    selected: ExerciseKind,
    onSelect: (ExerciseKind) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.modality_picker_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary,
                    )
                    Text(
                        text = stringResource(R.string.modality_picker_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_close),
                    onClick = onDismiss,
                ) {
                    Icon(Icons.Default.Close, stringResource(R.string.common_close), tint = c.inkSecondary)
                }
            }

            Spacer(Modifier.height(14.dp))
            KindPickerGroup(
                title = stringResource(R.string.modality_group_classic),
                kinds = ExerciseKind.classicGroup,
                selected = selected,
                onSelect = onSelect,
            )

            Spacer(Modifier.height(14.dp))
            KindPickerGroup(
                title = stringResource(R.string.modality_group_conditioning),
                kinds = ExerciseKind.conditioningGroup,
                selected = selected,
                onSelect = onSelect,
            )

            Spacer(Modifier.height(14.dp))
            KindPickerGroup(
                title = stringResource(R.string.modality_group_technique),
                kinds = ExerciseKind.techniqueGroup,
                selected = selected,
                onSelect = onSelect,
            )
        }
    }
}

@Composable
private fun KindPickerGroup(
    title: String,
    kinds: List<ExerciseKind>,
    selected: ExerciseKind,
    onSelect: (ExerciseKind) -> Unit,
) {
    val c = ForgeThemeTokens.colors
    ForgeSectionLabel(title = title)
    Spacer(Modifier.height(4.dp))
    kinds.forEachIndexed { idx, kind ->
        val isSel = kind == selected
        val desc = kind.localizedDescription()
        ForgeTooltipBox(
            tooltip = desc,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSel) c.accentTint else c.surfaceSheet)
                    .clickable(role = Role.Button) { onSelect(kind) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = kind.localizedLabel(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSel) c.onAccentTint else c.inkPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isSel) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (idx < kinds.lastIndex) ForgeHairline()
    }
}

/**
 * Contextual configuration panel rendered ONLY when the active [ExerciseKind] has specific parameters
 * (Tabata, EMOM, AMRAP, Isometric Hold, Rest-Pause/Myo-Reps, Tempo) or an assisted-weight hint.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModalityConfigSection(
    kind: ExerciseKind,
    config: ModalityConfig,
    onConfigChange: (ModalityConfig) -> Unit,
    weightUnit: WeightUnit = WeightUnit.KG,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    if (kind.isAssisted) {
        ForgeSurface(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = 14.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Text(
                text = stringResource(R.string.modality_assisted_hint, weightUnit.symbol),
                style = MaterialTheme.typography.bodySmall,
                color = c.inkSecondary,
            )
        }
        return
    }
    if (!kind.hasModalityConfig) return

    ForgeSurface(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ForgeSectionLabel(title = stringResource(R.string.modality_config_section))

            when (kind) {
                ExerciseKind.TABATA -> {
                    val curW = config.resolvedTabataWork()
                    val curR = config.resolvedTabataRest()
                    val curRounds = config.resolvedTabataRounds()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ForgeTonalChip(
                            label = stringResource(R.string.timers_preset_classic),
                            selected = curW == 20 && curR == 10 && curRounds == 8,
                            onClick = { onConfigChange(config.copy(tabataWorkSeconds = 20, tabataRestSeconds = 10, tabataRounds = 8)) },
                        )
                        ForgeTonalChip(
                            label = stringResource(R.string.timers_preset_hiit),
                            selected = curW == 30 && curR == 30 && curRounds == 10,
                            onClick = { onConfigChange(config.copy(tabataWorkSeconds = 30, tabataRestSeconds = 30, tabataRounds = 10)) },
                        )
                        ForgeTonalChip(
                            label = stringResource(R.string.timers_preset_emom),
                            selected = curW == 45 && curR == 15 && curRounds == 6,
                            onClick = { onConfigChange(config.copy(tabataWorkSeconds = 45, tabataRestSeconds = 15, tabataRounds = 6)) },
                        )
                    }
                    ForgeNumericStepper(
                        label = stringResource(R.string.timers_col_work_s),
                        valueText = (config.tabataWorkSeconds ?: 20).toString(),
                        onValueTextChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(3).toIntOrNull()
                            onConfigChange(config.copy(tabataWorkSeconds = clean))
                        },
                        onStep = { delta ->
                            val next = (curW + delta * 5).coerceIn(5, 600)
                            onConfigChange(config.copy(tabataWorkSeconds = next))
                        },
                        keyboardType = KeyboardType.Number,
                        suffix = "s",
                    )
                    ForgeNumericStepper(
                        label = stringResource(R.string.timers_col_rest_s),
                        valueText = (config.tabataRestSeconds ?: 10).toString(),
                        onValueTextChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(3).toIntOrNull()
                            onConfigChange(config.copy(tabataRestSeconds = clean))
                        },
                        onStep = { delta ->
                            val next = (curR + delta * 5).coerceIn(0, 600)
                            onConfigChange(config.copy(tabataRestSeconds = next))
                        },
                        keyboardType = KeyboardType.Number,
                        suffix = "s",
                    )
                    ForgeNumericStepper(
                        label = stringResource(R.string.tabata_rounds_label),
                        valueText = (config.tabataRounds ?: 8).toString(),
                        onValueTextChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(2).toIntOrNull()
                            onConfigChange(config.copy(tabataRounds = clean))
                        },
                        onStep = { delta ->
                            val next = (curRounds + delta).coerceIn(1, 50)
                            onConfigChange(config.copy(tabataRounds = next))
                        },
                        keyboardType = KeyboardType.Number,
                    )
                }

                ExerciseKind.EMOM -> {
                    val curInterval = config.resolvedEmomInterval()
                    val curRounds = config.resolvedEmomRounds()
                    val curReps = config.resolvedEmomTargetReps()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_emom_preset_10m),
                            selected = curInterval == 60 && curRounds == 10,
                            onClick = { onConfigChange(config.copy(emomIntervalSeconds = 60, emomRounds = 10)) },
                        )
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_emom_preset_12m),
                            selected = curInterval == 60 && curRounds == 12,
                            onClick = { onConfigChange(config.copy(emomIntervalSeconds = 60, emomRounds = 12)) },
                        )
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_emom_preset_e90s),
                            selected = curInterval == 90 && curRounds == 8,
                            onClick = { onConfigChange(config.copy(emomIntervalSeconds = 90, emomRounds = 8)) },
                        )
                    }
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_emom_interval_s),
                        valueText = curInterval.toString(),
                        onValueTextChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(3).toIntOrNull()
                            onConfigChange(config.copy(emomIntervalSeconds = clean))
                        },
                        onStep = { delta ->
                            onConfigChange(config.copy(emomIntervalSeconds = (curInterval + delta * 15).coerceIn(15, 300)))
                        },
                        keyboardType = KeyboardType.Number,
                        suffix = "s",
                    )
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_emom_rounds),
                        valueText = curRounds.toString(),
                        onValueTextChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(2).toIntOrNull()
                            onConfigChange(config.copy(emomRounds = clean))
                        },
                        onStep = { delta ->
                            onConfigChange(config.copy(emomRounds = (curRounds + delta).coerceIn(1, 60)))
                        },
                        keyboardType = KeyboardType.Number,
                    )
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_emom_target_reps),
                        valueText = curReps.toString(),
                        onValueTextChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(3).toIntOrNull()
                            onConfigChange(config.copy(emomTargetReps = clean))
                        },
                        onStep = { delta ->
                            onConfigChange(config.copy(emomTargetReps = (curReps + delta).coerceIn(1, 200)))
                        },
                        keyboardType = KeyboardType.Number,
                    )
                }

                ExerciseKind.AMRAP -> {
                    val curSec = config.resolvedAmrapDuration()
                    val curMin = (curSec / 60).coerceIn(1, 60)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_amrap_preset_8),
                            selected = curMin == 8,
                            onClick = { onConfigChange(config.copy(amrapDurationSeconds = 480)) },
                        )
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_amrap_preset_10),
                            selected = curMin == 10,
                            onClick = { onConfigChange(config.copy(amrapDurationSeconds = 600)) },
                        )
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_amrap_preset_12),
                            selected = curMin == 12,
                            onClick = { onConfigChange(config.copy(amrapDurationSeconds = 720)) },
                        )
                    }
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_amrap_duration_min),
                        valueText = curMin.toString(),
                        onValueTextChange = { raw ->
                            val mins = raw.filter { it.isDigit() }.take(2).toIntOrNull()
                            onConfigChange(config.copy(amrapDurationSeconds = mins?.times(60)))
                        },
                        onStep = { delta ->
                            val nextMin = (curMin + delta).coerceIn(1, 60)
                            onConfigChange(config.copy(amrapDurationSeconds = nextMin * 60))
                        },
                        keyboardType = KeyboardType.Number,
                        suffix = "min",
                    )
                }

                ExerciseKind.ISOMETRIC_HOLD -> {
                    val curTarget = config.resolvedHoldTarget()
                    val curPrep = config.resolvedHoldPrep()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_hold_preset_30),
                            selected = curTarget == 30,
                            onClick = { onConfigChange(config.copy(holdTargetSeconds = 30)) },
                        )
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_hold_preset_45),
                            selected = curTarget == 45,
                            onClick = { onConfigChange(config.copy(holdTargetSeconds = 45)) },
                        )
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_hold_preset_60),
                            selected = curTarget == 60,
                            onClick = { onConfigChange(config.copy(holdTargetSeconds = 60)) },
                        )
                    }
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_hold_target_s),
                        valueText = curTarget.toString(),
                        onValueTextChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(3).toIntOrNull()
                            onConfigChange(config.copy(holdTargetSeconds = clean))
                        },
                        onStep = { delta ->
                            onConfigChange(config.copy(holdTargetSeconds = (curTarget + delta * 5).coerceIn(3, 600)))
                        },
                        keyboardType = KeyboardType.Number,
                        suffix = "s",
                    )
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_hold_prep_s),
                        valueText = curPrep.toString(),
                        onValueTextChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(2).toIntOrNull()
                            onConfigChange(config.copy(holdPrepSeconds = clean))
                        },
                        onStep = { delta ->
                            onConfigChange(config.copy(holdPrepSeconds = (curPrep + delta).coerceIn(0, 15)))
                        },
                        keyboardType = KeyboardType.Number,
                        suffix = "s",
                    )
                }

                ExerciseKind.REST_PAUSE -> {
                    val curMiniRest = config.resolvedRestPauseMiniRest()
                    val curMiniSets = config.resolvedRestPauseTargetMiniSets()
                    val curThresh = config.resolvedRestPauseRepThreshold()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_rp_preset_15s),
                            selected = curMiniRest == 15 && curMiniSets == 4,
                            onClick = { onConfigChange(config.copy(restPauseMiniRestSeconds = 15, restPauseTargetMiniSets = 4)) },
                        )
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_rp_preset_20s),
                            selected = curMiniRest == 20 && curMiniSets == 3,
                            onClick = { onConfigChange(config.copy(restPauseMiniRestSeconds = 20, restPauseTargetMiniSets = 3)) },
                        )
                    }
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_rp_mini_rest_s),
                        valueText = curMiniRest.toString(),
                        onValueTextChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(2).toIntOrNull()
                            onConfigChange(config.copy(restPauseMiniRestSeconds = clean))
                        },
                        onStep = { delta ->
                            onConfigChange(config.copy(restPauseMiniRestSeconds = (curMiniRest + delta * 5).coerceIn(5, 60)))
                        },
                        keyboardType = KeyboardType.Number,
                        suffix = "s",
                    )
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_rp_mini_sets),
                        valueText = curMiniSets.toString(),
                        onValueTextChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(2).toIntOrNull()
                            onConfigChange(config.copy(restPauseTargetMiniSets = clean))
                        },
                        onStep = { delta ->
                            onConfigChange(config.copy(restPauseTargetMiniSets = (curMiniSets + delta).coerceIn(1, 10)))
                        },
                        keyboardType = KeyboardType.Number,
                    )
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_rp_threshold),
                        valueText = curThresh.toString(),
                        onValueTextChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(2).toIntOrNull()
                            onConfigChange(config.copy(restPauseRepThreshold = clean))
                        },
                        onStep = { delta ->
                            onConfigChange(config.copy(restPauseRepThreshold = (curThresh + delta).coerceIn(1, 30)))
                        },
                        keyboardType = KeyboardType.Number,
                    )
                }

                ExerciseKind.TEMPO -> {
                    val (ecc, bot, con, top) = config.resolvedTempoQuad()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_tempo_preset_3110),
                            selected = ecc == 3 && bot == 1 && con == 1 && top == 0,
                            onClick = { onConfigChange(config.copy(tempoEccentricSec = 3, tempoBottomPauseSec = 1, tempoConcentricSec = 1, tempoTopPauseSec = 0)) },
                        )
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_tempo_preset_4010),
                            selected = ecc == 4 && bot == 0 && con == 1 && top == 0,
                            onClick = { onConfigChange(config.copy(tempoEccentricSec = 4, tempoBottomPauseSec = 0, tempoConcentricSec = 1, tempoTopPauseSec = 0)) },
                        )
                        ForgeTonalChip(
                            label = stringResource(R.string.modality_tempo_preset_2120),
                            selected = ecc == 2 && bot == 1 && con == 2 && top == 0,
                            onClick = { onConfigChange(config.copy(tempoEccentricSec = 2, tempoBottomPauseSec = 1, tempoConcentricSec = 2, tempoTopPauseSec = 0)) },
                        )
                    }
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_tempo_eccentric),
                        valueText = ecc.toString(),
                        onValueTextChange = { raw ->
                            onConfigChange(config.copy(tempoEccentricSec = raw.filter { it.isDigit() }.take(2).toIntOrNull()))
                        },
                        onStep = { delta ->
                            onConfigChange(config.copy(tempoEccentricSec = (ecc + delta).coerceIn(1, 10)))
                        },
                        keyboardType = KeyboardType.Number,
                        suffix = "s",
                    )
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_tempo_bottom),
                        valueText = bot.toString(),
                        onValueTextChange = { raw ->
                            onConfigChange(config.copy(tempoBottomPauseSec = raw.filter { it.isDigit() }.take(2).toIntOrNull()))
                        },
                        onStep = { delta ->
                            onConfigChange(config.copy(tempoBottomPauseSec = (bot + delta).coerceIn(0, 10)))
                        },
                        keyboardType = KeyboardType.Number,
                        suffix = "s",
                    )
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_tempo_concentric),
                        valueText = con.toString(),
                        onValueTextChange = { raw ->
                            onConfigChange(config.copy(tempoConcentricSec = raw.filter { it.isDigit() }.take(2).toIntOrNull()))
                        },
                        onStep = { delta ->
                            onConfigChange(config.copy(tempoConcentricSec = (con + delta).coerceIn(1, 10)))
                        },
                        keyboardType = KeyboardType.Number,
                        suffix = "s",
                    )
                    ForgeNumericStepper(
                        label = stringResource(R.string.modality_tempo_top),
                        valueText = top.toString(),
                        onValueTextChange = { raw ->
                            onConfigChange(config.copy(tempoTopPauseSec = raw.filter { it.isDigit() }.take(2).toIntOrNull()))
                        },
                        onStep = { delta ->
                            onConfigChange(config.copy(tempoTopPauseSec = (top + delta).coerceIn(0, 10)))
                        },
                        keyboardType = KeyboardType.Number,
                        suffix = "s",
                    )
                }

                else -> Unit
            }
        }
    }
}

data class CircuitStationCandidate(
    val id: String,
    val name: String,
    val isInCircuit: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CircuitConfigSheet(
    candidates: List<CircuitStationCandidate>,
    initialTransitionSeconds: Int,
    initialRoundRestSeconds: Int,
    initialStationWorkSeconds: Int?,
    initialRounds: Int = 3,
    hasExistingCircuit: Boolean,
    onApply: (stationIds: List<String>, transitionSeconds: Int, roundRestSeconds: Int, stationWorkSeconds: Int?, rounds: Int) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isImeVisible = WindowInsets.isImeVisible

    var selectedIds by remember(candidates) {
        mutableStateOf(
            candidates.filter { it.isInCircuit }.map { it.id }.ifEmpty {
                candidates.take(4).map { it.id }
            }.toSet(),
        )
    }
    var roundsText by remember { mutableStateOf(initialRounds.coerceIn(1, 20).toString()) }
    var transitionText by remember { mutableStateOf(initialTransitionSeconds.coerceIn(0, 180).toString()) }
    var roundRestText by remember { mutableStateOf(initialRoundRestSeconds.coerceIn(0, 600).toString()) }
    var timedStationEnabled by remember { mutableStateOf(initialStationWorkSeconds != null) }
    var stationWorkText by remember { mutableStateOf((initialStationWorkSeconds ?: 40).coerceIn(5, 600).toString()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !isImeVisible),
    ) {
        ForgeImeBackHandler()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.circuit_config_title), style = MaterialTheme.typography.titleLarge, color = c.inkPrimary)
                    Text(stringResource(R.string.circuit_config_subtitle), style = MaterialTheme.typography.bodySmall, color = c.inkSecondary)
                }
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_close),
                    onClick = onDismiss,
                ) {
                    Icon(Icons.Default.Close, stringResource(R.string.common_close), tint = c.inkSecondary)
                }
            }

            ForgeSectionLabel(title = stringResource(R.string.circuit_stations_select, selectedIds.size))
            candidates.forEachIndexed { idx, item ->
                val checked = item.id in selectedIds
                ForgeTooltipBox(
                    tooltip = item.name,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { on ->
                                selectedIds = if (on) selectedIds + item.id else selectedIds - item.id
                            },
                            colors = CheckboxDefaults.colors(checkedColor = c.accent),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${idx + 1}. ${item.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.inkPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (idx < candidates.lastIndex) ForgeHairline()
            }

            ForgeNumericStepper(
                label = stringResource(R.string.circuit_rounds_label),
                valueText = roundsText,
                onValueTextChange = { roundsText = it.filter { ch -> ch.isDigit() }.take(2) },
                onStep = { delta ->
                    val cur = roundsText.toIntOrNull() ?: 3
                    roundsText = (cur + delta).coerceIn(1, 20).toString()
                },
                keyboardType = KeyboardType.Number,
            )

            ForgeNumericStepper(
                label = stringResource(R.string.circuit_transition_s),
                valueText = transitionText,
                onValueTextChange = { transitionText = it.filter { ch -> ch.isDigit() }.take(3) },
                onStep = { delta ->
                    val cur = transitionText.toIntOrNull() ?: 15
                    transitionText = (cur + delta * 5).coerceIn(0, 180).toString()
                },
                keyboardType = KeyboardType.Number,
                suffix = "s",
            )

            ForgeNumericStepper(
                label = stringResource(R.string.circuit_round_rest_s),
                valueText = roundRestText,
                onValueTextChange = { roundRestText = it.filter { ch -> ch.isDigit() }.take(3) },
                onStep = { delta ->
                    val cur = roundRestText.toIntOrNull() ?: 60
                    roundRestText = (cur + delta * 10).coerceIn(0, 600).toString()
                },
                keyboardType = KeyboardType.Number,
                suffix = "s",
            )

            ForgeSurface(
                cornerRadius = 14.dp,
                contentPadding = PaddingValues(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.circuit_station_timed_toggle),
                        style = MaterialTheme.typography.titleSmall,
                        color = c.inkPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = timedStationEnabled,
                        onCheckedChange = { timedStationEnabled = it },
                        colors = forgeSwitchColors(),
                    )
                }
                if (timedStationEnabled) {
                    Spacer(Modifier.height(10.dp))
                    ForgeNumericStepper(
                        label = stringResource(R.string.circuit_station_work_s),
                        valueText = stationWorkText,
                        onValueTextChange = { stationWorkText = it.filter { ch -> ch.isDigit() }.take(3) },
                        onStep = { delta ->
                            val cur = stationWorkText.toIntOrNull() ?: 40
                            stationWorkText = (cur + delta * 5).coerceIn(5, 600).toString()
                        },
                        keyboardType = KeyboardType.Number,
                        suffix = "s",
                    )
                }
            }

            val orderedIds = candidates.map { it.id }.filter { it in selectedIds }
            ForgePrimaryButton(
                text = stringResource(R.string.circuit_apply_btn),
                icon = Icons.Default.Check,
                enabled = orderedIds.size >= 2,
                onClick = {
                    val tr = (transitionText.toIntOrNull() ?: 15).coerceIn(0, 180)
                    val rr = (roundRestText.toIntOrNull() ?: 60).coerceIn(0, 600)
                    val sw = if (timedStationEnabled) (stationWorkText.toIntOrNull() ?: 40).coerceIn(5, 600) else null
                    val rds = (roundsText.toIntOrNull() ?: 3).coerceIn(1, 20)
                    onApply(orderedIds, tr, rr, sw, rds)
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (hasExistingCircuit) {
                ForgeTonalButton(
                    text = stringResource(R.string.circuit_clear_btn),
                    icon = Icons.Outlined.DeleteOutline,
                    containerColor = c.destructiveTint,
                    contentColor = c.destructive,
                    onClick = onClear,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
