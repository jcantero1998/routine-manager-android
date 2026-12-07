package com.forge.workout.ui.coaching

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.data.coaching.RelationshipStatus
import com.forge.workout.data.coaching.ShareScope
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeSearchBar
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedPluralsExercises
import com.forge.workout.ui.i18n.localizedPluralsWeeks
import com.forge.workout.ui.i18n.localizedShortLabel
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.util.Date

@Composable
fun CoachClientDetailScreen(
    container: AppContainer,
    clientId: String,
    onBack: () -> Unit,
    onOpenSession: (clientId: String, sessionId: String) -> Unit,
) {
    val vm: CoachClientDetailViewModel = viewModel(
        key = "coach-client-$clientId",
        factory = CoachClientDetailViewModel.factory(container, clientId),
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settingsFlow
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val statusMessage by vm.statusMessage.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val snackbarHostState = remember { SnackbarHostState() }
    val resolvedStatus = statusMessage?.asString()

    LaunchedEffect(statusMessage, resolvedStatus) {
        if (statusMessage != null && resolvedStatus != null) {
            snackbarHostState.showSnackbar(resolvedStatus)
            vm.clearStatusMessage()
        }
    }

    var selectedSection by rememberSaveable { mutableStateOf(CoachClientSection.OVERVIEW) }
    var showArchivedRoutines by rememberSaveable { mutableStateOf(false) }
    var showArchivedExercises by rememberSaveable { mutableStateOf(false) }
    var showArchivedMesocycles by rememberSaveable { mutableStateOf(false) }
    var exerciseQuery by rememberSaveable { mutableStateOf("") }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showEndConfirm by rememberSaveable { mutableStateOf(false) }

    var detailRoutine by remember { mutableStateOf<RoutineWithExercises?>(null) }
    var editingRoutine by remember { mutableStateOf<Pair<RoutineWithExercises?, Boolean>?>(null) }
    var deletingRoutine by remember { mutableStateOf<RoutineWithExercises?>(null) }

    var editingExercise by remember { mutableStateOf<Pair<Exercise?, Boolean>?>(null) }
    var deletingExercise by remember { mutableStateOf<Exercise?>(null) }

    var editingMesocycle by remember { mutableStateOf<Pair<Mesocycle?, Boolean>?>(null) }
    var deletingMesocycle by remember { mutableStateOf<Mesocycle?>(null) }

    val clientName = state.client?.profile?.displayName?.trim()?.takeIf { it.isNotEmpty() }
        ?: stringResource(R.string.coach_unnamed_client, clientId.take(6))

    Scaffold(
        containerColor = c.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ForgeTopBar(
                title = clientName,
                onBack = onBack,
                actions = {
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.tooltip_coach_refresh),
                        onClick = vm::refresh,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.coaching_refresh),
                            tint = c.inkSecondary,
                        )
                    }
                    if (state.client != null) {
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.common_more_options),
                            onClick = { showOverflowMenu = true },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = stringResource(R.string.coaching_more_actions),
                                tint = c.inkPrimary,
                            )
                        }
                        val relStatus = state.client?.relationship?.status
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (relStatus == RelationshipStatus.PAUSED) {
                                                R.string.coach_client_resume_cta
                                            } else {
                                                R.string.coach_client_pause_cta
                                            },
                                        ),
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    vm.togglePauseResume()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.coach_client_end_cta),
                                        color = c.destructive,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showEndConfirm = true
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                state.isLoading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = c.accent)
                    }
                }

                state.error != null || state.client == null -> {
                    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                        ForgeEmptyBlock(
                            title = state.error?.asString()
                                ?: stringResource(R.string.coach_client_not_found),
                            description = stringResource(R.string.coaching_load_retry_hint),
                            icon = Icons.Outlined.WarningAmber,
                            primaryActionLabel = stringResource(R.string.coaching_retry),
                            onPrimaryAction = vm::refresh,
                        )
                    }
                }

                else -> {
                    val client = state.client!!
                    val scope = client.relationship.shareScope
                    val snap = state.snapshot

                    if (client.relationship.status == RelationshipStatus.PAUSED) {
                        ForgeSurface(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = c.destructiveTint,
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.coach_client_paused_banner),
                                style = MaterialTheme.typography.titleSmall,
                                color = c.destructive,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.coach_client_paused_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                        }
                    }

                    // Summary KPIs
                    ClientSummaryCard(
                        scope = scope,
                        sessions = snap.sessions,
                        activeRoutinesCount = snap.routines.count { !it.routine.isArchived },
                        latestBodyweight = snap.bodyweight.maxByOrNull { it.takenAt },
                        weightUnit = settings.weightUnit,
                    )

                    // Scrollable Section Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CoachClientSection.entries.forEach { sec ->
                            ForgeTonalChip(
                                label = sec.localizedTitle(),
                                selected = selectedSection == sec,
                                onClick = { selectedSection = sec },
                            )
                        }
                    }

                    when (selectedSection) {
                        CoachClientSection.OVERVIEW -> {
                            CoachNotesPanel(
                                title = stringResource(R.string.coach_notes_general_title),
                                notes = state.notes,
                                isLoading = false,
                                isSubmitting = state.isAddingNote,
                                deletingIds = state.deletingNoteIds,
                                onAddNote = vm::addGeneralNote,
                                onDeleteNote = vm::deleteGeneralNote,
                            )
                        }

                        CoachClientSection.ROUTINES -> {
                            RoutinesSectionContent(
                                scope = scope,
                                routines = snap.routines,
                                showArchived = showArchivedRoutines,
                                onToggleArchived = { showArchivedRoutines = !showArchivedRoutines },
                                onCreate = { editingRoutine = null to true },
                                onOpenDetail = { detailRoutine = it },
                                onEdit = { editingRoutine = it to false },
                                onToggleArchive = vm::toggleArchiveRoutine,
                                onDelete = { deletingRoutine = it },
                            )
                        }

                        CoachClientSection.EXERCISES -> {
                            ExercisesSectionContent(
                                scope = scope,
                                exercises = snap.exercises,
                                query = exerciseQuery,
                                onQueryChange = { exerciseQuery = it },
                                showArchived = showArchivedExercises,
                                onToggleArchived = { showArchivedExercises = !showArchivedExercises },
                                onCreate = { editingExercise = null to true },
                                onEdit = { editingExercise = it to false },
                                onToggleArchive = vm::toggleArchiveExercise,
                                onDelete = { deletingExercise = it },
                            )
                        }

                        CoachClientSection.MESOCYCLES -> {
                            MesocyclesSectionContent(
                                scope = scope,
                                mesocycles = snap.mesocycles,
                                showArchived = showArchivedMesocycles,
                                onToggleArchived = { showArchivedMesocycles = !showArchivedMesocycles },
                                onCreate = { editingMesocycle = null to true },
                                onEdit = { editingMesocycle = it to false },
                                onMove = { id, delta -> vm.moveMesocycle(id, delta, showArchivedMesocycles) },
                                onToggleArchive = vm::toggleArchiveMesocycle,
                                onDelete = { deletingMesocycle = it },
                            )
                        }

                        CoachClientSection.SESSIONS -> {
                            SessionsSectionContent(
                                scope = scope,
                                sessions = snap.sessions,
                                onOpenSession = { sessionId -> onOpenSession(clientId, sessionId) },
                            )
                        }

                        CoachClientSection.METRICS -> {
                            MetricsSectionContent(
                                scope = scope,
                                bodyweight = snap.bodyweight,
                                measurements = snap.measurements,
                                weightUnit = settings.weightUnit,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEndConfirm) {
        ForgeConfirmDialog(
            title = stringResource(R.string.coach_client_end_confirm_title, clientName),
            message = stringResource(R.string.coach_client_end_confirm_message),
            confirmLabel = stringResource(R.string.coach_client_end_cta),
            isDestructive = true,
            onConfirm = {
                showEndConfirm = false
                vm.endRelationship(onEnded = onBack)
            },
            onDismiss = { showEndConfirm = false },
        )
    }

    detailRoutine?.let { routine ->
        val canEdit = state.client?.relationship?.shareScope?.allowEdit?.routines == true
        CoachRoutineDetailDialog(
            routine = routine,
            canEdit = canEdit,
            onEdit = {
                detailRoutine = null
                editingRoutine = routine to false
            },
            onDismiss = { detailRoutine = null },
        )
    }

    editingRoutine?.let { (target, isNew) ->
        CoachRoutineEditorDialog(
            existing = target,
            availableExercises = state.snapshot.exercises,
            nextOrder = state.snapshot.routines.size,
            isSaving = state.isSavingCatalog,
            onSave = { built, creating ->
                vm.saveRoutine(built, creating) { editingRoutine = null }
            },
            onDismiss = { editingRoutine = null },
        )
    }

    deletingRoutine?.let { routine ->
        ForgeConfirmDialog(
            title = stringResource(R.string.coach_routine_delete_title),
            message = stringResource(R.string.coach_routine_delete_message, routine.routine.name),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                deletingRoutine = null
                vm.deleteRoutine(routine)
            },
            onDismiss = { deletingRoutine = null },
        )
    }

    editingExercise?.let { (target, isNew) ->
        CoachExerciseEditorDialog(
            existing = target,
            isSaving = state.isSavingCatalog,
            onSave = { built, creating ->
                vm.saveExercise(built, creating) { editingExercise = null }
            },
            onDismiss = { editingExercise = null },
        )
    }

    deletingExercise?.let { exercise ->
        ForgeConfirmDialog(
            title = stringResource(R.string.coach_exercise_delete_title),
            message = stringResource(R.string.coach_exercise_delete_message, exercise.name),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                deletingExercise = null
                vm.deleteExercise(exercise)
            },
            onDismiss = { deletingExercise = null },
        )
    }

    editingMesocycle?.let { (target, isNew) ->
        CoachMesocycleEditorDialog(
            existing = target,
            clientRoutines = state.snapshot.routines,
            nextOrder = state.snapshot.mesocycles.size,
            isSaving = state.isSavingCatalog,
            weightUnit = settings.weightUnit,
            onSave = { built, creating ->
                vm.saveMesocycle(built, creating) { editingMesocycle = null }
            },
            onDismiss = { editingMesocycle = null },
        )
    }

    deletingMesocycle?.let { meso ->
        ForgeConfirmDialog(
            title = stringResource(R.string.coach_meso_delete_title),
            message = stringResource(R.string.coach_meso_delete_message, meso.name),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                deletingMesocycle = null
                vm.deleteMesocycle(meso)
            },
            onDismiss = { deletingMesocycle = null },
        )
    }
}

