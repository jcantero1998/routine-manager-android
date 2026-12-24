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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.service.WearOpenResult
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.SupersetLayout
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.formatRange
import com.forge.workout.domain.timer.TabataPhase
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.ModalityRunnerPhase
import com.forge.workout.domain.workout.WorkoutModalityRunnerState
import com.forge.workout.domain.workout.WorkoutTabataState
import com.forge.workout.ui.components.ForgeAccentButton
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeCustomNumberDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.ForgeTooltipTextButton
import com.forge.workout.ui.components.KeepScreenOnEffect
import com.forge.workout.ui.exercises.CircuitConfigSheet
import com.forge.workout.ui.exercises.CircuitStationCandidate
import com.forge.workout.ui.exercises.ExercisePickerSheet
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizeTargetSummary
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedShortLabel
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    onOpenExerciseDetail: (String) -> Unit = {},
) {
    val vm: ActiveWorkoutViewModel = viewModel(factory = ActiveWorkoutViewModel.factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val isFinishing by vm.isFinishing.collectAsStateWithLifecycle()
    val autoRunnerState by container.autoWorkoutRunner.uiState.collectAsStateWithLifecycle()
    val guideSeen by vm.workoutGuideSeen.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val locale = LocalAppLocale.current
    val isSpanish = remember(locale) { locale.language.equals("es", ignoreCase = true) }
    val catalogTemplates = remember { container.exerciseCatalogRepository.getAll() }
    val imeVisible = WindowInsets.isImeVisible
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var showTopMenu by remember { mutableStateOf(false) }
    var showExercisesSheet by remember { mutableStateOf(false) }
    var showAddExercisePicker by remember { mutableStateOf(false) }
    var showSwapPicker by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showGuideSheet by remember { mutableStateOf(false) }
    var showModalitySheet by remember { mutableStateOf(false) }
    var showCircuitSheet by remember { mutableStateOf(false) }
    var showEntryNotesDialog by remember { mutableStateOf(false) }
    var showSessionNotesDialog by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var showFinishConfirm by remember { mutableStateOf(false) }
    var pendingRemoveEntry by remember { mutableStateOf<SessionEntryWithSets?>(null) }
    var pendingDeleteCompletedSet by remember { mutableStateOf<Pair<String, LoggedSet>?>(null) }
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
    ) { granted ->
        if (granted) {
            container.activeWorkoutNotificationCoordinator.requestSync()
        }
    }

    LaunchedEffect(
        state.sessionDetails?.session?.id,
        state.restState.isActive,
        state.workoutTabata.isRunning,
        state.modalityRunner.isRunning,
        state.settings.notificationsEnabled,
        state.settings.showRestCountdownNotification,
        state.settings.showActiveWorkoutNotification,
    ) {
        val anyTimerActive = state.restState.isActive ||
            state.workoutTabata.isRunning ||
            state.modalityRunner.isRunning
        val wantsSessionNotif = state.sessionDetails != null && state.settings.showActiveWorkoutNotification
        val wantsTimerNotif = anyTimerActive &&
            (state.settings.notificationsEnabled || state.settings.showRestCountdownNotification)
        if ((wantsSessionNotif || wantsTimerNotif) &&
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

    KeepScreenOnEffect(
        state.settings.keepScreenOn && (state.sessionDetails != null || state.workoutTabata.isRunning),
    )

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

    val isPaused = session.status == SessionStatus.PAUSED
    val unit = state.settings.weightUnit

    // The highlighted ("focused") set is always the one the bottom button acts on.
    val nextPendingId = currentEntryWithSets?.sets?.firstOrNull { !it.isCompleted }?.id
    var focusedSetId by remember(currentEntryWithSets?.entry?.id, nextPendingId) {
        mutableStateOf(nextPendingId ?: currentEntryWithSets?.sets?.lastOrNull()?.id)
    }
    var customWeightStepByEntry by remember(session.id) { mutableStateOf<Map<String, Double>>(emptyMap()) }
    val focusedSet = currentEntryWithSets?.sets?.firstOrNull { it.id == focusedSetId }
    val actionSet = focusedSet?.takeIf { !it.isCompleted }
        ?: currentEntryWithSets?.sets?.firstOrNull { !it.isCompleted }
    val nextEntry = entries.getOrNull(state.currentEntryIndex + 1)
    val currentEntry = currentEntryWithSets?.entry
    val currentModCfg = currentEntry?.resolvedModalityConfig()
    val activeModalityRunnerForCurrent = state.modalityRunner.takeIf { it.entryId == currentEntry?.id }
    val rpDefaultThreshold = currentModCfg?.resolvedRestPauseRepThreshold() ?: 3
    var restPauseMiniRepsText by remember(
        activeModalityRunnerForCurrent?.entryId,
        activeModalityRunnerForCurrent?.phase,
        activeModalityRunnerForCurrent?.restPauseChain?.size,
        rpDefaultThreshold,
    ) {
        mutableStateOf(rpDefaultThreshold.toString())
    }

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
            ForgeTooltipIconButton(
                tooltip = stringResource(R.string.workout_minimize_desc),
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
                WorkoutElapsedClock(
                    session = session,
                    isPaused = isPaused,
                )
            }

            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_workout_finish)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .clickable(enabled = !isFinishing, role = Role.Button) { requestFinish() }
                            .heightIn(min = 44.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.workout_finish),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isFinishing) c.inkMuted else c.inkPrimary,
                        )
                    }
                }

                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.workout_menu_desc),
                    onClick = { showTopMenu = true },
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.workout_menu_desc),
                        tint = c.inkPrimary,
                    )
                }
            }
        }

        // 2. One segment per exercise: filled = sets done, brighter track = current exercise
        if (entries.isNotEmpty()) {
            ExerciseProgressStrip(
                entries = entries,
                currentIndex = state.currentEntryIndex,
                onClick = { showExercisesSheet = true },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
        }

        val otherTabata = state.workoutTabata.takeIf {
            it.isActiveOrPaused && it.entryId != currentEntry?.id
        }
        val otherModality = state.modalityRunner.takeIf {
            it.isActiveOrPaused && it.entryId != currentEntry?.id
        }
        if (otherTabata != null || otherModality != null) {
            val targetEntryId = otherTabata?.entryId ?: otherModality?.entryId
            val targetIdx = entries.indexOfFirst { it.entry.id == targetEntryId }
            val runnerKindLabel = when {
                otherTabata != null -> stringResource(R.string.exercise_kind_tabata_short)
                otherModality?.kind != null -> otherModality.kind.localizedShortLabel()
                else -> stringResource(R.string.circuit_summary_label)
            }
            val runnerEntryName = (otherTabata?.entryName ?: otherModality?.entryName).orEmpty()
                .ifBlank { entries.getOrNull(targetIdx)?.entry?.exerciseNameSnapshot.orEmpty() }
            val isOtherPaused = otherTabata?.paused ?: (otherModality?.paused == true)
            val otherRemMs = otherTabata?.phaseRemainingMs ?: otherModality?.phaseRemainingMs ?: 0L
            val otherRemSec = ((otherRemMs + 999L) / 1000L).toInt().coerceAtLeast(0)
            val bannerText = if (isOtherPaused) {
                stringResource(R.string.workout_other_runner_paused, runnerKindLabel, runnerEntryName)
            } else {
                stringResource(
                    R.string.workout_other_runner_banner,
                    runnerKindLabel,
                    runnerEntryName,
                    UnitConverter.formatCountdownSeconds(otherRemSec),
                )
            }
            ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_workout_other_runner_banner)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.accentTint)
                        .clickable(enabled = targetIdx >= 0, role = Role.Button) {
                            if (targetIdx >= 0) {
                                focusManager.clearFocus(force = true)
                                vm.selectEntry(targetIdx)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (isOtherPaused) Icons.Default.Pause else Icons.Default.Timer,
                        contentDescription = null,
                        tint = c.onAccentTint,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = bannerText,
                        style = ForgeNumericStyles.metricSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = c.onAccentTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = c.onAccentTint,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (isPaused) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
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
                ForgeTooltipTextButton(
                    tooltip = stringResource(R.string.tooltip_workout_resume_banner),
                    onClick = vm::togglePauseWorkout,
                ) {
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
                    ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_workout_handsfree_banner)) {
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

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(state.currentEntryIndex, entries.size) {
                        var totalDragX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDragX = 0f },
                            onHorizontalDrag = { _, dragAmount -> totalDragX += dragAmount },
                            onDragEnd = {
                                if (abs(totalDragX) > 120f) {
                                    if (totalDragX < 0 && state.currentEntryIndex < entries.lastIndex) {
                                        focusManager.clearFocus(force = true)
                                        vm.nextEntry()
                                    } else if (totalDragX > 0 && state.currentEntryIndex > 0) {
                                        focusManager.clearFocus(force = true)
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
                        val displaySet = focusedSet ?: currentEntryWithSets.sets.firstOrNull()
                        val displayIdx = if (displaySet != null) {
                            currentEntryWithSets.sets.indexOfFirst { it.id == displaySet.id }.coerceAtLeast(0)
                        } else 0
                        // Top block: optional tip + 2-line exercise header + horizontal set strip
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (guideSeen == false && details.totalCompletedSets == 0) {
                                WorkoutTipCard(
                                    onDismiss = vm::markWorkoutGuideSeen,
                                    onOpenGuide = { showGuideSheet = true },
                                    modifier = Modifier.padding(bottom = 14.dp),
                                )
                            }

                            val supersetLabels = SupersetLayout.computeLabels(entries.map { it.entry.supersetGroup })
                            val partnerIndices = SupersetLayout.partnerIndices(
                                entries.map { it.entry.supersetGroup },
                                state.currentEntryIndex,
                            )
                            if (partnerIndices.size >= 2) {
                                LazyRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    itemsIndexed(partnerIndices, key = { _, idx -> entries[idx].entry.id }) { _, pIdx ->
                                        val partnerEntry = entries[pIdx].entry
                                        val isCurrentPartner = pIdx == state.currentEntryIndex
                                        val label = supersetLabels.getOrNull(pIdx).orEmpty()
                                        ForgeTooltipBox(
                                            tooltip = stringResource(
                                                R.string.tooltip_workout_superset_partner,
                                                partnerEntry.exerciseNameSnapshot,
                                            ),
                                        ) {
                                            Text(
                                                text = if (label.isNotEmpty()) "$label · ${partnerEntry.exerciseNameSnapshot}" else partnerEntry.exerciseNameSnapshot,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isCurrentPartner) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isCurrentPartner) c.onAccent else c.onAccentTint,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .widthIn(max = 190.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(if (isCurrentPartner) c.accent else c.accentTint)
                                                    .clickable { vm.selectEntry(pIdx) }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            val infoMenuLabel = stringResource(R.string.workout_info_menu)
                            ForgeTooltipBox(
                                tooltip = stringResource(R.string.tooltip_workout_exercise_title),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(role = Role.Button, onClickLabel = infoMenuLabel) {
                                            showInfoSheet = true
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = currentCatalogExercise?.name ?: entry.exerciseNameSnapshot,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = c.inkPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .semantics { heading() },
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = c.inkMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            val hasVaryingSetTargets = currentEntryWithSets.sets.map { s ->
                                listOf(
                                    s.targetWeightKg,
                                    s.targetReps,
                                    s.targetRepsMax,
                                    s.targetTimeSeconds,
                                    s.targetDistanceMeters,
                                    s.targetRir,
                                    s.targetRirMax,
                                )
                            }.distinct().size > 1
                            val effKind = entry.effectiveKind
                            val modCfg = entry.resolvedModalityConfig()
                            val focusedTargetSummary = if (effKind.isTimedBlock) {
                                when (effKind) {
                                    ExerciseKind.TABATA -> if (currentEntryWithSets.sets.size > 1) {
                                        stringResource(
                                            R.string.tabata_summary_blocks,
                                            currentEntryWithSets.sets.size,
                                            modCfg.resolvedTabataRounds(),
                                            modCfg.resolvedTabataWork(),
                                            modCfg.resolvedTabataRest(),
                                        )
                                    } else {
                                        stringResource(
                                            R.string.tabata_summary_compact,
                                            modCfg.resolvedTabataRounds(),
                                            modCfg.resolvedTabataWork(),
                                            modCfg.resolvedTabataRest(),
                                        )
                                    }
                                    ExerciseKind.EMOM -> stringResource(
                                        R.string.modality_emom_summary,
                                        modCfg.resolvedEmomRounds(),
                                        modCfg.resolvedEmomInterval(),
                                        modCfg.resolvedEmomTargetReps(),
                                    )
                                    ExerciseKind.AMRAP -> stringResource(
                                        R.string.modality_amrap_summary,
                                        (modCfg.resolvedAmrapDuration() / 60).coerceAtLeast(1),
                                    )
                                    else -> localizeTargetSummary(entry.targetSummarySnapshot)
                                }
                            } else if (hasVaryingSetTargets && displaySet != null) {
                                val targetParts = mutableListOf<String>()
                                targetParts += stringResource(
                                    R.string.workout_set_target_header,
                                    displayIdx + 1,
                                    currentEntryWithSets.sets.size,
                                )
                                if (effKind.requiresReps) {
                                    val repsTxt = formatRange(displaySet.targetReps, displaySet.targetRepsMax)
                                    if (repsTxt.isNotEmpty()) {
                                        targetParts += stringResource(R.string.common_reps_value, repsTxt)
                                    }
                                }
                                if (effKind.allowsOptionalWeight && displaySet.targetWeightKg != null) {
                                    val wFormatted = UnitConverter.formatWeight(displaySet.targetWeightKg, unit)
                                    targetParts += if (effKind.isAssisted) {
                                        stringResource(R.string.workout_assisted_value_short, wFormatted)
                                    } else wFormatted
                                }
                                if (effKind.requiresTime && displaySet.targetTimeSeconds != null) {
                                    targetParts += stringResource(R.string.common_seconds_short, displaySet.targetTimeSeconds)
                                }
                                if (effKind.requiresDistance && displaySet.targetDistanceMeters != null) {
                                    targetParts += UnitConverter.formatDistanceMeters(displaySet.targetDistanceMeters)
                                }
                                val rirTxt = formatRange(displaySet.targetRir, displaySet.targetRirMax)
                                if (rirTxt.isNotEmpty()) {
                                    targetParts += stringResource(R.string.common_rir_value, rirTxt)
                                }
                                targetParts.joinToString(" · ")
                            } else {
                                localizeTargetSummary(entry.targetSummarySnapshot)
                            }

                            val unilateralLabel = stringResource(R.string.common_unilateral)
                            val perSideLabel = stringResource(R.string.common_per_side_short)
                            val barPlusLabel = if (!entry.weightIncludesBarSnapshot) {
                                val bar = entry.barWeightKgSnapshot ?: state.settings.defaultBarbellKg
                                stringResource(R.string.common_bar_plus_short, UnitConverter.formatWeight(bar, unit))
                            } else null
                            val subtitleParts = buildList {
                                if (focusedTargetSummary.isNotBlank()) add(focusedTargetSummary)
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
                                ForgeTooltipBox(
                                    tooltip = stringResource(R.string.tooltip_workout_entry_notes),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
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
                            }

                            if (!(effKind.isTimedBlock && currentEntryWithSets.sets.size == 1)) {
                                Spacer(Modifier.height(16.dp))
                                SetSelectorStrip(
                                    sets = currentEntryWithSets.sets,
                                    focusedSetId = focusedSet?.id ?: currentEntryWithSets.sets.firstOrNull()?.id,
                                    vibrationEnabled = state.settings.vibrationEnabled,
                                    pillMode = when {
                                        effKind.isTimedBlock -> SetPillMode.BLOCK
                                        entry.isCircuitStation -> SetPillMode.ROUND
                                        else -> SetPillMode.SET
                                    },
                                    onSelectSet = {
                                        focusManager.clearFocus(force = true)
                                        focusedSetId = it
                                    },
                                    onAddSet = { vm.addSet(entry.id) },
                                )
                            } else {
                                Spacer(Modifier.height(10.dp))
                            }
                        }

                        // Center stage: FocusedSetZone vertically centered in remaining canvas
                        if (displaySet != null) {
                            val meta = remember(
                                currentEntryWithSets,
                                displaySet,
                                displayIdx,
                                state.completedSessions,
                                state.catalogExercisesById,
                                state.settings,
                                state.latestBodyweightKg,
                            ) {
                                vm.setMetaFor(currentEntryWithSets, displaySet, displayIdx)
                            }
                            val effKind = entry.effectiveKind
                            val showPlateCalc = effKind.allowsOptionalWeight &&
                                !effKind.usesBodyweight &&
                                !effKind.isAssisted &&
                                (currentCatalogExercise?.equipment?.any { it.usesBar } == true ||
                                    (entry.barWeightKgSnapshot ?: 0.0) > 0.0)
                            val allowNegWeight = effKind.usesBodyweight
                            val circuitGroupEntries = if (entry.isCircuitStation && !entry.supersetGroup.isNullOrBlank()) {
                                entries.filter { it.entry.supersetGroup == entry.supersetGroup }
                            } else emptyList()
                            val stationIdx = circuitGroupEntries.indexOfFirst { it.entry.id == entry.id }
                            val nextStationName = if (stationIdx >= 0 && circuitGroupEntries.size >= 2) {
                                circuitGroupEntries[(stationIdx + 1) % circuitGroupEntries.size].entry.exerciseNameSnapshot
                            } else null
                            val currentDisplayWeight = displaySet.weightKg?.let { UnitConverter.kgToDisplay(it, unit) } ?: 0.0
                            val defaultWeightStep = UnitConverter.adaptiveWeightStepDisplay(
                                unit = unit,
                                currentDisplayWeight = currentDisplayWeight,
                                equipment = currentCatalogExercise?.equipment.orEmpty(),
                            )
                            val activeWeightStep = customWeightStepByEntry[entry.id] ?: defaultWeightStep
                            val stepOptions = UnitConverter.weightStepOptionsDisplay(unit)
                            val usesBar = currentCatalogExercise?.equipment?.any { it.usesBar } == true ||
                                (entry.barWeightKgSnapshot ?: 0.0) > 0.0
                            val effectiveBarKg = currentCatalogExercise?.customBarWeightKg
                                ?: entry.barWeightKgSnapshot?.takeIf { it > 0.0 }
                                ?: state.settings.defaultBarbellKg
                            val setDeletedMsg = stringResource(R.string.workout_set_deleted_msg, displaySet.position + 1)
                            val setUndoLabel = stringResource(R.string.workout_set_undo)
                            FocusedSetZone(
                                set = displaySet,
                                entry = entry,
                                kind = effKind,
                                isUnilateral = entry.unilateralSnapshot,
                                weightCountMode = entry.weightCountModeSnapshot,
                                weightIncludesBar = entry.weightIncludesBarSnapshot,
                                usesBar = usesBar,
                                barWeightKg = effectiveBarKg,
                                latestBodyweightKg = state.latestBodyweightKg,
                                unit = unit,
                                meta = meta,
                                showPlateCalculator = showPlateCalc,
                                weightStepDisplay = activeWeightStep,
                                vibrationEnabled = state.settings.vibrationEnabled,
                                canDeleteSet = currentEntryWithSets.sets.size > 1,
                                workoutTabata = state.workoutTabata.takeIf { it.entryId == entry.id },
                                onSkipTabata = vm::skipWorkoutTabataPhase,
                                onResetTabata = vm::resetWorkoutTabata,
                                onConfigureTabata = { w, r, rounds ->
                                    vm.updateEntryTabata(entry.id, w, r, rounds)
                                },
                                modalityRunner = state.modalityRunner.takeIf { it.entryId == entry.id },
                                circuitStationIndex = stationIdx.takeIf { it >= 0 }?.let { it + 1 },
                                circuitTotalStations = circuitGroupEntries.size,
                                circuitNextStationName = nextStationName,
                                onConfigureEmom = { cfg -> vm.updateEntryModalityConfig(entry.id, cfg) },
                                onMinusAmrapRound = vm::decrementAmrapRound,
                                onFinishAmrapEarly = vm::finishAmrapEarly,
                                onConfigureAmrap = { cfg -> vm.updateEntryModalityConfig(entry.id, cfg) },
                                onConfigureHold = { cfg -> vm.updateEntryModalityConfig(entry.id, cfg) },
                                restPauseMiniRepsText = restPauseMiniRepsText,
                                onRestPauseMiniRepsChange = { restPauseMiniRepsText = it },
                                onFinishRestPauseNow = vm::finishRestPauseNow,
                                onCompleteWithoutMiniSets = {
                                    focusManager.clearFocus(force = true)
                                    vm.toggleSetCompletion(currentEntryWithSets, displaySet)
                                },
                                onStartTempo = { cfg -> vm.startTempo(currentEntryWithSets, displaySet.id, cfg) },
                                onStartCircuitStationClock = { workSec ->
                                    vm.startCircuitStationClock(currentEntryWithSets, displaySet.id, workSec)
                                },
                                onPauseModalityRunner = vm::pauseModalityRunner,
                                onResumeModalityRunner = vm::resumeModalityRunner,
                                onResetModalityRunner = vm::resetModalityRunner,
                                onAddBlock = if (effKind.isTimedBlock) {
                                    { vm.addSet(entry.id) }
                                } else null,
                                onMarkDoneWithoutTimer = if ((effKind.isTimedBlock || effKind == ExerciseKind.ISOMETRIC_HOLD) && !displaySet.isCompleted) {
                                    {
                                        focusManager.clearFocus(force = true)
                                        if (state.workoutTabata.entryId == entry.id) {
                                            vm.resetWorkoutTabata()
                                        }
                                        if (state.modalityRunner.entryId == entry.id) {
                                            vm.resetModalityRunner()
                                        }
                                        vm.toggleSetCompletion(currentEntryWithSets, displaySet)
                                    }
                                } else null,
                                onDeleteSet = {
                                    focusManager.clearFocus(force = true)
                                    if (displaySet.isCompleted || displaySet.isHalfCompleted) {
                                        pendingDeleteCompletedSet = entry.id to displaySet
                                    } else {
                                        val deletedMsg = setDeletedMsg
                                        val undoLabel = setUndoLabel
                                        vm.removeSet(entry.id, displaySet.id)
                                        coroutineScope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            val res = snackbarHostState.showSnackbar(
                                                message = deletedMsg,
                                                actionLabel = undoLabel,
                                                duration = SnackbarDuration.Short,
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                vm.restoreSet(entry.id, displaySet)
                                            }
                                        }
                                    }
                                },
                                onCycleWeightStep = {
                                    if (state.settings.vibrationEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    val curIdx = stepOptions.indexOfFirst { kotlin.math.abs(it - activeWeightStep) < 0.01 }
                                    val nextStep = stepOptions[(curIdx + 1) % stepOptions.size]
                                    customWeightStepByEntry = customWeightStepByEntry + (entry.id to nextStep)
                                },
                                onToggleSplitSides = { enabled -> vm.toggleSplitSides(displaySet.id, enabled) },
                                onOpenPlateCalculator = { plateCalcTargetSetId = displaySet.id },
                                onStepWeight = { dir -> vm.stepWeight(displaySet.id, allowNegWeight, dir, activeWeightStep) },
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
                                onStepRightWeight = { dir -> vm.stepRightWeight(displaySet.id, allowNegWeight, dir, activeWeightStep) },
                                onRightWeightCommit = { raw ->
                                    val trimmed = raw.trim()
                                    if (trimmed.isEmpty()) {
                                        vm.patchSet(displaySet.id) { current ->
                                            current.copy(
                                                rightWeightKg = null,
                                                rightReps = current.rightReps ?: (current.reps ?: current.targetReps ?: 0),
                                            )
                                        }
                                    } else {
                                        val v = trimmed.replace(',', '.').toDoubleOrNull()
                                        if (v != null) {
                                            val clampedDisplay = if (allowNegWeight) v else v.coerceAtLeast(0.0)
                                            val kg = UnitConverter.displayToKg(clampedDisplay, unit)
                                            vm.patchSet(displaySet.id) { current -> current.copy(rightWeightKg = kg) }
                                        }
                                    }
                                },
                                onStepRightReps = { dir -> vm.stepRightReps(displaySet.id, dir) },
                                onRightRepsCommit = { raw ->
                                    val trimmed = raw.trim()
                                    if (trimmed.isEmpty()) {
                                        vm.patchSet(displaySet.id) { current ->
                                            current.copy(
                                                rightReps = if (current.rightWeightKg != null) null else 0,
                                            )
                                        }
                                    } else {
                                        trimmed.toIntOrNull()?.coerceAtLeast(0)?.let { r ->
                                            vm.patchSet(displaySet.id) { current -> current.copy(rightReps = r) }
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

        // 4. Bottom dock: snackbar + expandable minimal rest bar + single main CTA
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.canvas)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            SnackbarHost(hostState = snackbarHostState)

            if (state.restState.isActive) {
                DockedRestTimerPanel(
                    restState = state.restState,
                    isCollapsed = state.isRestCollapsed,
                    imeVisible = imeVisible,
                    vibrationEnabled = state.settings.vibrationEnabled,
                    onToggleCollapsed = vm::setRestCollapsed,
                    onPause = vm::pauseRest,
                    onResume = vm::resumeRest,
                    onAdjustSeconds = vm::adjustRest,
                    onSetRemainingSeconds = vm::setRestRemainingSeconds,
                    onSkip = vm::skipRest,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp),
                )
            }

            if (currentEntryWithSets != null) {
                val curEntry = currentEntryWithSets.entry
                val effKind = curEntry.effectiveKind
                val modCfg = curEntry.resolvedModalityConfig()
                val activeTabata = state.workoutTabata.takeIf { it.entryId == curEntry.id }
                val activeRunner = state.modalityRunner.takeIf { it.entryId == curEntry.id }
                val isLastExercise = state.currentEntryIndex >= entries.lastIndex
                val isNewFreeWorkout = session.routineId == null && !state.isRepeatedSession

                val circuitGroupEntries = if (curEntry.isCircuitStation && !curEntry.supersetGroup.isNullOrBlank()) {
                    entries.filter { it.entry.supersetGroup == curEntry.supersetGroup }
                } else emptyList()
                val stationIdx = circuitGroupEntries.indexOfFirst { it.entry.id == curEntry.id }
                val circuitNextName = if (stationIdx >= 0 && circuitGroupEntries.size >= 2) {
                    circuitGroupEntries[(stationIdx + 1) % circuitGroupEntries.size].entry.exerciseNameSnapshot
                } else null

                val ctaSpec = when {
                    actionSet != null -> when (effKind) {
                        ExerciseKind.TABATA -> when {
                            activeTabata == null || activeTabata.phase == TabataPhase.IDLE || activeTabata.phase == TabataPhase.DONE ->
                                BottomCtaSpec(
                                    text = stringResource(
                                        if (activeTabata?.phase == TabataPhase.DONE) R.string.timers_run_again else R.string.timers_start_tabata,
                                    ),
                                    icon = Icons.Default.PlayArrow,
                                    tooltip = stringResource(R.string.tooltip_timers_start),
                                    onClick = {
                                        vm.startWorkoutTabata(
                                            currentEntryWithSets,
                                            actionSet.id,
                                            modCfg.resolvedTabataWork(),
                                            modCfg.resolvedTabataRest(),
                                            modCfg.resolvedTabataRounds(),
                                        )
                                    },
                                )
                            activeTabata.paused -> BottomCtaSpec(
                                text = stringResource(R.string.common_resume),
                                icon = Icons.Default.PlayArrow,
                                tooltip = stringResource(R.string.tooltip_workout_tabata_resume),
                                onClick = vm::resumeWorkoutTabata,
                            )
                            else -> BottomCtaSpec(
                                text = stringResource(R.string.common_pause),
                                icon = Icons.Default.Pause,
                                tooltip = stringResource(R.string.tooltip_workout_tabata_pause),
                                onClick = vm::pauseWorkoutTabata,
                            )
                        }
                        ExerciseKind.EMOM -> when {
                            activeRunner == null || activeRunner.kind != ExerciseKind.EMOM ||
                                activeRunner.phase == ModalityRunnerPhase.IDLE || activeRunner.phase == ModalityRunnerPhase.DONE ->
                                BottomCtaSpec(
                                    text = stringResource(R.string.runner_emom_start),
                                    icon = Icons.Default.PlayArrow,
                                    tooltip = stringResource(R.string.tooltip_timers_start),
                                    onClick = { vm.startEmom(currentEntryWithSets, actionSet.id, modCfg) },
                                )
                            activeRunner.paused -> BottomCtaSpec(
                                text = stringResource(R.string.common_resume),
                                icon = Icons.Default.PlayArrow,
                                tooltip = stringResource(R.string.tooltip_timers_resume),
                                onClick = vm::resumeModalityRunner,
                            )
                            activeRunner.phase == ModalityRunnerPhase.ACTIVE -> BottomCtaSpec(
                                text = stringResource(R.string.runner_emom_reps_done_cta),
                                icon = Icons.Default.Check,
                                tooltip = stringResource(R.string.runner_emom_reps_done_cta),
                                onClick = vm::markEmomIntervalDone,
                            )
                            else -> BottomCtaSpec(
                                text = stringResource(R.string.common_pause),
                                icon = Icons.Default.Pause,
                                tooltip = stringResource(R.string.tooltip_timers_pause),
                                onClick = vm::pauseModalityRunner,
                            )
                        }
                        ExerciseKind.AMRAP -> when {
                            activeRunner == null || activeRunner.kind != ExerciseKind.AMRAP ||
                                activeRunner.phase == ModalityRunnerPhase.IDLE || activeRunner.phase == ModalityRunnerPhase.DONE ->
                                BottomCtaSpec(
                                    text = stringResource(R.string.runner_amrap_start),
                                    icon = Icons.Default.PlayArrow,
                                    tooltip = stringResource(R.string.tooltip_timers_start),
                                    onClick = { vm.startAmrap(currentEntryWithSets, actionSet.id, modCfg) },
                                )
                            activeRunner.paused -> BottomCtaSpec(
                                text = stringResource(R.string.common_resume),
                                icon = Icons.Default.PlayArrow,
                                tooltip = stringResource(R.string.tooltip_timers_resume),
                                onClick = vm::resumeModalityRunner,
                            )
                            activeRunner.phase == ModalityRunnerPhase.ACTIVE -> BottomCtaSpec(
                                text = stringResource(R.string.runner_amrap_plus_round),
                                icon = Icons.Default.Add,
                                tooltip = stringResource(R.string.runner_amrap_plus_round),
                                onClick = vm::incrementAmrapRound,
                            )
                            else -> BottomCtaSpec(
                                text = stringResource(R.string.common_pause),
                                icon = Icons.Default.Pause,
                                tooltip = stringResource(R.string.tooltip_timers_pause),
                                onClick = vm::pauseModalityRunner,
                            )
                        }
                        ExerciseKind.ISOMETRIC_HOLD -> when {
                            activeRunner == null || activeRunner.kind != ExerciseKind.ISOMETRIC_HOLD ||
                                activeRunner.phase == ModalityRunnerPhase.IDLE || activeRunner.phase == ModalityRunnerPhase.DONE ->
                                BottomCtaSpec(
                                    text = stringResource(
                                        if (activeRunner?.kind == ExerciseKind.ISOMETRIC_HOLD && activeRunner.phase == ModalityRunnerPhase.DONE) {
                                            R.string.timers_run_again
                                        } else {
                                            R.string.runner_hold_start
                                        },
                                    ),
                                    icon = Icons.Default.PlayArrow,
                                    tooltip = stringResource(R.string.tooltip_timers_start),
                                    onClick = { vm.startHold(currentEntryWithSets, actionSet.id, modCfg) },
                                )
                            activeRunner.paused -> BottomCtaSpec(
                                text = stringResource(R.string.common_resume),
                                icon = Icons.Default.PlayArrow,
                                tooltip = stringResource(R.string.tooltip_timers_resume),
                                onClick = vm::resumeModalityRunner,
                            )
                            activeRunner.phase == ModalityRunnerPhase.ACTIVE -> {
                                val held = ((activeRunner.phaseTotalMs - activeRunner.phaseRemainingMs) / 1000L)
                                    .toInt().coerceAtLeast(1)
                                val label = stringResource(R.string.runner_hold_stop_log, held)
                                BottomCtaSpec(
                                    text = label,
                                    icon = Icons.Default.Check,
                                    tooltip = label,
                                    onClick = vm::stopHoldAndLog,
                                )
                            }
                            else -> BottomCtaSpec(
                                text = stringResource(R.string.common_pause),
                                icon = Icons.Default.Pause,
                                tooltip = stringResource(R.string.tooltip_timers_pause),
                                onClick = vm::pauseModalityRunner,
                            )
                        }
                        ExerciseKind.REST_PAUSE -> when {
                            activeRunner == null || activeRunner.kind != ExerciseKind.REST_PAUSE ||
                                activeRunner.phase == ModalityRunnerPhase.IDLE || activeRunner.phase == ModalityRunnerPhase.DONE -> {
                                val startLabel = stringResource(
                                    R.string.runner_rp_start_minirest,
                                    modCfg.resolvedRestPauseMiniRest(),
                                )
                                BottomCtaSpec(
                                    text = startLabel,
                                    icon = Icons.Default.Timer,
                                    tooltip = startLabel,
                                    onClick = {
                                        val actReps = (actionSet.reps ?: actionSet.targetReps ?: 8).coerceAtLeast(1)
                                        vm.startRestPauseMiniRest(currentEntryWithSets, actionSet.id, actReps, modCfg)
                                    },
                                )
                            }
                            activeRunner.phase == ModalityRunnerPhase.MINI_SET_PROMPT -> BottomCtaSpec(
                                text = stringResource(R.string.runner_rp_log_miniset),
                                icon = Icons.Default.Check,
                                tooltip = stringResource(R.string.runner_rp_log_miniset),
                                onClick = {
                                    vm.submitRestPauseMiniSet(restPauseMiniRepsText.toIntOrNull() ?: 0)
                                },
                            )
                            activeRunner.paused -> BottomCtaSpec(
                                text = stringResource(R.string.common_resume),
                                icon = Icons.Default.PlayArrow,
                                tooltip = stringResource(R.string.tooltip_timers_resume),
                                onClick = vm::resumeModalityRunner,
                            )
                            else -> BottomCtaSpec(
                                text = stringResource(R.string.runner_rp_finish_set),
                                icon = Icons.Default.Check,
                                tooltip = stringResource(R.string.runner_rp_finish_set),
                                onClick = vm::finishRestPauseNow,
                            )
                        }
                        ExerciseKind.TEMPO -> {
                            val activeTempo = activeRunner?.takeIf {
                                it.kind == ExerciseKind.TEMPO &&
                                    it.phase != ModalityRunnerPhase.IDLE &&
                                    it.phase != ModalityRunnerPhase.DONE
                            }
                            when {
                                activeTempo != null && activeTempo.paused -> BottomCtaSpec(
                                    text = stringResource(R.string.common_resume),
                                    icon = Icons.Default.PlayArrow,
                                    tooltip = stringResource(R.string.tooltip_timers_resume),
                                    onClick = vm::resumeModalityRunner,
                                )
                                activeTempo != null && activeTempo.phase == ModalityRunnerPhase.ACTIVE -> {
                                    val fillCount = activeTempo.tempoRepCount.coerceAtLeast(1)
                                    val label = stringResource(R.string.runner_tempo_stop_fill, fillCount)
                                    BottomCtaSpec(
                                        text = label,
                                        icon = Icons.Default.Check,
                                        tooltip = label,
                                        onClick = vm::stopTempoAndLog,
                                    )
                                }
                                activeTempo != null -> BottomCtaSpec(
                                    text = stringResource(R.string.common_pause),
                                    icon = Icons.Default.Pause,
                                    tooltip = stringResource(R.string.tooltip_timers_pause),
                                    onClick = vm::pauseModalityRunner,
                                )
                                else -> {
                                    val useHalf = curEntry.unilateralSnapshot && state.settings.unilateralHalfSets
                                    val label = when {
                                        curEntry.isCircuitStation -> if (!circuitNextName.isNullOrBlank()) {
                                            stringResource(R.string.workout_complete_station_cta, circuitNextName)
                                        } else {
                                            stringResource(R.string.workout_complete_station_only_cta)
                                        }
                                        useHalf && actionSet.isHalfCompleted ->
                                            stringResource(R.string.workout_complete_2nd_side, actionSet.position + 1)
                                        useHalf ->
                                            stringResource(R.string.workout_complete_1st_side, actionSet.position + 1)
                                        else ->
                                            stringResource(R.string.workout_complete_set_n, actionSet.position + 1)
                                    }
                                    BottomCtaSpec(
                                        text = label,
                                        icon = Icons.Default.Check,
                                        tooltip = stringResource(R.string.tooltip_workout_complete_set),
                                        onClick = {
                                            if (guideSeen == false) vm.markWorkoutGuideSeen()
                                            vm.toggleSetCompletion(currentEntryWithSets, actionSet)
                                        },
                                    )
                                }
                            }
                        }
                        else -> {
                            val useHalf = curEntry.unilateralSnapshot && state.settings.unilateralHalfSets
                            val label = when {
                                curEntry.isCircuitStation -> if (!circuitNextName.isNullOrBlank()) {
                                    stringResource(R.string.workout_complete_station_cta, circuitNextName)
                                } else {
                                    stringResource(R.string.workout_complete_station_only_cta)
                                }
                                useHalf && actionSet.isHalfCompleted ->
                                    stringResource(R.string.workout_complete_2nd_side, actionSet.position + 1)
                                useHalf ->
                                    stringResource(R.string.workout_complete_1st_side, actionSet.position + 1)
                                else ->
                                    stringResource(R.string.workout_complete_set_n, actionSet.position + 1)
                            }
                            BottomCtaSpec(
                                text = label,
                                icon = Icons.Default.Check,
                                tooltip = stringResource(R.string.tooltip_workout_complete_set),
                                onClick = {
                                    if (guideSeen == false) vm.markWorkoutGuideSeen()
                                    vm.toggleSetCompletion(currentEntryWithSets, actionSet)
                                },
                            )
                        }
                    }
                    nextEntry != null -> BottomCtaSpec(
                        text = stringResource(R.string.workout_next_named_cta, nextEntry.entry.exerciseNameSnapshot),
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        tooltip = stringResource(R.string.tooltip_workout_next_exercise),
                        onClick = vm::nextEntry,
                    )
                    isNewFreeWorkout -> BottomCtaSpec(
                        text = stringResource(R.string.workout_add_exercise_cta),
                        icon = Icons.Default.Add,
                        tooltip = stringResource(R.string.tooltip_workout_add_exercise),
                        onClick = { showAddExercisePicker = true },
                    )
                    else -> BottomCtaSpec(
                        text = stringResource(R.string.workout_finish_cta),
                        icon = Icons.Default.Check,
                        tooltip = stringResource(R.string.tooltip_workout_finish),
                        onClick = requestFinish,
                    )
                }

                ForgeAccentButton(
                    text = ctaSpec.text,
                    icon = ctaSpec.icon,
                    enabled = !isFinishing,
                    loading = isFinishing && actionSet == null && isLastExercise && !isNewFreeWorkout,
                    tooltip = ctaSpec.tooltip,
                    onClick = {
                        focusManager.clearFocus(force = true)
                        ctaSpec.onClick()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .heightIn(min = 56.dp),
                )
            }
        }
    }

    // Sheets & Dialogs
    val watchOpenedMsg = stringResource(R.string.workout_show_on_watch_opened)
    val watchNoDeviceMsg = stringResource(R.string.workout_show_on_watch_no_device)
    val watchFailedMsg = stringResource(R.string.workout_show_on_watch_failed)

    if (showTopMenu) {
        val curEntry = currentEntryWithSets?.entry
        val curModalityLabel = curEntry?.effectiveKind?.localizedShortLabel()
        val hasCircuit = entries.any { it.entry.isCircuitStation }
        WorkoutActionsSheet(
            hasCurrentExercise = currentEntryWithSets != null,
            currentModalityLabel = curModalityLabel,
            hasCircuit = hasCircuit,
            canConfigureCircuit = entries.size >= 2,
            isPaused = isPaused,
            onOpenExercises = { showExercisesSheet = true },
            onTogglePause = vm::togglePauseWorkout,
            onStartManualRest = { currentEntryWithSets?.let(vm::startManualRest) },
            onOpenSessionNotes = { showSessionNotesDialog = true },
            onSwapExercise = { showSwapPicker = true },
            onChangeModality = curEntry?.let { { showModalitySheet = true } },
            onConfigureCircuit = if (entries.size >= 2) { { showCircuitSheet = true } } else null,
            onOpenExerciseNotes = { showEntryNotesDialog = true },
            onAddExercise = { showAddExercisePicker = true },
            onOpenWarmup = onOpenWarmup,
            onStartHandsFree = { container.autoWorkoutRunner.start(state.currentEntryIndex) },
            onShowOnWatch = {
                coroutineScope.launch {
                    val result = container.wearWorkoutSyncBridge.openOnWatch()
                    val msg = when (result) {
                        WearOpenResult.OPENED -> watchOpenedMsg
                        WearOpenResult.NO_WATCH_CONNECTED -> watchNoDeviceMsg
                        WearOpenResult.FAILED -> watchFailedMsg
                    }
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                }
            },
            onOpenGuide = { showGuideSheet = true },
            onDiscardWorkout = { showDiscardConfirm = true },
            onDismiss = { showTopMenu = false },
        )
    }

    if (showGuideSheet) {
        WorkoutGuideSheet(
            onDismiss = {
                showGuideSheet = false
                vm.markWorkoutGuideSeen()
            },
        )
    }

    if (showModalitySheet && currentEntryWithSets != null) {
        val curEntry = currentEntryWithSets.entry
        WorkoutModalitySheet(
            exerciseName = curEntry.exerciseNameSnapshot,
            initialKind = curEntry.effectiveKind,
            initialConfig = curEntry.resolvedModalityConfig(),
            weightUnit = state.settings.weightUnit,
            onSave = { nextKind, nextConfig ->
                vm.changeEntryModality(curEntry.id, nextKind, nextConfig)
                showModalitySheet = false
            },
            onDismiss = { showModalitySheet = false },
        )
    }

    if (showCircuitSheet && entries.size >= 2) {
        val circuitEntries = entries.filter { it.entry.isCircuitStation }
        val firstCfg = circuitEntries.firstOrNull()?.entry?.resolvedModalityConfig()
        val initialCircuitRounds = circuitEntries.firstOrNull()?.sets?.size ?: 3
        CircuitConfigSheet(
            candidates = entries.map { item ->
                CircuitStationCandidate(
                    id = item.entry.id,
                    name = item.entry.exerciseNameSnapshot,
                    isInCircuit = item.entry.isCircuitStation,
                )
            },
            initialTransitionSeconds = firstCfg?.circuitTransitionSeconds ?: 15,
            initialRoundRestSeconds = firstCfg?.circuitRoundRestSeconds ?: 60,
            initialStationWorkSeconds = firstCfg?.circuitStationWorkSeconds,
            initialRounds = initialCircuitRounds,
            hasExistingCircuit = circuitEntries.isNotEmpty(),
            onApply = { stationIds, transSec, roundRestSec, workSec, rounds ->
                vm.configureSessionCircuit(stationIds, transSec, roundRestSec, workSec, rounds)
                showCircuitSheet = false
            },
            onClear = {
                vm.configureSessionCircuit(emptyList(), 15, 60, null, null)
                showCircuitSheet = false
            },
            onDismiss = { showCircuitSheet = false },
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
            onToggleSuperset = vm::toggleSupersetWithPrevious,
            onDismiss = { showExercisesSheet = false },
        )
    }

    if (showAddExercisePicker) {
        ExercisePickerSheet(
            title = stringResource(R.string.workout_add_exercise_cta),
            exercises = activePickerExercises,
            multiSelect = true,
            catalogTemplates = catalogTemplates,
            onImportCatalogTemplates = { tpls -> container.importCatalogTemplates(tpls, isSpanish) },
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
            catalogTemplates = catalogTemplates,
            onImportCatalogTemplates = { tpls -> container.importCatalogTemplates(tpls, isSpanish) },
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
            imageFileProvider = container.imageStorageManager::resolveModel,
            onOpenExerciseDetail = onOpenExerciseDetail,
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
        val sideMult = if (
            currentEntryWithSets.entry.weightCountModeSnapshot == WeightCountMode.PER_SIDE &&
            !currentEntryWithSets.entry.unilateralSnapshot
        ) 2.0 else 1.0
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
                        rightWeightKg = if (sSide == Side.BOTH) fresh.rightWeightKg else null,
                        rightReps = if (sSide == Side.BOTH) fresh.rightReps else null,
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

    val deleteSetPair = pendingDeleteCompletedSet
    if (deleteSetPair != null) {
        val (entryId, target) = deleteSetPair
        ForgeConfirmDialog(
            title = stringResource(R.string.workout_delete_completed_set_title),
            message = stringResource(R.string.workout_delete_completed_set_msg, target.position + 1),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                pendingDeleteCompletedSet = null
                vm.removeSet(entryId, target.id)
            },
            onDismiss = { pendingDeleteCompletedSet = null },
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

private enum class SetPillMode {
    SET,
    BLOCK,
    ROUND,
}

@Composable
private fun SetSelectorStrip(
    sets: List<LoggedSet>,
    focusedSetId: String?,
    vibrationEnabled: Boolean,
    pillMode: SetPillMode = SetPillMode.SET,
    onSelectSet: (String) -> Unit,
    onAddSet: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val addSetDesc = stringResource(R.string.workout_add_set)
    val doneStatus = stringResource(R.string.workout_set_done_status)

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
            val pillDesc = when (pillMode) {
                SetPillMode.BLOCK -> stringResource(R.string.workout_block_pill_desc, idx + 1)
                SetPillMode.ROUND -> stringResource(R.string.workout_round_pill_desc, idx + 1)
                SetPillMode.SET -> stringResource(R.string.workout_set_pill_desc, idx + 1)
            }
            val labelText = when {
                isSelected && set.isHalfCompleted -> "½ $pillDesc"
                isSelected && set.setType != SetType.WORKING -> "$pillDesc · ${set.setType.shortCode}"
                isSelected -> pillDesc
                set.isHalfCompleted -> "½ ${idx + 1}"
                set.setType != SetType.WORKING -> set.setType.shortCode
                else -> "${idx + 1}"
            }

            val pillTooltip = stringResource(
                if (set.isCompleted) R.string.tooltip_workout_set_pill_done else R.string.tooltip_workout_set_pill,
                idx + 1,
            )
            ForgeTooltipBox(tooltip = pillTooltip) {
                Row(
                    modifier = Modifier
                        .animateContentSize()
                        .height(44.dp)
                        .widthIn(min = 44.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(containerColor)
                        .clickable(role = Role.Button) {
                            if (vibrationEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectSet(set.id)
                        }
                        .semantics(mergeDescendants = true) {
                            contentDescription = pillDesc
                            selected = isSelected
                            if (set.isCompleted) {
                                stateDescription = doneStatus
                            }
                        }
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
        }

        item(key = "add_set_pill") {
            ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_add_set)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(c.surfaceSubtle)
                        .clickable(role = Role.Button) {
                            if (vibrationEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onAddSet()
                        }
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
    ForgeTooltipBox(
        tooltip = stringResource(R.string.tooltip_workout_progress_strip),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 14.dp)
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
}

private data class BottomCtaSpec(
    val text: String,
    val icon: ImageVector,
    val tooltip: String,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusedSetZone(
    set: LoggedSet,
    entry: SessionEntry,
    kind: ExerciseKind,
    isUnilateral: Boolean,
    weightCountMode: WeightCountMode,
    weightIncludesBar: Boolean,
    usesBar: Boolean,
    barWeightKg: Double,
    latestBodyweightKg: Double?,
    unit: WeightUnit,
    meta: SetRowUiMeta,
    showPlateCalculator: Boolean,
    weightStepDisplay: Double,
    vibrationEnabled: Boolean,
    canDeleteSet: Boolean,
    workoutTabata: WorkoutTabataState?,
    onSkipTabata: () -> Unit,
    onResetTabata: () -> Unit,
    onConfigureTabata: (Int, Int, Int) -> Unit,
    modalityRunner: WorkoutModalityRunnerState?,
    circuitStationIndex: Int?,
    circuitTotalStations: Int,
    circuitNextStationName: String?,
    onConfigureEmom: (ModalityConfig) -> Unit,
    onMinusAmrapRound: () -> Unit,
    onFinishAmrapEarly: () -> Unit,
    onConfigureAmrap: (ModalityConfig) -> Unit,
    onConfigureHold: (ModalityConfig) -> Unit,
    restPauseMiniRepsText: String,
    onRestPauseMiniRepsChange: (String) -> Unit,
    onFinishRestPauseNow: () -> Unit,
    onCompleteWithoutMiniSets: () -> Unit,
    onStartTempo: (ModalityConfig) -> Unit,
    onStartCircuitStationClock: (Int) -> Unit,
    onPauseModalityRunner: () -> Unit,
    onResumeModalityRunner: () -> Unit,
    onResetModalityRunner: () -> Unit,
    onAddBlock: (() -> Unit)? = null,
    onMarkDoneWithoutTimer: (() -> Unit)? = null,
    onDeleteSet: () -> Unit,
    onCycleWeightStep: () -> Unit,
    onToggleSplitSides: (Boolean) -> Unit,
    onOpenPlateCalculator: () -> Unit,
    onStepWeight: (Int) -> Unit,
    onWeightCommit: (String) -> Unit,
    onStepReps: (Int) -> Unit,
    onRepsCommit: (String) -> Unit,
    onStepRightWeight: (Int) -> Unit,
    onRightWeightCommit: (String) -> Unit,
    onStepRightReps: (Int) -> Unit,
    onRightRepsCommit: (String) -> Unit,
    onStepTime: (Int) -> Unit,
    onTimeCommit: (String) -> Unit,
    onDistCommit: (String) -> Unit,
    onUndoComplete: () -> Unit,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val locale = LocalAppLocale.current
    var setTimerRunning by remember(set.id) { mutableStateOf(false) }
    var setTimerStartMs by remember(set.id) { mutableLongStateOf(0L) }
    var setTimerElapsedSec by remember(set.id) { mutableIntStateOf(0) }

    val canSplitSides = isUnilateral && (kind.requiresReps || kind.allowsOptionalWeight)
    var forceSplitUi by remember(set.id) { mutableStateOf(canSplitSides && set.hasSplitSides) }
    LaunchedEffect(set.id, set.hasSplitSides) {
        if (canSplitSides && set.hasSplitSides) {
            forceSplitUi = true
        }
    }
    val showSplitUi = canSplitSides && (set.hasSplitSides || forceSplitUi)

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

    val leftCode = stringResource(R.string.workout_side_left_short)
    val rightCode = stringResource(R.string.workout_side_right_short)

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
                        text = set.setType.localizedLabel().uppercase(locale),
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

        if (canSplitSides) {
            val splitDesc = stringResource(R.string.workout_split_lr_toggle_desc)
            val stepDesc = stringResource(R.string.workout_weight_step_desc)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                modifier = Modifier.padding(bottom = 14.dp),
            ) {
                ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_split_lr)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (showSplitUi) c.accentTint else c.surfaceSubtle,
                        border = if (showSplitUi) BorderStroke(1.dp, c.accent.copy(alpha = 0.45f)) else null,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(role = Role.Button) {
                                val next = !showSplitUi
                                forceSplitUi = next
                                onToggleSplitSides(next)
                            }
                            .semantics(mergeDescendants = true) { contentDescription = splitDesc },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                                contentDescription = null,
                                tint = if (showSplitUi) c.accent else c.inkSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(R.string.workout_split_lr_toggle),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (showSplitUi) c.accent else c.inkSecondary,
                            )
                        }
                    }
                }
                if (showSplitUi && kind.allowsOptionalWeight) {
                    ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_weight_step)) {
                        Text(
                            text = "±${UnitConverter.formatDecimal(weightStepDisplay, 1)} ${unit.symbol}",
                            style = ForgeNumericStyles.metricSmall,
                            color = c.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(c.accentTint)
                                .clickable(role = Role.Button, onClick = onCycleWeightStep)
                                .semantics { contentDescription = stepDesc }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        val runnerAfterWeightAndReps = kind == ExerciseKind.REST_PAUSE || kind == ExerciseKind.TEMPO

        @Composable
        fun RenderModalityRunner() {
            when (kind) {
                ExerciseKind.TABATA -> {
                    WorkoutTabataRunnerCard(
                        entry = entry,
                        tabataState = workoutTabata,
                        onSkip = onSkipTabata,
                        onReset = onResetTabata,
                        onConfigure = onConfigureTabata,
                    )
                }
                ExerciseKind.EMOM -> {
                    WorkoutEmomRunnerCard(
                        entry = entry,
                        runnerState = modalityRunner,
                        onPause = onPauseModalityRunner,
                        onReset = onResetModalityRunner,
                        onConfigure = onConfigureEmom,
                    )
                }
                ExerciseKind.AMRAP -> {
                    WorkoutAmrapRunnerCard(
                        entry = entry,
                        runnerState = modalityRunner,
                        onMinusRound = onMinusAmrapRound,
                        onFinishEarly = onFinishAmrapEarly,
                        onPause = onPauseModalityRunner,
                        onReset = onResetModalityRunner,
                        onConfigure = onConfigureAmrap,
                    )
                }
                ExerciseKind.ISOMETRIC_HOLD -> {
                    WorkoutHoldRunnerCard(
                        entry = entry,
                        runnerState = modalityRunner,
                        onPause = onPauseModalityRunner,
                        onReset = onResetModalityRunner,
                        onConfigure = onConfigureHold,
                    )
                }
                ExerciseKind.REST_PAUSE -> {
                    WorkoutRestPauseRunnerCard(
                        entry = entry,
                        runnerState = modalityRunner,
                        miniSetRepsText = restPauseMiniRepsText,
                        onMiniSetRepsChange = onRestPauseMiniRepsChange,
                        onFinishNow = onFinishRestPauseNow,
                        onCompleteWithoutMiniSets = onCompleteWithoutMiniSets,
                        onReset = onResetModalityRunner,
                    )
                }
                ExerciseKind.TEMPO -> {
                    WorkoutTempoRunnerCard(
                        entry = entry,
                        runnerState = modalityRunner,
                        onStart = onStartTempo,
                        onPause = onPauseModalityRunner,
                        onReset = onResetModalityRunner,
                    )
                }
                else -> Unit
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (entry.isCircuitStation && circuitStationIndex != null && circuitTotalStations >= 2) {
                CircuitStationBanner(
                    stationNumber = circuitStationIndex,
                    totalStations = circuitTotalStations,
                    nextStationName = circuitNextStationName,
                    stationWorkSeconds = entry.resolvedModalityConfig().circuitStationWorkSeconds,
                    runnerState = modalityRunner,
                    onStartStationClock = onStartCircuitStationClock,
                    onPauseRunner = onPauseModalityRunner,
                    onResumeRunner = onResumeModalityRunner,
                    onResetRunner = onResetModalityRunner,
                )
            }

            if (!runnerAfterWeightAndReps) {
                RenderModalityRunner()
            }

            val unitUpper = unit.symbol.uppercase(locale)
            val contextualWeightLabel = when {
                kind.isAssisted -> stringResource(R.string.modality_assistance_label, unitUpper)
                kind.usesBodyweight -> stringResource(R.string.workout_set_added_header, unitUpper)
                isUnilateral && weightCountMode == WeightCountMode.PER_SIDE ->
                    stringResource(R.string.workout_set_weight_per_limb_header, unitUpper)
                weightCountMode == WeightCountMode.PER_SIDE ->
                    stringResource(R.string.workout_set_weight_per_side_header, unitUpper)
                !weightIncludesBar && usesBar ->
                    stringResource(R.string.workout_set_weight_plates_header, unitUpper)
                else -> stringResource(R.string.workout_set_weight_header, unitUpper)
            }

            var weightExpanded by remember(set.id, kind) {
                mutableStateOf(!kind.usesCollapsibleWeight || set.weightKg != null)
            }

            if (showSplitUi) {
                val wLabel = contextualWeightLabel
                val repsHeader = stringResource(R.string.workout_set_reps_header)
                val externalLeftW = set.weightKg?.let {
                    UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, unit), 1)
                }.orEmpty()
                val externalRightW = set.resolvedRightWeightKg()?.let {
                    UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, unit), 1)
                }.orEmpty()

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SplitSideCard(
                        setId = set.id,
                        sideCode = leftCode,
                        sideLabel = stringResource(R.string.workout_side_left_label),
                        isActiveSide = !set.isHalfCompleted && !set.isCompleted,
                        isSideDone = set.isHalfCompleted || set.isCompleted,
                        showWeight = kind.allowsOptionalWeight,
                        showReps = kind.requiresReps,
                        weightHeader = wLabel,
                        repsHeader = repsHeader,
                        externalWeight = externalLeftW,
                        externalReps = set.reps?.toString().orEmpty(),
                        allowNegWeight = kind.usesBodyweight,
                        vibrationEnabled = vibrationEnabled,
                        onStepWeight = onStepWeight,
                        onWeightCommit = onWeightCommit,
                        onStepReps = onStepReps,
                        onRepsCommit = onRepsCommit,
                    )
                    SplitSideCard(
                        setId = set.id,
                        sideCode = rightCode,
                        sideLabel = stringResource(R.string.workout_side_right_label),
                        isActiveSide = set.isHalfCompleted && !set.isCompleted,
                        isSideDone = set.isCompleted,
                        showWeight = kind.allowsOptionalWeight,
                        showReps = kind.requiresReps,
                        weightHeader = wLabel,
                        repsHeader = repsHeader,
                        externalWeight = externalRightW,
                        externalReps = set.resolvedRightReps()?.toString().orEmpty(),
                        allowNegWeight = kind.usesBodyweight,
                        vibrationEnabled = vibrationEnabled,
                        onStepWeight = onStepRightWeight,
                        onWeightCommit = onRightWeightCommit,
                        onStepReps = onStepRightReps,
                        onRepsCommit = onRightRepsCommit,
                    )
                }
            } else {
                if (kind.allowsOptionalWeight) {
                    if (kind.usesCollapsibleWeight && !weightExpanded) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            ForgeTooltipBox(tooltip = stringResource(R.string.workout_add_weight_chip)) {
                                Surface(
                                    shape = RoundedCornerShape(percent = 50),
                                    color = c.surfaceSubtle,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(percent = 50))
                                        .clickable(role = Role.Button) { weightExpanded = true },
                                ) {
                                    Text(
                                        text = stringResource(R.string.workout_add_weight_chip),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = c.inkSecondary,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    } else {
                        val externalW = set.weightKg?.let {
                            UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, unit), 1)
                        }.orEmpty()
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ActiveNumericField(
                                label = contextualWeightLabel,
                                externalText = externalW,
                                resetKey = "${set.id}_w",
                                keyboardType = KeyboardType.Decimal,
                                imeAction = if (kind.requiresReps) ImeAction.Next else ImeAction.Done,
                                onImeNext = if (kind.requiresReps) {
                                    { focusManager.moveFocus(FocusDirection.Down) }
                                } else null,
                                allowNegative = kind.usesBodyweight,
                                showSteppers = true,
                                vibrationEnabled = vibrationEnabled,
                                onStep = onStepWeight,
                                onTextCommitted = onWeightCommit,
                                stepChipLabel = "±${UnitConverter.formatDecimal(weightStepDisplay, 1)} ${unit.symbol}",
                                onCycleStep = onCycleWeightStep,
                            )
                            val rawKg = set.weightKg ?: 0.0
                            if (kind.isAssisted) {
                                Spacer(Modifier.height(4.dp))
                                if (set.weightKg != null && rawKg == 0.0) {
                                    Text(
                                        text = stringResource(R.string.workout_assisted_bodyweight_free),
                                        style = ForgeNumericStyles.metricSmall,
                                        color = c.accent,
                                    )
                                } else {
                                    if (latestBodyweightKg != null && rawKg > 0.0) {
                                        val effectiveKg = (latestBodyweightKg - rawKg).coerceAtLeast(0.0)
                                        val effectiveFormatted = UnitConverter.formatWeight(effectiveKg, unit)
                                        Text(
                                            text = stringResource(R.string.modality_effective_load_preview, effectiveFormatted),
                                            style = ForgeNumericStyles.metricSmall,
                                            color = c.inkSecondary,
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.workout_assisted_micro_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkMuted,
                                    )
                                }
                            } else if (!kind.usesBodyweight && rawKg > 0.0) {
                                val mult = if (weightCountMode == WeightCountMode.PER_SIDE && !isUnilateral) 2.0 else 1.0
                                val barAdd = if (!weightIncludesBar && usesBar) barWeightKg else 0.0
                                if (mult > 1.0 || barAdd > 0.0) {
                                    val effectiveKg = rawKg * mult + barAdd
                                    val effectiveFormatted = UnitConverter.formatWeight(effectiveKg, unit)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(
                                            if (barAdd > 0.0) R.string.workout_effective_total_bar_caption else R.string.workout_effective_total_caption,
                                            effectiveFormatted,
                                        ),
                                        style = ForgeNumericStyles.metricSmall,
                                        color = c.inkMuted,
                                    )
                                }
                            }
                            if (kind.usesCollapsibleWeight && set.weightKg == null) {
                                TextButton(onClick = { weightExpanded = false }) {
                                    Text(
                                        text = stringResource(R.string.workout_hide_weight_chip),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.inkMuted,
                                    )
                                }
                            }
                        }
                    }
                }

                if (kind.requiresReps && !kind.isTimedBlock) {
                    ActiveNumericField(
                        label = stringResource(R.string.workout_set_reps_header),
                        externalText = set.reps?.toString().orEmpty(),
                        resetKey = "${set.id}_r",
                        keyboardType = KeyboardType.Number,
                        showSteppers = true,
                        vibrationEnabled = vibrationEnabled,
                        onStep = onStepReps,
                        onTextCommitted = onRepsCommit,
                    )
                }
            }

            if (runnerAfterWeightAndReps) {
                RenderModalityRunner()
            }

            if (kind.requiresTime && !kind.isTimedBlock) {
                ActiveNumericField(
                    label = stringResource(
                        if (kind == ExerciseKind.ISOMETRIC_HOLD) R.string.runner_hold_manual_seconds else R.string.workout_set_time_header,
                    ),
                    externalText = set.timeSeconds?.toString().orEmpty(),
                    resetKey = "${set.id}_t",
                    keyboardType = KeyboardType.Number,
                    showSteppers = true,
                    vibrationEnabled = vibrationEnabled,
                    onStep = { dir -> onStepTime(dir * 5) },
                    onTextCommitted = onTimeCommit,
                )
                if (kind != ExerciseKind.ISOMETRIC_HOLD) {
                    ForgeTonalButton(
                        text = if (setTimerRunning) {
                            stringResource(R.string.workout_stop_use_timer, UnitConverter.formatCountdownSeconds(setTimerElapsedSec))
                        } else {
                            stringResource(R.string.workout_start_set_timer)
                        },
                        icon = if (setTimerRunning) Icons.Default.Stop else Icons.Default.Timer,
                        containerColor = if (setTimerRunning) c.accentTint else c.surfaceSubtle,
                        contentColor = if (setTimerRunning) c.onAccentTint else c.inkPrimary,
                        textStyle = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        tooltip = stringResource(R.string.tooltip_workout_set_timer),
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
            }

            if (kind.requiresDistance) {
                ActiveNumericField(
                    label = stringResource(R.string.workout_set_distance_header),
                    externalText = set.distanceMeters?.let { UnitConverter.formatDecimal(it, 2) }.orEmpty(),
                    resetKey = "${set.id}_d",
                    keyboardType = KeyboardType.Decimal,
                    showSteppers = false,
                    vibrationEnabled = vibrationEnabled,
                    onStep = {},
                    onTextCommitted = onDistCommit,
                )
            }

            if ((kind.isTimedBlock || kind == ExerciseKind.ISOMETRIC_HOLD) && (onMarkDoneWithoutTimer != null || onAddBlock != null)) {
                val activeTimedBusy = (kind == ExerciseKind.TABATA && workoutTabata != null &&
                    workoutTabata.phase != TabataPhase.IDLE && workoutTabata.phase != TabataPhase.DONE) ||
                    (kind != ExerciseKind.TABATA && modalityRunner?.kind == kind &&
                        modalityRunner.phase != ModalityRunnerPhase.IDLE && modalityRunner.phase != ModalityRunnerPhase.DONE)
                if (!activeTimedBusy) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onMarkDoneWithoutTimer != null) {
                            ForgeTooltipTextButton(
                                tooltip = stringResource(R.string.tooltip_workout_complete_set),
                                onClick = onMarkDoneWithoutTimer,
                            ) {
                                Text(
                                    text = stringResource(R.string.workout_mark_done_manual),
                                    color = c.inkSecondary,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        if (onAddBlock != null) {
                            ForgeTooltipTextButton(
                                tooltip = stringResource(R.string.tooltip_workout_add_block),
                                onClick = onAddBlock,
                            ) {
                                Text(
                                    text = stringResource(R.string.workout_add_block_chip),
                                    color = c.accent,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }

            if (set.isCompleted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (kind.isTimedBlock) R.string.workout_block_done_status else R.string.workout_set_done_status,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = c.inkSecondary,
                    )
                    Spacer(Modifier.width(4.dp))
                    ForgeTooltipTextButton(
                        tooltip = stringResource(R.string.tooltip_workout_undo_complete),
                        onClick = onUndoComplete,
                    ) {
                        Text(stringResource(R.string.workout_set_undo), color = c.accent)
                    }
                }
            }
        }

        // Single quiet contextual utility line below inputs
        Spacer(Modifier.height(22.dp))
        val repsUnit = stringResource(R.string.common_reps_short)
        val roundsUnitLabel = stringResource(R.string.workout_amrap_rounds_unit)
        val prevSummary = meta.previousSet?.let { prev ->
            if (prev.hasSplitSides) {
                formatLoggedSetSummary(
                    prev,
                    unit,
                    leftCode = leftCode,
                    rightCode = rightCode,
                    repsUnit = repsUnit,
                    kind = kind,
                    roundsUnit = roundsUnitLabel,
                )
                    .takeIf { it != "—" }
                    .orEmpty()
            } else {
                buildList {
                    prev.weightKg?.let { w ->
                        val formatted = UnitConverter.formatWeight(w, unit)
                        add(if (kind.isAssisted) stringResource(R.string.workout_assisted_value_short, formatted) else formatted)
                    }
                    prev.reps?.let { r ->
                        add(if (kind == ExerciseKind.AMRAP) "$r $roundsUnitLabel" else "$r")
                    }
                    prev.timeSeconds?.let { add(stringResource(R.string.common_seconds_short, it)) }
                    prev.distanceMeters?.let { add(UnitConverter.formatDistanceMeters(it)) }
                }.joinToString(" × ")
            }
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
                    style = ForgeNumericStyles.metricSmall,
                    color = c.inkMuted,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            set.rpe?.let {
                Text(
                    text = stringResource(R.string.common_rpe_value, it.toString()),
                    style = ForgeNumericStyles.metricSmall,
                    color = c.inkMuted,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            set.rir?.let {
                Text(
                    text = stringResource(R.string.common_rir_value, it.toString()),
                    style = ForgeNumericStyles.metricSmall,
                    color = c.inkMuted,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            set.restOverrideSeconds?.let { restSec ->
                Text(
                    text = stringResource(R.string.common_rest_seconds_short, restSec),
                    style = ForgeNumericStyles.metricSmall,
                    color = c.accent,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            if (showPlateCalculator) {
                ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_plate_calc)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClick = onOpenPlateCalculator)
                            .semantics(mergeDescendants = true) { contentDescription = plateDesc }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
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
            }
            val hasSetDetails = set.rpe != null ||
                set.rir != null ||
                set.restOverrideSeconds != null ||
                set.notes.isNotBlank() ||
                set.setType != SetType.WORKING
            ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_set_details)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (hasSetDetails) c.accentTint else Color.Transparent)
                        .clickable(role = Role.Button, onClick = onOpenDetails)
                        .semantics(mergeDescendants = true) { contentDescription = detailsDesc }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasSetDetails) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(c.accent),
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Icon(
                        imageVector = Icons.Default.EditNote,
                        contentDescription = null,
                        tint = if (hasSetDetails) c.accent else c.inkSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.workout_details_short),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasSetDetails) c.accent else c.inkSecondary,
                    )
                }
            }
            if (canDeleteSet) {
                val deleteSetDesc = stringResource(R.string.workout_delete_set_desc)
                ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_delete_set)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClick = onDeleteSet)
                            .semantics(mergeDescendants = true) { contentDescription = deleteSetDesc }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = c.destructive,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.workout_delete_set_short),
                            style = MaterialTheme.typography.labelMedium,
                            color = c.destructive,
                        )
                    }
                }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutTabataRunnerCard(
    entry: SessionEntry,
    tabataState: WorkoutTabataState?,
    onSkip: () -> Unit,
    onReset: () -> Unit,
    onConfigure: (Int, Int, Int) -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val cfg = entry.resolvedModalityConfig()
    val workSec = (tabataState?.workSeconds ?: cfg.resolvedTabataWork()).coerceIn(5, 600)
    val restSec = (tabataState?.restSeconds ?: cfg.resolvedTabataRest()).coerceIn(0, 600)
    val totalRounds = (tabataState?.totalRounds ?: cfg.resolvedTabataRounds()).coerceIn(1, 50)
    val phase = tabataState?.phase ?: TabataPhase.IDLE
    val paused = tabataState?.paused ?: false
    val currentRound = tabataState?.currentRound ?: 1
    val phaseRemainingMs = tabataState?.phaseRemainingMs ?: (workSec * 1000L)
    val phaseTotalMs = tabataState?.phaseTotalMs ?: (workSec * 1000L)

    var editingField by remember { mutableStateOf<String?>(null) }

    val remSec = when (phase) {
        TabataPhase.IDLE -> workSec
        TabataPhase.DONE -> 0
        else -> ((phaseRemainingMs + 999L) / 1000L).toInt()
    }
    val progress = when (phase) {
        TabataPhase.IDLE -> 1f
        TabataPhase.DONE -> 0f
        else -> if (phaseTotalMs > 0L) (phaseRemainingMs.toFloat() / phaseTotalMs.toFloat()).coerceIn(0f, 1f) else 0f
    }
    val phaseLabel = when (phase) {
        TabataPhase.IDLE -> stringResource(R.string.timers_tabata_config_summary, totalRounds, workSec, restSec)
        TabataPhase.PREP -> stringResource(R.string.timers_status_get_ready)
        TabataPhase.WORK -> stringResource(R.string.timers_tabata_work_round, currentRound, totalRounds)
        TabataPhase.REST -> stringResource(R.string.timers_tabata_rest_round, currentRound, totalRounds)
        TabataPhase.DONE -> stringResource(R.string.timers_tabata_complete)
    }
    val phaseColor = when (phase) {
        TabataPhase.WORK -> c.accent
        TabataPhase.DONE -> c.success
        else -> c.inkSecondary
    }

    ForgeSurface(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = phaseLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = phaseColor,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = UnitConverter.formatCountdownSeconds(remSec),
                style = ForgeNumericStyles.countdownHero,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                color = phaseColor,
                trackColor = c.hairline,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(percent = 50)),
            )
            Spacer(Modifier.height(14.dp))

            when {
                phase == TabataPhase.IDLE || phase == TabataPhase.DONE -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_workout_tabata_work)) {
                            Surface(
                                shape = RoundedCornerShape(percent = 50),
                                color = c.surfaceSheet,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .clickable { editingField = "work" },
                            ) {
                                Text(
                                    text = "${stringResource(R.string.timers_col_work_s)}: ${workSec}s",
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.inkPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                        ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_workout_tabata_rest)) {
                            Surface(
                                shape = RoundedCornerShape(percent = 50),
                                color = c.surfaceSheet,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .clickable { editingField = "rest" },
                            ) {
                                Text(
                                    text = "${stringResource(R.string.timers_col_rest_s)}: ${restSec}s",
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.inkPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                        ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_workout_tabata_rounds)) {
                            Surface(
                                shape = RoundedCornerShape(percent = 50),
                                color = c.surfaceSheet,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .clickable { editingField = "rounds" },
                            ) {
                                Text(
                                    text = "${stringResource(R.string.tabata_rounds_label)}: $totalRounds",
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.inkPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }
                paused -> {
                    ForgeTonalButton(
                        text = stringResource(R.string.common_reset),
                        icon = Icons.Default.Refresh,
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.tooltip_workout_tabata_reset),
                    )
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ForgeTonalButton(
                            text = stringResource(R.string.common_reset),
                            icon = Icons.Default.Refresh,
                            onClick = onReset,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_workout_tabata_reset),
                        )
                        ForgeTonalButton(
                            text = stringResource(R.string.common_skip),
                            icon = Icons.Default.SkipNext,
                            onClick = onSkip,
                            modifier = Modifier.weight(1f),
                            tooltip = stringResource(R.string.tooltip_workout_tabata_skip),
                        )
                    }
                }
            }
        }
    }

    when (editingField) {
        "work" -> ForgeCustomNumberDialog(
            title = stringResource(R.string.timers_col_work_s),
            initialValue = workSec.toString(),
            unitSuffix = "s",
            minValue = 5.0,
            maxValue = 600.0,
            onConfirm = { v ->
                editingField = null
                onConfigure(v.toInt().coerceIn(5, 600), restSec, totalRounds)
            },
            onDismiss = { editingField = null },
        )
        "rest" -> ForgeCustomNumberDialog(
            title = stringResource(R.string.timers_col_rest_s),
            initialValue = restSec.toString(),
            unitSuffix = "s",
            minValue = 0.0,
            maxValue = 600.0,
            onConfirm = { v ->
                editingField = null
                onConfigure(workSec, v.toInt().coerceIn(0, 600), totalRounds)
            },
            onDismiss = { editingField = null },
        )
        "rounds" -> ForgeCustomNumberDialog(
            title = stringResource(R.string.tabata_rounds_label),
            initialValue = totalRounds.toString(),
            unitSuffix = "",
            minValue = 1.0,
            maxValue = 50.0,
            onConfirm = { v ->
                editingField = null
                onConfigure(workSec, restSec, v.toInt().coerceIn(1, 50))
            },
            onDismiss = { editingField = null },
        )
    }
}

@Composable
private fun PrBadge() {
    val c = ForgeThemeTokens.colors
    Text(
        text = stringResource(R.string.common_pr_badge),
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
    resetKey: String,
    keyboardType: KeyboardType,
    showSteppers: Boolean,
    onStep: (Int) -> Unit,
    onTextCommitted: (String) -> Unit,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Done,
    onImeNext: (() -> Unit)? = null,
    allowNegative: Boolean = false,
    vibrationEnabled: Boolean = true,
    stepChipLabel: String? = null,
    onCycleStep: (() -> Unit)? = null,
) {
    val c = ForgeThemeTokens.colors
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val allowDecimal = keyboardType == KeyboardType.Decimal
    var localValue by remember(resetKey) {
        mutableStateOf(TextFieldValue(externalText, TextRange(externalText.length)))
    }
    var isFocused by remember(resetKey) { mutableStateOf(false) }

    LaunchedEffect(externalText, isFocused, resetKey) {
        if (!isFocused && localValue.text != externalText) {
            localValue = TextFieldValue(externalText, TextRange(externalText.length))
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = c.inkMuted,
                textAlign = TextAlign.Center,
            )
            if (stepChipLabel != null && onCycleStep != null) {
                val stepDesc = stringResource(R.string.workout_weight_step_desc)
                ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_weight_step)) {
                    Text(
                        text = stepChipLabel,
                        style = ForgeNumericStyles.metricSmall,
                        color = c.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(c.accentTint)
                            .clickable(role = Role.Button, onClick = onCycleStep)
                            .semantics { contentDescription = stepDesc }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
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
                        if (vibrationEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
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
                        value = localValue,
                        onValueChange = { next ->
                            val filtered = filterNumericInput(
                                raw = next.text,
                                allowDecimal = allowDecimal,
                                allowNegative = allowNegative,
                            )
                            val changed = filtered != localValue.text
                            localValue = if (filtered == next.text) {
                                next
                            } else {
                                TextFieldValue(filtered, TextRange(filtered.length))
                            }
                            if (changed) {
                                onTextCommitted(filtered)
                            }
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
                            imeAction = imeAction,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = {
                                if (onImeNext != null) onImeNext() else focusManager.moveFocus(FocusDirection.Down)
                            },
                            onDone = { focusManager.clearFocus(force = true) },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = inputDesc }
                            .onFocusChanged { focusState ->
                                val wasFocused = isFocused
                                isFocused = focusState.isFocused
                                if (!wasFocused && focusState.isFocused && localValue.text.isNotEmpty()) {
                                    localValue = localValue.copy(selection = TextRange(0, localValue.text.length))
                                } else if (wasFocused && !focusState.isFocused && localValue.text != externalText) {
                                    onTextCommitted(localValue.text)
                                }
                            },
                    )
                    if (localValue.text.isEmpty()) {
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
                        if (vibrationEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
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
private fun SplitSideCard(
    setId: String,
    sideCode: String,
    sideLabel: String,
    isActiveSide: Boolean,
    isSideDone: Boolean,
    showWeight: Boolean,
    showReps: Boolean,
    weightHeader: String,
    repsHeader: String,
    externalWeight: String,
    externalReps: String,
    allowNegWeight: Boolean,
    vibrationEnabled: Boolean,
    onStepWeight: (Int) -> Unit,
    onWeightCommit: (String) -> Unit,
    onStepReps: (Int) -> Unit,
    onRepsCommit: (String) -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val focusManager = LocalFocusManager.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = c.surfaceSubtle,
        border = BorderStroke(
            width = if (isActiveSide) 1.5.dp else 1.dp,
            color = if (isActiveSide) c.accent else c.hairline,
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (isActiveSide || isSideDone) c.accentTint else c.canvas),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = sideCode,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isActiveSide || isSideDone) c.accent else c.inkSecondary,
                        )
                    }
                    Text(
                        text = sideLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = c.inkPrimary,
                    )
                }
                if (isSideDone) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showWeight) {
                    CompactSplitNumericField(
                        label = weightHeader,
                        externalText = externalWeight,
                        keyboardType = KeyboardType.Decimal,
                        imeAction = if (showReps) ImeAction.Next else ImeAction.Done,
                        onImeNext = if (showReps) {
                            { focusManager.moveFocus(FocusDirection.Right) }
                        } else null,
                        allowNegative = allowNegWeight,
                        vibrationEnabled = vibrationEnabled,
                        onStep = onStepWeight,
                        onTextCommitted = onWeightCommit,
                        resetKey = "${setId}_${sideCode}_w",
                        modifier = Modifier.weight(1f),
                    )
                }
                if (showReps) {
                    CompactSplitNumericField(
                        label = repsHeader,
                        externalText = externalReps,
                        keyboardType = KeyboardType.Number,
                        vibrationEnabled = vibrationEnabled,
                        onStep = onStepReps,
                        onTextCommitted = onRepsCommit,
                        resetKey = "${setId}_${sideCode}_r",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactSplitNumericField(
    label: String,
    externalText: String,
    keyboardType: KeyboardType,
    onStep: (Int) -> Unit,
    onTextCommitted: (String) -> Unit,
    resetKey: String,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Done,
    onImeNext: (() -> Unit)? = null,
    allowNegative: Boolean = false,
    vibrationEnabled: Boolean = true,
) {
    val c = ForgeThemeTokens.colors
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val allowDecimal = keyboardType == KeyboardType.Decimal
    var localValue by remember(resetKey) {
        mutableStateOf(TextFieldValue(externalText, TextRange(externalText.length)))
    }
    var isFocused by remember(resetKey) { mutableStateOf(false) }

    LaunchedEffect(externalText, isFocused, resetKey) {
        if (!isFocused && localValue.text != externalText) {
            localValue = TextFieldValue(externalText, TextRange(externalText.length))
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.inkMuted,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val decDesc = stringResource(R.string.common_decrease_param, label)
            val incDesc = stringResource(R.string.common_increase_param, label)
            val inputDesc = stringResource(R.string.workout_input_desc, label)

            ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_workout_stepper_minus)) {
                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.canvas)
                        .clickable(role = Role.Button) {
                            if (vibrationEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            isFocused = false
                            focusManager.clearFocus(force = true)
                            onStep(-1)
                        }
                        .semantics { contentDescription = decDesc },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Remove, contentDescription = null, tint = c.inkPrimary, modifier = Modifier.size(16.dp))
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                shape = RoundedCornerShape(10.dp),
                color = c.canvas,
                border = if (isFocused) BorderStroke(1.dp, c.accent) else null,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp),
                ) {
                    BasicTextField(
                        value = localValue,
                        onValueChange = { next ->
                            val filtered = filterNumericInput(
                                raw = next.text,
                                allowDecimal = allowDecimal,
                                allowNegative = allowNegative,
                            )
                            val changed = filtered != localValue.text
                            localValue = if (filtered == next.text) {
                                next
                            } else {
                                TextFieldValue(filtered, TextRange(filtered.length))
                            }
                            if (changed) {
                                onTextCommitted(filtered)
                            }
                        },
                        singleLine = true,
                        cursorBrush = SolidColor(c.accent),
                        textStyle = ForgeNumericStyles.metricMedium.copy(
                            fontSize = 18.sp,
                            lineHeight = 22.sp,
                            color = c.inkPrimary,
                            textAlign = TextAlign.Center,
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = keyboardType,
                            imeAction = imeAction,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = {
                                if (onImeNext != null) onImeNext() else focusManager.moveFocus(FocusDirection.Down)
                            },
                            onDone = { focusManager.clearFocus(force = true) },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = inputDesc }
                            .onFocusChanged { focusState ->
                                val wasFocused = isFocused
                                isFocused = focusState.isFocused
                                if (!wasFocused && focusState.isFocused && localValue.text.isNotEmpty()) {
                                    localValue = localValue.copy(selection = TextRange(0, localValue.text.length))
                                } else if (wasFocused && !focusState.isFocused && localValue.text != externalText) {
                                    onTextCommitted(localValue.text)
                                }
                            },
                    )
                    if (localValue.text.isEmpty()) {
                        Text(
                            text = "—",
                            style = ForgeNumericStyles.metricMedium.copy(fontSize = 18.sp, lineHeight = 22.sp),
                            color = c.inkMuted,
                        )
                    }
                }
            }

            ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_workout_stepper_plus)) {
                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.canvas)
                        .clickable(role = Role.Button) {
                            if (vibrationEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            isFocused = false
                            focusManager.clearFocus(force = true)
                            onStep(1)
                        }
                        .semantics { contentDescription = incDesc },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = c.inkPrimary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private fun filterNumericInput(
    raw: String,
    allowDecimal: Boolean,
    allowNegative: Boolean,
): String {
    if (raw.isEmpty()) return ""
    val sb = StringBuilder(raw.length)
    var hasDecimal = false
    raw.forEachIndexed { idx, ch ->
        when {
            ch.isDigit() -> sb.append(ch)
            allowNegative && ch == '-' && idx == 0 && sb.isEmpty() -> sb.append(ch)
            allowDecimal && (ch == '.' || ch == ',') && !hasDecimal -> {
                hasDecimal = true
                sb.append(ch)
            }
        }
    }
    return sb.toString()
}

@Composable
private fun StepperButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    ForgeTooltipBox(tooltip = description) {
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
}

@Composable
private fun WorkoutElapsedClock(
    session: WorkoutSession,
    isPaused: Boolean,
) {
    val c = ForgeThemeTokens.colors
    // Isolated 1 Hz ticker so the workout screen root never recomposes every second.
    val nowMs by produceState(
        initialValue = System.currentTimeMillis(),
        session.id,
        isPaused,
        session.pausedAt,
        session.totalPausedMs,
    ) {
        while (!isPaused) {
            value = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000L)
        }
        value = System.currentTimeMillis()
    }
    Text(
        text = UnitConverter.formatDurationMs(session.netDurationMs(nowMs)),
        style = ForgeNumericStyles.metricMedium,
        color = if (isPaused) c.accent else c.inkSecondary,
        maxLines = 1,
    )
}
