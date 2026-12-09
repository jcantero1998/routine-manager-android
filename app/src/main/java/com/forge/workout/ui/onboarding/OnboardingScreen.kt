package com.forge.workout.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.util.ExerciseNameLocalizer
import com.forge.workout.domain.util.StarterCatalog
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeHeroCard
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedWeekdayShort
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenHelp: () -> Unit,
    onCompletedRoutine: (routineId: String) -> Unit,
    onCompletedDashboard: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val settings by container.settingsRepository.settingsFlow.collectAsStateWithLifecycle(initialValue = com.forge.workout.domain.model.AppSettings())
    val locale = LocalAppLocale.current
    val isSpanish = remember(locale) { locale.language.equals("es", ignoreCase = true) }
    val starterExercises = remember(isSpanish) { StarterCatalog.createStarterBundle(isSpanish = isSpanish).exercises }
    val defaultRoutineName = stringResource(R.string.muscle_full_body)

    var step by rememberSaveable { mutableIntStateOf(0) }
    var selectedStarterIds by rememberSaveable {
        mutableStateOf(
            listOf("starter-bench-press", "starter-barbell-row", "starter-back-squat"),
        )
    }
    var routineName by rememberSaveable(defaultRoutineName) { mutableStateOf(defaultRoutineName) }
    var selectedDays by rememberSaveable { mutableStateOf(listOf(1, 3, 5)) }
    var isSaving by remember { mutableStateOf(false) }

    fun dismissWizard(onDismissed: () -> Unit) {
        if (isSaving) return
        isSaving = true
        scope.launch {
            container.settingsRepository.updateSettings { it.copy(onboardingCompleted = true) }
            withContext(Dispatchers.Main.immediate) {
                isSaving = false
                onDismissed()
            }
        }
    }

    BackHandler(enabled = !isSaving) {
        if (step > 0) {
            step -= 1
        } else {
            dismissWizard(onBack)
        }
    }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.onboarding_title),
                onBack = if (step > 0) {
                    { step -= 1 }
                } else null,
                actions = {
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.common_close),
                        onClick = { dismissWizard(onBack) },
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.common_close),
                            tint = c.inkSecondary,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (step > 0) {
                Text(
                    text = stringResource(R.string.onboarding_step_indicator, step, 3),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.accent,
                )
            }

            when (step) {
                0 -> {
                    ForgeHeroCard(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.accentTint),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_brand_dumbbell),
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.onboarding_welcome_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = c.inkPrimary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.onboarding_welcome_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.inkSecondary,
                        )
                        Spacer(Modifier.height(20.dp))
                        ForgePrimaryButton(
                            text = stringResource(R.string.onboarding_start_wizard),
                            icon = Icons.Outlined.AutoAwesome,
                            onClick = { step = 1 },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    ForgeTonalButton(
                        text = stringResource(R.string.routines_browse_templates),
                        icon = Icons.Outlined.ViewModule,
                        onClick = onOpenTemplates,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ForgeTonalButton(
                        text = stringResource(R.string.onboarding_sign_in_cta),
                        icon = Icons.Outlined.CloudSync,
                        onClick = onOpenAccount,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ForgeTonalButton(
                        text = stringResource(R.string.onboarding_help_cta),
                        icon = Icons.AutoMirrored.Outlined.HelpOutline,
                        onClick = onOpenHelp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val skipLabel = stringResource(R.string.onboarding_skip)
                    com.forge.workout.ui.components.ForgeTooltipTextButton(
                        tooltip = skipLabel,
                        onClick = { dismissWizard(onCompletedDashboard) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(skipLabel, color = c.inkSecondary)
                    }
                }

                1 -> {
                    Text(
                        text = stringResource(R.string.onboarding_step1_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.inkPrimary,
                    )
                    Text(
                        text = stringResource(R.string.onboarding_step1_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkSecondary,
                    )
                    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                        starterExercises.forEachIndexed { idx, ex ->
                            val checked = ex.id in selectedStarterIds
                            com.forge.workout.ui.components.ForgeTooltipBox(
                                tooltip = stringResource(R.string.tooltip_exercise_picker_row),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .toggleable(
                                            value = checked,
                                            role = Role.Checkbox,
                                            onValueChange = { nowChecked ->
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedStarterIds = if (nowChecked) {
                                                    (selectedStarterIds + ex.id).distinct()
                                                } else {
                                                    selectedStarterIds - ex.id
                                                }
                                            },
                                        )
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = null,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ex.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = c.inkPrimary,
                                        )
                                        Text(
                                            text = ex.muscleGroups.take(2).map { it.localizedLabel() }.joinToString(", "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.inkSecondary,
                                        )
                                    }
                                }
                            }
                            if (idx < starterExercises.lastIndex) ForgeHairline()
                        }
                    }
                    ForgePrimaryButton(
                        text = stringResource(R.string.common_continue),
                        enabled = selectedStarterIds.isNotEmpty(),
                        onClick = { step = 2 },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                2 -> {
                    Text(
                        text = stringResource(R.string.onboarding_step2_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.inkPrimary,
                    )
                    Text(
                        text = stringResource(R.string.onboarding_step2_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkSecondary,
                    )
                    OutlinedTextField(
                        value = routineName,
                        onValueChange = { routineName = it },
                        label = { Text(stringResource(R.string.routine_builder_name_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { focusManager.clearFocus() },
                        ),
                        colors = forgeFieldColors(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ForgeSectionLabel(title = stringResource(R.string.routine_builder_days_label))
                    val orderedDays = remember(settings.firstDayOfWeek) {
                        if (settings.firstDayOfWeek == 7) listOf(7, 1, 2, 3, 4, 5, 6)
                        else listOf(1, 2, 3, 4, 5, 6, 7)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        orderedDays.forEach { dayIso ->
                            ForgeTonalChip(
                                label = localizedWeekdayShort(dayIso),
                                selected = dayIso in selectedDays,
                                onClick = {
                                    selectedDays = if (dayIso in selectedDays) {
                                        selectedDays - dayIso
                                    } else {
                                        (selectedDays + dayIso).sorted()
                                    }
                                },
                            )
                        }
                    }
                    ForgePrimaryButton(
                        text = stringResource(R.string.common_continue),
                        enabled = routineName.isNotBlank(),
                        onClick = { step = 3 },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                else -> {
                    val chosen = starterExercises.filter { it.id in selectedStarterIds }
                    Text(
                        text = stringResource(R.string.onboarding_step3_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.inkPrimary,
                    )
                    Text(
                        text = stringResource(R.string.onboarding_step3_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkSecondary,
                    )
                    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = routineName.trim(),
                            style = MaterialTheme.typography.titleMedium,
                            color = c.inkPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = chosen.joinToString(" · ") { it.name },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                    }
                    ForgePrimaryButton(
                        text = stringResource(R.string.onboarding_finish_cta),
                        enabled = !isSaving && routineName.isNotBlank() && chosen.isNotEmpty(),
                        loading = isSaving,
                        onClick = {
                            isSaving = true
                            scope.launch {
                                val now = System.currentTimeMillis()
                                val existing = container.exerciseRepository.getAll()
                                val catalog = container.exerciseCatalogRepository.getAll()
                                val byNorm = mutableMapOf<String, Exercise>()
                                existing.forEach { ex ->
                                    ExerciseNameLocalizer.equivalentNormalizedNames(ex.name, catalog).forEach { eqName ->
                                        byNorm.putIfAbsent(eqName, ex)
                                    }
                                }
                                val toInsert = mutableListOf<Exercise>()
                                val finalExercises = chosen.map { starter ->
                                    val match = ExerciseNameLocalizer.equivalentNormalizedNames(starter.name, catalog)
                                        .firstNotNullOfOrNull { byNorm[it] }
                                    if (match != null) {
                                        match
                                    } else {
                                        val copy = starter.copy(createdAt = now, updatedAt = now)
                                        toInsert += copy
                                        copy
                                    }
                                }
                                if (toInsert.isNotEmpty()) {
                                    container.exerciseRepository.upsertAll(toInsert)
                                }
                                val routineId = UUID.randomUUID().toString()
                                val routine = Routine(
                                    id = routineId,
                                    name = routineName.trim(),
                                    scheduledDays = selectedDays,
                                    createdAt = now,
                                    updatedAt = now,
                                )
                                val rx = finalExercises.mapIndexed { idx, ex ->
                                    RoutineExercise(
                                        id = UUID.randomUUID().toString(),
                                        routineId = routineId,
                                        exerciseId = ex.id,
                                        position = idx,
                                        targetSets = ex.defaultSets ?: 3,
                                        targetWeightKg = ex.defaultWeightKg,
                                        targetReps = ex.defaultReps,
                                        targetRepsMax = ex.defaultRepsMax,
                                        targetTimeSeconds = ex.defaultTimeSeconds,
                                        targetDistanceMeters = ex.defaultDistanceMeters,
                                        targetRir = ex.defaultRir,
                                        targetRirMax = ex.defaultRirMax,
                                        restSeconds = ex.defaultRestSeconds,
                                    )
                                }
                                container.routineRepository.saveRoutineWithExercises(routine, rx)
                                container.settingsRepository.updateSettings { it.copy(onboardingCompleted = true) }
                                withContext(Dispatchers.Main.immediate) {
                                    isSaving = false
                                    onCompletedRoutine(routineId)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val skipLabel = stringResource(R.string.onboarding_skip)
                    com.forge.workout.ui.components.ForgeTooltipTextButton(
                        tooltip = skipLabel,
                        onClick = { dismissWizard(onCompletedDashboard) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(skipLabel, color = c.inkSecondary)
                    }
                }
            }
        }
    }
}
