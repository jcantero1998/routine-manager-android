package com.forge.workout.ui.routines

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.SetTarget
import com.forge.workout.domain.model.formatRangeInput
import com.forge.workout.domain.model.parseIntRange
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.ui.components.ForgeNumericStepper
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.forgeSwitchColors
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.exercises.ExerciseKindSelector
import com.forge.workout.ui.exercises.ModalityConfigSection
import com.forge.workout.ui.exercises.SetTargetRowDraft
import com.forge.workout.ui.theme.ForgeThemeTokens

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RoutinePrescriptionSheet(
    exercise: Exercise,
    prescription: RoutineExercise,
    settings: AppSettings,
    onOpenExerciseDetails: (() -> Unit)? = null,
    onReplaceExercise: (() -> Unit)? = null,
    onSave: (RoutineExercise) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = ForgeThemeTokens.colors
    val unit = settings.weightUnit
    val unitSymbol = unit.symbol
    val isImeVisible = WindowInsets.isImeVisible

    var selectedKind by remember { mutableStateOf(prescription.effectiveKind(exercise)) }
    var modalityConfig by remember {
        mutableStateOf(
            prescription.resolvedModalityConfig(exercise)
                ?: ModalityConfig.defaultFor(selectedKind)
                ?: ModalityConfig()
        )
    }

    val fallbackSets = prescription.targetSets.coerceIn(1, 20)
    var targetSetsText by remember { mutableStateOf(fallbackSets.toString()) }
    val resolvedTargetSets = targetSetsText.toIntOrNull()?.coerceIn(1, 20) ?: fallbackSets
    var weightText by remember {
        mutableStateOf(
            prescription.targetWeightKg?.let {
                UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, unit), 1)
            }.orEmpty()
        )
    }
    var repsText by remember {
        mutableStateOf(formatRangeInput(prescription.targetReps, prescription.targetRepsMax))
    }
    var timeText by remember {
        mutableStateOf(prescription.targetTimeSeconds?.toString().orEmpty())
    }
    var distanceText by remember {
        mutableStateOf(
            prescription.targetDistanceMeters?.let { UnitConverter.formatDecimal(it, 2) }.orEmpty()
        )
    }
    var rirText by remember {
        mutableStateOf(formatRangeInput(prescription.targetRir, prescription.targetRirMax))
    }
    var restText by remember {
        mutableStateOf((prescription.restSeconds ?: exercise.defaultRestSeconds)?.toString().orEmpty())
    }
    var notes by remember { mutableStateOf(prescription.notes) }

    var perSetEnabled by remember { mutableStateOf(prescription.setTargets.isNotEmpty()) }
    var perSetRows by remember {
        mutableStateOf(
            prescription.setTargets.map { st ->
                SetTargetRowDraft(
                    weightText = st.weightKg?.let {
                        UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, unit), 1)
                    }.orEmpty(),
                    repsText = formatRangeInput(st.reps, st.repsMax),
                    timeText = st.timeSeconds?.toString().orEmpty(),
                    distanceText = st.distanceMeters?.let { UnitConverter.formatDecimal(it, 2) }.orEmpty(),
                    rirText = formatRangeInput(st.rir, st.rirMax),
                )
            }
        )
    }

    fun syncRowsToSets(count: Int) {
        if (!perSetEnabled) return
        perSetRows = when {
            perSetRows.size == count -> perSetRows
            perSetRows.size > count -> perSetRows.take(count)
            else -> {
                val tmpl = perSetRows.lastOrNull() ?: SetTargetRowDraft(
                    weightText = weightText,
                    repsText = repsText,
                    timeText = timeText,
                    distanceText = distanceText,
                    rirText = rirText,
                )
                perSetRows + List(count - perSetRows.size) { tmpl }
            }
        }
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = exercise.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary,
                    )
                    Text(
                        text = stringResource(R.string.rx_sheet_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                    if (onOpenExerciseDetails != null || onReplaceExercise != null) {
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (onOpenExerciseDetails != null) {
                                val detailsLabel = stringResource(R.string.rx_sheet_view_details)
                                com.forge.workout.ui.components.ForgeTooltipBox(tooltip = detailsLabel) {
                                    Text(
                                        text = detailsLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.accent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(onClick = onOpenExerciseDetails)
                                            .padding(vertical = 2.dp),
                                    )
                                }
                            }
                            if (onReplaceExercise != null) {
                                val replaceLabel = stringResource(R.string.rx_sheet_replace_ex)
                                com.forge.workout.ui.components.ForgeTooltipBox(tooltip = replaceLabel) {
                                    Text(
                                        text = replaceLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.accent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(onClick = onReplaceExercise)
                                            .padding(vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_close),
                    onClick = onDismiss,
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), tint = c.inkSecondary)
                }
            }

            ForgeSurface(
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.exercises_type_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = c.inkPrimary,
                )
                Spacer(Modifier.height(10.dp))
                ExerciseKindSelector(
                    selected = selectedKind,
                    onSelect = { next ->
                        val prev = selectedKind
                        selectedKind = next
                        val def = ModalityConfig.defaultFor(next)
                        if (def != null) {
                            modalityConfig = when (next) {
                                ExerciseKind.TABATA -> modalityConfig.copy(
                                    tabataWorkSeconds = modalityConfig.tabataWorkSeconds ?: def.tabataWorkSeconds,
                                    tabataRestSeconds = modalityConfig.tabataRestSeconds ?: def.tabataRestSeconds,
                                    tabataRounds = modalityConfig.tabataRounds ?: def.tabataRounds,
                                )
                                ExerciseKind.EMOM -> modalityConfig.copy(
                                    emomIntervalSeconds = modalityConfig.emomIntervalSeconds ?: def.emomIntervalSeconds,
                                    emomRounds = modalityConfig.emomRounds ?: def.emomRounds,
                                    emomTargetReps = modalityConfig.emomTargetReps ?: def.emomTargetReps,
                                )
                                ExerciseKind.AMRAP -> modalityConfig.copy(
                                    amrapDurationSeconds = modalityConfig.amrapDurationSeconds ?: def.amrapDurationSeconds,
                                )
                                ExerciseKind.ISOMETRIC_HOLD -> modalityConfig.copy(
                                    holdTargetSeconds = modalityConfig.holdTargetSeconds ?: def.holdTargetSeconds,
                                    holdPrepSeconds = modalityConfig.holdPrepSeconds ?: def.holdPrepSeconds,
                                )
                                ExerciseKind.REST_PAUSE -> modalityConfig.copy(
                                    restPauseMiniRestSeconds = modalityConfig.restPauseMiniRestSeconds ?: def.restPauseMiniRestSeconds,
                                    restPauseTargetMiniSets = modalityConfig.restPauseTargetMiniSets ?: def.restPauseTargetMiniSets,
                                    restPauseRepThreshold = modalityConfig.restPauseRepThreshold ?: def.restPauseRepThreshold,
                                )
                                ExerciseKind.TEMPO -> modalityConfig.copy(
                                    tempoEccentricSec = modalityConfig.tempoEccentricSec ?: def.tempoEccentricSec,
                                    tempoBottomPauseSec = modalityConfig.tempoBottomPauseSec ?: def.tempoBottomPauseSec,
                                    tempoConcentricSec = modalityConfig.tempoConcentricSec ?: def.tempoConcentricSec,
                                    tempoTopPauseSec = modalityConfig.tempoTopPauseSec ?: def.tempoTopPauseSec,
                                )
                                else -> modalityConfig
                            }
                        }
                        if ((next == ExerciseKind.TABATA || next == ExerciseKind.EMOM || next == ExerciseKind.AMRAP) &&
                            prev != next &&
                            targetSetsText == "3"
                        ) {
                            targetSetsText = "1"
                            perSetEnabled = false
                        }
                    },
                )
                ModalityConfigSection(
                    kind = selectedKind,
                    config = modalityConfig,
                    onConfigChange = { modalityConfig = it },
                    weightUnit = unit,
                )
            }

            ForgeNumericStepper(
                label = stringResource(
                    if (selectedKind.isTimedBlock) R.string.ex_edit_blocks_label else R.string.rx_sheet_target_sets,
                ),
                valueText = targetSetsText,
                onValueTextChange = { raw ->
                    val digitsOnly = raw.filter { it.isDigit() }.take(2)
                    targetSetsText = digitsOnly
                    digitsOnly.toIntOrNull()?.coerceIn(1, 20)?.let { parsed ->
                        syncRowsToSets(parsed)
                    }
                },
                onStep = { delta ->
                    val next = ((targetSetsText.toIntOrNull() ?: resolvedTargetSets) + delta).coerceIn(1, 20)
                    targetSetsText = next.toString()
                    syncRowsToSets(next)
                },
                keyboardType = KeyboardType.Number,
            )

            if (!perSetEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (selectedKind.allowsOptionalWeight) {
                        OutlinedTextField(
                            value = weightText,
                            onValueChange = { weightText = it },
                            label = {
                                Text(
                                    stringResource(
                                        when {
                                            selectedKind.isAssisted -> R.string.modality_assistance_label
                                            selectedKind.usesBodyweight -> R.string.ex_edit_added_weight
                                            else -> R.string.ex_edit_weight_unit
                                        },
                                        unitSymbol,
                                    ),
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (selectedKind.requiresReps) {
                        OutlinedTextField(
                            value = repsText,
                            onValueChange = { repsText = it },
                            label = { Text(stringResource(R.string.ex_edit_reps_range)) },
                            placeholder = { Text(stringResource(R.string.rx_sheet_reps_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                val showGenericTime = selectedKind.requiresTime && selectedKind != ExerciseKind.ISOMETRIC_HOLD
                if (showGenericTime || selectedKind.requiresDistance) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (showGenericTime) {
                            OutlinedTextField(
                                value = timeText,
                                onValueChange = { timeText = it },
                                label = { Text(stringResource(R.string.ex_edit_time_s)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = forgeFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (selectedKind.requiresDistance) {
                            OutlinedTextField(
                                value = distanceText,
                                onValueChange = { distanceText = it },
                                label = { Text(stringResource(R.string.ex_edit_distance_m)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = forgeFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                if (!selectedKind.isTimedBlock || resolvedTargetSets > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!selectedKind.isTimedBlock) {
                            OutlinedTextField(
                                value = rirText,
                                onValueChange = { rirText = it },
                                label = { Text(stringResource(R.string.rx_sheet_target_rir)) },
                                placeholder = { Text(stringResource(R.string.rx_sheet_target_rir_placeholder)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = forgeFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedTextField(
                            value = restText,
                            onValueChange = { restText = it },
                            label = {
                                Text(
                                    stringResource(
                                        if (selectedKind.isTimedBlock) R.string.ex_edit_rest_between_blocks else R.string.ex_edit_rest_s,
                                    ),
                                )
                            },
                            placeholder = { Text("${settings.defaultRestSeconds}") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                OutlinedTextField(
                    value = restText,
                    onValueChange = { restText = it },
                    label = { Text(stringResource(R.string.rx_sheet_rest_between_sets)) },
                    placeholder = { Text("${settings.defaultRestSeconds}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (!selectedKind.isTimedBlock) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.rx_sheet_custom_each_set), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                        Text(
                            text = stringResource(R.string.rx_sheet_custom_each_set_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                    }
                    Switch(
                        checked = perSetEnabled,
                        onCheckedChange = { on ->
                            perSetEnabled = on
                            if (on) syncRowsToSets(resolvedTargetSets)
                        },
                        colors = forgeSwitchColors(),
                    )
                }
            }

            if (perSetEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    perSetRows.forEachIndexed { idx, row ->
                        ForgeSurface(
                            cornerRadius = 14.dp,
                            contentPadding = PaddingValues(12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.ex_edit_set_n, idx + 1),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = c.inkPrimary,
                            )
                            Spacer(Modifier.height(6.dp))
                                    if (selectedKind.allowsOptionalWeight || selectedKind.requiresReps) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (selectedKind.allowsOptionalWeight) {
                                                OutlinedTextField(
                                                    value = row.weightText,
                                                    onValueChange = { v ->
                                                        perSetRows = perSetRows.toMutableList().apply {
                                                            set(idx, row.copy(weightText = v))
                                                        }
                                                    },
                                                    label = { Text(unitSymbol) },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = forgeFieldColors(),
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            if (selectedKind.requiresReps) {
                                        OutlinedTextField(
                                            value = row.repsText,
                                            onValueChange = { v ->
                                                perSetRows = perSetRows.toMutableList().apply {
                                                    set(idx, row.copy(repsText = v))
                                                }
                                            },
                                            label = { Text(stringResource(R.string.ex_edit_col_reps)) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = forgeFieldColors(),
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (selectedKind.requiresTime) {
                                            OutlinedTextField(
                                                value = row.timeText,
                                                onValueChange = { v ->
                                                    perSetRows = perSetRows.toMutableList().apply {
                                                        set(idx, row.copy(timeText = v))
                                                    }
                                                },
                                                label = { Text(stringResource(R.string.ex_edit_col_sec)) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = forgeFieldColors(),
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (selectedKind.requiresDistance) {
                                    OutlinedTextField(
                                        value = row.distanceText,
                                        onValueChange = { v ->
                                            perSetRows = perSetRows.toMutableList().apply {
                                                set(idx, row.copy(distanceText = v))
                                            }
                                        },
                                        label = { Text("m") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = forgeFieldColors(),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                OutlinedTextField(
                                    value = row.rirText,
                                    onValueChange = { v ->
                                        perSetRows = perSetRows.toMutableList().apply {
                                            set(idx, row.copy(rirText = v))
                                        }
                                    },
                                    label = { Text(stringResource(R.string.ex_edit_col_rir)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = forgeFieldColors(),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.rx_sheet_notes_label)) },
                placeholder = { Text(stringResource(R.string.rx_sheet_notes_placeholder)) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            ForgePrimaryButton(
                text = stringResource(R.string.rx_sheet_save),
                icon = Icons.Default.Check,
                tooltip = stringResource(R.string.tooltip_routines_save),
                onClick = {
                    val scalarWeight = if (selectedKind.allowsOptionalWeight) {
                        weightText.replace(',', '.').toDoubleOrNull()
                            ?.let { w -> if (selectedKind.usesBodyweight) w else w.coerceAtLeast(0.0) }
                            ?.let { UnitConverter.displayToKg(it, unit) }
                    } else null
                    val (rMin, rMax) = if (selectedKind.requiresReps) {
                        parseIntRange(repsText) ?: (null to null)
                    } else null to null
                    val scalarTime = if (selectedKind.requiresTime) {
                        timeText.trim().toIntOrNull()?.coerceAtLeast(0)
                    } else null
                    val scalarDist = if (selectedKind.requiresDistance) {
                        distanceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0)
                    } else null
                    val (rirMin, rirMax) = parseIntRange(rirText) ?: (null to null)
                    val rest = restText.trim().toIntOrNull()?.coerceAtLeast(0)

                    val compiledTargets = if (perSetEnabled && perSetRows.isNotEmpty()) {
                        perSetRows.take(resolvedTargetSets).let { base ->
                            if (base.size < resolvedTargetSets) {
                                val tmpl = base.last()
                                base + List(resolvedTargetSets - base.size) { tmpl }
                            } else base
                        }.map { row ->
                            val rw = if (selectedKind.allowsOptionalWeight) {
                                row.weightText.replace(',', '.').toDoubleOrNull()
                                    ?.let { w -> if (selectedKind.usesBodyweight) w else w.coerceAtLeast(0.0) }
                                    ?.let { UnitConverter.displayToKg(it, unit) }
                            } else null
                            val (rrMin, rrMax) = if (selectedKind.requiresReps) {
                                parseIntRange(row.repsText) ?: (null to null)
                            } else null to null
                            val rt = if (selectedKind.requiresTime) {
                                row.timeText.trim().toIntOrNull()?.coerceAtLeast(0)
                            } else null
                            val rd = if (selectedKind.requiresDistance) {
                                row.distanceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0)
                            } else null
                            val (rrir, rrirMax) = parseIntRange(row.rirText) ?: (null to null)
                            SetTarget(
                                weightKg = rw,
                                reps = rrMin,
                                repsMax = rrMax,
                                timeSeconds = rt,
                                distanceMeters = rd,
                                rir = rrir,
                                rirMax = rrirMax,
                            )
                        }
                    } else {
                        emptyList()
                    }
                    val first = compiledTargets.firstOrNull()
                    val existingCircuit = prescription.modalityConfig
                    val mergedConfig = if (selectedKind.hasModalityConfig || existingCircuit != null) {
                        val base = if (selectedKind.hasModalityConfig) modalityConfig else ModalityConfig()
                        base.copy(
                            circuitTransitionSeconds = existingCircuit?.circuitTransitionSeconds,
                            circuitRoundRestSeconds = existingCircuit?.circuitRoundRestSeconds,
                            circuitStationWorkSeconds = existingCircuit?.circuitStationWorkSeconds,
                        ).takeUnless { it.isEmpty() }
                    } else null
                    val finalTabataWork = if (selectedKind == ExerciseKind.TABATA) {
                        (modalityConfig.tabataWorkSeconds ?: 20).coerceIn(5, 600)
                    } else null
                    val finalTabataRest = if (selectedKind == ExerciseKind.TABATA) {
                        (modalityConfig.tabataRestSeconds ?: 10).coerceIn(0, 600)
                    } else null
                    val finalTabataRounds = if (selectedKind == ExerciseKind.TABATA) {
                        (modalityConfig.tabataRounds ?: 8).coerceIn(1, 50)
                    } else null
                    onSave(
                        prescription.copy(
                            targetSets = if (perSetEnabled) compiledTargets.size else resolvedTargetSets,
                            targetWeightKg = if (perSetEnabled) first?.weightKg else scalarWeight,
                            targetReps = if (perSetEnabled) first?.reps else rMin,
                            targetRepsMax = if (perSetEnabled) first?.repsMax else rMax,
                            targetTimeSeconds = if (perSetEnabled) first?.timeSeconds else scalarTime,
                            targetDistanceMeters = if (perSetEnabled) first?.distanceMeters else scalarDist,
                            targetRir = if (perSetEnabled) first?.rir else rirMin,
                            targetRirMax = if (perSetEnabled) first?.rirMax else rirMax,
                            restSeconds = rest,
                            setTargets = compiledTargets,
                            kindOverride = selectedKind.takeIf { it != exercise.kind },
                            modalityConfig = mergedConfig,
                            tabataWorkSeconds = finalTabataWork,
                            tabataRestSeconds = finalTabataRest,
                            tabataRounds = finalTabataRounds,
                            notes = notes.trim(),
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
