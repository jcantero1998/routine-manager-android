package com.forge.workout.ui.routines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.MesoProgression
import com.forge.workout.domain.model.MesoProgressionMode
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.templates.BodyZone
import com.forge.workout.domain.templates.BuilderGoal
import com.forge.workout.domain.templates.ExerciseStyle
import com.forge.workout.domain.templates.ExerciseTemplateSpec
import com.forge.workout.domain.templates.GeneratorAnswers
import com.forge.workout.domain.templates.RoutineGeneratorEngine
import com.forge.workout.domain.templates.RoutineTemplates
import com.forge.workout.domain.templates.TemplateLevel
import com.forge.workout.domain.templates.TrainingLocation
import com.forge.workout.domain.util.ExerciseCatalogSearch
import com.forge.workout.domain.util.ExerciseNameLocalizer
import com.forge.workout.ui.components.ForgeCustomNumberDialog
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
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedSummary
import com.forge.workout.ui.i18n.localizedWeekdayShort
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutineGeneratorScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val existingExercises by container.exerciseRepository.observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val isSpanish = remember(locale) { locale.language.equals("es", ignoreCase = true) }
    val catalog = remember { container.exerciseCatalogRepository.getAll() }

    var step by remember { mutableIntStateOf(1) }
    var answers by remember { mutableStateOf(GeneratorAnswers()) }
    var ageText by remember { mutableStateOf("") }
    var alsoCreateMesocycle by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var variantSeed by remember { mutableIntStateOf(0) }
    var overrides by remember { mutableStateOf<Map<Pair<Int, Int>, ExerciseTemplateSpec>>(emptyMap()) }
    var swapTarget by remember { mutableStateOf<Triple<Int, Int, ExerciseTemplateSpec>?>(null) }

    LaunchedEffect(answers, variantSeed) {
        overrides = emptyMap()
    }

    val focusOptions = remember {
        listOf(
            MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.SHOULDERS,
            MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.QUADS,
            MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES, MuscleGroup.CORE,
        )
    }
    val equipOptions = remember {
        listOf(
            Equipment.BARBELL, Equipment.DUMBBELL, Equipment.MACHINE,
            Equipment.SMITH_MACHINE, Equipment.CABLE, Equipment.KETTLEBELL,
            Equipment.BAND, Equipment.BODYWEIGHT,
        )
    }

    val generated = remember(step, answers, isSpanish, catalog, variantSeed) {
        if (step == 6) {
            RoutineGeneratorEngine.generate(
                answers = answers,
                isSpanish = isSpanish,
                catalog = catalog,
                variantSeed = variantSeed,
            )
        } else {
            null
        }
    }
    val effectiveProgram = remember(generated, overrides) {
        val base = generated ?: return@remember null
        if (overrides.isEmpty()) {
            base
        } else {
            base.copy(
                routines = base.routines.mapIndexed { dayIdx, day ->
                    day.copy(
                        exercises = day.exercises.mapIndexed { exIdx, spec ->
                            overrides[dayIdx to exIdx] ?: spec
                        },
                    )
                },
            )
        }
    }
    val preview = remember(effectiveProgram, existingExercises, isSpanish, catalog) {
        effectiveProgram?.let { program ->
            RoutineTemplates.previewProgram(
                program = program,
                existingExercises = existingExercises.filterNot { it.isArchived },
                isSpanish = isSpanish,
                catalog = catalog,
            )
        }
    }
    val generatedBlockName = effectiveProgram?.let {
        stringResource(R.string.gen_meso_block_name, it.name)
    }.orEmpty()

    BackHandler(enabled = step > 1 && !isSaving) { step -= 1 }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.gen_title),
                onBack = {
                    if (step > 1 && !isSaving) step -= 1 else if (!isSaving) onBack()
                },
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                ForgeHairline()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (step > 1) {
                        ForgeTonalButton(
                            text = stringResource(R.string.common_back),
                            enabled = !isSaving,
                            onClick = { step -= 1 },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (step < 6) {
                        ForgePrimaryButton(
                            text = stringResource(R.string.common_next),
                            onClick = { step += 1 },
                            modifier = Modifier.weight(1.4f),
                        )
                    } else {
                        ForgePrimaryButton(
                            text = if (isSaving) stringResource(R.string.gen_creating) else stringResource(R.string.gen_create_program),
                            icon = Icons.Default.Check,
                            enabled = !isSaving,
                            loading = isSaving,
                            tooltip = stringResource(R.string.tooltip_template_apply),
                            onClick = {
                                val programToSave = effectiveProgram ?: return@ForgePrimaryButton
                                if (isSaving) return@ForgePrimaryButton
                                isSaving = true
                                scope.launch {
                                    try {
                                        val createdIds = RoutineTemplates.applyProgram(
                                            program = programToSave,
                                            exerciseRepo = container.exerciseRepository,
                                            routineRepo = container.routineRepository,
                                            isSpanish = isSpanish,
                                            catalog = catalog,
                                        )
                                        if (alsoCreateMesocycle) {
                                            val weekSlots = MutableList<String?>(7) { null }
                                            programToSave.routines.forEachIndexed { rIdx, rSpec ->
                                                val rId = createdIds.getOrNull(rIdx)
                                                if (rId != null) {
                                                    rSpec.scheduledDays.forEach { isoDay ->
                                                        val idx = (isoDay - 1).coerceIn(0, 6)
                                                        weekSlots[idx] = rId
                                                    }
                                                }
                                            }
                                            val now = System.currentTimeMillis()
                                            container.mesocycleRepository.upsert(
                                                Mesocycle(
                                                    id = UUID.randomUUID().toString(),
                                                    name = generatedBlockName,
                                                    notes = programToSave.description,
                                                    startDate = now,
                                                    weekCount = 4,
                                                    baseWeek = weekSlots,
                                                    progression = MesoProgression(
                                                        mode = MesoProgressionMode.PERCENT,
                                                        perWeek = 2.5,
                                                        deloadWeeks = listOf(3),
                                                    ),
                                                    createdAt = now,
                                                    updatedAt = now,
                                                ),
                                            )
                                        }
                                        container.settingsRepository.updateSettings { it.copy(onboardingCompleted = true) }
                                        withContext(Dispatchers.Main.immediate) {
                                            onSaved()
                                        }
                                    } finally {
                                        isSaving = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1.4f),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.gen_step_of_6, step),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.accent,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = when (step) {
                        1 -> stringResource(R.string.gen_step_1_title)
                        2 -> stringResource(R.string.gen_step_2_title)
                        3 -> stringResource(R.string.gen_step_3_title)
                        4 -> stringResource(R.string.gen_step_4_title)
                        5 -> stringResource(R.string.gen_step_5_title)
                        else -> stringResource(R.string.gen_step_6_title)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
            }
            LinearProgressIndicator(
                progress = { step / 6f },
                color = c.accent,
                trackColor = c.surfaceSubtle,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth(),
            )

            when (step) {
                1 -> {
                    ForgeSectionLabel(title = stringResource(R.string.gen_where_train))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TrainingLocation.entries.forEach { loc ->
                            ForgeTonalChip(
                                label = loc.localizedLabel(),
                                selected = answers.location == loc,
                                onClick = { answers = answers.copy(location = loc) },
                            )
                        }
                    }

                    ForgeSectionLabel(title = stringResource(R.string.gen_preferred_styles))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ExerciseStyle.entries.forEach { style ->
                            val selected = style in answers.styles
                            ForgeTonalChip(
                                label = style.localizedLabel(),
                                selected = selected,
                                onClick = {
                                    val next = if (selected) answers.styles - style else answers.styles + style
                                    answers = answers.copy(styles = next)
                                },
                            )
                        }
                    }
                }

                2 -> {
                    ForgeSectionLabel(title = stringResource(R.string.gen_training_experience))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TemplateLevel.entries.forEach { lvl ->
                            ForgeTonalChip(
                                label = lvl.localizedLabel(),
                                selected = answers.level == lvl,
                                onClick = { answers = answers.copy(level = lvl) },
                            )
                        }
                    }

                    ForgeSectionLabel(title = stringResource(R.string.gen_days_per_week))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(2, 3, 4, 5, 6).forEach { d ->
                            ForgeTonalChip(
                                label = stringResource(R.string.common_days_short, d),
                                selected = answers.daysPerWeek == d,
                                onClick = { answers = answers.copy(daysPerWeek = d) },
                            )
                        }
                    }
                }

                3 -> {
                    ForgeSectionLabel(title = stringResource(R.string.gen_primary_goal))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BuilderGoal.entries.forEach { g ->
                            val selected = answers.goal == g
                            ForgeSurface(
                                onClick = { answers = answers.copy(goal = g) },
                                containerColor = if (selected) c.accentTint else c.surfaceSubtle,
                                cornerRadius = 14.dp,
                                contentPadding = PaddingValues(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                                tooltip = g.localizedSummary(),
                            ) {
                                Text(
                                    text = g.localizedLabel(),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) c.onAccentTint else c.inkPrimary,
                                )
                                Text(
                                    text = g.localizedSummary(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) c.onAccentTint else c.inkSecondary,
                                )
                            }
                        }
                    }

                    var showCustomSessionLen by remember { mutableStateOf(false) }
                    ForgeSectionLabel(title = stringResource(R.string.gen_session_length))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(30, 45, 60, 90).forEach { mins ->
                            ForgeTonalChip(
                                label = stringResource(R.string.common_minutes_short, mins),
                                selected = answers.sessionMinutes == mins,
                                onClick = { answers = answers.copy(sessionMinutes = mins) },
                            )
                        }
                        val isCustomLen = answers.sessionMinutes !in listOf(30, 45, 60, 90)
                        ForgeTonalChip(
                            label = if (isCustomLen) {
                                stringResource(R.string.common_custom_value_param, stringResource(R.string.common_minutes_short, answers.sessionMinutes))
                            } else {
                                stringResource(R.string.common_custom)
                            },
                            selected = isCustomLen,
                            onClick = { showCustomSessionLen = true },
                        )
                    }
                    if (showCustomSessionLen) {
                        ForgeCustomNumberDialog(
                            title = stringResource(R.string.gen_session_length),
                            initialValue = answers.sessionMinutes.toString(),
                            unitSuffix = "m",
                            minValue = 15.0,
                            maxValue = 180.0,
                            onConfirm = { v ->
                                answers = answers.copy(sessionMinutes = v.toInt().coerceIn(15, 180))
                                showCustomSessionLen = false
                            },
                            onDismiss = { showCustomSessionLen = false },
                        )
                    }
                }

                4 -> {
                    ForgeSectionLabel(title = stringResource(R.string.gen_available_equipment))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        equipOptions.forEach { eq ->
                            val selected = eq in answers.equipment
                            ForgeTonalChip(
                                label = eq.localizedLabel(),
                                selected = selected,
                                onClick = {
                                    val next = if (selected) answers.equipment - eq else answers.equipment + eq
                                    answers = answers.copy(equipment = next)
                                },
                            )
                        }
                    }
                }

                5 -> {
                    ForgeSectionLabel(title = stringResource(R.string.gen_priority_muscles))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        focusOptions.forEach { m ->
                            val selected = m in answers.focusMuscles
                            ForgeTonalChip(
                                label = m.localizedLabel(),
                                selected = selected,
                                onClick = {
                                    val next = when {
                                        selected -> answers.focusMuscles - m
                                        answers.focusMuscles.size < 2 -> answers.focusMuscles + m
                                        else -> answers.focusMuscles.drop(1) + m
                                    }
                                    answers = answers.copy(focusMuscles = next)
                                },
                            )
                        }
                    }

                    ForgeSectionLabel(title = stringResource(R.string.gen_avoid_joints))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BodyZone.entries.forEach { zone ->
                            val selected = zone in answers.avoidZones
                            ForgeTonalChip(
                                label = zone.localizedLabel(),
                                selected = selected,
                                onClick = {
                                    val next = if (selected) answers.avoidZones - zone else answers.avoidZones + zone
                                    answers = answers.copy(avoidZones = next)
                                },
                            )
                        }
                    }
                }

                6 -> {
                    OutlinedTextField(
                        value = ageText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(3)
                            ageText = clean
                            answers = answers.copy(age = clean.toIntOrNull())
                        },
                        label = { Text(stringResource(R.string.gen_age_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.gen_create_meso_title), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                            Text(stringResource(R.string.gen_create_meso_sub), style = MaterialTheme.typography.bodySmall, color = c.inkSecondary)
                        }
                        Switch(
                            checked = alsoCreateMesocycle,
                            onCheckedChange = { alsoCreateMesocycle = it },
                            colors = forgeSwitchColors(),
                        )
                    }

                    val previewProgram = effectiveProgram
                    val summaryPreview = preview
                    if (previewProgram != null && summaryPreview != null) {
                        ForgeSurface(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp,
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, null, tint = c.accent)
                                        Text(
                                            text = previewProgram.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = c.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    TextButton(onClick = { variantSeed += 1 }) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            tint = c.accent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.gen_try_variant),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = c.accent,
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(
                                        R.string.gen_preview_summary,
                                        summaryPreview.routineCount,
                                        summaryPreview.newExercises.size,
                                        summaryPreview.reusedExercises.size,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.inkSecondary,
                                )
                                Text(
                                    text = stringResource(R.string.gen_tap_to_swap_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkMuted,
                                )
                                ForgeHairline()
                                previewProgram.routines.forEachIndexed { dayIdx, day ->
                                    Text(
                                        text = "${day.name} (${day.scheduledDays.map { localizedWeekdayShort(it) }.joinToString(", ")})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.inkPrimary,
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        day.exercises.forEachIndexed { exIdx, spec ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        swapTarget = Triple(dayIdx, exIdx, spec)
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = spec.name,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = c.inkPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = "${spec.targetSets}×${spec.targetReps ?: "${spec.targetTimeSeconds}s"} · ${spec.restSeconds}s",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = c.inkSecondary,
                                                    )
                                                }
                                                Icon(
                                                    imageVector = Icons.Default.SwapHoriz,
                                                    contentDescription = stringResource(R.string.gen_swap_sheet_title),
                                                    tint = c.inkMuted,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                    if (dayIdx < previewProgram.routines.lastIndex) {
                                        ForgeHairline()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    swapTarget?.let { (dayIdx, exIdx, currentSpec) ->
        val dayExercises = effectiveProgram?.routines?.getOrNull(dayIdx)?.exercises.orEmpty()
        val excludeNorms = remember(dayExercises, catalog) {
            dayExercises.flatMap { ex ->
                ExerciseNameLocalizer.equivalentNormalizedNames(ex.name, catalog)
            }.toSet()
        }
        val recommended = remember(currentSpec, answers, excludeNorms, isSpanish, catalog) {
            RoutineGeneratorEngine.alternativesFor(
                current = currentSpec,
                answers = answers,
                excludeNormalizedNames = excludeNorms,
                isSpanish = isSpanish,
                catalog = catalog,
            )
        }
        GeneratorSwapSheet(
            currentSpec = currentSpec,
            recommended = recommended,
            catalog = catalog,
            excludeNormalizedNames = excludeNorms,
            isSpanish = isSpanish,
            onSelect = { replacement ->
                overrides = overrides + ((dayIdx to exIdx) to replacement)
                swapTarget = null
            },
            onDismiss = { swapTarget = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GeneratorSwapSheet(
    currentSpec: ExerciseTemplateSpec,
    recommended: List<ExerciseTemplateSpec>,
    catalog: List<ExerciseCatalogTemplate>,
    excludeNormalizedNames: Set<String>,
    isSpanish: Boolean,
    onSelect: (ExerciseTemplateSpec) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = ForgeThemeTokens.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.isImeVisible
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }

    fun hideIme() {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && isImeVisible) {
            hideIme()
        }
    }

    val catalogSearchResults = remember(query, catalog, excludeNormalizedNames, isSpanish) {
        if (query.isBlank()) {
            emptyList()
        } else {
            ExerciseCatalogSearch.search(
                templates = catalog,
                query = query,
                isSpanish = isSpanish,
                excludeNormalizedNames = excludeNormalizedNames,
                limit = 40,
            ).map { tpl ->
                val isTime = tpl.kind.requiresTime && !tpl.kind.requiresReps
                ExerciseTemplateSpec(
                    name = tpl.localizedName(isSpanish),
                    kind = tpl.kind,
                    muscleGroups = tpl.muscleGroups,
                    equipment = tpl.equipment,
                    unilateral = tpl.unilateral,
                    perSide = tpl.weightCountMode == WeightCountMode.PER_SIDE,
                    targetSets = currentSpec.targetSets,
                    targetReps = if (isTime) null else (currentSpec.targetReps ?: tpl.defaultReps ?: 10),
                    targetTimeSeconds = if (isTime) (currentSpec.targetTimeSeconds ?: tpl.defaultTimeSeconds ?: 45) else null,
                    restSeconds = currentSpec.restSeconds,
                    targetRir = if (isTime) null else currentSpec.targetRir,
                    notes = tpl.localizedNotes(isSpanish),
                )
            }
        }
    }

    val displayed = if (query.isBlank()) recommended else catalogSearchResults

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
                .fillMaxHeight(0.88f)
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
                        text = stringResource(R.string.gen_swap_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary,
                    )
                    Text(
                        text = currentSpec.name,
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

            Spacer(Modifier.height(10.dp))

            Text(
                text = stringResource(
                    if (query.isBlank()) R.string.gen_swap_sheet_recommended else R.string.gen_swap_sheet_all,
                ),
                style = MaterialTheme.typography.labelLarge,
                color = c.inkSecondary,
            )

            Spacer(Modifier.height(6.dp))

            if (displayed.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    ForgeEmptyBlock(
                        title = stringResource(R.string.exercises_not_found_title),
                        description = stringResource(R.string.exercises_not_found_desc),
                        primaryActionLabel = if (query.isNotEmpty()) stringResource(R.string.exercises_clear_filters) else null,
                        onPrimaryAction = if (query.isNotEmpty()) { { query = "" } } else null,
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
                    itemsIndexed(displayed, key = { idx, item -> "${idx}_${item.name}" }) { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    hideIme()
                                    onSelect(item)
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = buildList {
                                    if (item.muscleGroups.isNotEmpty()) {
                                        add(item.muscleGroups.take(2).map { it.localizedLabel() }.joinToString(", "))
                                    }
                                    if (item.equipment.isNotEmpty()) {
                                        add(item.equipment.first().localizedLabel())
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
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (idx < displayed.lastIndex) ForgeHairline()
                    }
                }
            }
        }
    }
}
