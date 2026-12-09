package com.forge.workout.ui.history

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.SupersetLayout
import com.forge.workout.domain.stats.StatsEngine
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.components.forgeSwitchColors
import com.forge.workout.ui.exercises.ExercisePickerSheet
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import com.forge.workout.ui.workout.CreateRoutineFromSessionSheet
import com.forge.workout.ui.workout.WorkoutSharePreviewSheet
import com.forge.workout.ui.workout.formatLoggedSetSummary
import com.forge.workout.ui.workout.rememberWorkoutShareCardData
import java.text.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import kotlinx.coroutines.launch

@Composable
fun SessionDetailScreen(
    sessionId: String,
    container: AppContainer,
    onBack: () -> Unit,
    onRepeated: () -> Unit,
) {
    val vm: SessionDetailViewModel = viewModel(
        key = "ses_detail_$sessionId",
        factory = SessionDetailViewModel.factory(sessionId, container),
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val isSpanish = remember(locale) { locale.language.equals("es", ignoreCase = true) }
    val catalogTemplates = remember { container.exerciseCatalogRepository.getAll() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }

    var editingPair by remember { mutableStateOf<Pair<SessionEntryWithSets, LoggedSet>?>(null) }
    var editingSessionNotes by remember { mutableStateOf(false) }
    var sessionNotesDraft by remember { mutableStateOf("") }
    var editingEntryNotesId by remember { mutableStateOf<String?>(null) }
    var entryNotesDraft by remember { mutableStateOf("") }
    var showDeleteSessionConfirm by remember { mutableStateOf(false) }
    var showRepeatActiveConfirm by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    var showEditInfoDialog by remember { mutableStateOf(false) }
    var showAddExerciseSheet by remember { mutableStateOf(false) }
    var removingEntryId by remember { mutableStateOf<String?>(null) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showCreateRoutineDialog by remember { mutableStateOf(false) }
    var routineNameDraft by remember { mutableStateOf("") }
    var isCreatingRoutine by remember { mutableStateOf(false) }
    var routineCreateError by remember { mutableStateOf<String?>(null) }

    val details = state.details
    val dateFormat = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale) }
    val canCreateRoutine = remember(details, state.exercisesById) {
        details != null &&
            details.session.routineId == null &&
            details.entries.any { it.entry.exerciseId in state.exercisesById }
    }
    val freeWorkoutFallback = stringResource(R.string.common_free_workout)
    val muscleFocus = remember(details, state.exercisesById) {
        if (details != null) StatsEngine.muscleFocusForSession(details, state.exercisesById, limit = 2) else emptyList()
    }
    val suggestedRoutineName = details?.session?.routineNameSnapshot?.trim().orEmpty()
        .ifBlank { muscleFocus.map { it.muscle.localizedLabel() }.joinToString(" · ") }
        .ifBlank { freeWorkoutFallback }
    val routineNameRequiredText = stringResource(R.string.summary_save_routine_name_required)
    val routineCreateErrorText = stringResource(R.string.ses_detail_routine_create_error)

    Scaffold(
        containerColor = c.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ForgeTopBar(
                title = "",
                onBack = onBack,
                actions = {
                    if (details != null) {
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_summary_share),
                            onClick = { showShareSheet = true },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = stringResource(R.string.summary_share_desc),
                                tint = c.inkPrimary,
                            )
                        }
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_session_edit_info),
                            onClick = { showEditInfoDialog = true },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.ses_detail_edit_info_desc),
                                tint = c.inkPrimary,
                            )
                        }
                        Box {
                            com.forge.workout.ui.components.ForgeTooltipIconButton(
                                tooltip = stringResource(R.string.common_more_options),
                                onClick = { showTopMenu = true },
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.common_more_options),
                                    tint = c.inkPrimary,
                                )
                            }
                            DropdownMenu(
                                expanded = showTopMenu,
                                onDismissRequest = { showTopMenu = false },
                                containerColor = c.surfaceSheet,
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.workout_add_exercise_cta)) },
                                    leadingIcon = { Icon(Icons.Default.Add, null) },
                                    onClick = {
                                        showTopMenu = false
                                        showAddExerciseSheet = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.ses_detail_edit_info)) },
                                    leadingIcon = { Icon(Icons.Default.Edit, null) },
                                    onClick = {
                                        showTopMenu = false
                                        showEditInfoDialog = true
                                    },
                                )
                                if (canCreateRoutine) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.summary_add_to_routines)) },
                                        leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, null) },
                                        onClick = {
                                            showTopMenu = false
                                            routineNameDraft = suggestedRoutineName
                                            routineCreateError = null
                                            showCreateRoutineDialog = true
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.ses_detail_delete_workout), color = c.destructive) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = c.destructive) },
                                    onClick = {
                                        showTopMenu = false
                                        showDeleteSessionConfirm = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (details != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.canvas)
                        .navigationBarsPadding(),
                ) {
                    ForgeHairline()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        ForgePrimaryButton(
                            text = stringResource(R.string.ses_detail_repeat_workout),
                            icon = Icons.Default.Replay,
                            tooltip = stringResource(R.string.tooltip_session_repeat),
                            onClick = {
                                if (state.hasActiveWorkout) {
                                    showRepeatActiveConfirm = true
                                } else {
                                    vm.repeatWorkout(onStarted = onRepeated)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
    ) { padding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = c.accent)
            }
            return@Scaffold
        }

        if (details == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                ForgeEmptyBlock(
                    title = stringResource(R.string.ses_detail_not_found_title),
                    description = stringResource(R.string.ses_detail_not_found_desc),
                    primaryActionLabel = stringResource(R.string.common_go_back),
                    onPrimaryAction = onBack,
                )
            }
            return@Scaffold
        }

        val session = details.session

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        ) {
            // Editorial Header
            item(key = "header") {
                Text(
                    text = dateFormat.format(Date(session.startedAt)).uppercase(locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = session.routineNameSnapshot.ifBlank { stringResource(R.string.common_free_workout) },
                    style = MaterialTheme.typography.headlineMedium,
                    color = c.inkPrimary,
                )
                Spacer(Modifier.height(18.dp))

                ForgeHairline()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OverviewStat(
                        label = stringResource(R.string.summary_stat_duration),
                        value = UnitConverter.formatDurationMs(session.netDurationMs()),
                        modifier = Modifier.weight(1f),
                    )
                    OverviewStat(
                        label = stringResource(R.string.summary_stat_volume),
                        value = UnitConverter.formatVolume(state.totalVolumeKg, state.settings.weightUnit),
                        modifier = Modifier.weight(1f),
                    )
                    OverviewStat(
                        label = if (state.prCount > 0) stringResource(R.string.ses_detail_sets_pr_header) else stringResource(R.string.ses_detail_sets_header),
                        value = if (state.prCount > 0) {
                            "${details.totalCompletedSets} · ${state.prCount}"
                        } else {
                            details.totalCompletedSets.toString()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                ForgeHairline()
                Spacer(Modifier.height(18.dp))
            }

            // Session Notes
            item(key = "session_notes") {
                if (editingSessionNotes) {
                    OutlinedTextField(
                        value = sessionNotesDraft,
                        onValueChange = { sessionNotesDraft = it },
                        label = { Text(stringResource(R.string.log_past_notes_label)) },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = forgeFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        val cancelText = stringResource(R.string.common_cancel)
                        com.forge.workout.ui.components.ForgeTooltipTextButton(
                            tooltip = cancelText,
                            onClick = { editingSessionNotes = false },
                        ) {
                            Text(cancelText, color = c.inkSecondary)
                        }
                        val saveText = stringResource(R.string.common_save)
                        com.forge.workout.ui.components.ForgeTooltipTextButton(
                            tooltip = saveText,
                            onClick = {
                                vm.updateSessionNotes(sessionNotesDraft)
                                editingSessionNotes = false
                            },
                        ) {
                            Text(saveText, color = c.accent)
                        }
                    }
                } else {
                    com.forge.workout.ui.components.ForgeTooltipBox(
                        tooltip = stringResource(R.string.ses_detail_edit_notes_desc),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    sessionNotesDraft = session.notes
                                    editingSessionNotes = true
                                }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.ses_detail_notes_header),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.inkMuted,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = session.notes.ifBlank { stringResource(R.string.ses_detail_notes_tap) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (session.notes.isBlank()) c.inkMuted else c.inkSecondary,
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.ses_detail_edit_notes_desc),
                                tint = c.inkMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
            }

            // Warm-up / Cooldown summary if logged
            val hasWarmup = session.warmupDurationMs != null || session.warmupNotes.isNotBlank()
            val hasCooldown = session.cooldownDurationMs != null || session.cooldownNotes.isNotBlank()
            if (hasWarmup || hasCooldown) {
                item(key = "warmup_cooldown") {
                    val warmupBadge = stringResource(R.string.ses_detail_warmup_badge)
                    val cooldownBadge = stringResource(R.string.ses_detail_cooldown_badge)
                    ForgeSurface(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (hasWarmup) {
                                Text(
                                    text = buildString {
                                        append(warmupBadge)
                                        session.warmupDurationMs?.let {
                                            append(" · ")
                                            append(UnitConverter.formatDurationMs(it))
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.inkMuted,
                                )
                                if (session.warmupNotes.isNotBlank()) {
                                    Text(
                                        text = session.warmupNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                    )
                                }
                            }
                            if (hasWarmup && hasCooldown) {
                                ForgeHairline()
                            }
                            if (hasCooldown) {
                                Text(
                                    text = buildString {
                                        append(cooldownBadge)
                                        session.cooldownDurationMs?.let {
                                            append(" · ")
                                            append(UnitConverter.formatDurationMs(it))
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.inkMuted,
                                )
                                if (session.cooldownNotes.isNotBlank()) {
                                    Text(
                                        text = session.cooldownNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }

            // Exercises & Sets
            val supersetLabels = SupersetLayout.computeLabels(details.entries.map { it.entry.supersetGroup })
            details.entries.forEachIndexed { entryIdx, entryWithSets ->
                val entry = entryWithSets.entry
                val ssLabel = supersetLabels.getOrNull(entryIdx)
                item(key = "entry_header_${entry.id}") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (ssLabel != null) {
                                Text(
                                    text = ssLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = c.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(c.accentTint)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            ForgeSectionLabel(
                                title = entry.exerciseNameSnapshot,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val noteLabel = if (entry.notes.isBlank()) stringResource(R.string.common_note) else stringResource(R.string.common_edit_note)
                            com.forge.workout.ui.components.ForgeTooltipTextButton(
                                tooltip = noteLabel,
                                onClick = {
                                    if (editingEntryNotesId == entry.id) {
                                        editingEntryNotesId = null
                                    } else {
                                        entryNotesDraft = entry.notes
                                        editingEntryNotesId = entry.id
                                    }
                                },
                            ) {
                                Text(
                                    text = noteLabel,
                                    color = c.accent,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            val removeLabel = stringResource(R.string.common_remove)
                            com.forge.workout.ui.components.ForgeTooltipTextButton(
                                tooltip = removeLabel,
                                onClick = { removingEntryId = entry.id },
                            ) {
                                Text(
                                    text = removeLabel,
                                    color = c.destructive,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }

                    if (editingEntryNotesId == entry.id) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = entryNotesDraft,
                            onValueChange = { entryNotesDraft = it },
                            label = { Text(stringResource(R.string.ses_detail_ex_note_title)) },
                            minLines = 2,
                            maxLines = 3,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            val cancelText = stringResource(R.string.common_cancel)
                            com.forge.workout.ui.components.ForgeTooltipTextButton(
                                tooltip = cancelText,
                                onClick = { editingEntryNotesId = null },
                            ) {
                                Text(cancelText, color = c.inkSecondary)
                            }
                            val saveText = stringResource(R.string.common_save)
                            com.forge.workout.ui.components.ForgeTooltipTextButton(
                                tooltip = saveText,
                                onClick = {
                                    vm.updateEntryNotes(entry.id, entryNotesDraft)
                                    editingEntryNotesId = null
                                },
                            ) {
                                Text(saveText, color = c.accent)
                            }
                        }
                    } else if (entry.notes.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = entry.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                }

                entryWithSets.sets.forEachIndexed { idx, set ->
                    item(key = "set_${set.id}") {
                        val sideLabel = set.side.localizedLabel()
                        val rpeLabel = set.rpe?.let { stringResource(R.string.common_rpe_value, it.toString()) }
                        val rirLabel = set.rir?.let { stringResource(R.string.common_rir_value, it.toString()) }
                        com.forge.workout.ui.components.ForgeTooltipBox(
                            tooltip = stringResource(R.string.tooltip_session_set_row),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingPair = entryWithSets to set }
                                    .padding(vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                            val badge = when (set.setType) {
                                SetType.WORKING -> "${idx + 1}"
                                SetType.WARMUP -> "W"
                                SetType.DROPSET -> "D"
                                SetType.FAILURE -> "F"
                            }
                            Text(
                                text = badge,
                                style = ForgeNumericStyles.metricSmall,
                                color = if (set.setType == SetType.WORKING) c.inkMuted else c.accent,
                                modifier = Modifier.width(28.dp),
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                val leftCode = stringResource(R.string.workout_side_left_short)
                                val rightCode = stringResource(R.string.workout_side_right_short)
                                val repsUnit = stringResource(R.string.common_reps_short)
                                val roundsUnit = stringResource(R.string.workout_amrap_rounds_unit)
                                val assistSuffix = stringResource(R.string.modality_assistance_short)
                                Text(
                                    text = formatHistoricalSetMetrics(
                                        set = set,
                                        kind = entry.effectiveKind,
                                        settings = state.settings,
                                        leftCode = leftCode,
                                        rightCode = rightCode,
                                        repsUnit = repsUnit,
                                        roundsUnit = roundsUnit,
                                        assistSuffix = assistSuffix,
                                    ).ifBlank { stringResource(R.string.ses_detail_logged_set) },
                                    style = ForgeNumericStyles.metricMedium,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val secondaryParts = buildList {
                                    if (entry.unilateralSnapshot && !set.hasSplitSides && set.side != Side.BOTH) {
                                        add(sideLabel)
                                    }
                                    rpeLabel?.let { add(it) }
                                    rirLabel?.let { add(it) }
                                    if (set.notes.isNotBlank()) add(set.notes)
                                }.joinToString(" · ")
                                if (secondaryParts.isNotEmpty()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = secondaryParts,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            if (set.id in state.prSetIds) {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.accentTint)
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.common_pr_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.onAccentTint,
                                    )
                                }
                            }
                            Text(
                                text = if (set.isCompleted) stringResource(R.string.common_done) else stringResource(R.string.common_skipped),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (set.isCompleted) c.inkMuted else c.destructive,
                            )
                        }
                        }

                        if (idx < entryWithSets.sets.lastIndex) {
                            ForgeHairline()
                        }
                    }
                }

                item(key = "add_set_${entry.id}") {
                    com.forge.workout.ui.components.ForgeTooltipTextButton(
                        tooltip = stringResource(R.string.tooltip_add_set),
                        onClick = { vm.addSet(entry.id) },
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.workout_add_set), color = c.accent, style = MaterialTheme.typography.labelLarge)
                    }
                }

                item(key = "entry_spacer_${entry.id}") {
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }

    editingPair?.let { (entryWithSets, set) ->
        EditHistoricalSetSheet(
            entryWithSets = entryWithSets,
            set = set,
            defaultCompletedAt = details?.session?.endedAt ?: details?.session?.startedAt ?: System.currentTimeMillis(),
            settings = state.settings,
            onSave = { updated ->
                vm.updateSet(updated)
                editingPair = null
            },
            onDelete = {
                vm.deleteSet(entryWithSets.entry.id, set.id)
                editingPair = null
            },
            onDismiss = { editingPair = null },
        )
    }

    if (showDeleteSessionConfirm) {
        ForgeConfirmDialog(
            title = stringResource(R.string.ses_detail_delete_title),
            message = stringResource(R.string.ses_detail_delete_msg),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                showDeleteSessionConfirm = false
                vm.deleteSession(onDeleted = onBack)
            },
            onDismiss = { showDeleteSessionConfirm = false },
        )
    }

    removingEntryId?.let { targetEntryId ->
        val exName = details?.entries?.firstOrNull { it.entry.id == targetEntryId }?.entry?.exerciseNameSnapshot
            ?: stringResource(R.string.common_exercise_fallback)
        ForgeConfirmDialog(
            title = stringResource(R.string.ses_detail_remove_ex_title),
            message = stringResource(R.string.ses_detail_remove_ex_msg, exName),
            confirmLabel = stringResource(R.string.common_remove),
            isDestructive = true,
            onConfirm = {
                removingEntryId = null
                vm.removeExercise(targetEntryId)
            },
            onDismiss = { removingEntryId = null },
        )
    }

    if (showEditInfoDialog && details != null) {
        EditSessionInfoDialog(
            initialTitle = details.session.routineNameSnapshot,
            initialStartedAt = details.session.startedAt,
            initialDurationMinutes = (details.session.netDurationMs() / 60_000L).toInt().coerceAtLeast(1),
            onSave = { title, startedAt, mins ->
                vm.updateSessionInfo(title, startedAt, mins)
                showEditInfoDialog = false
            },
            onDismiss = { showEditInfoDialog = false },
        )
    }

    if (showAddExerciseSheet) {
        ExercisePickerSheet(
            title = stringResource(R.string.ses_detail_add_ex_title),
            exercises = state.allExercises,
            multiSelect = true,
            catalogTemplates = catalogTemplates,
            onImportCatalogTemplates = { tpls -> container.importCatalogTemplates(tpls, isSpanish) },
            onConfirmSelection = { chosen ->
                vm.addExercises(chosen)
                showAddExerciseSheet = false
            },
            onDismiss = { showAddExerciseSheet = false },
        )
    }

    if (showRepeatActiveConfirm) {
        ForgeConfirmDialog(
            title = stringResource(R.string.ses_detail_replace_active_title),
            message = stringResource(R.string.ses_detail_replace_active_msg),
            confirmLabel = stringResource(R.string.ses_detail_replace_start),
            isDestructive = true,
            onConfirm = {
                showRepeatActiveConfirm = false
                vm.repeatWorkout(replaceActive = true, onStarted = onRepeated)
            },
            onDismiss = { showRepeatActiveConfirm = false },
        )
    }

    if (showCreateRoutineDialog && details != null) {
        val savableExerciseNames = remember(details, state.exercisesById) {
            details.entries
                .sortedBy { it.entry.position }
                .filter { it.entry.exerciseId in state.exercisesById }
                .map { it.entry.exerciseNameSnapshot }
        }
        val triggerCreate: () -> Unit = {
            if (!isCreatingRoutine) {
                if (routineNameDraft.isBlank()) {
                    routineCreateError = routineNameRequiredText
                } else {
                    isCreatingRoutine = true
                    routineCreateError = null
                    vm.saveAsRoutine(routineNameDraft) { savedName ->
                        isCreatingRoutine = false
                        if (savedName != null) {
                            showCreateRoutineDialog = false
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    resources.getString(R.string.ses_detail_routine_created_toast, savedName),
                                )
                            }
                        } else {
                            routineCreateError = routineCreateErrorText
                        }
                    }
                }
            }
        }
        CreateRoutineFromSessionSheet(
            title = stringResource(R.string.summary_add_to_routines),
            subtitle = stringResource(R.string.summary_add_to_routines_subtitle),
            name = routineNameDraft,
            onNameChange = {
                routineNameDraft = it
                if (routineCreateError != null) routineCreateError = null
            },
            exerciseNames = savableExerciseNames,
            error = routineCreateError,
            isCreating = isCreatingRoutine,
            confirmLabel = stringResource(R.string.ses_detail_create_routine_confirm),
            onConfirm = triggerCreate,
            onDismiss = { if (!isCreatingRoutine) showCreateRoutineDialog = false },
        )
    }

    if (showShareSheet && details != null) {
        val shareData = rememberWorkoutShareCardData(
            details = details,
            allSessions = state.allCompletedSessions,
            exercisesById = state.exercisesById,
            settings = state.settings,
            latestBodyweightKg = state.latestBodyweightKg,
            completedTitleOverride = stringResource(R.string.progress_share_session_badge),
        )
        val routineDisplayName = details.session.routineNameSnapshot.ifBlank {
            stringResource(R.string.common_empty_workout)
        }
        WorkoutSharePreviewSheet(
            data = shareData,
            themeColor = state.settings.themeColor,
            initialDarkMode = c.isDark,
            shareSubject = stringResource(R.string.summary_share_header, routineDisplayName),
            onDismiss = { showShareSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EditHistoricalSetSheet(
    entryWithSets: SessionEntryWithSets,
    set: LoggedSet,
    defaultCompletedAt: Long,
    settings: AppSettings,
    onSave: (LoggedSet) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val kind = entryWithSets.entry.exerciseKindSnapshot
    val unit = settings.weightUnit
    val canSplitSides = entryWithSets.entry.unilateralSnapshot && (kind.requiresReps || kind.allowsOptionalWeight)

    var splitSides by remember(set.id) { mutableStateOf(canSplitSides && set.hasSplitSides) }
    var weightText by remember(set.id) {
        mutableStateOf(
            set.weightKg?.let {
                UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, unit), 1)
            }.orEmpty(),
        )
    }
    var repsText by remember(set.id) { mutableStateOf(set.reps?.toString().orEmpty()) }
    var rightWeightText by remember(set.id) {
        mutableStateOf(
            set.resolvedRightWeightKg()?.let {
                UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, unit), 1)
            }.orEmpty(),
        )
    }
    var rightRepsText by remember(set.id) {
        mutableStateOf(set.resolvedRightReps()?.toString().orEmpty())
    }
    var timeText by remember(set.id) { mutableStateOf(set.timeSeconds?.toString().orEmpty()) }
    var distanceText by remember(set.id) {
        mutableStateOf(set.distanceMeters?.let { UnitConverter.formatDecimal(it, 2) }.orEmpty())
    }
    var setType by remember(set.id) { mutableStateOf(set.setType) }
    var side by remember(set.id) { mutableStateOf(set.side) }
    var rpe by remember(set.id) { mutableStateOf(set.rpe) }
    var rir by remember(set.id) { mutableStateOf(set.rir) }
    var isCompleted by remember(set.id) { mutableStateOf(set.isCompleted) }
    var notes by remember(set.id) { mutableStateOf(set.notes) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
    ) {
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
                Text(
                    text = stringResource(R.string.ses_detail_edit_set_title, entryWithSets.entry.exerciseNameSnapshot),
                    style = MaterialTheme.typography.titleMedium,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row {
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.tooltip_delete_set),
                        onClick = onDelete,
                    ) {
                        Icon(Icons.Default.Delete, stringResource(R.string.set_details_delete_desc), tint = c.destructive)
                    }
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.common_close),
                        onClick = onDismiss,
                    ) {
                        Icon(Icons.Default.Close, stringResource(R.string.common_close), tint = c.inkSecondary)
                    }
                }
            }

            if (canSplitSides) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.workout_split_lr_switch_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = c.inkPrimary,
                    )
                    Switch(
                        checked = splitSides,
                        onCheckedChange = { enabled ->
                            splitSides = enabled
                            if (enabled) {
                                side = Side.BOTH
                                if (rightWeightText.isBlank()) rightWeightText = weightText
                                if (rightRepsText.isBlank()) rightRepsText = repsText
                            }
                        },
                        colors = forgeSwitchColors(),
                    )
                }
            }

            if (splitSides && canSplitSides) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (kind.allowsOptionalWeight) {
                            OutlinedTextField(
                                value = weightText,
                                onValueChange = { weightText = it },
                                label = { Text(stringResource(R.string.ses_detail_left_weight_unit, unit.symbol)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = forgeFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (kind.tracksRepsOrRounds) {
                            OutlinedTextField(
                                value = repsText,
                                onValueChange = { repsText = it },
                                label = {
                                    Text(
                                        stringResource(
                                            if (kind == ExerciseKind.AMRAP) R.string.metric_rounds else R.string.ses_detail_left_reps,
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (kind.allowsOptionalWeight) {
                            OutlinedTextField(
                                value = rightWeightText,
                                onValueChange = { rightWeightText = it },
                                label = { Text(stringResource(R.string.ses_detail_right_weight_unit, unit.symbol)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = forgeFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (kind.tracksRepsOrRounds) {
                            OutlinedTextField(
                                value = rightRepsText,
                                onValueChange = { rightRepsText = it },
                                label = { Text(stringResource(R.string.ses_detail_right_reps)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = forgeFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (kind.tracksDuration || kind.requiresDistance) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (kind.tracksDuration) {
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
                            if (kind.requiresDistance) {
                                OutlinedTextField(
                                    value = distanceText,
                                    onValueChange = { distanceText = it },
                                    label = { Text(stringResource(R.string.ses_detail_dist_m)) },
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
            } else if (kind == ExerciseKind.WEIGHT_REPS_TIME_DISTANCE) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = weightText,
                            onValueChange = { weightText = it },
                            label = {
                                Text(
                                    stringResource(
                                        when {
                                            kind.isAssisted -> R.string.modality_assistance_label
                                            kind.usesBodyweight -> R.string.ex_edit_added_weight
                                            else -> R.string.ex_edit_weight_unit
                                        },
                                        unit.symbol,
                                    ),
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = repsText,
                            onValueChange = { repsText = it },
                            label = { Text(stringResource(R.string.ex_edit_col_reps)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        OutlinedTextField(
                            value = distanceText,
                            onValueChange = { distanceText = it },
                            label = { Text(stringResource(R.string.ses_detail_dist_m)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (kind.allowsOptionalWeight) {
                        OutlinedTextField(
                            value = weightText,
                            onValueChange = { weightText = it },
                            label = {
                                Text(
                                    stringResource(
                                        when {
                                            kind.isAssisted -> R.string.modality_assistance_label
                                            kind.usesBodyweight -> R.string.ex_edit_added_weight
                                            else -> R.string.ex_edit_weight_unit
                                        },
                                        unit.symbol,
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
                    if (kind.tracksRepsOrRounds) {
                        OutlinedTextField(
                            value = repsText,
                            onValueChange = { repsText = it },
                            label = {
                                Text(
                                    stringResource(
                                        if (kind == ExerciseKind.AMRAP) R.string.metric_rounds else R.string.ex_edit_col_reps,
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
                    if (kind.tracksDuration) {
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
                    if (kind.requiresDistance) {
                        OutlinedTextField(
                            value = distanceText,
                            onValueChange = { distanceText = it },
                            label = { Text(stringResource(R.string.ses_detail_dist_m)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.workout_completed_desc),
                    style = MaterialTheme.typography.titleSmall,
                    color = c.inkPrimary,
                )
                Switch(
                    checked = isCompleted,
                    onCheckedChange = { isCompleted = it },
                    colors = forgeSwitchColors(),
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SetType.entries.forEach { t ->
                    ForgeTonalChip(
                        label = t.localizedLabel(),
                        selected = setType == t,
                        onClick = { setType = t },
                    )
                }
            }

            if (entryWithSets.entry.unilateralSnapshot && !splitSides) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Side.entries.forEach { s ->
                        ForgeTonalChip(
                            label = s.localizedLabel(),
                            selected = side == s,
                            onClick = { side = s },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.set_details_rpe),
                    style = MaterialTheme.typography.labelLarge,
                    color = c.inkSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(6.0, 6.5, 7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0).forEach { v ->
                        val label = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()
                        ForgeTonalChip(
                            label = label,
                            selected = rpe == v,
                            onClick = { rpe = if (rpe == v) null else v },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.set_details_rir),
                    style = MaterialTheme.typography.labelLarge,
                    color = c.inkSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (0..5).forEach { v ->
                        ForgeTonalChip(
                            label = "$v",
                            selected = rir == v,
                            onClick = { rir = if (rir == v) null else v },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.set_details_notes)) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            ForgePrimaryButton(
                text = stringResource(R.string.ses_detail_save_set),
                icon = Icons.Default.Check,
                onClick = {
                    val wKg = if (kind.allowsOptionalWeight) {
                        weightText.trim().replace(',', '.').toDoubleOrNull()
                            ?.let { w -> if (kind.usesBodyweight) w else w.coerceAtLeast(0.0) }
                            ?.let { UnitConverter.displayToKg(it, unit) }
                    } else null
                    val r = if (kind.tracksRepsOrRounds) repsText.trim().toIntOrNull()?.coerceAtLeast(0) else null
                    val rwKg = if (splitSides && canSplitSides && kind.allowsOptionalWeight) {
                        rightWeightText.trim().replace(',', '.').toDoubleOrNull()
                            ?.let { w -> if (kind.usesBodyweight) w else w.coerceAtLeast(0.0) }
                            ?.let { UnitConverter.displayToKg(it, unit) }
                    } else null
                    val rrParsed = if (splitSides && canSplitSides && kind.tracksRepsOrRounds) {
                        rightRepsText.trim().toIntOrNull()?.coerceAtLeast(0)
                    } else null
                    val finalRightReps = if (splitSides && canSplitSides && rwKg == null && rrParsed == null) {
                        0
                    } else {
                        rrParsed
                    }
                    val t = if (kind.tracksDuration) timeText.trim().toIntOrNull()?.coerceAtLeast(0) else null
                    val d = if (kind.requiresDistance) {
                        distanceText.trim().replace(',', '.').toDoubleOrNull()
                    } else null
                    onSave(
                        set.copy(
                            weightKg = wKg,
                            reps = r,
                            rightWeightKg = if (splitSides && canSplitSides) rwKg else null,
                            rightReps = if (splitSides && canSplitSides) finalRightReps else null,
                            timeSeconds = t,
                            distanceMeters = d,
                            setType = setType,
                            side = when {
                                splitSides && canSplitSides -> Side.BOTH
                                entryWithSets.entry.unilateralSnapshot -> side
                                else -> Side.BOTH
                            },
                            rpe = rpe,
                            rir = rir,
                            notes = notes.trim(),
                            completedAt = if (isCompleted) (set.completedAt ?: defaultCompletedAt) else null,
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditSessionInfoDialog(
    initialTitle: String,
    initialStartedAt: Long,
    initialDurationMinutes: Int,
    onSave: (title: String, startedAt: Long, durationMinutes: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val zone = remember { ZoneId.systemDefault() }
    val initialDateTime = remember(initialStartedAt) {
        Instant.ofEpochMilli(initialStartedAt).atZone(zone)
    }
    var title by remember { mutableStateOf(initialTitle) }
    var selectedDate by remember { mutableStateOf(initialDateTime.toLocalDate()) }
    var timeOfDay by remember { mutableStateOf(initialDateTime.toLocalTime()) }
    var durationText by remember { mutableStateOf(initialDurationMinutes.toString()) }
    var showDatePicker by remember { mutableStateOf(false) }

    val dateFormatter = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceSheet,
        title = { Text(stringResource(R.string.ses_detail_edit_info_title), color = c.inkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.ses_detail_title_label)) },
                    placeholder = { Text(stringResource(R.string.common_free_workout)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )

                val selectedEpochMs = selectedDate.atTime(timeOfDay).atZone(zone).toInstant().toEpochMilli()
                com.forge.workout.ui.components.ForgeTooltipBox(
                    tooltip = stringResource(R.string.tooltip_log_past_date_time),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showDatePicker = true }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(stringResource(R.string.ses_detail_date_label), style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = dateFormatter.format(Date(selectedEpochMs)),
                                style = MaterialTheme.typography.bodyLarge,
                                color = c.inkPrimary,
                            )
                        }
                        Icon(Icons.Default.CalendarMonth, null, tint = c.accent)
                    }
                }

                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(stringResource(R.string.log_past_duration_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            val saveText = stringResource(R.string.common_save)
            com.forge.workout.ui.components.ForgeTooltipTextButton(
                tooltip = saveText,
                onClick = {
                    val mins = durationText.toIntOrNull()?.coerceIn(1, 1440) ?: initialDurationMinutes
                    val newStartedAt = selectedDate.atTime(timeOfDay).atZone(zone).toInstant().toEpochMilli()
                    onSave(title, newStartedAt, mins)
                },
            ) {
                Text(saveText, color = c.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            val cancelText = stringResource(R.string.common_cancel)
            com.forge.workout.ui.components.ForgeTooltipTextButton(
                tooltip = cancelText,
                onClick = onDismiss,
            ) {
                Text(cancelText, color = c.inkSecondary)
            }
        },
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                val okText = stringResource(R.string.common_ok)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = okText,
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(okText, color = c.accent)
                }
            },
            dismissButton = {
                val cancelText = stringResource(R.string.common_cancel)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = cancelText,
                    onClick = { showDatePicker = false },
                ) {
                    Text(cancelText, color = c.inkSecondary)
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun OverviewStat(label: String, value: String, modifier: Modifier = Modifier) {
    val c = ForgeThemeTokens.colors
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
        Spacer(Modifier.height(4.dp))
        Text(value, style = ForgeNumericStyles.metricMedium, color = c.inkPrimary, maxLines = 1)
    }
}

fun formatHistoricalSetMetrics(
    set: LoggedSet,
    kind: ExerciseKind,
    settings: AppSettings,
    leftCode: String = "L",
    rightCode: String = "R",
    repsUnit: String = "reps",
    secSuffix: String = "s",
    roundsUnit: String = "rounds",
    assistSuffix: String = "assist",
): String {
    if (set.hasSplitSides || kind == ExerciseKind.AMRAP || kind == ExerciseKind.EMOM || kind == ExerciseKind.TABATA) {
        return formatLoggedSetSummary(
            set = set,
            unit = settings.weightUnit,
            leftCode = leftCode,
            rightCode = rightCode,
            repsUnit = repsUnit,
            secSuffix = secSuffix,
            kind = kind,
            roundsUnit = roundsUnit,
            assistSuffix = assistSuffix,
        ).takeIf { it != "—" }.orEmpty()
    }
    val parts = mutableListOf<String>()
    if (kind.requiresWeight || (kind.allowsOptionalWeight && set.weightKg != null)) {
        set.weightKg?.let { kg ->
            val base = UnitConverter.formatWeight(kg, settings.weightUnit)
            parts += if (kind.isAssisted) "$base $assistSuffix" else base
        }
    }
    if (kind.requiresReps) {
        set.reps?.let { parts += "$it $repsUnit" }
    }
    if (kind.requiresTime) {
        set.timeSeconds?.let { parts += "$it$secSuffix" }
    }
    if (kind.requiresDistance) {
        set.distanceMeters?.let { parts += UnitConverter.formatDistanceMeters(it) }
    }
    return parts.joinToString(" × ")
}
