package com.forge.workout.ui.exercises

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.util.ExerciseCatalogSearch
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSearchBar
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.components.forgeSwitchColors
import com.forge.workout.ui.i18n.ForgeLocale
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.i18n.labelResId
import com.forge.workout.ui.i18n.localizedDescription
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedShortLabel
import com.forge.workout.ui.theme.ForgeThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseEditScreen(
    exerciseId: String?,
    templateId: String? = null,
    container: AppContainer,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val vm: ExerciseEditViewModel = viewModel(
        key = "ex_edit_${exerciseId ?: templateId ?: "new"}",
        factory = ExerciseEditViewModel.factory(exerciseId, templateId, container),
    )
    val state by vm.uiState.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.isImeVisible
    var showAdvanced by remember(state.isLoaded) { mutableStateOf(state.perSetEnabled) }
    var showAlternativePicker by remember { mutableStateOf(false) }
    var showTemplatePicker by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    val hasUnsaved = state.isLoaded && vm.hasUnsavedChanges()
    val requestBack: () -> Unit = {
        if (hasUnsaved) showDiscardConfirm = true else onBack()
    }

    ForgeImeBackHandler()
    BackHandler(enabled = hasUnsaved && !isImeVisible) { showDiscardConfirm = true }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) vm.addPhotoFromUri(uri)
    }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(if (state.isEditing) R.string.ex_edit_title else R.string.ex_new_title),
                onBack = requestBack,
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                ForgeHairline()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    ForgePrimaryButton(
                        text = stringResource(if (state.isEditing) R.string.ex_edit_save else R.string.ex_edit_create),
                        enabled = !state.isSaving && !state.isAiFilling && state.isLoaded,
                        loading = state.isSaving,
                        onClick = { vm.save(onSaved) },
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_exercise_save),
                    )
                }
            }
        },
    ) { padding ->
        if (!state.isLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = c.accent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(28.dp),
                )
            }
            return@Scaffold
        }

        val unitSymbol = state.settings.weightUnit.symbol

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            ForgeSectionLabel(title = stringResource(R.string.ex_edit_basics))
            Spacer(Modifier.height(10.dp))

            val resolvedNameError = state.nameError?.asString()
            OutlinedTextField(
                value = state.name,
                onValueChange = vm::setName,
                label = { Text(stringResource(R.string.ex_edit_name_label)) },
                isError = resolvedNameError != null,
                supportingText = resolvedNameError?.let { { Text(it) } },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            if (!state.isEditing) {
                val locale = LocalAppLocale.current
                val isSpanish = remember(locale) { locale.language.equals("es", ignoreCase = true) }
                if (state.templateSuggestions.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    ForgeSurface(
                        containerColor = c.surfaceSheet,
                        borderColor = c.cardBorder,
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.ex_edit_suggestions_title),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = c.accent,
                            )
                            ForgeTooltipIconButton(
                                tooltip = stringResource(R.string.common_close),
                                onClick = vm::dismissTemplateSuggestions,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.common_close),
                                    tint = c.inkMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        state.templateSuggestions.forEachIndexed { idx, tpl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        keyboardController?.hide()
                                        focusManager.clearFocus(force = true)
                                        vm.applyTemplate(tpl)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tpl.localizedName(isSpanish),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = buildList {
                                        if (tpl.muscleGroups.isNotEmpty()) {
                                            add(tpl.muscleGroups.take(2).map { it.localizedLabel() }.joinToString(", "))
                                        }
                                        if (tpl.equipment.isNotEmpty()) {
                                            add(tpl.equipment.first().localizedLabel())
                                        }
                                    }.joinToString(" · ")
                                    if (meta.isNotEmpty()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = c.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            if (idx < state.templateSuggestions.lastIndex) ForgeHairline()
                        }
                    }
                } else if (state.appliedTemplateName != null) {
                    Spacer(Modifier.height(10.dp))
                    ForgeSurface(
                        containerColor = c.accentTint,
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(
                                    if (state.appliedSourceIsAi) {
                                        R.string.ex_edit_prefilled_ai_hint
                                    } else {
                                        R.string.ex_edit_prefilled_hint
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkPrimary,
                            )
                        }
                    }
                } else if (state.name.isBlank()) {
                    Spacer(Modifier.height(10.dp))
                    ForgeTonalButton(
                        text = stringResource(R.string.ex_edit_pick_template),
                        icon = Icons.Default.AutoAwesome,
                        onClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            showTemplatePicker = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (state.name.trim().length >= 2 && state.appliedTemplateName == null) {
                    Spacer(Modifier.height(10.dp))
                    ForgeTonalButton(
                        text = stringResource(
                            if (state.isAiFilling) {
                                R.string.ex_edit_ai_autofill_loading
                            } else {
                                R.string.ex_edit_ai_autofill
                            },
                        ),
                        icon = Icons.Default.AutoAwesome,
                        loading = state.isAiFilling,
                        enabled = !state.isAiFilling && !state.isSaving,
                        onClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            vm.autofillWithAi(isSpanish)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                state.aiFillError?.let { aiErr ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = aiErr.asString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.destructive,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            ForgeSectionLabel(title = stringResource(R.string.exercises_type_label))
            Spacer(Modifier.height(10.dp))
            ExerciseKindSelector(
                selected = state.kind,
                onSelect = vm::setKind,
            )
            ModalityConfigSection(
                kind = state.kind,
                config = state.modalityConfig,
                onConfigChange = vm::setModalityConfig,
                weightUnit = state.settings.weightUnit,
            )

            Spacer(Modifier.height(22.dp))
            ForgeHairline()
            Spacer(Modifier.height(22.dp))

            ForgeSectionLabel(title = stringResource(R.string.exercises_muscle_label))
            Spacer(Modifier.height(10.dp))
            MuscleGroupSelector(
                selectedMuscles = state.muscleGroups,
                onToggleMuscle = vm::toggleMuscle,
            )

            Spacer(Modifier.height(20.dp))
            ForgeSectionLabel(title = stringResource(R.string.exercises_equipment_label))
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Equipment.entries.forEach { eq ->
                    ForgeTonalChip(
                        label = eq.localizedLabel(),
                        selected = eq in state.equipment,
                        onClick = { vm.toggleEquipment(eq) },
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            ForgeHairline()
            Spacer(Modifier.height(22.dp))

            ForgeSectionLabel(title = stringResource(R.string.ex_edit_targets_section))
            Spacer(Modifier.height(10.dp))

            val parsedSetsCount = state.defaultSetsText.trim().toIntOrNull() ?: 1
            val isTimedBlock = state.kind.isTimedBlock
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = state.defaultSetsText,
                    onValueChange = vm::setDefaultSets,
                    label = {
                        Text(
                            stringResource(
                                if (isTimedBlock) R.string.ex_edit_blocks_label else R.string.ex_edit_sets,
                            ),
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                if (!isTimedBlock || parsedSetsCount > 1) {
                    OutlinedTextField(
                        value = state.defaultRestText,
                        onValueChange = vm::setDefaultRest,
                        label = {
                            Text(
                                stringResource(
                                    if (isTimedBlock) R.string.ex_edit_rest_between_blocks else R.string.ex_edit_rest_s,
                                ),
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (!state.perSetEnabled) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.kind.allowsOptionalWeight) {
                        OutlinedTextField(
                            value = state.defaultWeightText,
                            onValueChange = vm::setDefaultWeight,
                            label = {
                                Text(
                                    stringResource(
                                        when {
                                            state.kind.isAssisted -> R.string.modality_assistance_label
                                            state.kind.usesBodyweight -> R.string.ex_edit_added_weight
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
                    if (state.kind.requiresReps) {
                        OutlinedTextField(
                            value = state.defaultRepsText,
                            onValueChange = vm::setDefaultReps,
                            label = { Text(stringResource(R.string.ex_edit_reps_range)) },
                            placeholder = { Text(stringResource(R.string.ex_edit_reps_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                val showGenericTime = state.kind.requiresTime && state.kind != ExerciseKind.ISOMETRIC_HOLD
                if (showGenericTime || state.kind.requiresDistance) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (showGenericTime) {
                            OutlinedTextField(
                                value = state.defaultTimeText,
                                onValueChange = vm::setDefaultTime,
                                label = { Text(stringResource(R.string.ex_edit_time_s)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = forgeFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (state.kind.requiresDistance) {
                            OutlinedTextField(
                                value = state.defaultDistanceText,
                                onValueChange = vm::setDefaultDistance,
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
            }

            Spacer(Modifier.height(22.dp))
            ForgeHairline()

            // Progressive Disclosure: Advanced Options collapsed by default
            com.forge.workout.ui.components.ForgeTooltipBox(
                tooltip = stringResource(R.string.ex_edit_advanced),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ex_edit_advanced),
                            style = MaterialTheme.typography.titleMedium,
                            color = c.inkPrimary,
                        )
                        Text(
                            text = stringResource(R.string.ex_edit_advanced_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                    }
                    Icon(
                        imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = c.inkSecondary,
                    )
                }
            }

            AnimatedVisibility(visible = showAdvanced) {
                Column(
                    modifier = Modifier.padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.ex_edit_unilateral_title), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                            Text(
                                text = stringResource(R.string.ex_edit_unilateral_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                        }
                        Switch(
                            checked = state.unilateral,
                            onCheckedChange = vm::setUnilateral,
                            colors = forgeSwitchColors(),
                        )
                    }

                    if (state.kind.allowsOptionalWeight) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.ex_edit_weight_mode_label),
                                style = MaterialTheme.typography.titleSmall,
                                color = c.inkPrimary,
                            )
                            Text(
                                text = stringResource(R.string.ex_edit_weight_mode_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                            Spacer(Modifier.height(2.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WeightCountMode.entries.forEach { mode ->
                                    ForgeTonalChip(
                                        label = mode.localizedLabel(),
                                        selected = state.weightCountMode == mode,
                                        onClick = { vm.setWeightCountMode(mode) },
                                        tooltip = stringResource(
                                            if (mode == WeightCountMode.PER_SIDE) {
                                                R.string.tooltip_exercise_weight_per_side
                                            } else {
                                                R.string.tooltip_exercise_weight_total
                                            },
                                        ),
                                    )
                                }
                            }
                            val usesBar = state.equipment.any { it.usesBar }
                            val barKg = state.customBarWeightText.replace(',', '.').toDoubleOrNull()
                                ?.let { UnitConverter.displayToKg(it, state.settings.weightUnit) }
                                ?: state.settings.defaultBarbellKg
                            val sampleKg = UnitConverter.displayToKg(20.0, state.settings.weightUnit)
                            val sampleStr = UnitConverter.formatWeight(sampleKg, state.settings.weightUnit)
                            val doubledStr = UnitConverter.formatWeight(sampleKg * 2.0, state.settings.weightUnit)
                            val barStr = UnitConverter.formatWeight(barKg, state.settings.weightUnit)
                            val previewText = when {
                                state.unilateral && state.weightCountMode == WeightCountMode.PER_SIDE ->
                                    stringResource(R.string.ex_edit_preview_unilateral_per_limb, sampleStr, doubledStr)
                                state.unilateral ->
                                    stringResource(R.string.ex_edit_preview_unilateral_total, sampleStr)
                                state.weightCountMode == WeightCountMode.PER_SIDE && usesBar && !state.weightIncludesBar ->
                                    stringResource(
                                        R.string.ex_edit_preview_bilateral_per_side_bar,
                                        sampleStr,
                                        barStr,
                                        UnitConverter.formatWeight(sampleKg * 2.0 + barKg, state.settings.weightUnit),
                                    )
                                state.weightCountMode == WeightCountMode.PER_SIDE ->
                                    stringResource(R.string.ex_edit_preview_bilateral_per_side, sampleStr, doubledStr)
                                usesBar && !state.weightIncludesBar ->
                                    stringResource(
                                        R.string.ex_edit_preview_bilateral_plates_only,
                                        sampleStr,
                                        barStr,
                                        UnitConverter.formatWeight(sampleKg + barKg, state.settings.weightUnit),
                                    )
                                else -> stringResource(R.string.ex_edit_preview_bilateral_total, sampleStr)
                            }
                            ForgeSurface(
                                cornerRadius = 12.dp,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = previewText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkSecondary,
                                )
                            }
                        }

                        if (state.equipment.any { it.usesBar }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.ex_edit_includes_bar_title), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                                    Text(
                                        text = stringResource(R.string.ex_edit_includes_bar_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                    )
                                }
                                Switch(
                                    checked = state.weightIncludesBar,
                                    onCheckedChange = vm::setWeightIncludesBar,
                                    colors = forgeSwitchColors(),
                                )
                            }
                            OutlinedTextField(
                                value = state.customBarWeightText,
                                onValueChange = vm::setCustomBarWeight,
                                label = { Text(stringResource(R.string.ex_edit_custom_bar, unitSymbol)) },
                                placeholder = {
                                    Text(
                                        stringResource(
                                            R.string.ex_edit_custom_bar_default,
                                            UnitConverter.formatWeight(state.settings.defaultBarbellKg, state.settings.weightUnit),
                                        ),
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = forgeFieldColors(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (!state.perSetEnabled && !state.kind.isTimedBlock) {
                        OutlinedTextField(
                            value = state.defaultRirText,
                            onValueChange = vm::setDefaultRir,
                            label = { Text(stringResource(R.string.ex_edit_target_rir)) },
                            placeholder = { Text(stringResource(R.string.ex_edit_target_rir_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (!state.kind.isTimedBlock) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.ex_edit_per_set_title), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                                Text(
                                    text = stringResource(R.string.ex_edit_per_set_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkSecondary,
                                )
                            }
                            Switch(
                                checked = state.perSetEnabled,
                                onCheckedChange = vm::togglePerSetEnabled,
                                colors = forgeSwitchColors(),
                            )
                        }
                    }

                    if (state.perSetEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.setTargetRows.forEachIndexed { idx, row ->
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
                                    if (state.kind.allowsOptionalWeight || state.kind.requiresReps) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (state.kind.allowsOptionalWeight) {
                                                OutlinedTextField(
                                                    value = row.weightText,
                                                    onValueChange = { v -> vm.updateSetTargetRow(idx) { it.copy(weightText = v) } },
                                                    label = { Text(unitSymbol) },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = forgeFieldColors(),
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            if (state.kind.requiresReps) {
                                                OutlinedTextField(
                                                    value = row.repsText,
                                                    onValueChange = { v -> vm.updateSetTargetRow(idx) { it.copy(repsText = v) } },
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
                                        if (state.kind.requiresTime) {
                                            OutlinedTextField(
                                                value = row.timeText,
                                                onValueChange = { v -> vm.updateSetTargetRow(idx) { it.copy(timeText = v) } },
                                                label = { Text(stringResource(R.string.ex_edit_col_sec)) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = forgeFieldColors(),
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (state.kind.requiresDistance) {
                                            OutlinedTextField(
                                                value = row.distanceText,
                                                onValueChange = { v -> vm.updateSetTargetRow(idx) { it.copy(distanceText = v) } },
                                                label = { Text(stringResource(R.string.ex_edit_col_meters)) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = forgeFieldColors(),
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        OutlinedTextField(
                                            value = row.rirText,
                                            onValueChange = { v -> vm.updateSetTargetRow(idx) { it.copy(rirText = v) } },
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

                    // Alternative exercises
                    Column {
                        Text(stringResource(R.string.ex_edit_alternatives), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                        Spacer(Modifier.height(6.dp))
                        val catalogById = remember(state.allCatalogExercises) {
                            state.allCatalogExercises.associateBy { it.id }
                        }
                        if (state.alternativeIds.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                state.alternativeIds.forEach { altId ->
                                    val alt = catalogById[altId]
                                    if (alt != null) {
                                        com.forge.workout.ui.components.ForgeTooltipBox(
                                            tooltip = stringResource(R.string.tooltip_exercise_alt_chip),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(percent = 50))
                                                    .background(c.surfaceSubtle)
                                                    .clickable { vm.removeAlternative(altId) }
                                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = if (alt.isArchived) {
                                                        stringResource(R.string.ex_edit_alt_archived, alt.name)
                                                    } else alt.name,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = c.inkPrimary,
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = stringResource(R.string.ex_edit_remove_alt_desc),
                                                    tint = c.inkSecondary,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        ForgeTonalButton(
                            text = stringResource(R.string.ex_edit_add_alternative),
                            icon = Icons.Default.Add,
                            onClick = { showAlternativePicker = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    OutlinedTextField(
                        value = state.notes,
                        onValueChange = vm::setNotes,
                        label = { Text(stringResource(R.string.ex_edit_notes_label)) },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Column {
                        Text(stringResource(R.string.ex_edit_photos_label), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                        Spacer(Modifier.height(8.dp))
                        if (state.imagePaths.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                state.imagePaths.forEach { path ->
                                    val resolvedModel = remember(path) {
                                        container.imageStorageManager.resolveModel(path)
                                    }
                                    if (resolvedModel != null) {
                                        Box(modifier = Modifier.size(92.dp)) {
                                            AsyncImage(
                                                model = resolvedModel,
                                                contentDescription = stringResource(R.string.ex_edit_photo_thumb_desc),
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(14.dp)),
                                            )
                                            com.forge.workout.ui.components.ForgeTooltipBox(
                                                tooltip = stringResource(R.string.ex_edit_remove_photo_desc),
                                                modifier = Modifier.align(Alignment.TopEnd),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(4.dp)
                                                        .size(24.dp)
                                                        .clip(CircleShape)
                                                        .background(c.destructive)
                                                        .clickable { vm.removePhoto(path) },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        Icons.Default.Close,
                                                        contentDescription = stringResource(R.string.ex_edit_remove_photo_desc),
                                                        tint = c.surfaceSheet,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        ForgeTonalButton(
                            text = stringResource(R.string.ex_edit_choose_photo),
                            icon = Icons.Default.AddAPhoto,
                            tooltip = stringResource(R.string.tooltip_exercise_add_photo),
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }

    if (showAlternativePicker) {
        val candidates = state.allCatalogExercises.filterNot { it.isArchived || it.id in state.alternativeIds }
        ExercisePickerSheet(
            title = stringResource(R.string.ex_edit_select_alternatives),
            exercises = candidates,
            multiSelect = true,
            onConfirmSelection = { chosen ->
                chosen.forEach { vm.addAlternative(it.id) }
                showAlternativePicker = false
            },
            onDismiss = { showAlternativePicker = false },
        )
    }

    if (showTemplatePicker) {
        val allTemplates = remember { container.exerciseCatalogRepository.getAll() }
        val locale = LocalAppLocale.current
        val isSpanish = remember(locale) { locale.language.equals("es", ignoreCase = true) }
        CatalogTemplatePickerSheet(
            templates = allTemplates,
            isSpanish = isSpanish,
            onSelectTemplate = { tpl ->
                vm.applyTemplate(tpl)
                showTemplatePicker = false
            },
            onDismiss = { showTemplatePicker = false },
        )
    }

    if (showDiscardConfirm) {
        ForgeConfirmDialog(
            title = stringResource(R.string.unsaved_changes_title),
            message = stringResource(R.string.unsaved_changes_message),
            confirmLabel = stringResource(R.string.common_discard),
            isDestructive = true,
            onConfirm = {
                showDiscardConfirm = false
                onBack()
            },
            onDismiss = { showDiscardConfirm = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CatalogTemplatePickerSheet(
    templates: List<ExerciseCatalogTemplate>,
    isSpanish: Boolean,
    onSelectTemplate: (ExerciseCatalogTemplate) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = ForgeThemeTokens.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.isImeVisible
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    var selectedMuscle by remember { mutableStateOf<MuscleGroup?>(null) }

    fun hideIme() {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && isImeVisible) {
            hideIme()
        }
    }

    val resources = LocalResources.current
    val locale = LocalAppLocale.current
    val availableMuscles = remember(templates, locale, resources) {
        templates
            .flatMap { tpl ->
                tpl.muscleGroups.flatMap { m ->
                    if (m.isSubMuscle) listOf(m.broadGroup, m) else listOf(m)
                }
            }
            .distinct()
            .sortedBy { resources.getString(it.labelResId()).lowercase(locale) }
    }

    val filtered = remember(templates, query, selectedMuscle, isSpanish) {
        ExerciseCatalogSearch.search(
            templates = templates,
            query = query,
            isSpanish = isSpanish,
            muscleFilter = selectedMuscle,
        )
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
                .fillMaxHeight(0.9f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ex_edit_template_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary,
                    )
                    Text(
                        text = stringResource(R.string.ex_edit_template_sheet_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_close),
                    onClick = onDismiss,
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.common_close),
                        tint = c.inkSecondary,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            ForgeSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.exercises_search_hint),
                modifier = Modifier.fillMaxWidth(),
            )

            if (availableMuscles.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ForgeTonalChip(
                        label = stringResource(R.string.common_all),
                        selected = selectedMuscle == null,
                        onClick = {
                            hideIme()
                            selectedMuscle = null
                        },
                    )
                    availableMuscles.forEach { m ->
                        ForgeTonalChip(
                            label = m.localizedLabel(),
                            selected = selectedMuscle == m,
                            onClick = {
                                hideIme()
                                selectedMuscle = if (selectedMuscle == m) null else m
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    ForgeEmptyBlock(
                        title = stringResource(R.string.exercises_not_found_title),
                        description = stringResource(R.string.exercises_not_found_desc),
                        primaryActionLabel = if (query.isNotEmpty() || selectedMuscle != null) stringResource(R.string.exercises_clear_filters) else null,
                        onPrimaryAction = if (query.isNotEmpty() || selectedMuscle != null) {
                            {
                                query = ""
                                selectedMuscle = null
                            }
                        } else {
                            null
                        },
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    itemsIndexed(filtered, key = { _, tpl -> tpl.id }) { idx, tpl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    hideIme()
                                    onSelectTemplate(tpl)
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tpl.localizedName(isSpanish),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = buildList {
                                    if (tpl.muscleGroups.isNotEmpty()) {
                                        add(tpl.muscleGroups.take(2).map { it.localizedLabel() }.joinToString(", "))
                                    }
                                    if (tpl.equipment.isNotEmpty()) {
                                        add(tpl.equipment.first().localizedLabel())
                                    }
                                }.joinToString(" · ")
                                if (sub.isNotEmpty()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (idx < filtered.lastIndex) ForgeHairline()
                    }
                }
            }
        }
    }
}
