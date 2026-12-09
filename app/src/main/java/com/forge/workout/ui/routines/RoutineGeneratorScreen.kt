package com.forge.workout.ui.routines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.MesoProgression
import com.forge.workout.domain.model.MesoProgressionMode
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.templates.BodyZone
import com.forge.workout.domain.templates.BuilderGoal
import com.forge.workout.domain.templates.ExerciseStyle
import com.forge.workout.domain.templates.GeneratorAnswers
import com.forge.workout.domain.templates.RoutineGeneratorEngine
import com.forge.workout.domain.templates.RoutineTemplates
import com.forge.workout.domain.templates.TemplateLevel
import com.forge.workout.domain.templates.TrainingLocation
import com.forge.workout.ui.components.ForgeCustomNumberDialog
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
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
            Equipment.CABLE, Equipment.KETTLEBELL, Equipment.BAND, Equipment.BODYWEIGHT,
        )
    }

    val generated = remember(answers, isSpanish, catalog) {
        RoutineGeneratorEngine.generate(answers, isSpanish = isSpanish, catalog = catalog)
    }
    val preview = remember(generated, existingExercises, isSpanish, catalog) {
        RoutineTemplates.previewProgram(
            program = generated,
            existingExercises = existingExercises.filterNot { it.isArchived },
            isSpanish = isSpanish,
            catalog = catalog,
        )
    }
    val generatedBlockName = stringResource(R.string.gen_meso_block_name, generated.name)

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
                                if (isSaving) return@ForgePrimaryButton
                                isSaving = true
                                scope.launch {
                                    try {
                                        val createdIds = RoutineTemplates.applyProgram(
                                            program = generated,
                                            exerciseRepo = container.exerciseRepository,
                                            routineRepo = container.routineRepository,
                                            isSpanish = isSpanish,
                                            catalog = catalog,
                                        )
                                        if (alsoCreateMesocycle) {
                                            val weekSlots = MutableList<String?>(7) { null }
                                            generated.routines.forEachIndexed { rIdx, rSpec ->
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
                                                    notes = generated.description,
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

                    ForgeSurface(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.AutoAwesome, null, tint = c.accent)
                                Text(generated.name, style = MaterialTheme.typography.titleMedium, color = c.inkPrimary)
                            }
                            Text(
                                text = stringResource(
                                    R.string.gen_preview_summary,
                                    preview.routineCount,
                                    preview.newExercises.size,
                                    preview.reusedExercises.size,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = c.inkSecondary,
                            )
                            ForgeHairline()
                            generated.routines.forEach { day ->
                                Text(
                                    text = "${day.name} (${day.scheduledDays.map { localizedWeekdayShort(it) }.joinToString(", ")})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.inkPrimary,
                                )
                                Text(
                                    text = day.exercises.joinToString(" · ") {
                                        "${it.name} (${it.targetSets}×${it.targetReps ?: "${it.targetTimeSeconds}s"})"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
