package com.forge.workout.ui.workout

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.model.formatRange
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeAccentButton
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.KeepScreenOnEffect
import com.forge.workout.ui.exercises.ExercisePickerSheet
import com.forge.workout.ui.i18n.localizeTargetSummary
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.delay
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActiveWorkoutScreen(
    container: AppContainer,
    newlyCreatedExerciseId: String?,
    onConsumedNewExerciseId: () -> Unit,
    onMinimize: () -> Unit,
    onOpenWarmup: () -> Unit,
    onWorkoutFinished: (String) -> Unit,
    onWorkoutDiscarded: () -> Unit,
    onCreateNewExercise: () -> Unit,
) {
    val vm: ActiveWorkoutViewModel = viewModel(factory = ActiveWorkoutViewModel.factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val autoRunnerState by container.autoWorkoutRunner.uiState.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val imeVisible = WindowInsets.isImeVisible
    var showTopMenu by remember { mutableStateOf(false) }
    var showExercisesSheet by remember { mutableStateOf(false) }
    var showAddExercisePicker by remember { mutableStateOf(false) }
    var showSwapPicker by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showEntryNotesDialog by remember { mutableStateOf(false) }
    var showSessionNotesDialog by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var showFinishConfirm by remember { mutableStateOf(false) }
    var pendingRemoveEntry by remember { mutableStateOf<SessionEntryWithSets?>(null) }
    var detailsTargetSetId by remember { mutableStateOf<String?>(null) }
    var plateCalcTargetSetId by remember { mutableStateOf<String?>(null) }
    var pendingCreateMode by rememberSaveable { mutableStateOf<String?>(null) }
    var requestedNotifPermission by remember { mutableStateOf(false) }

    BackHandler(enabled = autoRunnerState.isActive) {
        container.autoWorkoutRunner.stop(clearRest = false)
    }

    LaunchedEffect(vm) {
        vm.autoOpenSetIds.collect { setId ->
            detailsTargetSetId = setId
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    LaunchedEffect(state.restState.isActive, state.settings.notificationsEnabled) {
        if (state.restState.isActive &&
            state.settings.notificationsEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !requestedNotifPermission
        ) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestedNotifPermission = true
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    KeepScreenOnEffect(state.settings.keepScreenOn && state.sessionDetails != null)

    LaunchedEffect(newlyCreatedExerciseId, pendingCreateMode) {
        if (newlyCreatedExerciseId != null) {
            when (val mode = pendingCreateMode) {
                "add" -> vm.addExercisesToSession(listOf(newlyCreatedExerciseId))
                else -> if (mode != null && mode.startsWith("swap:")) {
                    vm.swapExercise(mode.removePrefix("swap:"), newlyCreatedExerciseId)
                }
            }
            pendingCreateMode = null
            onConsumedNewExerciseId()
        }
    }

    val details = state.sessionDetails
    if (state.isLoading) {
        Box(modifier = Modifier.fillMaxSize().background(c.canvas))
        return
    }

    if (details == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(c.canvas)
                .statusBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            ForgeEmptyBlock(
                icon = Icons.Default.Timer,
                title = stringResource(R.string.workout_no_active_title),
                description = stringResource(R.string.workout_no_active_desc),
                primaryActionLabel = stringResource(R.string.common_go_back),
                onPrimaryAction = onMinimize,
            )
        }
        return
    }

    val session = details.session
    val entries = details.entries
    val currentEntryWithSets = state.currentEntry
    val catalogMap = remember(state.catalogExercises) { state.catalogExercises.associateBy { it.id } }
    val activePickerExercises = remember(state.catalogExercises) {
        state.catalogExercises.filterNot { it.isArchived }
    }
    val currentCatalogExercise = currentEntryWithSets?.let { catalogMap[it.entry.exerciseId] }
    val requestFinish = {
        focusManager.clearFocus(force = true)
        val hasZeroCompleted = details.totalCompletedSets == 0
        val hasIncompleteWorking = details.entries.any { e ->
            e.sets.any { it.setType != SetType.WARMUP && !it.isCompleted }
        }
        if (hasZeroCompleted || hasIncompleteWorking) {
            showFinishConfirm = true
        } else {
            vm.finishWorkout(onWorkoutFinished)
        }
    }

    val netElapsedMs = session.netDurationMs(state.nowEpochMs)
    val isPaused = session.status == SessionStatus.PAUSED

    // Main Full-Screen Focus Shell
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas),
    ) {
        // 1. Minimalist Top Bar (Minimize | Tappable Clock | Finish + Menu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onMinimize) {
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.workout_minimize_desc),
                    tint = c.inkPrimary,
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = vm::togglePauseWorkout)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = if (isPaused) stringResource(R.string.workout_resume) else stringResource(R.string.workout_pause),
                        tint = if (isPaused) c.inkMuted else c.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = UnitConverter.formatDurationMs(netElapsedMs),
                        style = ForgeNumericStyles.metricMedium,
                        color = if (isPaused) c.inkSecondary else c.inkPrimary,
                    )
                }
                val emptyWorkoutLabel = stringResource(R.string.common_empty_workout)
                Text(
                    text = if (isPaused) stringResource(R.string.workout_paused_tap_resume) else session.routineNameSnapshot.ifBlank { emptyWorkoutLabel },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isPaused) c.accent else c.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.workout_finish),
                    style = MaterialTheme.typography.labelLarge,
                    color = c.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .clickable { requestFinish() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
                Box {
                    IconButton(onClick = { showTopMenu = true }) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.workout_menu_desc),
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
                            onClick = { showTopMenu = false; showAddExercisePicker = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.workout_exercises_reorder_menu)) },
                            onClick = { showTopMenu = false; showExercisesSheet = true },
                        )
                        if (currentEntryWithSets != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.workout_swap_current_menu)) },
                                leadingIcon = { Icon(Icons.Default.SwapHoriz, null) },
                                onClick = { showTopMenu = false; showSwapPicker = true },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.workout_session_notes_title)) },
                            leadingIcon = { Icon(Icons.Default.EditNote, null) },
                            onClick = { showTopMenu = false; showSessionNotesDialog = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.workout_warmup_timer)) },
                            leadingIcon = { Icon(Icons.Default.Timer, null) },
                            onClick = { showTopMenu = false; onOpenWarmup() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.workout_hands_free_mode)) },
                            leadingIcon = { Icon(Icons.Default.PlayArrow, null) },
                            onClick = {
                                showTopMenu = false
                                container.autoWorkoutRunner.start(state.currentEntryIndex)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.workout_discard_menu), color = c.destructive) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = c.destructive) },
                            onClick = { showTopMenu = false; showDiscardConfirm = true },
                        )
                    }
                }
            }
        }

        // Sleek 2dp Progress Line
        val overallProgress = if (details.totalSets > 0) {
            details.totalCompletedSets.toFloat() / details.totalSets.toFloat()
        } else 0f
        LinearProgressIndicator(
            progress = { overallProgress },
            color = c.accent,
            trackColor = c.surfaceSubtle,
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
        )

        if (session.mesocycleId != null || (state.isAutomaticRoutine && !autoRunnerState.isActive)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (session.mesocycleId != null) {
                    Text(
                        text = stringResource(R.string.workout_block_week_chip, (session.mesoWeekIndex ?: 0) + 1),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.surfaceSubtle)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                if (state.isAutomaticRoutine && !autoRunnerState.isActive) {
                    Text(
                        text = stringResource(R.string.workout_hands_free_launch),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = c.onAccentTint,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.accentTint)
                            .clickable { container.autoWorkoutRunner.start(state.currentEntryIndex) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // 2. Main Focus Stage
        if (entries.isEmpty() || currentEntryWithSets == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                ForgeEmptyBlock(
                    icon = Icons.Default.Add,
                    title = stringResource(R.string.workout_empty_title),
                    description = stringResource(R.string.workout_empty_desc),
                    primaryActionLabel = stringResource(R.string.workout_add_exercise_cta),
                    onPrimaryAction = { showAddExercisePicker = true },
                )
            }
        } else {
            val entry = currentEntryWithSets.entry
            val nextPendingId = currentEntryWithSets.sets.firstOrNull { !it.isCompleted }?.id
            var focusedSetId by remember(entry.id, nextPendingId) {
                mutableStateOf(nextPendingId ?: currentEntryWithSets.sets.lastOrNull()?.id)
            }
            var totalDragX by remember { mutableFloatStateOf(0f) }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(state.currentEntryIndex, entries.size) {
                        detectHorizontalDragGestures(
                            onDragStart = { totalDragX = 0f },
                            onHorizontalDrag = { _, dragAmount -> totalDragX += dragAmount },
                            onDragEnd = {
                                if (abs(totalDragX) > 120f) {
                                    if (totalDragX < 0 && state.currentEntryIndex < entries.lastIndex) {
                                        vm.nextEntry()
                                    } else if (totalDragX > 0 && state.currentEntryIndex > 0) {
                                        vm.previousEntry()
                                    }
                                }
                                totalDragX = 0f
                            },
                        )
                    },
            ) {
                // Exercise Switcher Rail
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = vm::previousEntry,
                        enabled = state.currentEntryIndex > 0,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.workout_prev_exercise_desc),
                            tint = if (state.currentEntryIndex > 0) c.inkPrimary else c.inkMuted,
                        )
                    }

                    Text(
                        text = stringResource(R.string.workout_exercise_of_total, state.currentEntryIndex + 1, entries.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(c.surfaceSubtle)
                            .clickable { showExercisesSheet = true }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )

                    IconButton(
                        onClick = vm::nextEntry,
                        enabled = state.currentEntryIndex < entries.lastIndex,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.workout_next_exercise_desc),
                            tint = if (state.currentEntryIndex < entries.lastIndex) c.inkPrimary else c.inkMuted,
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                ) {
                    // Open Typographic Exercise Header
                    item(key = "header_${entry.id}") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.exerciseNameSnapshot,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = c.inkPrimary,
                                )
                                val unilateralLabel = stringResource(R.string.common_unilateral)
                                val perSideLabel = stringResource(R.string.common_per_side_short)
                                val barPlusLabel = if (!entry.weightIncludesBarSnapshot) {
                                    val bar = entry.barWeightKgSnapshot ?: state.settings.defaultBarbellKg
                                    stringResource(
                                        R.string.common_bar_plus_short,
                                        UnitConverter.formatWeight(bar, state.settings.weightUnit),
                                    )
                                } else null
                                val localizedSummary = localizeTargetSummary(entry.targetSummarySnapshot)
                                val subtitleParts = buildList {
                                    if (localizedSummary.isNotBlank()) add(localizedSummary)
                                    if (entry.unilateralSnapshot) add(unilateralLabel)
                                    if (entry.weightCountModeSnapshot == WeightCountMode.PER_SIDE) add(perSideLabel)
                                    if (barPlusLabel != null) add(barPlusLabel)
                                }
                                if (subtitleParts.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = subtitleParts.joinToString(" · "),
                                        style = ForgeNumericStyles.metricSmall,
                                        color = c.inkSecondary,
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { showInfoSheet = true },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Info,
                                        contentDescription = stringResource(R.string.workout_exercise_info_desc),
                                        tint = c.inkSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { showEntryNotesDialog = true },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Default.EditNote,
                                        contentDescription = stringResource(R.string.workout_exercise_notes_desc),
                                        tint = if (entry.notes.isNotBlank()) c.accent else c.inkSecondary,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { showSwapPicker = true },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Default.SwapHoriz,
                                        contentDescription = stringResource(R.string.workout_swap_exercise_desc),
                                        tint = c.inkSecondary,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }

                        if (entry.notes.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = entry.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }

                    // Streamlined Sets: Single Focused Set Well + Compact Hairline Rows
                    itemsIndexed(
                        items = currentEntryWithSets.sets,
                        key = { _, s -> s.id },
                    ) { idx, set ->
                        val meta = vm.setMetaFor(currentEntryWithSets, set, idx)
                        val isFocusedSet = set.id == focusedSetId ||
                            (focusedSetId == null && idx == 0)

                        if (isFocusedSet) {
                            val showPlateCalc = entry.exerciseKindSnapshot.allowsOptionalWeight &&
                                !entry.exerciseKindSnapshot.usesBodyweight &&
                                (currentCatalogExercise?.equipment?.any { it.usesBar } == true ||
                                    (entry.barWeightKgSnapshot ?: 0.0) > 0.0)
                            val allowNegWeight = entry.exerciseKindSnapshot.usesBodyweight
                            FocusedSetWell(
                                set = set,
                                setIndex = idx,
                                kind = entry.exerciseKindSnapshot,
                                isUnilateral = entry.unilateralSnapshot,
                                unit = state.settings.weightUnit,
                                meta = meta,
                                showPlateCalculator = showPlateCalc,
                                onOpenPlateCalculator = { plateCalcTargetSetId = set.id },
                                onStepWeight = { dir -> vm.stepWeight(set.id, allowNegWeight, dir) },
                                onWeightCommit = { raw ->
                                    val trimmed = raw.trim()
                                    if (trimmed.isEmpty()) {
                                        vm.patchSet(set.id) { current -> current.copy(weightKg = null) }
                                    } else {
                                        val v = trimmed.replace(',', '.').toDoubleOrNull()
                                        if (v != null) {
                                            val clampedDisplay = if (allowNegWeight) v else v.coerceAtLeast(0.0)
                                            val kg = UnitConverter.displayToKg(clampedDisplay, state.settings.weightUnit)
                                            vm.patchSet(set.id) { current -> current.copy(weightKg = kg) }
                                        }
                                    }
                                },
                                onStepReps = { dir -> vm.stepReps(set.id, dir) },
                                onRepsCommit = { raw ->
                                    val trimmed = raw.trim()
                                    if (trimmed.isEmpty()) {
                                        vm.patchSet(set.id) { current -> current.copy(reps = null) }
                                    } else {
                                        val r = trimmed.toIntOrNull()?.coerceAtLeast(0)
                                        if (r != null) {
                                            vm.patchSet(set.id) { current -> current.copy(reps = r) }
                                        }
                                    }
                                },
                                onStepTime = { deltaSec -> vm.stepTime(set.id, deltaSec) },
                                onTimeCommit = { raw ->
                                    val trimmed = raw.trim()
                                    if (trimmed.isEmpty()) {
                                        vm.patchSet(set.id) { current -> current.copy(timeSeconds = null) }
                                    } else {
                                        val t = trimmed.toIntOrNull()?.coerceAtLeast(0)
                                        if (t != null) {
                                            vm.patchSet(set.id) { current -> current.copy(timeSeconds = t) }
                                        }
                                    }
                                },
                                onDistCommit = { raw ->
                                    val trimmed = raw.trim()
                                    if (trimmed.isEmpty()) {
                                        vm.patchSet(set.id) { current -> current.copy(distanceMeters = null) }
                                    } else {
                                        val d = trimmed.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0)
                                        if (d != null) {
                                            vm.patchSet(set.id) { current -> current.copy(distanceMeters = d) }
                                        }
                                    }
                                },
                                onToggleComplete = {
                                    focusManager.clearFocus(force = true)
                                    vm.toggleSetCompletion(currentEntryWithSets, set)
                                },
                                onOpenDetails = { detailsTargetSetId = set.id },
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        } else {
                            CompactSetRow(
                                set = set,
                                setIndex = idx,
                                kind = entry.exerciseKindSnapshot,
                                isUnilateral = entry.unilateralSnapshot,
                                unit = state.settings.weightUnit,
                                meta = meta,
                                onSelect = { focusedSetId = set.id },
                                onToggleComplete = {
                                    focusManager.clearFocus(force = true)
                                    vm.toggleSetCompletion(currentEntryWithSets, set)
                                },
                                onOpenDetails = { detailsTargetSetId = set.id },
                            )
                            if (idx < currentEntryWithSets.sets.lastIndex &&
                                currentEntryWithSets.sets.getOrNull(idx + 1)?.id != focusedSetId
                            ) {
                                ForgeHairline()
                            }
                        }
                    }

                    // Quiet + Add Set row
                    item(key = "add_set_${entry.id}") {
                        ForgeHairline()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { vm.addSet(entry.id) }
                                .padding(vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.workout_add_set),
                                style = MaterialTheme.typography.titleSmall,
                                color = c.accent,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }

        // 3. Docked Rest Timer + Sticky Bottom Thumb Action Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.canvas)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            if (state.restState.isActive) {
                DockedRestTimerPanel(
                    restState = state.restState,
                    nowEpochMs = state.nowEpochMs,
                    isCollapsed = state.isRestCollapsed || imeVisible,
                    onToggleCollapsed = vm::setRestCollapsed,
                    onPause = vm::pauseRest,
                    onResume = vm::resumeRest,
                    onAdjustSeconds = vm::adjustRest,
                    onSkip = vm::skipRest,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            if (currentEntryWithSets != null) {
                val nextPending = currentEntryWithSets.sets.firstOrNull { !it.isCompleted }
                val isLastExercise = state.currentEntryIndex >= entries.lastIndex

                ForgeHairline()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(c.surfaceSubtle)
                            .clickable { vm.startManualRest(currentEntryWithSets) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = stringResource(R.string.workout_start_rest_desc),
                            tint = c.accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    val ctaText = when {
                        nextPending != null -> {
                            val useHalf = currentEntryWithSets.entry.unilateralSnapshot &&
                                state.settings.unilateralHalfSets
                            when {
                                useHalf && nextPending.isHalfCompleted ->
                                    stringResource(R.string.workout_complete_2nd_side, nextPending.position + 1)
                                useHalf ->
                                    stringResource(R.string.workout_complete_1st_side, nextPending.position + 1)
                                else ->
                                    stringResource(R.string.workout_complete_set_n, nextPending.position + 1)
                            }
                        }
                        !isLastExercise -> stringResource(R.string.workout_next_exercise_cta)
                        else -> stringResource(R.string.workout_finish_cta)
                    }

                    ForgeAccentButton(
                        text = ctaText,
                        icon = if (nextPending != null || isLastExercise) Icons.Default.Check else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        onClick = {
                            when {
                                nextPending != null -> {
                                    focusManager.clearFocus(force = true)
                                    vm.toggleSetCompletion(currentEntryWithSets, nextPending)
                                }
                                !isLastExercise -> vm.nextEntry()
                                else -> requestFinish()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    // Sheets & Dialogs
    if (showExercisesSheet && currentEntryWithSets != null) {
        WorkoutExercisesSheet(
            entries = entries,
            currentIndex = state.currentEntryIndex,
            onSelectExercise = vm::selectEntry,
            onMoveExercise = vm::reorderEntry,
            onRemoveExercise = { targetId ->
                val targetEntry = entries.firstOrNull { it.entry.id == targetId }
                if (targetEntry != null && targetEntry.sets.any { it.isCompleted || it.isHalfCompleted }) {
                    pendingRemoveEntry = targetEntry
                } else {
                    vm.removeEntry(targetId)
                }
            },
            onAddExercise = { showAddExercisePicker = true },
            onDismiss = { showExercisesSheet = false },
        )
    }

    if (showAddExercisePicker) {
        ExercisePickerSheet(
            title = stringResource(R.string.workout_add_exercise_cta),
            exercises = activePickerExercises,
            multiSelect = true,
            onConfirmSelection = { chosen ->
                vm.addExercisesToSession(chosen.map { it.id })
                showAddExercisePicker = false
            },
            onCreateNewExercise = {
                pendingCreateMode = "add"
                showAddExercisePicker = false
                onCreateNewExercise()
            },
            onDismiss = { showAddExercisePicker = false },
        )
    }

    if (showSwapPicker && currentEntryWithSets != null) {
        val suggested = currentCatalogExercise?.alternativeIds?.toSet() ?: emptySet()
        val candidates = activePickerExercises.filterNot { it.id == currentEntryWithSets.entry.exerciseId }
        ExercisePickerSheet(
            title = stringResource(R.string.workout_swap_exercise_title),
            exercises = candidates,
            multiSelect = false,
            suggestedIds = suggested,
            onConfirmSelection = { chosen ->
                val replacement = chosen.firstOrNull()
                if (replacement != null) {
                    vm.swapExercise(currentEntryWithSets.entry.id, replacement.id)
                }
                showSwapPicker = false
            },
            onCreateNewExercise = {
                pendingCreateMode = "swap:${currentEntryWithSets.entry.id}"
                showSwapPicker = false
                onCreateNewExercise()
            },
            onDismiss = { showSwapPicker = false },
        )
    }

    if (showInfoSheet && currentEntryWithSets != null) {
        val altExercises = currentCatalogExercise?.alternativeIds
            ?.mapNotNull { catalogMap[it] }
            .orEmpty()
        ExerciseInfoSheet(
            exercise = currentCatalogExercise,
            entry = currentEntryWithSets,
            alternatives = altExercises,
            imageFileProvider = container.imageStorageManager::fileFor,
            onDismiss = { showInfoSheet = false },
        )
    }

    val calcSet = plateCalcTargetSetId?.let { targetId ->
        currentEntryWithSets?.sets?.firstOrNull { it.id == targetId }
    }
    if (calcSet != null && currentEntryWithSets != null) {
        val barKg = currentCatalogExercise?.customBarWeightKg
            ?: currentEntryWithSets.entry.barWeightKgSnapshot?.takeIf { it > 0.0 }
            ?: state.settings.defaultBarbellKg
        val sideMult = if (currentEntryWithSets.entry.weightCountModeSnapshot == WeightCountMode.PER_SIDE) 2.0 else 1.0
        val barOffset = if (!currentEntryWithSets.entry.weightIncludesBarSnapshot) barKg else 0.0
        val baseRaw = calcSet.weightKg ?: currentCatalogExercise?.defaultWeightKg ?: 0.0
        val initialTotalKg = (baseRaw * sideMult + barOffset).coerceAtLeast(barKg)
        PlateCalculatorSheet(
            initialTargetKg = initialTotalKg,
            defaultBarKg = barKg,
            settings = state.settings,
            onApplyWeightKg = { achievedTotalKg ->
                val rawWeightKg = ((achievedTotalKg - barOffset) / sideMult).coerceAtLeast(0.0)
                vm.patchSet(calcSet.id) { current -> current.copy(weightKg = rawWeightKg) }
            },
            onDismiss = { plateCalcTargetSetId = null },
        )
    }

    if (showEntryNotesDialog && currentEntryWithSets != null) {
        NotesEditDialog(
            title = stringResource(R.string.workout_ex_notes_title),
            initialNotes = currentEntryWithSets.entry.notes,
            placeholder = stringResource(R.string.workout_ex_notes_hint),
            onSave = { notes ->
                vm.updateEntryNotes(currentEntryWithSets.entry.id, notes)
                showEntryNotesDialog = false
            },
            onDismiss = { showEntryNotesDialog = false },
        )
    }

    if (showSessionNotesDialog) {
        NotesEditDialog(
            title = stringResource(R.string.workout_session_notes_title),
            initialNotes = session.notes,
            placeholder = stringResource(R.string.workout_session_notes_hint),
            onSave = { notes ->
                vm.updateSessionNotes(notes)
                showSessionNotesDialog = false
            },
            onDismiss = { showSessionNotesDialog = false },
        )
    }

    if (autoRunnerState.isActive) {
        HandsFreeOverlay(
            state = autoRunnerState,
            onTogglePause = container.autoWorkoutRunner::togglePause,
            onSkipPhase = container.autoWorkoutRunner::skipPhase,
            onPrevSet = { container.autoWorkoutRunner.jumpRelative(-1) },
            onNextSet = { container.autoWorkoutRunner.jumpRelative(1) },
            onExit = { container.autoWorkoutRunner.stop(clearRest = false) },
            onFinishWorkout = {
                container.autoWorkoutRunner.stop(clearRest = false)
                vm.finishWorkout(onWorkoutFinished)
            },
        )
    }

    val targetSetIndex = currentEntryWithSets?.sets?.indexOfFirst { it.id == detailsTargetSetId } ?: -1
    val targetSet = currentEntryWithSets?.sets?.getOrNull(targetSetIndex)
    if (currentEntryWithSets != null && targetSet != null && targetSetIndex >= 0) {
        val defaultRest = currentEntryWithSets.entry.defaultRestSecondsSnapshot
            ?: state.settings.defaultRestSeconds
        SetDetailsSheet(
            set = targetSet,
            setIndex = targetSetIndex,
            totalSets = currentEntryWithSets.sets.size,
            isUnilateral = currentEntryWithSets.entry.unilateralSnapshot,
            defaultRestSeconds = defaultRest,
            onSave = { sType, sSide, sRpe, sRir, sRest, sNotes ->
                vm.patchSet(targetSet.id) { fresh ->
                    fresh.copy(
                        setType = sType,
                        side = sSide,
                        rpe = sRpe,
                        rir = sRir,
                        restOverrideSeconds = sRest,
                        notes = sNotes,
                    )
                }
                detailsTargetSetId = null
            },
            onClearHalfSet = {
                vm.clearSetCompletion(targetSet.id)
                detailsTargetSetId = null
            },
            onMoveUp = if (targetSetIndex > 0) {
                {
                    vm.reorderSet(currentEntryWithSets.entry.id, targetSetIndex, targetSetIndex - 1)
                    detailsTargetSetId = null
                }
            } else null,
            onMoveDown = if (targetSetIndex < currentEntryWithSets.sets.lastIndex) {
                {
                    vm.reorderSet(currentEntryWithSets.entry.id, targetSetIndex, targetSetIndex + 1)
                    detailsTargetSetId = null
                }
            } else null,
            onDelete = if (currentEntryWithSets.sets.size > 1) {
                {
                    vm.removeSet(currentEntryWithSets.entry.id, targetSet.id)
                    detailsTargetSetId = null
                }
            } else null,
            onDismiss = { detailsTargetSetId = null },
        )
    }

    val removeTarget = pendingRemoveEntry
    if (removeTarget != null) {
        val done = removeTarget.sets.count { it.isCompleted || it.isHalfCompleted }
        ForgeConfirmDialog(
            title = stringResource(R.string.workout_remove_ex_title),
            message = stringResource(
                R.string.workout_remove_ex_done_msg,
                "\"${removeTarget.entry.exerciseNameSnapshot}\"",
                done,
            ),
            confirmLabel = stringResource(R.string.common_remove),
            isDestructive = true,
            onConfirm = {
                val id = removeTarget.entry.id
                pendingRemoveEntry = null
                vm.removeEntry(id)
            },
            onDismiss = { pendingRemoveEntry = null },
        )
    }

    if (showFinishConfirm) {
        val done = details.totalCompletedSets
        val total = details.totalSets
        val msg = if (done == 0) {
            stringResource(R.string.workout_finish_empty_msg)
        } else {
            stringResource(R.string.workout_finish_incomplete_msg, done, total)
        }
        ForgeConfirmDialog(
            title = if (done == 0) stringResource(R.string.workout_finish_empty_title) else stringResource(R.string.workout_finish_incomplete_title),
            message = msg,
            confirmLabel = if (done == 0) stringResource(R.string.workout_save_anyway) else stringResource(R.string.workout_finish_cta),
            dismissLabel = stringResource(R.string.workout_keep_training),
            isDestructive = false,
            onConfirm = {
                showFinishConfirm = false
                vm.finishWorkout(onWorkoutFinished)
            },
            onDismiss = { showFinishConfirm = false },
        )
    }

    if (showDiscardConfirm) {
        ForgeConfirmDialog(
            title = stringResource(R.string.workout_discard_title),
            message = stringResource(R.string.workout_discard_active_msg),
            confirmLabel = stringResource(R.string.workout_discard_short),
            isDestructive = true,
            onConfirm = {
                showDiscardConfirm = false
                vm.discardWorkout(onWorkoutDiscarded)
            },
            onDismiss = { showDiscardConfirm = false },
        )
    }
}

@Composable
private fun FocusedSetWell(
    set: LoggedSet,
    setIndex: Int,
    kind: ExerciseKind,
    isUnilateral: Boolean,
    unit: WeightUnit,
    meta: SetRowUiMeta,
    showPlateCalculator: Boolean,
    onOpenPlateCalculator: () -> Unit,
    onStepWeight: (Int) -> Unit,
    onWeightCommit: (String) -> Unit,
    onStepReps: (Int) -> Unit,
    onRepsCommit: (String) -> Unit,
    onStepTime: (Int) -> Unit,
    onTimeCommit: (String) -> Unit,
    onDistCommit: (String) -> Unit,
    onToggleComplete: () -> Unit,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    var setTimerRunning by remember(set.id) { mutableStateOf(false) }
    var setTimerStartMs by remember(set.id) { mutableLongStateOf(0L) }
    var setTimerElapsedSec by remember(set.id) { mutableIntStateOf(0) }

    LaunchedEffect(setTimerRunning, set.id) {
        if (setTimerRunning) {
            while (true) {
                setTimerElapsedSec = ((System.currentTimeMillis() - setTimerStartMs) / 1000L)
                    .toInt()
                    .coerceAtLeast(0)
                delay(250L)
            }
        }
    }

    ForgeSurface(
        modifier = modifier.fillMaxWidth(),
        containerColor = c.surfaceSubtle,
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val label = if (set.setType == SetType.WORKING) {
                    stringResource(R.string.ex_edit_set_n, setIndex + 1)
                } else {
                    stringResource(R.string.workout_set_n_type, setIndex + 1, set.setType.localizedLabel())
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (set.isCompleted) c.accent else c.inkPrimary,
                )
                if (isUnilateral && set.side != Side.BOTH) {
                    Text(
                        text = set.side.localizedLabel(),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.inkSecondary,
                    )
                }
                if (meta.isLivePr) {
                    Text(
                        text = "PR",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.accent,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showPlateCalculator) {
                    IconButton(
                        onClick = onOpenPlateCalculator,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Default.FitnessCenter,
                            contentDescription = stringResource(R.string.workout_plate_calc_desc),
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onOpenDetails,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.Default.MoreHoriz,
                        contentDescription = stringResource(R.string.workout_set_options_desc),
                        tint = c.inkSecondary,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                set.isCompleted -> c.accent
                                set.isHalfCompleted -> c.accentTint
                                else -> c.surfaceSheet
                            }
                        )
                        .clickable(onClick = onToggleComplete),
                    contentAlignment = Alignment.Center,
                ) {
                    if (set.isHalfCompleted) {
                        Text("½", style = MaterialTheme.typography.titleSmall, color = c.accent)
                    } else {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = if (set.isCompleted) stringResource(R.string.workout_completed_desc) else stringResource(R.string.workout_complete_set_desc),
                            tint = if (set.isCompleted) c.onAccent else c.inkMuted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Previous / Goal Micro Hint
        val prevSummary = meta.previousSet?.let { prev ->
            buildList {
                prev.weightKg?.let { add(UnitConverter.formatWeight(it, unit)) }
                prev.reps?.let { add("$it") }
                prev.timeSeconds?.let { add("${it}s") }
                prev.distanceMeters?.let { add(UnitConverter.formatDistanceMeters(it)) }
            }.joinToString(" × ")
        }.orEmpty()
        val prevHint = if (prevSummary.isNotEmpty()) stringResource(R.string.workout_prev_prefix, prevSummary) else null

        val tgtReps = formatRange(set.targetReps, set.targetRepsMax)
        val tgtRepsLabel = if (tgtReps.isNotEmpty()) stringResource(R.string.common_reps_value, tgtReps) else null
        val tgtRir = formatRange(set.targetRir, set.targetRirMax)
        val tgtRirLabel = if (tgtRir.isNotEmpty()) stringResource(R.string.common_rir_value, tgtRir) else null
        val tgtParts = buildList {
            if (kind.allowsOptionalWeight && set.targetWeightKg != null) {
                add(UnitConverter.formatWeight(set.targetWeightKg, unit))
            }
            if (tgtRepsLabel != null) add(tgtRepsLabel)
            set.targetTimeSeconds?.let { add("${it}s") }
            set.targetDistanceMeters?.let { add(UnitConverter.formatDistanceMeters(it)) }
            if (tgtRirLabel != null) add(tgtRirLabel)
        }
        val goalHint = if (tgtParts.isNotEmpty()) stringResource(R.string.workout_goal_prefix, tgtParts.joinToString(" · ")) else null
        val rpeHint = set.rpe?.let { stringResource(R.string.common_rpe_value, "$it") }
        val rirHint = set.rir?.let { stringResource(R.string.common_rir_value, "$it") }

        val hints = buildList {
            if (prevHint != null) add(prevHint)
            if (goalHint != null) add(goalHint)
            if (rpeHint != null) add(rpeHint)
            if (rirHint != null) add(rirHint)
            if (set.notes.isNotBlank()) add("\"${set.notes}\"")
        }
        if (hints.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = hints.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = c.inkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(14.dp))

        // Inputs tailored cleanly to ExerciseKind
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (kind.allowsOptionalWeight) {
                val wLabel = when {
                    kind.usesBodyweight -> stringResource(R.string.workout_set_added_header, unit.symbol.uppercase())
                    else -> stringResource(R.string.workout_set_weight_header, unit.symbol.uppercase())
                }
                val externalW = set.weightKg?.let {
                    UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, unit), 1)
                }.orEmpty()
                ActiveNumericField(
                    label = wLabel,
                    externalText = externalW,
                    keyboardType = KeyboardType.Decimal,
                    showSteppers = true,
                    onStep = onStepWeight,
                    onTextCommitted = onWeightCommit,
                )
            }

            if (kind.requiresReps) {
                ActiveNumericField(
                    label = stringResource(R.string.workout_set_reps_header),
                    externalText = set.reps?.toString().orEmpty(),
                    keyboardType = KeyboardType.Number,
                    showSteppers = true,
                    onStep = onStepReps,
                    onTextCommitted = onRepsCommit,
                )
            }

            if (kind.requiresTime) {
                ActiveNumericField(
                    label = stringResource(R.string.workout_set_time_header),
                    externalText = set.timeSeconds?.toString().orEmpty(),
                    keyboardType = KeyboardType.Number,
                    showSteppers = true,
                    onStep = { dir -> onStepTime(dir * 5) },
                    onTextCommitted = onTimeCommit,
                )

                ForgeTonalButton(
                    text = if (setTimerRunning) {
                        stringResource(R.string.workout_stop_use_timer, UnitConverter.formatCountdownSeconds(setTimerElapsedSec))
                    } else {
                        stringResource(R.string.workout_start_set_timer)
                    },
                    icon = if (setTimerRunning) Icons.Default.Stop else Icons.Default.Timer,
                    containerColor = if (setTimerRunning) c.accentTint else c.surfaceSheet,
                    contentColor = if (setTimerRunning) c.accent else c.inkPrimary,
                    onClick = {
                        if (setTimerRunning) {
                            setTimerRunning = false
                            onTimeCommit(setTimerElapsedSec.coerceAtLeast(1).toString())
                        } else {
                            setTimerStartMs = System.currentTimeMillis()
                            setTimerElapsedSec = 0
                            setTimerRunning = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (kind.requiresDistance) {
                ActiveNumericField(
                    label = stringResource(R.string.workout_set_distance_header),
                    externalText = set.distanceMeters?.let { UnitConverter.formatDecimal(it, 2) }.orEmpty(),
                    keyboardType = KeyboardType.Decimal,
                    showSteppers = false,
                    onStep = {},
                    onTextCommitted = onDistCommit,
                )
            }
        }
    }
}

@Composable
private fun CompactSetRow(
    set: LoggedSet,
    setIndex: Int,
    kind: ExerciseKind,
    isUnilateral: Boolean,
    unit: WeightUnit,
    meta: SetRowUiMeta,
    onSelect: () -> Unit,
    onToggleComplete: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val repsText = if (kind.requiresReps && set.reps != null) stringResource(R.string.common_reps_int, set.reps) else null
    val tapToLogText = stringResource(R.string.workout_tap_to_log)
    val metricParts = buildList {
        if (kind.allowsOptionalWeight && set.weightKg != null) {
            add(UnitConverter.formatWeight(set.weightKg, unit))
        }
        if (repsText != null) {
            add(repsText)
        }
        if (kind.requiresTime && set.timeSeconds != null) {
            add("${set.timeSeconds}s")
        }
        if (kind.requiresDistance && set.distanceMeters != null) {
            add(UnitConverter.formatDistanceMeters(set.distanceMeters))
        }
    }.joinToString(" × ").ifEmpty { tapToLogText }

    val nonWorkingTypeLabel = if (set.setType != SetType.WORKING) set.setType.localizedLabel() else null
    val rpeLabel = set.rpe?.let { stringResource(R.string.common_rpe_value, "$it") }
    val rirLabel = set.rir?.let { stringResource(R.string.common_rir_value, "$it") }
    val subParts = buildList {
        if (nonWorkingTypeLabel != null) add(nonWorkingTypeLabel)
        if (isUnilateral && set.side != Side.BOTH) add(set.side.shortCode)
        if (rpeLabel != null) add(rpeLabel)
        if (rirLabel != null) add(rirLabel)
        if (set.notes.isNotBlank()) add("\"${set.notes}\"")
    }.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (set.setType == SetType.WORKING) "${setIndex + 1}" else set.setType.shortCode,
                style = ForgeNumericStyles.metricMedium,
                color = if (set.isCompleted) c.accent else c.inkMuted,
                modifier = Modifier.width(28.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = metricParts,
                        style = ForgeNumericStyles.metricMedium,
                        color = if (set.isCompleted) c.inkPrimary else c.inkSecondary,
                    )
                    if (meta.isLivePr) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "PR",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = c.accent,
                        )
                    }
                }
                if (subParts.isNotEmpty()) {
                    Text(
                        text = subParts,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onOpenDetails,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.MoreHoriz,
                    contentDescription = stringResource(R.string.workout_set_options_desc),
                    tint = c.inkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (set.isCompleted) c.accent else c.canvas)
                    .then(
                        if (!set.isCompleted) {
                            Modifier.border(1.dp, c.hairline, CircleShape)
                        } else Modifier
                    )
                    .clickable(onClick = onToggleComplete),
                contentAlignment = Alignment.Center,
            ) {
                if (set.isCompleted) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = stringResource(R.string.workout_completed_desc),
                        tint = c.onAccent,
                        modifier = Modifier.size(16.dp),
                    )
                } else if (set.isHalfCompleted) {
                    Text("½", style = MaterialTheme.typography.labelSmall, color = c.accent)
                }
            }
        }
    }
}

@Composable
private fun ActiveNumericField(
    label: String,
    externalText: String,
    keyboardType: KeyboardType,
    showSteppers: Boolean,
    onStep: (Int) -> Unit,
    onTextCommitted: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    val focusManager = LocalFocusManager.current
    var localText by remember { mutableStateOf(externalText) }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(externalText, isFocused) {
        if (!isFocused && localText != externalText) {
            localText = externalText
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.inkMuted,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showSteppers) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(c.surfaceSheet)
                        .clickable {
                            isFocused = false
                            focusManager.clearFocus(force = true)
                            onStep(-1)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Remove,
                        contentDescription = stringResource(R.string.common_decrease_param, label),
                        tint = c.inkPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            val inputDesc = stringResource(R.string.workout_input_desc, label)
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                color = c.surfaceSheet,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp),
                ) {
                    BasicTextField(
                        value = localText,
                        onValueChange = { next ->
                            localText = next
                            onTextCommitted(next)
                        },
                        singleLine = true,
                        cursorBrush = SolidColor(c.accent),
                        textStyle = ForgeNumericStyles.setInputHero.copy(
                            color = c.inkPrimary,
                            textAlign = TextAlign.Center,
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = keyboardType,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { focusManager.clearFocus(force = true) },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = inputDesc }
                            .onFocusChanged { focusState ->
                                val wasFocused = isFocused
                                isFocused = focusState.isFocused
                                if (wasFocused && !focusState.isFocused) {
                                    if (localText != externalText) {
                                        onTextCommitted(localText)
                                    }
                                }
                            },
                    )
                    if (localText.isEmpty()) {
                        Text(
                            text = "—",
                            style = ForgeNumericStyles.setInputHero,
                            color = c.inkMuted,
                        )
                    }
                }
            }

            if (showSteppers) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(c.surfaceSheet)
                        .clickable {
                            isFocused = false
                            focusManager.clearFocus(force = true)
                            onStep(1)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(R.string.common_increase_param, label),
                        tint = c.inkPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