@Composable
private fun CoachClientSection.localizedTitle(): String = when (this) {
    CoachClientSection.OVERVIEW -> stringResource(R.string.coach_tab_overview)
    CoachClientSection.ROUTINES -> stringResource(R.string.coaching_share_routines)
    CoachClientSection.EXERCISES -> stringResource(R.string.coaching_share_exercises)
    CoachClientSection.MESOCYCLES -> stringResource(R.string.coaching_share_mesocycles)
    CoachClientSection.SESSIONS -> stringResource(R.string.coaching_share_sessions)
    CoachClientSection.METRICS -> stringResource(R.string.coach_tab_metrics)
}

@Composable
private fun ClientSummaryCard(
    scope: ShareScope,
    sessions: List<com.forge.workout.domain.model.WorkoutSessionWithDetails>,
    activeRoutinesCount: Int,
    latestBodyweight: BodyweightEntry?,
    weightUnit: WeightUnit = WeightUnit.KG,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val now = remember { System.currentTimeMillis() }
    val cutoff30d = now - 30L * 86_400_000L
    val lastSession = sessions.maxByOrNull { it.session.startedAt }
    val sessions30d = sessions.count { it.session.startedAt >= cutoff30d }

    ForgeSurface(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
    ) {
        ForgeSectionLabel(title = stringResource(R.string.coach_summary_title))
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryKpiCell(
                label = stringResource(R.string.coach_summary_last_activity),
                value = when {
                    !scope.sessions -> "—"
                    lastSession != null -> DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
                        .format(Date(lastSession.session.startedAt))
                    else -> stringResource(R.string.coach_summary_never)
                },
                modifier = Modifier.weight(1f),
            )
            SummaryKpiCell(
                label = stringResource(R.string.coach_summary_active_routines),
                value = if (scope.routines) activeRoutinesCount.toString() else "—",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryKpiCell(
                label = stringResource(R.string.coach_summary_sessions_30d),
                value = if (scope.sessions) sessions30d.toString() else "—",
                modifier = Modifier.weight(1f),
            )
            SummaryKpiCell(
                label = stringResource(R.string.coach_summary_bodyweight),
                value = when {
                    !scope.bodyweight -> "—"
                    latestBodyweight != null -> UnitConverter.formatWeight(latestBodyweight.weightKg, weightUnit)
                    else -> stringResource(R.string.coach_summary_never)
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SummaryKpiCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = ForgeNumericStyles.metricMedium,
            color = c.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NotSharedCard(message: String) {
    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
        ForgeEmptyBlock(
            title = message,
            description = stringResource(R.string.coach_not_shared_desc),
            icon = Icons.Outlined.Lock,
        )
    }
}

@Composable
private fun RoutinesSectionContent(
    scope: ShareScope,
    routines: List<RoutineWithExercises>,
    showArchived: Boolean,
    onToggleArchived: () -> Unit,
    onCreate: () -> Unit,
    onOpenDetail: (RoutineWithExercises) -> Unit,
    onEdit: (RoutineWithExercises) -> Unit,
    onToggleArchive: (RoutineWithExercises) -> Unit,
    onDelete: (RoutineWithExercises) -> Unit,
) {
    val c = ForgeThemeTokens.colors
    if (!scope.routines) {
        NotSharedCard(stringResource(R.string.coach_share_off_routines))
        return
    }
    val canEdit = scope.allowEdit.routines
    val visible = routines
        .filter { showArchived || !it.routine.isArchived }
        .sortedWith(compareBy<RoutineWithExercises> { it.routine.sortOrder }.thenBy { it.routine.name.lowercase() })

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ForgeTonalChip(
            label = stringResource(R.string.coach_show_archived),
            selected = showArchived,
            onClick = onToggleArchived,
        )
        if (canEdit) {
            ForgeTonalButton(
                text = stringResource(R.string.coach_routine_new_cta),
                icon = Icons.Outlined.Add,
                onClick = onCreate,
            )
        }
    }

    if (visible.isEmpty()) {
        ForgeSurface(modifier = Modifier.fillMaxWidth()) {
            ForgeEmptyBlock(
                title = stringResource(R.string.coach_empty_routines),
                description = stringResource(
                    if (canEdit) R.string.coach_empty_editable_hint else R.string.coach_empty_readonly_hint,
                ),
            )
        }
    } else {
        visible.forEach { routine ->
            ForgeSurface(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenDetail(routine) },
                contentPadding = PaddingValues(16.dp),
                tooltip = stringResource(R.string.tooltip_routine_row),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = routine.routine.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = c.inkPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = localizedPluralsExercises(routine.items.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                    }
                    if (canEdit) {
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_coach_edit_item),
                            onClick = { onEdit(routine) },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Outlined.Edit, stringResource(R.string.common_edit), tint = c.inkSecondary, modifier = Modifier.size(18.dp))
                        }
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_coach_archive_item),
                            onClick = { onToggleArchive(routine) },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = if (routine.routine.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                contentDescription = stringResource(R.string.coach_toggle_archive),
                                tint = c.inkSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_coach_delete_item),
                            onClick = { onDelete(routine) },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.common_delete), tint = c.destructive, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.inkMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExercisesSectionContent(
    scope: ShareScope,
    exercises: List<Exercise>,
    query: String,
    onQueryChange: (String) -> Unit,
    showArchived: Boolean,
    onToggleArchived: () -> Unit,
    onCreate: () -> Unit,
    onEdit: (Exercise) -> Unit,
    onToggleArchive: (Exercise) -> Unit,
    onDelete: (Exercise) -> Unit,
) {
    val c = ForgeThemeTokens.colors
    if (!scope.exercises) {
        NotSharedCard(stringResource(R.string.coach_share_off_exercises))
        return
    }
    val canEdit = scope.allowEdit.exercises
    val visible = exercises
        .filter { ex ->
            (showArchived || !ex.isArchived) &&
                (query.isBlank() || ex.name.contains(query.trim(), ignoreCase = true))
        }
        .sortedBy { it.name.lowercase() }

    ForgeSearchBar(
        query = query,
        onQueryChange = onQueryChange,
        placeholder = stringResource(R.string.exercises_search_hint),
        modifier = Modifier.fillMaxWidth(),
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ForgeTonalChip(
            label = stringResource(R.string.coach_show_archived),
            selected = showArchived,
            onClick = onToggleArchived,
        )
        if (canEdit) {
            ForgeTonalButton(
                text = stringResource(R.string.coach_exercise_new_cta),
                icon = Icons.Outlined.Add,
                onClick = onCreate,
            )
        }
    }

    if (visible.isEmpty()) {
        ForgeSurface(modifier = Modifier.fillMaxWidth()) {
            ForgeEmptyBlock(
                title = stringResource(R.string.coach_empty_exercises),
                description = stringResource(
                    if (canEdit) R.string.coach_empty_editable_hint else R.string.coach_empty_readonly_hint,
                ),
            )
        }
    } else {
        visible.forEach { ex ->
            ForgeSurface(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ex.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = c.inkPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = ex.kind.localizedShortLabel(),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                    }
                    if (canEdit) {
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_coach_edit_item),
                            onClick = { onEdit(ex) },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Outlined.Edit, stringResource(R.string.common_edit), tint = c.inkSecondary, modifier = Modifier.size(18.dp))
                        }
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_coach_archive_item),
                            onClick = { onToggleArchive(ex) },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = if (ex.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                contentDescription = stringResource(R.string.coach_toggle_archive),
                                tint = c.inkSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_coach_delete_item),
                            onClick = { onDelete(ex) },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.common_delete), tint = c.destructive, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MesocyclesSectionContent(
    scope: ShareScope,
    mesocycles: List<Mesocycle>,
    showArchived: Boolean,
    onToggleArchived: () -> Unit,
    onCreate: () -> Unit,
    onEdit: (Mesocycle) -> Unit,
    onMove: (String, Int) -> Unit,
    onToggleArchive: (Mesocycle) -> Unit,
    onDelete: (Mesocycle) -> Unit,
) {
    val c = ForgeThemeTokens.colors
    if (!scope.mesocycles) {
        NotSharedCard(stringResource(R.string.coach_share_off_mesocycles))
        return
    }
    val canEdit = scope.allowEdit.mesocycles
    val visible = mesocycles
        .filter { showArchived || !it.isArchived }
        .sortedWith(compareBy<Mesocycle> { it.sortOrder }.thenBy { it.name.lowercase() })

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ForgeTonalChip(
            label = stringResource(R.string.coach_show_archived),
            selected = showArchived,
            onClick = onToggleArchived,
        )
        if (canEdit) {
            ForgeTonalButton(
                text = stringResource(R.string.coach_meso_new_cta),
                icon = Icons.Outlined.Add,
                onClick = onCreate,
            )
        }
    }

    if (visible.isEmpty()) {
        ForgeSurface(modifier = Modifier.fillMaxWidth()) {
            ForgeEmptyBlock(
                title = stringResource(R.string.coach_empty_mesocycles),
                description = stringResource(
                    if (canEdit) R.string.coach_empty_editable_hint else R.string.coach_empty_readonly_hint,
                ),
            )
        }
    } else {
        visible.forEachIndexed { idx, meso ->
            ForgeSurface(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = meso.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = c.inkPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = localizedPluralsWeeks(meso.weekCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                    }
                    if (canEdit) {
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_routines_move_up),
                            onClick = { onMove(meso.id, -1) },
                            enabled = idx > 0,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Outlined.ArrowUpward, stringResource(R.string.coach_move_up), tint = c.inkSecondary, modifier = Modifier.size(18.dp))
                        }
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_routines_move_down),
                            onClick = { onMove(meso.id, 1) },
                            enabled = idx < visible.lastIndex,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Outlined.ArrowDownward, stringResource(R.string.coach_move_down), tint = c.inkSecondary, modifier = Modifier.size(18.dp))
                        }
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_coach_edit_item),
                            onClick = { onEdit(meso) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Outlined.Edit, stringResource(R.string.common_edit), tint = c.inkSecondary, modifier = Modifier.size(18.dp))
                        }
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_coach_archive_item),
                            onClick = { onToggleArchive(meso) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = if (meso.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                contentDescription = stringResource(R.string.coach_toggle_archive),
                                tint = c.inkSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_coach_delete_item),
                            onClick = { onDelete(meso) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.common_delete), tint = c.destructive, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionsSectionContent(
    scope: ShareScope,
    sessions: List<com.forge.workout.domain.model.WorkoutSessionWithDetails>,
    onOpenSession: (String) -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    if (!scope.sessions) {
        NotSharedCard(stringResource(R.string.coach_share_off_sessions))
        return
    }
    val recent = sessions.take(30)
    if (recent.isEmpty()) {
        ForgeSurface(modifier = Modifier.fillMaxWidth()) {
            ForgeEmptyBlock(
                title = stringResource(R.string.coach_empty_sessions),
                description = stringResource(R.string.coach_empty_readonly_hint),
            )
        }
        return
    }
    recent.forEach { details ->
        val s = details.session
        val dateStr = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(s.startedAt))
        val durMin = (s.netDurationMs() / 60_000L).toInt().coerceAtLeast(1)
        val setsCount = details.totalCompletedSets
        ForgeSurface(
            modifier = Modifier.fillMaxWidth(),
            onClick = { onOpenSession(s.id) },
            contentPadding = PaddingValues(16.dp),
            tooltip = stringResource(R.string.tooltip_history_session_row),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = s.routineNameSnapshot.ifBlank { dateStr },
                        style = MaterialTheme.typography.titleSmall,
                        color = c.inkPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.coach_session_row_meta, dateStr, durMin, setsCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.inkMuted)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetricsSectionContent(
    scope: ShareScope,
    bodyweight: List<BodyweightEntry>,
    measurements: List<com.forge.workout.domain.model.BodyMeasurementEntry>,
    weightUnit: com.forge.workout.domain.model.WeightUnit = com.forge.workout.domain.model.WeightUnit.KG,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current

    ForgeSectionLabel(title = stringResource(R.string.coaching_share_bodyweight))
    if (!scope.bodyweight) {
        NotSharedCard(stringResource(R.string.coach_share_off_bodyweight))
    } else if (bodyweight.isEmpty()) {
        ForgeSurface(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Text(
                text = stringResource(R.string.coach_empty_bodyweight),
                style = MaterialTheme.typography.bodySmall,
                color = c.inkMuted,
            )
        }
    } else {
        ForgeSurface(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            bodyweight.take(30).forEachIndexed { idx, entry ->
                if (idx > 0) ForgeHairline(Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = UnitConverter.formatWeight(entry.weightKg, weightUnit),
                        style = ForgeNumericStyles.metricMedium,
                        color = c.inkPrimary,
                    )
                    Text(
                        text = DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
                            .format(Date(entry.takenAt)),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
            }
        }
    }

    ForgeSectionLabel(title = stringResource(R.string.coaching_share_measurements))
    if (!scope.measurements) {
        NotSharedCard(stringResource(R.string.coach_share_off_measurements))
    } else if (measurements.isEmpty()) {
        ForgeSurface(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Text(
                text = stringResource(R.string.coach_empty_measurements),
                style = MaterialTheme.typography.bodySmall,
                color = c.inkMuted,
            )
        }
    } else {
        ForgeSurface(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            measurements.take(20).forEachIndexed { idx, entry ->
                if (idx > 0) ForgeHairline(Modifier.padding(vertical = 10.dp))
                Text(
                    text = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(entry.takenAt)),
                    style = MaterialTheme.typography.titleSmall,
                    color = c.inkPrimary,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    entry.recordedParts().forEach { (part, cm) ->
                        Text(
                            text = "${part.localizedLabel()}: ${UnitConverter.formatDecimal(cm, 1)} cm",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                    }
                }
            }
        }
    }
}
