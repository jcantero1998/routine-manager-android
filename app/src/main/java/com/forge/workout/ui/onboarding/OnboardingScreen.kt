package com.forge.workout.ui.onboarding

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.util.ExerciseCatalogSearch
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeHeroCard
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSearchBar
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.labelResId
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedWeekdayShort
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val RECOMMENDED_CATALOG_IDS: List<String> = listOf(
    "cat_bench_press_bb",
    "cat_incline_press_db",
    "cat_ohp_bb",
    "cat_lateral_raise_db",
    "cat_tricep_pushdown_rope",
    "cat_pull_up",
    "cat_barbell_row",
    "cat_lat_pulldown",
    "cat_face_pull",
    "cat_barbell_curl",
    "cat_back_squat",
    "cat_rdl_bb",
    "cat_leg_press",
    "cat_seated_leg_curl",
    "cat_hip_thrust_bb",
    "cat_standing_calf_raise",
    "cat_plank",
    "cat_incline_walk",
)

private val PRESET_FULL_BODY_IDS: List<String> = listOf(
    "cat_back_squat",
    "cat_bench_press_bb",
    "cat_lat_pulldown",
    "cat_lateral_raise_db",
    "cat_rdl_db",
    "cat_plank",
)

private val PRESET_UPPER_IDS: List<String> = listOf(
    "cat_bench_press_bb",
    "cat_barbell_row",
    "cat_incline_press_db",
    "cat_lat_pulldown",
    "cat_lateral_raise_db",
    "cat_barbell_curl",
    "cat_tricep_pushdown_rope",
)

private val PRESET_LOWER_IDS: List<String> = listOf(
    "cat_back_squat",
    "cat_hip_thrust_bb",
    "cat_rdl_bb",
    "cat_leg_press",
    "cat_seated_leg_curl",
    "cat_abductor_machine",
    "cat_standing_calf_raise",
)

private val PRESET_HOME_DB_IDS: List<String> = listOf(
    "cat_goblet_squat",
    "cat_bench_press_db",
    "cat_single_arm_db_row",
    "cat_shoulder_press_db",
    "cat_lateral_raise_db",
    "cat_rdl_db",
    "cat_plank",
)

