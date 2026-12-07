package com.forge.workout.ui.routines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.share.MappingResolution
import com.forge.workout.domain.share.RoutineShareCodec
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeSearchBar
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.i18n.localizedPluralsExercises
import com.forge.workout.ui.i18n.localizedWeekdayShort
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutinesScreen(
    container: AppContainer,
    onOpenRoutine: (String) -> Unit,
    onCreateRoutine: () -> Unit,
    onEditRoutine: (String) -> Unit,
    onWorkoutStarted: (withWarmup: Boolean) -> Unit,
    onOpenTemplates: () -> Unit = {},
    onOpenGenerator: () -> Unit = {},
    onOpenMesocycles: () -> Unit = {},
    initialShareText: String? = null,
    onConsumedShareText: () -> Unit = {},
) {
    val vm: RoutineLibraryViewModel = viewModel(factory = RoutineLibraryViewModel.factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val todayIso = remember { LocalDate.now().dayOfWeek.value }
    var duplicateTarget by remember { mutableStateOf<Routine?>(null) }
    var duplicateName by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<Routine?>(null) }
    var reorderMode by remember { mutableStateOf(false) }
    var headerMenuOpen by remember { mutableStateOf(false) }
    var showShareImportDialog by remember { mutableStateOf(false) }
    var shareInputText by remember { mutableStateOf("") }
    var selectionMode by remember { mutableStateOf(false) }
    var bulkSelectedIds by remember { mutableStateOf(emptySet<String>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.common_undo)
    val bulkArchivedMsg = stringResource(R.string.bulk_archived_msg)
    val bulkUnarchivedMsg = stringResource(R.string.bulk_unarchived_msg)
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
    val allExercises by container.exerciseRepository.observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allRoutines by container.routineRepository.observeAllWithExercises()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(initialShareText) {
        if (!initialShareText.isNullOrBlank()) {
            shareInputText = initialShareText
            showShareImportDialog = true
            onConsumedShareText()
        }
    }

    val hasAnyFilters = state.availableGroups.isNotEmpty() || state.hasArchivedRoutines || state.showArchived

    BackHandler(enabled = selectionMode || reorderMode) {
        selectionMode = false
        bulkSelectedIds = emptySet()
        reorderMode = false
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
                text = stringResource(R.string.routines_title),
                style = MaterialTheme.typography.displaySmall,
                color = c.inkPrimary,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (reorderMode) {
                    val doneLabel = stringResource(R.string.common_done)
                    com.forge.workout.ui.components.ForgeTooltipTextButton(
                        tooltip = doneLabel,
                        onClick = { reorderMode = false },
                    ) {
                        Text(doneLabel, color = c.accent, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.routines_new_desc),
                        onClick = onCreateRoutine,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.routines_new_desc),
                            tint = c.inkPrimary,
                        )
                    }
                    Box {
                        ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.routines_menu_desc),
                            onClick = { headerMenuOpen = true },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.routines_menu_desc),
                                tint = c.inkPrimary,
                            )
                        }
                        DropdownMenu(
                            expanded = headerMenuOpen,
                            onDismissRequest = { headerMenuOpen = false },
                            containerColor = c.surfaceSheet,
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.routines_browse_templates)) },
                                onClick = {
                                    headerMenuOpen = false
                                    onOpenTemplates()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.routines_smart_generator)) },
                                onClick = {
                                    headerMenuOpen = false
                                    onOpenGenerator()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.routines_training_blocks)) },
                                onClick = {
                                    headerMenuOpen = false
                                    onOpenMesocycles()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.routines_import_shared)) },
                                onClick = {
                                    headerMenuOpen = false
                                    shareInputText = ""
                                    showShareImportDialog = true
                                },
                            )
                            if (state.items.size > 1) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.routines_reorder)) },
                                    onClick = {
                                        headerMenuOpen = false
                                        reorderMode = true
                                    },
                                )
                            }
                            if (state.items.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.bulk_select_mode)) },
                                    onClick = {
                                        headerMenuOpen = false
                                        selectionMode = true
                                        bulkSelectedIds = emptySet()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        ForgeSearchBar(
            query = state.searchQuery,
            onQueryChange = vm::setSearchQuery,
            placeholder = stringResource(R.string.routines_search_hint),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        )

        if (hasAnyFilters) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ForgeTonalChip(
                    label = stringResource(R.string.common_all),
                    selected = state.selectedGroup == null && !state.showArchived,
                    onClick = {
                        vm.selectGroup(null)
                        if (state.showArchived) vm.toggleShowArchived()
                    },
                )
                state.availableGroups.forEach { group ->
                    ForgeTonalChip(
                        label = group,
                        selected = state.selectedGroup == group,
                        onClick = {
                            vm.selectGroup(if (state.selectedGroup == group) null else group)
                        },
                    )
                }
                ForgeTonalChip(
                    label = stringResource(R.string.common_archived),
                    selected = state.showArchived,
                    onClick = vm::toggleShowArchived,
                )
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

        if (state.totalRoutineCount == 0) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ForgeEmptyBlock(
                    icon = Icons.Outlined.Layers,
                    title = stringResource(R.string.routines_empty_title),
                    description = stringResource(R.string.routines_empty_desc),
                    primaryActionLabel = stringResource(R.string.routines_create_routine),
                    onPrimaryAction = onCreateRoutine,
                    secondaryActionLabel = stringResource(R.string.routines_browse_templates),
                    onSecondaryAction = onOpenTemplates,
                    primaryActionTooltip = stringResource(R.string.routines_new_desc),
                    secondaryActionTooltip = stringResource(R.string.tooltip_routines_templates),
                )
                Spacer(Modifier.height(6.dp))
                ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_routines_generator)) {
                    TextButton(onClick = onOpenGenerator) {
                        Text(stringResource(R.string.routines_or_smart_wizard), color = c.accent)
                    }
                }
            }
        } else if (state.items.isEmpty()) {
            val offerShowArchived = state.hasArchivedRoutines && !state.showArchived
            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                ForgeEmptyBlock(
                    title = stringResource(R.string.routines_no_match_title),
                    description = stringResource(R.string.routines_no_match_desc),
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
                itemsIndexed(state.items, key = { _, item -> item.detail.routine.id }) { idx, item ->
                    val rwe = item.detail
                    val routine = rwe.routine
                    val isToday = todayIso in routine.scheduledDays
                    var menuOpen by remember { mutableStateOf(false) }
                    val isBulkSelected = routine.id in bulkSelectedIds

                    ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_routine_row),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (selectionMode) {
                                        bulkSelectedIds = if (isBulkSelected) bulkSelectedIds - routine.id else bulkSelectedIds + routine.id
                                    } else {
                                        onOpenRoutine(routine.id)
                                    }
                                }
                                .padding(vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                        if (selectionMode) {
                            Checkbox(
                                checked = isBulkSelected,
                                onCheckedChange = { checked ->
                                    bulkSelectedIds = if (checked) bulkSelectedIds + routine.id else bulkSelectedIds - routine.id
                                },
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = routine.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (isToday && !routine.isArchived) {
                                    Text(
                                        text = stringResource(R.string.common_today),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.accent,
                                    )
                                }
                                if (routine.isArchived) {
                                    Text(
                                        text = stringResource(R.string.common_archived),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.inkMuted,
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            val exCountStr = localizedPluralsExercises(rwe.items.size)
                            val daysStr = routine.scheduledDays.sorted().map { localizedWeekdayShort(it) }.joinToString(", ")
                            val meta = buildList {
                                add(exCountStr)
                                if (daysStr.isNotEmpty()) {
                                    add(daysStr)
                                } else if (routine.folderGroup.isNotBlank()) {
                                    add(routine.folderGroup)
                                }
                            }.joinToString(" · ")
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (reorderMode) {
                                ForgeTooltipIconButton(
                                    tooltip = stringResource(R.string.tooltip_routines_move_up),
                                    onClick = { vm.moveRoutine(routine.id, -1) },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowUpward,
                                        contentDescription = stringResource(R.string.routines_move_up_desc),
                                        tint = if (idx > 0) c.inkPrimary else c.inkMuted.copy(alpha = 0.4f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                ForgeTooltipIconButton(
                                    tooltip = stringResource(R.string.tooltip_routines_move_down),
                                    onClick = { vm.moveRoutine(routine.id, 1) },
                                    enabled = idx < state.items.lastIndex,
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowDownward,
                                        contentDescription = stringResource(R.string.routines_move_down_desc),
                                        tint = if (idx < state.items.lastIndex) c.inkPrimary else c.inkMuted.copy(alpha = 0.4f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else if (!state.hasActiveWorkout && !routine.isArchived && rwe.items.isNotEmpty()) {
                                ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_routines_start)) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(c.surfaceSubtle)
                                            .clickable { vm.startRoutineWorkout(routine.id, onWorkoutStarted) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = stringResource(R.string.home_start_routine_desc, routine.name),
                                            tint = c.inkPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            if (!reorderMode) {
                                Box {
                                    ForgeTooltipIconButton(
                                        tooltip = stringResource(R.string.tooltip_routines_options),
                                        onClick = { menuOpen = true },
                                        modifier = Modifier.size(38.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = stringResource(R.string.routines_actions_desc),
                                            tint = c.inkMuted,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = menuOpen,
                                        onDismissRequest = { menuOpen = false },
                                        containerColor = c.surfaceSheet,
                                    ) {
                                        val dupDefaultName = stringResource(R.string.common_copy_suffix, routine.name)
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.common_edit)) },
                                            leadingIcon = { Icon(Icons.Default.Edit, null) },
                                            onClick = {
                                                menuOpen = false
                                                onEditRoutine(routine.id)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.common_duplicate)) },
                                            leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                            onClick = {
                                                menuOpen = false
                                                duplicateTarget = routine
                                                duplicateName = dupDefaultName
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Text(stringResource(if (routine.isArchived) R.string.common_unarchive else R.string.common_archive))
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    if (routine.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                                    null,
                                                )
                                            },
                                            onClick = {
                                                menuOpen = false
                                                val targetArchive = !routine.isArchived
                                                vm.setArchived(routine.id, targetArchive)
                                                showArchiveUndoSnackbar(setOf(routine.id), archived = targetArchive)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.common_delete), color = c.destructive) },
                                            leadingIcon = {
                                                Icon(Icons.Default.Delete, null, tint = c.destructive)
                                            },
                                            onClick = {
                                                menuOpen = false
                                                deleteTarget = routine
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    }
                    ForgeHairline()
                }

                if (!state.hasActiveWorkout) {
                    item(key = "empty_workout_footer") {
                        ForgeTooltipBox(
                            tooltip = stringResource(R.string.tooltip_home_start_free),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.startFreeWorkout(onWorkoutStarted) }
                                    .padding(vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = c.inkSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.home_start_empty_workout),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.inkPrimary,
                                )
                            }
                        }
                        ForgeHairline()
                    }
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

    val dup = duplicateTarget
    if (dup != null) {
        AlertDialog(
            onDismissRequest = { duplicateTarget = null },
            containerColor = c.surfaceSheet,
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.routines_dup_title), color = c.inkPrimary) },
            text = {
                OutlinedTextField(
                    value = duplicateName,
                    onValueChange = { duplicateName = it },
                    label = { Text(stringResource(R.string.routines_dup_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                val dupText = stringResource(R.string.common_duplicate)
                ForgeTooltipBox(tooltip = dupText) {
                    Button(
                        onClick = {
                            vm.duplicateRoutine(dup.id, duplicateName)
                            duplicateTarget = null
                        },
                        enabled = duplicateName.trim().isNotEmpty(),
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.inkPrimary,
                            contentColor = c.canvas,
                        ),
                    ) {
                        Text(dupText)
                    }
                }
            },
            dismissButton = {
                val cancelText = stringResource(R.string.common_cancel)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = cancelText,
                    onClick = { duplicateTarget = null },
                ) {
                    Text(cancelText, color = c.inkSecondary)
                }
            },
        )
    }

    val del = deleteTarget
    if (del != null) {
        ForgeConfirmDialog(
            title = stringResource(R.string.routines_delete_title),
            message = stringResource(R.string.routines_delete_msg_short, del.name),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                vm.deleteRoutine(del.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }

    if (showShareImportDialog) {
        val existingNames = remember(allRoutines) { allRoutines.map { it.routine.name } }
        val plan = remember(shareInputText, allExercises, existingNames) {
            RoutineShareCodec.parseSharePlan(shareInputText, allExercises, existingNames)
        }
        AlertDialog(
            onDismissRequest = { showShareImportDialog = false },
            containerColor = c.surfaceSheet,
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.routines_import_shared), color = c.inkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = shareInputText,
                        onValueChange = { shareInputText = it },
                        label = { Text(stringResource(R.string.routines_share_paste_label)) },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (plan != null) {
                        val reused = plan.mapping.count { it.kind == MappingResolution.REUSE }
                        val created = plan.mapping.count { it.kind == MappingResolution.CREATE }
                        Text(
                            text = stringResource(
                                R.string.routines_share_ready,
                                plan.suggestedRoutineName,
                                plan.prescriptions.size,
                                created,
                                reused,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accent,
                        )
                    } else if (shareInputText.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.routines_share_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkMuted,
                        )
                    }
                }
            },
            confirmButton = {
                val importText = stringResource(R.string.routines_import_btn)
                ForgeTooltipBox(tooltip = importText) {
                    Button(
                        enabled = plan != null,
                        onClick = {
                            val targetPlan = plan ?: return@Button
                            showShareImportDialog = false
                            scope.launch {
                                val importedId = RoutineShareCodec.applyImportPlan(
                                    plan = targetPlan,
                                    exerciseRepo = container.exerciseRepository,
                                    routineRepo = container.routineRepository,
                                )
                                withContext(Dispatchers.Main.immediate) {
                                    onOpenRoutine(importedId)
                                }
                            }
                        },
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.inkPrimary,
                            contentColor = c.canvas,
                        ),
                    ) {
                        Text(importText)
                    }
                }
            },
            dismissButton = {
                val cancelText = stringResource(R.string.common_cancel)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = cancelText,
                    onClick = { showShareImportDialog = false },
                ) {
                    Text(cancelText, color = c.inkSecondary)
                }
            },
        )
    }
}
