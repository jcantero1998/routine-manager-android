package com.forge.workout.ui.exercises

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.util.ExerciseCatalogSearch
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSearchBar
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.forgeSwitchColors
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.labelResId
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedShortLabel
import com.forge.workout.ui.i18n.localizedValue
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExercisesScreen(
    container: AppContainer,
    onOpenExercise: (String) -> Unit,
    onCreateExercise: () -> Unit,
    onCreateFromTemplate: (String) -> Unit = {},
) {
    val vm: ExerciseLibraryViewModel = viewModel(factory = ExerciseLibraryViewModel.factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    var showFilterSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showStarterSheet by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var bulkSelectedIds by remember { mutableStateOf(emptySet<String>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val isImeVisible = WindowInsets.isImeVisible
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && isImeVisible) {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }
    val undoLabel = stringResource(R.string.common_undo)
    val bulkArchivedMsg = stringResource(R.string.bulk_archived_msg)
    val bulkUnarchivedMsg = stringResource(R.string.bulk_unarchived_msg)

    fun showArchiveUndoSnackbar(ids: Set<String>, archived: Boolean) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val msg = if (archived) bulkArchivedMsg else bulkUnarchivedMsg
            val res = withTimeoutOrNull(7_000L) {
                snackbarHostState.showSnackbar(
                    message = msg,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Indefinite,
                )
            }
            if (res == null) {
                snackbarHostState.currentSnackbarData?.dismiss()
            } else if (res == SnackbarResult.ActionPerformed) {
                vm.bulkSetArchived(ids, !archived)
            }
        }
    }

    val activeFilterCount = (if (state.selectedKind != null) 1 else 0) +
        state.selectedMuscles.size +
        state.selectedEquipment.size +
        (if (state.showArchived) 1 else 0)

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        bulkSelectedIds = emptySet()
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.exercises_title),
                style = MaterialTheme.typography.displaySmall,
                color = c.inkPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.exercises_new_desc),
                    onClick = onCreateExercise,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.exercises_new_desc),
                        tint = c.inkPrimary,
                    )
                }

                Box {
                    ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.exercises_menu_desc),
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.exercises_menu_desc),
                            tint = c.inkPrimary,
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        containerColor = c.surfaceSheet,
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.exercises_browse_starter)) },
                            onClick = {
                                showOverflowMenu = false
                                showStarterSheet = true
                            },
                        )
                        if (state.items.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.bulk_select_mode)) },
                                onClick = {
                                    showOverflowMenu = false
                                    selectionMode = true
                                    bulkSelectedIds = emptySet()
                                },
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ForgeSearchBar(
                query = state.searchQuery,
                onQueryChange = vm::setSearchQuery,
                placeholder = stringResource(R.string.exercises_search_hint),
                modifier = Modifier.weight(1f),
            )
            ForgeTooltipBox(tooltip = stringResource(R.string.exercises_filters_desc)) {
                Surface(
                    modifier = Modifier
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { showFilterSheet = true },
                    shape = RoundedCornerShape(16.dp),
                    color = if (activeFilterCount > 0) c.accentTint else c.surfaceSubtle,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = stringResource(R.string.exercises_filters_desc),
                            tint = if (activeFilterCount > 0) c.accent else c.inkPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        if (activeFilterCount > 0) {
                            Text(
                                text = "$activeFilterCount",
                                style = ForgeNumericStyles.metricSmall,
                                color = c.accent,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (selectionMode) {
            ForgeSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                cornerRadius = 16.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.bulk_selected_count, bulkSelectedIds.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = c.inkPrimary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val hasSel = bulkSelectedIds.isNotEmpty()
                        ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_routines_bulk_archive),
                            enabled = hasSel,
                            onClick = {
                                val ids = bulkSelectedIds
                                vm.bulkSetArchived(ids, true)
                                selectionMode = false
                                bulkSelectedIds = emptySet()
                                showArchiveUndoSnackbar(ids, archived = true)
                            },
                        ) {
                            Icon(
                                Icons.Default.Archive,
                                stringResource(R.string.common_archive),
                                tint = if (hasSel) c.inkPrimary else c.inkMuted.copy(alpha = 0.4f),
                            )
                        }
                        ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_routines_bulk_archive),
                            enabled = hasSel,
                            onClick = {
                                val ids = bulkSelectedIds
                                vm.bulkSetArchived(ids, false)
                                selectionMode = false
                                bulkSelectedIds = emptySet()
                                showArchiveUndoSnackbar(ids, archived = false)
                            },
                        ) {
                            Icon(
                                Icons.Default.Unarchive,
                                stringResource(R.string.common_unarchive),
                                tint = if (hasSel) c.inkPrimary else c.inkMuted.copy(alpha = 0.4f),
                            )
                        }
                        ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_routines_bulk_delete),
                            enabled = hasSel,
                            onClick = { showBulkDeleteConfirm = true },
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                stringResource(R.string.common_delete),
                                tint = if (hasSel) c.destructive else c.inkMuted.copy(alpha = 0.4f),
                            )
                        }
                        ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_routines_exit_selection),
                            onClick = {
                                selectionMode = false
                                bulkSelectedIds = emptySet()
                            },
                        ) {
                            Icon(Icons.Default.Close, stringResource(R.string.common_cancel), tint = c.inkSecondary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        if (state.totalCatalogCount == 0) {
            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                ForgeEmptyBlock(
                    icon = Icons.Outlined.FitnessCenter,
                    title = stringResource(R.string.exercises_empty_title),
                    description = stringResource(R.string.exercises_empty_desc),
                    primaryActionLabel = stringResource(R.string.exercises_new_desc),
                    onPrimaryAction = onCreateExercise,
                    secondaryActionLabel = stringResource(R.string.exercises_browse_starter),
                    onSecondaryAction = { showStarterSheet = true },
                    primaryActionTooltip = stringResource(R.string.exercises_new_desc),
                    secondaryActionTooltip = stringResource(R.string.exercises_browse_starter),
                )
            }
        } else if (state.items.isEmpty()) {
            val offerShowArchived = state.hasArchivedExercises && !state.showArchived
            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                ForgeEmptyBlock(
                    title = stringResource(R.string.exercises_not_found_title),
                    description = stringResource(R.string.exercises_not_found_desc),
                    primaryActionLabel = stringResource(R.string.exercises_clear_filters),
                    onPrimaryAction = vm::clearFilters,
                    secondaryActionLabel = if (offerShowArchived) stringResource(R.string.common_archived) else null,
                    onSecondaryAction = if (offerShowArchived) vm::toggleShowArchived else null,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
            ) {
                itemsIndexed(state.items, key = { _, it -> it.exercise.id }) { _, item ->
                    val ex = item.exercise
                    val isSelected = ex.id in bulkSelectedIds
                    ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_exercise_row),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (selectionMode) {
                                        bulkSelectedIds = if (isSelected) bulkSelectedIds - ex.id else bulkSelectedIds + ex.id
                                    } else {
                                        onOpenExercise(ex.id)
                                    }
                                }
                                .padding(vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                        if (selectionMode) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { checked ->
                                    bulkSelectedIds = if (checked) bulkSelectedIds + ex.id else bulkSelectedIds - ex.id
                                },
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ex.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (ex.isArchived) c.inkMuted else c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            val meta = buildList {
                                if (ex.muscleGroups.isNotEmpty()) {
                                    add(ex.muscleGroups.take(2).map { it.localizedLabel() }.joinToString(", "))
                                }
                                if (ex.equipment.isNotEmpty()) {
                                    add(ex.equipment.first().localizedLabel())
                                }
                                if (ex.isArchived) add(stringResource(R.string.common_archived))
                            }.joinToString(" · ")
                            Text(
                                text = meta.ifEmpty { ex.kind.localizedShortLabel() },
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        val best = item.bestRecord
                        if (best != null) {
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = item.bestMetric.localizedValue(best.value, state.settings.weightUnit),
                                style = ForgeNumericStyles.metricSmall,
                                fontWeight = FontWeight.Medium,
                                color = c.inkSecondary,
                            )
                        }
                    }
                    }
                    ForgeHairline()
                }
            }
        }
    }

    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding(),
    )
    }

    if (showBulkDeleteConfirm) {
        ForgeConfirmDialog(
            title = stringResource(R.string.bulk_delete_title),
            message = stringResource(R.string.bulk_delete_msg, bulkSelectedIds.size),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                vm.bulkDelete(bulkSelectedIds)
                showBulkDeleteConfirm = false
                selectionMode = false
                bulkSelectedIds = emptySet()
            },
            onDismiss = { showBulkDeleteConfirm = false },
        )
    }

    if (showFilterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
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
                    Text(stringResource(R.string.exercises_sort_filter_title), style = MaterialTheme.typography.titleLarge, color = c.inkPrimary)
                    if (activeFilterCount > 0 || state.sortOrder != ExerciseSortOrder.ALPHABETICAL) {
                        val resetText = stringResource(R.string.common_reset)
                        com.forge.workout.ui.components.ForgeTooltipTextButton(
                            tooltip = resetText,
                            onClick = {
                                vm.clearFilters()
                                vm.setSortOrder(ExerciseSortOrder.ALPHABETICAL)
                            },
                        ) {
                            Text(resetText, color = c.accent)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.exercises_sort_by), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExerciseSortOrder.entries.forEach { order ->
                        ForgeTonalChip(
                            label = order.localizedLabel(),
                            selected = state.sortOrder == order,
                            onClick = { vm.setSortOrder(order) },
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.exercises_type_label), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExerciseKind.entries.forEach { kind ->
                        ForgeTonalChip(
                            label = kind.localizedShortLabel(),
                            selected = state.selectedKind == kind,
                            onClick = { vm.setKindFilter(kind) },
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.exercises_muscle_label), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                Spacer(Modifier.height(8.dp))
                MuscleGroupSelector(
                    selectedMuscles = state.selectedMuscles,
                    onToggleMuscle = vm::toggleMuscleFilter,
                    showPrimaryHint = false,
                )

                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.exercises_equipment_label), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Equipment.entries.forEach { eq ->
                        ForgeTonalChip(
                            label = eq.localizedLabel(),
                            selected = eq in state.selectedEquipment,
                            onClick = { vm.toggleEquipmentFilter(eq) },
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.exercises_show_archived), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                    Switch(
                        checked = state.showArchived,
                        onCheckedChange = { vm.toggleShowArchived() },
                        colors = forgeSwitchColors(),
                    )
                }

                Spacer(Modifier.height(22.dp))
                ForgePrimaryButton(
                    text = stringResource(R.string.exercises_done_count, state.items.size),
                    onClick = { showFilterSheet = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showStarterSheet) {
        val catalogTemplates = remember { container.exerciseCatalogRepository.getAll() }
        val existingNames = state.allNormalizedNames
        val locale = LocalAppLocale.current
        val resources = LocalResources.current
        val isSpanish = remember(locale) { locale.language.equals("es", ignoreCase = true) }
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        val catalogListState = rememberLazyListState()
        var catalogQuery by remember { mutableStateOf("") }
        var catalogMuscle by remember { mutableStateOf<MuscleGroup?>(null) }
        var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

        fun hideCatalogIme() {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }

        LaunchedEffect(catalogListState.isScrollInProgress) {
            if (catalogListState.isScrollInProgress && isImeVisible) {
                hideCatalogIme()
            }
        }

        val availableMuscles = remember(catalogTemplates, locale, resources) {
            catalogTemplates
                .flatMap { tpl ->
                    tpl.muscleGroups.flatMap { m ->
                        if (m.isSubMuscle) listOf(m.broadGroup, m) else listOf(m)
                    }
                }
                .distinct()
                .sortedBy { resources.getString(it.labelResId()).lowercase(locale) }
        }

        val filteredCatalog = remember(catalogTemplates, catalogQuery, catalogMuscle, isSpanish) {
            ExerciseCatalogSearch.search(
                templates = catalogTemplates,
                query = catalogQuery,
                isSpanish = isSpanish,
                muscleFilter = catalogMuscle,
            )
        }

        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showStarterSheet = false },
            sheetState = sheetState,
            containerColor = c.surfaceSheet,
            properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !isImeVisible),
        ) {
            ForgeImeBackHandler()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.92f)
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
                            text = stringResource(R.string.exercises_catalog_sheet_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = c.inkPrimary,
                        )
                        Text(
                            text = stringResource(R.string.exercises_catalog_sheet_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                    }
                    ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.common_close),
                        onClick = { showStarterSheet = false },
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
                    query = catalogQuery,
                    onQueryChange = { catalogQuery = it },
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
                            selected = catalogMuscle == null,
                            onClick = {
                                hideCatalogIme()
                                catalogMuscle = null
                            },
                        )
                        availableMuscles.forEach { m ->
                            ForgeTonalChip(
                                label = m.localizedLabel(),
                                selected = catalogMuscle == m,
                                onClick = {
                                    hideCatalogIme()
                                    catalogMuscle = if (catalogMuscle == m) null else m
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (filteredCatalog.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ForgeEmptyBlock(
                            title = stringResource(R.string.exercises_not_found_title),
                            description = stringResource(R.string.exercises_not_found_desc),
                            primaryActionLabel = if (catalogQuery.isNotEmpty() || catalogMuscle != null) {
                                stringResource(R.string.exercises_clear_filters)
                            } else {
                                null
                            },
                            onPrimaryAction = if (catalogQuery.isNotEmpty() || catalogMuscle != null) {
                                {
                                    catalogQuery = ""
                                    catalogMuscle = null
                                }
                            } else {
                                null
                            },
                        )
                    }
                } else {
                    LazyColumn(
                        state = catalogListState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        itemsIndexed(filteredCatalog, key = { _, tpl -> tpl.id }) { idx, tpl ->
                            val alreadyAdded = UnitConverter.normalizeSearch(tpl.nameEs) in existingNames ||
                                UnitConverter.normalizeSearch(tpl.nameEn) in existingNames
                            val checked = alreadyAdded || tpl.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !alreadyAdded) {
                                        hideCatalogIme()
                                        selectedIds = if (tpl.id in selectedIds) {
                                            selectedIds - tpl.id
                                        } else {
                                            selectedIds + tpl.id
                                        }
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    enabled = !alreadyAdded,
                                    onCheckedChange = { on ->
                                        if (!alreadyAdded) {
                                            selectedIds = if (on) selectedIds + tpl.id else selectedIds - tpl.id
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = c.accent),
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tpl.localizedName(isSpanish),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (alreadyAdded) c.inkMuted else c.inkPrimary,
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
                                    val alreadyText = if (alreadyAdded) stringResource(R.string.exercises_already_in_lib) else ""
                                    Text(
                                        text = meta + alreadyText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (!alreadyAdded) {
                                    ForgeTooltipIconButton(
                                        tooltip = stringResource(R.string.exercises_catalog_customize_desc),
                                        onClick = {
                                            hideCatalogIme()
                                            showStarterSheet = false
                                            onCreateFromTemplate(tpl.id)
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = stringResource(R.string.exercises_catalog_customize_desc),
                                            tint = c.inkSecondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            if (idx < filteredCatalog.lastIndex) ForgeHairline()
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                val toImport = remember(catalogTemplates, selectedIds, existingNames) {
                    catalogTemplates.filter { tpl ->
                        tpl.id in selectedIds &&
                            UnitConverter.normalizeSearch(tpl.nameEs) !in existingNames &&
                            UnitConverter.normalizeSearch(tpl.nameEn) !in existingNames
                    }
                }
                ForgePrimaryButton(
                    text = if (toImport.isEmpty()) {
                        stringResource(R.string.ex_picker_select_exercises)
                    } else {
                        stringResource(R.string.exercises_add_selected, toImport.size)
                    },
                    enabled = toImport.isNotEmpty(),
                    onClick = {
                        vm.importCatalogTemplates(toImport, isSpanish)
                        showStarterSheet = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}