private enum class OnboardingCatalogFilter {
    RECOMMENDED,
    ALL,
    MUSCLE,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenGenerator: () -> Unit = {},
    onOpenTemplates: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenHelp: () -> Unit,
    onCompletedRoutine: (routineId: String) -> Unit,
    onCompletedDashboard: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptics = LocalHapticFeedback.current
    val isImeVisible = WindowInsets.isImeVisible
    val resources = LocalResources.current
    val settings by container.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.forge.workout.domain.model.AppSettings(),
    )
    val locale = LocalAppLocale.current
    val isSpanish = remember(locale) { locale.language.equals("es", ignoreCase = true) }

    val allCatalog = remember { container.exerciseCatalogRepository.getAll() }
    val catalogById = remember(allCatalog) { allCatalog.associateBy { it.id } }
    val recommendedTemplates = remember(allCatalog, catalogById) {
        RECOMMENDED_CATALOG_IDS.mapNotNull { catalogById[it] }.ifEmpty { allCatalog.take(18) }
    }
    val broadMuscles = remember(locale, resources) {
        MuscleGroup.broadGroups.sortedBy { resources.getString(it.labelResId()).lowercase(locale) }
    }

    val presetFullBodyLabel = stringResource(R.string.onboarding_preset_full_body)
    val presetUpperLabel = stringResource(R.string.onboarding_preset_upper)
    val presetLowerLabel = stringResource(R.string.onboarding_preset_lower)
    val presetHomeDbLabel = stringResource(R.string.onboarding_preset_home_db)

    var step by rememberSaveable { mutableIntStateOf(0) }
    var selectedCatalogIds by rememberSaveable { mutableStateOf(PRESET_FULL_BODY_IDS) }
    var activePresetKey by rememberSaveable { mutableStateOf<String?>("full_body") }
    var routineName by rememberSaveable(presetFullBodyLabel) { mutableStateOf(presetFullBodyLabel) }
    var selectedDays by rememberSaveable { mutableStateOf(listOf(1, 3, 5)) }
    var isSaving by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(OnboardingCatalogFilter.RECOMMENDED) }
    var selectedMuscle by remember { mutableStateOf<MuscleGroup?>(null) }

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

    fun applyPreset(key: String, ids: List<String>, suggestedName: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        selectedCatalogIds = ids.filter { it in catalogById }
        activePresetKey = key
        routineName = suggestedName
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
        if (step == 1) {
            val listState = rememberLazyListState()
            LaunchedEffect(listState.isScrollInProgress) {
                if (listState.isScrollInProgress && isImeVisible) {
                    keyboardController?.hide()
                    focusManager.clearFocus(force = true)
                }
            }

            val displayedTemplates = remember(
                allCatalog,
                recommendedTemplates,
                searchQuery,
                filterMode,
                selectedMuscle,
                isSpanish,
            ) {
                when {
                    searchQuery.isNotBlank() -> ExerciseCatalogSearch.search(
                        templates = allCatalog,
                        query = searchQuery,
                        isSpanish = isSpanish,
                        muscleFilter = if (filterMode == OnboardingCatalogFilter.MUSCLE) selectedMuscle else null,
                    )
                    filterMode == OnboardingCatalogFilter.RECOMMENDED -> recommendedTemplates
                    filterMode == OnboardingCatalogFilter.MUSCLE && selectedMuscle != null -> ExerciseCatalogSearch.search(
                        templates = allCatalog,
                        query = "",
                        isSpanish = isSpanish,
                        muscleFilter = selectedMuscle,
                    )
                    else -> ExerciseCatalogSearch.search(
                        templates = allCatalog,
                        query = "",
                        isSpanish = isSpanish,
                    )
                }
            }

            val selectedTemplates = remember(selectedCatalogIds, catalogById) {
                selectedCatalogIds.mapNotNull { catalogById[it] }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_step_indicator, step, 3),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.accent,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.onboarding_step1_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.inkPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.onboarding_step1_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                )

                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.onboarding_presets_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ForgeTonalChip(
                        label = presetFullBodyLabel,
                        selected = activePresetKey == "full_body",
                        onClick = { applyPreset("full_body", PRESET_FULL_BODY_IDS, presetFullBodyLabel) },
                    )
                    ForgeTonalChip(
                        label = presetUpperLabel,
                        selected = activePresetKey == "upper",
                        onClick = { applyPreset("upper", PRESET_UPPER_IDS, presetUpperLabel) },
                    )
                    ForgeTonalChip(
                        label = presetLowerLabel,
                        selected = activePresetKey == "lower",
                        onClick = { applyPreset("lower", PRESET_LOWER_IDS, presetLowerLabel) },
                    )
                    ForgeTonalChip(
                        label = presetHomeDbLabel,
                        selected = activePresetKey == "home_db",
                        onClick = { applyPreset("home_db", PRESET_HOME_DB_IDS, presetHomeDbLabel) },
                    )
                }

                if (selectedTemplates.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.onboarding_selected_count, selectedTemplates.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        selectedTemplates.forEach { tpl ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.accentTint)
                                    .clickable {
                                        activePresetKey = null
                                        selectedCatalogIds = selectedCatalogIds - tpl.id
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = tpl.localizedName(isSpanish),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.onAccentTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.common_close),
                                    tint = c.onAccentTint,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                ForgeSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = stringResource(R.string.exercises_search_hint),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ForgeTonalChip(
                        label = stringResource(R.string.onboarding_filter_recommended),
                        selected = filterMode == OnboardingCatalogFilter.RECOMMENDED && searchQuery.isBlank(),
                        onClick = {
                            filterMode = OnboardingCatalogFilter.RECOMMENDED
                            selectedMuscle = null
                        },
                    )
                    ForgeTonalChip(
                        label = stringResource(R.string.common_all),
                        selected = filterMode == OnboardingCatalogFilter.ALL || (searchQuery.isNotBlank() && selectedMuscle == null),
                        onClick = {
                            filterMode = OnboardingCatalogFilter.ALL
                            selectedMuscle = null
                        },
                    )
                    broadMuscles.forEach { muscle ->
                        ForgeTonalChip(
                            label = muscle.localizedLabel(),
                            selected = filterMode == OnboardingCatalogFilter.MUSCLE && selectedMuscle == muscle,
                            onClick = {
                                filterMode = OnboardingCatalogFilter.MUSCLE
                                selectedMuscle = muscle
                            },
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                if (displayedTemplates.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ForgeEmptyBlock(
                            title = stringResource(R.string.exercises_not_found_title),
                            description = stringResource(R.string.exercises_not_found_desc),
                            primaryActionLabel = stringResource(R.string.exercises_clear_filters),
                            onPrimaryAction = {
                                searchQuery = ""
                                filterMode = OnboardingCatalogFilter.RECOMMENDED
                                selectedMuscle = null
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
                        itemsIndexed(displayedTemplates, key = { _, tpl -> tpl.id }) { idx, tpl ->
                            val checked = tpl.id in selectedCatalogIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .toggleable(
                                        value = checked,
                                        role = Role.Checkbox,
                                        onValueChange = { nowChecked ->
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            activePresetKey = null
                                            selectedCatalogIds = if (nowChecked) {
                                                (selectedCatalogIds + tpl.id).distinct()
                                            } else {
                                                selectedCatalogIds - tpl.id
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
                                        text = tpl.localizedName(isSpanish),
                                        style = MaterialTheme.typography.titleSmall,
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
                            }
                            if (idx < displayedTemplates.lastIndex) ForgeHairline()
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                ForgePrimaryButton(
                    text = stringResource(R.string.common_continue),
                    enabled = selectedCatalogIds.isNotEmpty(),
                    onClick = { step = 2 },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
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
                            text = stringResource(R.string.onboarding_smart_wizard_cta),
                            icon = Icons.Outlined.AutoAwesome,
                            onClick = onOpenGenerator,
                            modifier = Modifier.fillMaxWidth(),
                        )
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
                        val chosenTemplates: List<ExerciseCatalogTemplate> = remember(selectedCatalogIds, catalogById) {
                            selectedCatalogIds.mapNotNull { catalogById[it] }
                        }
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
                                text = chosenTemplates.joinToString(" · ") { it.localizedName(isSpanish) },
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                        }
                        ForgePrimaryButton(
                            text = stringResource(R.string.onboarding_finish_cta),
                            enabled = !isSaving && routineName.isNotBlank() && chosenTemplates.isNotEmpty(),
                            loading = isSaving,
                            onClick = {
                                isSaving = true
                                scope.launch {
                                    val now = System.currentTimeMillis()
                                    val finalExercises = container.importCatalogTemplates(chosenTemplates, isSpanish)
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
}
