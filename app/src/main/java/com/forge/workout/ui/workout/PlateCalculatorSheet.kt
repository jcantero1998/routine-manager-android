package com.forge.workout.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.util.PlateCalculator
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeCustomNumberDialog
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.ui.components.ForgeNumericStepper
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlateCalculatorSheet(
    initialTargetKg: Double,
    defaultBarKg: Double,
    settings: AppSettings,
    onApplyWeightKg: ((Double) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val unit = settings.weightUnit
    val stepDisplay = UnitConverter.weightStepDisplay(unit)
    val isImeVisible = WindowInsets.isImeVisible
    var showCustomBarDialog by remember { mutableStateOf(false) }

    var targetText by remember {
        mutableStateOf(
            UnitConverter.formatDecimal(
                UnitConverter.kgToDisplay(initialTargetKg.coerceAtLeast(defaultBarKg), unit),
                1,
            ),
        )
    }
    var barKg by remember { mutableStateOf(defaultBarKg) }

    val parsedTargetDisplay = targetText.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
    val targetKg = UnitConverter.displayToKg(parsedTargetDisplay, unit)
    val result = remember(targetKg, barKg, unit, settings.availablePlatesKg) {
        PlateCalculator.solveForUnit(
            targetTotalKg = targetKg,
            barWeightKg = barKg,
            unit = unit,
            configuredPlatesKg = settings.availablePlatesKg,
        )
    }

    val barPresets = remember(defaultBarKg, unit) {
        val raw = if (unit == WeightUnit.LB) {
            listOf(
                defaultBarKg,
                UnitConverter.displayToKg(45.0, WeightUnit.LB),
                UnitConverter.displayToKg(35.0, WeightUnit.LB),
                UnitConverter.displayToKg(15.0, WeightUnit.LB),
                0.0,
            )
        } else {
            listOf(defaultBarKg, 20.0, 15.0, 10.0, 0.0)
        }
        val deduped = mutableListOf<Double>()
        for (p in raw) {
            if (deduped.none { kotlin.math.abs(it - p) < 0.2 }) deduped += p
        }
        deduped
    }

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.plate_calc_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.plate_calc_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_close),
                    onClick = onDismiss,
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), tint = c.inkSecondary)
                }
            }

            ForgeNumericStepper(
                label = stringResource(R.string.plate_calc_target_label, unit.symbol),
                valueText = targetText,
                onValueTextChange = { targetText = it },
                onStep = { dir ->
                    val next = (parsedTargetDisplay + dir * stepDisplay).coerceAtLeast(0.0)
                    targetText = UnitConverter.formatDecimal(next, 1)
                },
                keyboardType = KeyboardType.Decimal,
                suffix = unit.symbol,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.plate_calc_barbell_label), style = MaterialTheme.typography.labelMedium, color = c.inkSecondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    barPresets.forEach { presetKg ->
                        val label = if (presetKg <= 0.0) {
                            stringResource(R.string.common_none)
                        } else {
                            UnitConverter.formatWeight(presetKg, unit)
                        }
                        ForgeTonalChip(
                            label = label,
                            selected = kotlin.math.abs(barKg - presetKg) < 0.05,
                            onClick = { barKg = presetKg },
                            tooltip = stringResource(R.string.tooltip_plate_bar_preset),
                        )
                    }
                    val isCustomBar = barPresets.none { kotlin.math.abs(barKg - it) < 0.05 }
                    ForgeTonalChip(
                        label = if (isCustomBar) {
                            stringResource(R.string.common_custom_value_param, UnitConverter.formatWeight(barKg, unit))
                        } else {
                            stringResource(R.string.common_custom)
                        },
                        selected = isCustomBar,
                        onClick = { showCustomBarDialog = true },
                        tooltip = stringResource(R.string.tooltip_plate_bar_custom),
                    )
                }
            }

            // Visual barbell sleeve & result summary
            ForgeSurface(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(18.dp),
            ) {
                Text(
                    text = stringResource(R.string.plate_calc_achieved_header),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = UnitConverter.formatWeight(result.achievedTotalKg, unit),
                    style = ForgeNumericStyles.metricLarge,
                    color = c.inkPrimary,
                )

                if (result.hasRemainder) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            R.string.plate_calc_unavail_hint,
                            UnitConverter.formatWeight(result.remainderPerSideKg, unit),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.accent,
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Visual Sleeve Diagram (Bar collar -> outside plates)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Barbell shaft segment
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(10.dp)
                            .background(c.inkMuted.copy(alpha = 0.65f)),
                    )
                    // Collar
                    Box(
                        modifier = Modifier
                            .width(8.dp)
                            .height(26.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(c.inkSecondary),
                    )
                    Spacer(Modifier.width(3.dp))
                    if (result.platesPerSideKg.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .background(c.hairline),
                        )
                    } else {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            result.platesPerSideKg.take(10).forEach { plateKg ->
                                val (discColor, discHeight) = plateStyle(plateKg, c.isDark)
                                Box(
                                    modifier = Modifier
                                        .width(if (plateKg >= 15.0) 14.dp else 10.dp)
                                        .height(discHeight)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(discColor)
                                        .border(0.5.dp, c.hairline, RoundedCornerShape(4.dp)),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(8.dp)
                                    .background(c.inkMuted.copy(alpha = 0.4f)),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                ForgeHairline()
                Spacer(Modifier.height(12.dp))

                if (result.groupedPlates.isEmpty()) {
                    Text(
                        text = if (targetKg <= barKg) stringResource(R.string.plate_calc_bar_only) else stringResource(R.string.plate_calc_no_plates),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkSecondary,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.plate_calc_per_side_header),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkMuted,
                    )
                    Spacer(Modifier.height(6.dp))
                    result.groupedPlates.forEach { (plateKg, count) ->
                        val displayPlate = UnitConverter.kgToDisplay(plateKg, unit)
                        val plateText = "${UnitConverter.formatDecimal(displayPlate, 2)} ${unit.symbol}"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${count}×  $plateText",
                                style = ForgeNumericStyles.metricMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = c.inkPrimary,
                            )
                            Text(
                                text = stringResource(R.string.plate_calc_each_side),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                        }
                    }
                }
            }

            if (onApplyWeightKg != null) {
                ForgePrimaryButton(
                    text = stringResource(R.string.plate_calc_use_weight, UnitConverter.formatWeight(result.achievedTotalKg, unit)),
                    onClick = {
                        onApplyWeightKg(result.achievedTotalKg)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showCustomBarDialog) {
        val currentBarDisplay = UnitConverter.kgToDisplay(barKg, unit)
        val maxDisplay = if (unit == WeightUnit.LB) 220.0 else 100.0
        ForgeCustomNumberDialog(
            title = stringResource(R.string.plate_calc_custom_bar_title, unit.symbol),
            initialValue = UnitConverter.formatDecimal(currentBarDisplay, 1),
            unitSuffix = unit.symbol,
            minValue = 0.0,
            maxValue = maxDisplay,
            allowDecimal = true,
            onConfirm = { v ->
                barKg = UnitConverter.displayToKg(v, unit)
                showCustomBarDialog = false
            },
            onDismiss = { showCustomBarDialog = false },
        )
    }
}

private fun plateStyle(plateKg: Double, isDark: Boolean): Pair<Color, Dp> = when {
    plateKg >= 24.5 -> Color(0xFFDC2626) to 58.dp
    plateKg >= 19.5 -> Color(0xFF2563EB) to 56.dp
    plateKg >= 14.5 -> Color(0xFFD97706) to 50.dp
    plateKg >= 9.5 -> Color(0xFF16A34A) to 44.dp
    plateKg >= 4.5 -> (if (isDark) Color(0xFFE5E5E0) else Color(0xFFFFFFFF)) to 36.dp
    plateKg >= 2.0 -> Color(0xFFB91C1C) to 30.dp
    else -> (if (isDark) Color(0xFF737373) else Color(0xFF94A3B8)) to 26.dp
}
