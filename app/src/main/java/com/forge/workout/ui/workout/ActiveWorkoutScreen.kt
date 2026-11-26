package com.forge.workout.ui.workout

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeAccentButton
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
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
    val guideSeen by vm.workoutGuideSeen.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val imeVisible = WindowInsets.isImeVisible
    var showTopMenu by remember { mutableStateOf(false) }
    var showExercisesSheet by remember { mutableStateOf(false) }
    var showAddExercisePicker by remember { mutableStateOf(false) }
    var showSwapPicker by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showGuideSheet by remember { mutableStateOf(false) }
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
    val unit = state.settings.weightUnit

    // The highlighted ("focused") set is always the one the bottom button acts on.
    val nextPendingId = currentEntryWithSets?.sets?.firstOrNull { !it.isCompleted }?.id
    var focusedSetId by remember(currentEntryWithSets?.entry?.id, nextPendingId) {
        mutableStateOf(nextPendingId ?: currentEntryWithSets?.sets?.lastOrNull()?.id)
    }
    val focusedSet = currentEntryWithSets?.sets?.firstOrNull { it.id == focusedSetId }
    val actionSet = focusedSet?.takeIf { !it.isCompleted }
        ?: currentEntryWithSets?.sets?.firstOrNull { !it.isCompleted }
    val nextEntry = entries.getOrNull(state.currentEntryIndex + 1)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas),
    ) {
        // 1. Minimal single-line top bar: minimize · geometrically centered clock · Finish · single menu
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 2.dp)
                .heightIn(min = 48.dp),
        ) {
            IconButton(
                onClick = onMinimize,
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.workout_minimize_desc),
                    tint = c.inkPrimary,
                )
            }

            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isPaused) {
                    Icon(
                        Icons.Default.Pause,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = UnitConverter.formatDurationMs(netElapsedMs),
                    style = ForgeNumericStyles.metricMedium,
                    color = if (isPaused) c.accent else c.inkSecondary,
                    maxLines = 1,
                )
            }

            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .clickable(role = Role.Button) { requestFinish() }
                        .heightIn(min = 40.dp)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.workout_finish),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = c.inkPrimary,
                    )
                }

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
                        if (currentEntryWithSets != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.workout_all_exercises)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, null) },
                                onClick = { showTopMenu = false; showExercisesSheet = true },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.workout_info_menu)) },
                                leadingIcon = { Icon(Icons.Default.Info, null) },
                                onClick = { showTopMenu = false; showInfoSheet = true },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.workout_ex_notes_title)) },
                                leadingIcon = { Icon(Icons.Default.EditNote, null) },
                                onClick = { showTopMenu = false; showEntryNotesDialog = true },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.workout_swap_exercise_title)) },
                                leadingIcon = { Icon(Icons.Default.SwapHoriz, null) },
                                onClick = { showTopMenu = false; showSwapPicker = true },
                            )
                            if (entries.size > 1) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.rt_builder_remove_exercise), color = c.destructive) },
                                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = c.destructive) },
                                    onClick = {
                                        showTopMenu = false
                                        if (currentEntryWithSets.sets.any { it.isCompleted || it.isHalfCompleted }) {
                                            pendingRemoveEntry = currentEntryWithSets
                                        } else {
                                            vm.removeEntry(currentEntryWithSets.entry.id)
                                        }
                                    },
                                )
                            }
                            HorizontalDivider(color = c.hairline)
                        }
                        DropdownMenuItem(
                            text = { Text(if (isPaused) stringResource(R.string.workout_resume) else stringResource(R.string.workout_pause)) },
                            leadingIcon = { Icon(if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause, null) },
                            onClick = { showTopMenu = false; vm.togglePauseWorkout() },
                        )
                        if (currentEntryWithSets != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.workout_start_rest_desc)) },
                                leadingIcon = { Icon(Icons.Default.Timer, null) },
                                onClick = { showTopMenu = false; vm.startManualRest(currentEntryWithSets) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.workout_add_exercise_cta)) },
                            leadingIcon = { Icon(Icons.Default.Add, null) },
                            onClick = { showTopMenu = false; showAddExercisePicker = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.workout_session_notes_title)) },
                            leadingIcon = { Icon(Icons.Default.EditNote, null) },
                            onClick = { showTopMenu = false; showSessionNotesDialog = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.workout_warmup_timer)) },
                            leadingIcon = { Icon(Icons.Default.SelfImprovement, null) },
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
                            text = { Text(stringResource(R.string.workout_guide_menu)) },
                            leadingIcon = { Icon(Icons.Default.Lightbulb, null) },
                            onClick = { showTopMenu = false; showGuideSheet = true },
                        )
                        HorizontalDivider(color = c.hairline)
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.workout_discard_menu), color = c.destructive) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = c.destructive) },
                            onClick = { showTopMenu = false; showDiscardConfirm = true },
                        )
                    }
                }
            }
        }

        // 2. One segment per exercise: filled = sets done, brighter track = current exercise
        if (entries.isNotEmpty()) {
            ExerciseProgressStrip(
                entries = entries,
                currentIndex = state.currentEntryIndex,
                onClick = { showExercisesSheet = true },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        if (isPaused) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.accentTint)
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Pause, contentDescription = null, tint = c.onAccentTint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.workout_paused_banner),
                    style = MaterialTheme.typography.labelLarge,
                    color = c.onAccentTint,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = vm::togglePauseWorkout) {
                    Text(
                        text = stringResource(R.string.common_resume),
                        color = c.onAccentTint,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (session.mesocycleId != null || (state.isAutomaticRoutine && !autoRunnerState.isActive)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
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
                            .padding(horizontal = 10.dp, vertical = 6.dp),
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
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // 3. Main stage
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
            var totalDragX by remember { mutableFloatStateOf(0f) }

            BoxWithConstraints(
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
                val viewportHeight = maxHeight
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = viewportHeight)
                            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Top block: optional tip + 2-line exercise header + horizontal set strip
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (guideSeen == false && details.totalCompletedSets == 0) {
                                WorkoutTipCard(
                                    onDismiss = vm::markWorkoutGuideSeen,
                                    onOpenGuide = { showGuideSheet = true },
                                    modifier = Modifier.padding(bottom = 14.dp),
                                )
                            }

                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = entry.exerciseNameSnapshot,
                                style = MaterialTheme.typography.headlineMedium,
                                color = c.inkPrimary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { heading() },
                            )

                            val unilateralLabel = stringResource(R.string.common_unilateral)
                            val perSideLabel = stringResource(R.string.common_per_side_short)
                            val barPlusLabel = if (!entry.weightIncludesBarSnapshot) {
                                val bar = entry.barWeightKgSnapshot ?: state.settings.defaultBarbellKg
                                stringResource(R.string.common_bar_plus_short, UnitConverter.formatWeight(bar, unit))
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

                            if (entry.notes.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(c.surfaceSubtle)
                                        .clickable { showEntryNotesDialog = true }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.EditNote, contentDescription = null, tint = c.inkSecondary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = entry.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                    )
                                }
                            }

                            Spacer(Modifier.height(16.dp))
                            SetSelectorStrip(
                                sets = currentEntryWithSets.sets,
                                focusedSetId = focusedSet?.id ?: currentEntryWithSets.sets.firstOrNull()?.id,
                                onSelectSet = { focusedSetId = it },
                                onAddSet = { vm.addSet(entry.id) },
                            )
                        }

                        // Center stage: FocusedSetZone vertically centered in remaining canvas
                        val displaySet = focusedSet ?: currentEntryWithSets.sets.firstOrNull()
                        if (displaySet != null) {
                            val displayIdx = currentEntryWithSets.sets.indexOfFirst { it.id == displaySet.id }.coerceAtLeast(0)
                            val meta = vm.setMetaFor(currentEntryWithSets, displaySet, displayIdx)
                            val showPlateCalc = entry.exerciseKindSnapshot.allowsOptionalWeight &&
                                !entry.exerciseKindSnapshot.usesBodyweight &&
                                (currentCatalogExercise?.equipment?.any { it.usesBar } == true ||
                                    (entry.barWeightKgSnapshot ?: 0.0) > 0.0)
                            val allowNegWeight = entry.exerciseKindSnapshot.usesBodyweight
                            FocusedSetZone(
                                set = displaySet,
                                kind = entry.exerciseKindSnapshot,
                                isUnilateral = entry.unilateralSnapshot,
                                unit = unit,
                                meta = meta,
                                showPlateCalculator = showPlateCalc,
                                onOpenPlateCalculator = { plateCalcTargetSetId = displaySet.id },
                                onStepWeight = { dir -> vm.stepWeight(displaySet.id, allowNegWeight, dir) },
                                onWeightCommit = { raw ->
                                    val trimmed = raw.trim()
                                    if (trimmed.isEmpty()) {
                                        vm.patchSet(displaySet.id) { current -> current.copy(weightKg = null) }
                                    } else {
                                        val v = trimmed.replace(',', '.').toDoubleOrNull()
                                        if (v != null) {
                                            val clampedDisplay = if (allowNegWeight) v else v.coerceAtLeast(0.0)
                                            val kg = UnitConverter.displayToKg(clampedDisplay, unit)
                                            vm.patchSet(displaySet.id) { current -> current.copy(weightKg = kg) }
                                        }
                                    }
                                },
                                onStepReps = { dir -> vm.stepReps(displaySet.id, dir) },
                                onRepsCommit = { raw ->
                                    val trimmed = raw.trim()
                                    if (trimmed.isEmpty()) {
                                        vm.patchSet(displaySet.id) { current -> current.copy(reps = null) }
                                    } else {
                                        trimmed.toIntOrNull()?.coerceAtLeast(0)?.let { r ->
                                            vm.patchSet(displaySet.id) { current -> current.copy(reps = r) }
                                        }
                                    }
                                },
                                onStepTime = { deltaSec -> vm.stepTime(displaySet.id, deltaSec) },
                                onTimeCommit = { raw ->
                                    val trimmed = raw.trim()
                                    if (trimmed.isEmpty()) {
                                        vm.patchSet(displaySet.id) { current -> current.copy(timeSeconds = null) }
                                    } else {
                                        trimmed.toIntOrNull()?.coerceAtLeast(0)?.let { t ->
                                            vm.patchSet(displaySet.id) { current -> current.copy(timeSeconds = t) }
                                        }
                                    }
                                },
                                onDistCommit = { raw ->
                                    val trimmed = raw.trim()
                                    if (trimmed.isEmpty()) {
                                        vm.patchSet(displaySet.id) { current -> current.copy(distanceMeters = null) }
                                    } else {
                                        trimmed.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0)?.let { d ->
                                            vm.patchSet(displaySet.id) { current -> current.copy(distanceMeters = d) }
                                        }
                                    }
                                },
                                onUndoComplete = {
                                    focusManager.clearFocus(force = true)
                                    vm.toggleSetCompletion(currentEntryWithSets, displaySet)
                                },
                                onOpenDetails = { detailsTargetSetId = displaySet.id },
                                modifier = Modifier.padding(vertical = 20.dp),
                            )
                        }

                        // Bottom balance anchor so inputs sit comfortably in the thumb zone
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }

        // 4. Bottom dock: expandable minimal rest bar (collapsed by default) + single main CTA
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
                    isCollapsed = state.isRestCollapsed,
                    imeVisible = imeVisible,
                    onToggleCollapsed = vm::setRestCollapsed,
                    onPause = vm::pauseRest,
                    onResume = vm::resumeRest,
                    onAdjustSeconds = vm::adjustRest,
                    onSkip = vm::skipRest,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp),
                )
            }

            if (currentEntryWithSets != null) {
                val isLastExercise = state.currentEntryIndex >= entries.lastIndex
                val ctaText = when {
                    actionSet != null -> {
                        val useHalf = currentEntryWithSets.entry.unilateralSnapshot &&
                            state.settings.unilateralHalfSets
                        when {
                            useHalf && actionSet.isHalfCompleted ->
                                stringResource(R.string.workout_complete_2nd_side, actionSet.position + 1)
                            useHalf ->
                                stringResource(R.string.workout_complete_1st_side, actionSet.position + 1)
                            else ->
                                stringResource(R.string.workout_complete_set_n, actionSet.position + 1)
                        }
                    }
                    nextEntry != null -> stringResource(R.string.workout_next_named_cta, nextEntry.entry.exerciseNameSnapshot)
                    else -> stringResource(R.string.workout_finish_cta)
                }

                ForgeAccentButton(
                    text = ctaText,
                    icon = if (actionSet != null || isLastExercise) Icons.Default.Check else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    onClick = {
                        when {
                            actionSet != null -> {
                                focusManager.clearFocus(force = true)
                                if (guideSeen == false) vm.markWorkoutGuideSeen()
                                vm.toggleSetCompletion(currentEntryWithSets, actionSet)
                            }
                            !isLastExercise -> vm.nextEntry()
                            else -> requestFinish()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .heightIn(min = 56.dp),
                )
            }
        }
    }

    // Sheets & Dialogs
    if (showGuideSheet) {
        WorkoutGuideSheet(
            onDismiss = {
                showGuideSheet = false
                vm.markWorkoutGuideSeen()
            },
        )
    }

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
private fun SetSelectorStrip(
    sets: List<LoggedSet>,
    focusedSetId: String?,
    onSelectSet: (String) -> Unit,
    onAddSet: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val addSetDesc = stringResource(R.string.workout_add_set)

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(
            items = sets,
            key = { _, s -> s.id },
        ) { idx, set ->
            val isSelected = set.id == focusedSetId || (focusedSetId == null && idx == 0)
            val containerColor = when {
                isSelected -> c.accent
                set.isCompleted || set.isHalfCompleted -> c.accentTint
                else -> c.surfaceSubtle
            }
            val contentColor = when {
                isSelected -> c.onAccent
                set.isCompleted || set.isHalfCompleted -> c.onAccentTint
                else -> c.inkSecondary
            }
            val pillDesc = stringResource(R.string.workout_set_pill_desc, idx + 1)
            val labelText = when {
                isSelected && set.isHalfCompleted -> "½ $pillDesc"
                isSelected && set.setType != SetType.WORKING -> "$pillDesc · ${set.setType.shortCode}"
                isSelected -> pillDesc
                set.isHalfCompleted -> "½ ${idx + 1}"
                set.setType != SetType.WORKING -> set.setType.shortCode
                else -> "${idx + 1}"
            }

            Row(
                modifier = Modifier
                    .animateContentSize()
                    .height(40.dp)
                    .widthIn(min = 44.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(containerColor)
                    .clickable(role = Role.Button) { onSelectSet(set.id) }
                    .semantics(mergeDescendants = true) { contentDescription = pillDesc }
                    .padding(horizontal = if (isSelected) 16.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (set.isCompleted) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = labelText,
                    style = ForgeNumericStyles.metricSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = contentColor,
                    maxLines = 1,
                )
            }
        }

        item(key = "add_set_pill") {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(c.surfaceSubtle)
                    .clickable(role = Role.Button, onClick = onAddSet)
                    .semantics { contentDescription = addSetDesc },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = c.inkSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun ExerciseProgressStrip(
    entries: List<SessionEntryWithSets>,
    currentIndex: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    val desc = stringResource(R.string.workout_exercise_of_total, currentIndex + 1, entries.size)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .height(6.dp)
            .semantics { contentDescription = desc },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        entries.forEachIndexed { idx, item ->
            val total = item.sets.size.coerceAtLeast(1)
            val done = item.sets.count { it.isCompleted }
            val fraction = (done.toFloat() / total).coerceIn(0f, 1f)
            val isCurrent = idx == currentIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (isCurrent) c.inkMuted else c.hairline),
            ) {
                if (fraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(c.accent),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusedSetZone(
    set: LoggedSet,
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
    onUndoComplete: () -> Unit,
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

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val hasStatusTags = set.setType != SetType.WORKING ||
            (isUnilateral && set.side != Side.BOTH) ||
            meta.isLivePr
        if (hasStatusTags) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                modifier = Modifier.padding(bottom = 12.dp),
            ) {
                if (set.setType != SetType.WORKING) {
                    Text(
                        text = set.setType.localizedLabel().uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent,
                    )
                }
                if (isUnilateral && set.side != Side.BOTH) {
                    Text(
                        text = set.side.localizedLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkSecondary,
                    )
                }
                if (meta.isLivePr) {
                    PrBadge()
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (kind.allowsOptionalWeight) {
                val wLabel = if (kind.usesBodyweight) {
                    stringResource(R.string.workout_set_added_header, unit.symbol.uppercase())
                } else {
                    stringResource(R.string.workout_set_weight_header, unit.symbol.uppercase())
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
                    containerColor = if (setTimerRunning) c.accentTint else c.surfaceSubtle,
                    contentColor = if (setTimerRunning) c.onAccentTint else c.inkPrimary,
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

            if (set.isCompleted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.workout_set_done_status),
                        style = MaterialTheme.typography.labelLarge,
                        color = c.inkSecondary,
                    )
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = onUndoComplete) {
                        Text(stringResource(R.string.workout_set_undo), color = c.accent)
                    }
                }
            }
        }

        // Single quiet contextual utility line below inputs
        Spacer(Modifier.height(22.dp))
        val prevSummary = meta.previousSet?.let { prev ->
            buildList {
                prev.weightKg?.let { add(UnitConverter.formatWeight(it, unit)) }
                prev.reps?.let { add("$it") }
                prev.timeSeconds?.let { add("${it}s") }
                prev.distanceMeters?.let { add(UnitConverter.formatDistanceMeters(it)) }
            }.joinToString(" × ")
        }.orEmpty()
        val plateDesc = stringResource(R.string.workout_plate_calc_desc)
        val detailsDesc = stringResource(R.string.workout_set_options_desc)

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (prevSummary.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.workout_prev_prefix, prevSummary),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            set.rpe?.let {
                Text(
                    text = "RPE $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            set.rir?.let {
                Text(
                    text = "RIR $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (showPlateCalculator) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onOpenPlateCalculator)
                        .semantics(mergeDescendants = true) { contentDescription = plateDesc }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.FitnessCenter,
                        contentDescription = null,
                        tint = c.inkSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.workout_plates_short),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.inkSecondary,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onOpenDetails)
                    .semantics(mergeDescendants = true) { contentDescription = detailsDesc }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.EditNote,
                    contentDescription = null,
                    tint = c.inkSecondary,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.workout_details_short),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
            }
        }
        if (set.notes.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "\"${set.notes}\"",
                style = MaterialTheme.typography.bodySmall,
                color = c.inkMuted,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PrBadge() {
    val c = ForgeThemeTokens.colors
    Text(
        text = "PR",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = c.onAccentTint,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(c.accentTint)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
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

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.inkMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showSteppers) {
                StepperButton(
                    icon = Icons.Default.Remove,
                    description = stringResource(R.string.common_decrease_param, label),
                    onClick = {
                        isFocused = false
                        focusManager.clearFocus(force = true)
                        onStep(-1)
                    },
                )
            }

            val inputDesc = stringResource(R.string.workout_input_desc, label)
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(58.dp),
                shape = RoundedCornerShape(16.dp),
                color = if (isFocused) c.surfaceSubtle else Color.Transparent,
                border = if (isFocused) BorderStroke(1.dp, c.accent) else null,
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
                            fontSize = 42.sp,
                            lineHeight = 46.sp,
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
                            style = ForgeNumericStyles.setInputHero.copy(fontSize = 42.sp, lineHeight = 46.sp),
                            color = c.inkMuted,
                        )
                    }
                }
            }

            if (showSteppers) {
                StepperButton(
                    icon = Icons.Default.Add,
                    description = stringResource(R.string.common_increase_param, label),
                    onClick = {
                        isFocused = false
                        focusManager.clearFocus(force = true)
                        onStep(1)
                    },
                )
            }
        }
    }
}

@Composable
private fun StepperButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(c.surfaceSubtle)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = c.inkPrimary, modifier = Modifier.size(22.dp))
    }
}
