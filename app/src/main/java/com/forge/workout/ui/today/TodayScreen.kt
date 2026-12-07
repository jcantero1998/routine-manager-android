package com.forge.workout.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.data.auth.AuthState
import com.forge.workout.data.coaching.AppView
import com.forge.workout.data.sync.SyncStatus
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ActiveWorkoutHeroCard
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeHeroCard
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedActiveTimerSummary
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedPluralsExercises
import com.forge.workout.ui.i18n.localizedPluralsSets
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

@Composable
fun TodayScreen(
    container: AppContainer,
    onOpenSettings: () -> Unit,
    onOpenAccount: () -> Unit = {},
    onOpenCoachPortal: () -> Unit = {},
    onOpenTimers: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    onOpenOnboarding: () -> Unit = {},
    onOpenMesocycle: (String) -> Unit = {},
    onOpenRoutinesTab: () -> Unit,
    onOpenRoutine: (String) -> Unit,
    onCreateRoutine: () -> Unit,
    onOpenSessionDetail: (String) -> Unit,
    onWorkoutStarted: (withWarmup: Boolean) -> Unit,
    restState: ActiveRestTimerState = ActiveRestTimerState(),
    onActiveHeroVisibleChanged: (Boolean) -> Unit = {},
) {
    val vm: TodayViewModel = viewModel(factory = TodayViewModel.factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val isStarting by vm.isStarting.collectAsStateWithLifecycle()
    val standaloneTimerState by container.standaloneTimersController.uiState.collectAsStateWithLifecycle()
    val authState by container.authManager.authState.collectAsStateWithLifecycle()
    val syncState by container.syncOrchestrator.state.collectAsStateWithLifecycle()
    val canSwitchToTrainer by container.appModeManager.canSwitchToTrainer.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val dateLabel = remember(state.todayDate, locale) {
        state.todayDate.format(DateTimeFormatter.ofPattern("EEEE, MMM d", locale))
            .uppercase(locale)
    }

    val active = state.activeSession
    val mesoToday = state.activeMesoToday
    val heroRoutine = state.suggestedRoutine
    val density = LocalDensity.current

    DisposableEffect(active?.session?.id) {
        if (active == null) {
            onActiveHeroVisibleChanged(false)
        }
        onDispose {
            onActiveHeroVisibleChanged(false)
        }
    }

    var heroNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active?.session?.id, active?.session?.status) {
        heroNowMs = System.currentTimeMillis()
        if (active?.session?.status == SessionStatus.IN_PROGRESS) {
            while (true) {
                delay(1000L)
                heroNowMs = System.currentTimeMillis()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))

        // Editorial Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (authState is AuthState.SignedIn &&
                    (syncState.status == SyncStatus.SYNCING ||
                        syncState.status == SyncStatus.ERROR ||
                        syncState.pendingCount > 0 ||
                        syncState.fatalCount > 0)
                ) {
                    val hasError = syncState.status == SyncStatus.ERROR || syncState.fatalCount > 0
                    ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.home_sync_desc),
                        onClick = onOpenAccount,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = if (hasError) Icons.Outlined.WarningAmber else Icons.Outlined.CloudSync,
                            contentDescription = stringResource(R.string.home_sync_desc),
                            tint = if (hasError) c.destructive else c.accent,
                        )
                    }
                }
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.home_settings_desc),
                    onClick = onOpenSettings,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.home_settings_desc),
                        tint = c.inkSecondary,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canSwitchToTrainer) {
                HomeQuickActionChip(
                    label = stringResource(R.string.app_mode_coach_chip),
                    icon = Icons.Outlined.Groups,
                    iconTint = c.accent,
                    tooltip = stringResource(R.string.tooltip_home_coach_portal),
                    onClick = {
                        container.appModeManager.setAppView(AppView.TRAINER)
                        onOpenCoachPortal()
                    },
                )
            }
            HomeQuickActionChip(
                label = stringResource(R.string.home_assistant_desc),
                icon = Icons.Outlined.AutoAwesome,
                tooltip = stringResource(R.string.tooltip_home_assistant),
                onClick = onOpenAssistant,
            )
            HomeQuickActionChip(
                label = stringResource(R.string.home_timers_desc),
                icon = Icons.Outlined.Timer,
                tooltip = stringResource(R.string.tooltip_home_timers),
                onClick = onOpenTimers,
            )
        }

        Spacer(Modifier.height(16.dp))

        if (state.isLoading) {
            return
        }

        // 7-day consistency strip directly on canvas (replaces streak/counter clutter)
        if (state.totalRoutinesCount > 0 || state.lastSession != null) {
            WeekStripRow(
                weekStatus = state.weekStatus,
                locale = locale,
            )
            Spacer(Modifier.height(16.dp))
        } else {
            Spacer(Modifier.height(6.dp))
        }

        // 1. Single Hero Spotlight
        when {
            active != null -> {
                val thresholdPx = with(density) { 80.dp.toPx() }
                ActiveWorkoutHeroCard(
                    sessionDetails = active,
                    restState = restState,
                    onContinueClick = { onWorkoutStarted(false) },
                    modifier = Modifier.onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            onActiveHeroVisibleChanged(coords.boundsInWindow().bottom > thresholdPx)
                        }
                    },
                )
            }

            heroRoutine != null -> {
                ForgeHeroCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenRoutine(heroRoutine.routine.id) },
                    tooltip = stringResource(R.string.tooltip_home_hero_routine),
                ) {
                    val badgeText = when {
                        mesoToday != null && heroRoutine.routine.id == mesoToday.routineId ->
                            stringResource(
                                R.string.home_today_meso_badge,
                                mesoToday.mesocycle.name.uppercase(locale),
                                mesoToday.weekIndex + 1,
                            )
                        state.isSuggestedDoneToday -> stringResource(R.string.home_done_today_badge)
                        state.isSuggestedScheduledToday -> stringResource(R.string.home_today_badge)
                        state.trainedToday -> stringResource(R.string.home_trained_today_next_badge)
                        else -> stringResource(R.string.home_up_next_badge)
                    }
                    val badgeColor = if (state.isSuggestedDoneToday) c.success else c.accent
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = heroRoutine.routine.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    val allHeroMuscles = heroRoutine.items
                        .flatMap { it.exercise.muscleGroups }
                        .distinct()
                    val heroMuscleText = if (allHeroMuscles.isEmpty()) {
                        ""
                    } else {
                        val shown = allHeroMuscles.take(3).map { it.localizedLabel() }.joinToString(", ")
                        val extra = allHeroMuscles.size - 3
                        if (extra > 0) "$shown +$extra" else shown
                    }
                    val totalSets = heroRoutine.items.sumOf { it.prescription.targetSets }
                    val exCountStr = localizedPluralsExercises(heroRoutine.items.size)
                    val setCountStr = localizedPluralsSets(totalSets)
                    val heroMeta = buildList {
                        if (heroMuscleText.isNotEmpty()) add(heroMuscleText)
                        add(exCountStr)
                        if (totalSets > 0) add(setCountStr)
                    }.joinToString(" · ")
                    Text(
                        text = heroMeta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val daysAgo = state.lastDoneDaysByRoutineId[heroRoutine.routine.id]
                    if (daysAgo != null) {
                        Spacer(Modifier.height(4.dp))
                        val recencyText = when (daysAgo) {
                            0 -> stringResource(R.string.home_last_done_today)
                            1 -> stringResource(R.string.home_last_done_yesterday)
                            else -> stringResource(R.string.home_last_done_days_ago, daysAgo)
                        }
                        Text(
                            text = recencyText,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkMuted,
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    ForgePrimaryButton(
                        text = stringResource(
                            if (state.isSuggestedDoneToday) R.string.home_train_again else R.string.home_start_workout,
                        ),
                        icon = Icons.Default.PlayArrow,
                        enabled = !isStarting,
                        loading = isStarting,
                        onClick = { vm.startRoutine(heroRoutine.routine.id, onWorkoutStarted) },
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(
                            if (mesoToday != null && heroRoutine.routine.id == mesoToday.routineId) {
                                R.string.tooltip_home_start_meso_today
                            } else {
                                R.string.tooltip_home_start_routine
                            },
                        ),
                    )
                }
            }

            else -> {
                ForgeHeroCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.home_get_started_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.home_ready_to_train),
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.inkPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.home_ready_to_train_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkSecondary,
                    )
                    Spacer(Modifier.height(20.dp))
                    ForgePrimaryButton(
                        text = stringResource(R.string.home_create_routine),
                        onClick = onCreateRoutine,
                        modifier = Modifier.fillMaxWidth(),
                        tooltip = stringResource(R.string.routines_new_desc),
                    )
                    Spacer(Modifier.height(14.dp))
                    ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_home_start_free),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text(
                            text = stringResource(R.string.home_empty_workout_short),
                            style = MaterialTheme.typography.labelLarge,
                            color = c.inkSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { vm.startFreeWorkout(onWorkoutStarted) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    ForgeTooltipBox(
                        tooltip = stringResource(R.string.tooltip_home_onboarding),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_open_from_home),
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenOnboarding)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // 2. Quick Free Workout Action Row & Active Block Hint
        state.activeMesoToday?.let { activeBlock ->
            Spacer(Modifier.height(14.dp))
            ForgeSurface(
                onClick = { onOpenMesocycle(activeBlock.mesocycle.id) },
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 16.dp,
                tooltip = stringResource(R.string.tooltip_home_active_meso),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                R.string.home_active_block_header,
                                activeBlock.weekIndex + 1,
                                activeBlock.mesocycle.weekCount,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accent,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = activeBlock.mesocycle.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = c.inkMuted,
                    )
                }
            }
        }

        val timerSummary = if (standaloneTimerState.isAnyActiveOrPaused) {
            localizedActiveTimerSummary(standaloneTimerState)
        } else null
        if (timerSummary != null) {
            Spacer(Modifier.height(14.dp))
            ForgeSurface(
                onClick = onOpenTimers,
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 16.dp,
                tooltip = stringResource(R.string.tooltip_home_running_timer),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = timerSummary,
                            style = ForgeNumericStyles.metricMedium,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = c.inkMuted,
                    )
                }
            }
        }

        if (active == null && heroRoutine != null) {
            Spacer(Modifier.height(16.dp))
            ForgeHairline()
            ForgeTooltipBox(
                tooltip = stringResource(R.string.tooltip_home_start_free),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isStarting) { vm.startFreeWorkout(onWorkoutStarted) }
                        .padding(vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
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
                            fontWeight = FontWeight.Medium,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = c.inkMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            ForgeHairline()
        }

        // 3. Last Workout Row (human-readable recency & duration before fallback routines)
        val last = state.lastSession
        if (last != null) {
            Spacer(Modifier.height(24.dp))
            ForgeSectionLabel(title = stringResource(R.string.home_last_workout_section))
            Spacer(Modifier.height(8.dp))
            ForgeHairline()
            ForgeTooltipBox(
                tooltip = stringResource(R.string.tooltip_home_last_workout),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSessionDetail(last.session.id) }
                        .padding(vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = last.session.routineNameSnapshot.ifBlank { stringResource(R.string.common_empty_workout) },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        val relativeDay = when (val daysAgo = state.lastSessionDaysAgo ?: 0) {
                            0 -> stringResource(R.string.common_today)
                            1 -> stringResource(R.string.common_yesterday)
                            else -> stringResource(R.string.common_days_ago, daysAgo)
                        }
                        val humanDur = formatHumanDuration(last.session.netDurationMs())
                        val setStr = localizedPluralsSets(last.totalCompletedSets)
                        val summary = buildString {
                            append(relativeDay)
                            append(" · ")
                            append(humanDur)
                            append(" · ")
                            append(setStr)
                            if (state.lastSessionVolumeKg > 0.0) {
                                append(" · ")
                                append(UnitConverter.formatVolume(state.lastSessionVolumeKg, state.settings.weightUnit))
                            }
                        }
                        Text(
                            text = summary,
                            style = ForgeNumericStyles.metricSmall,
                            color = c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = c.inkMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            ForgeHairline()
        }

        // 4. Hairline Quick Routine Rows
        val quickRoutines = state.allActiveRoutines
            .filter { it.routine.id != heroRoutine?.routine?.id }
            .ifEmpty { state.allActiveRoutines }
            .take(4)

        if (quickRoutines.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            ForgeSectionLabel(
                title = stringResource(R.string.home_routines_section),
                actionLabel = stringResource(R.string.home_routines_all),
                onActionClick = onOpenRoutinesTab,
                actionTooltip = stringResource(R.string.tooltip_nav_routines),
            )
            Spacer(Modifier.height(8.dp))
            ForgeHairline()
            quickRoutines.forEach { rwe ->
                val scheduledToday = state.todayDate.dayOfWeek.value in rwe.routine.scheduledDays
                ForgeTooltipBox(
                    tooltip = stringResource(R.string.tooltip_home_quick_routine),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenRoutine(rwe.routine.id) }
                            .padding(vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = rwe.routine.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (scheduledToday) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.common_today),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.accent,
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            val allRowMuscles = rwe.items
                                .flatMap { it.exercise.muscleGroups }
                                .distinct()
                            val rowMuscleText = if (allRowMuscles.isEmpty()) {
                                ""
                            } else {
                                val shown = allRowMuscles.take(2).map { it.localizedLabel() }.joinToString(", ")
                                val extra = allRowMuscles.size - 2
                                if (extra > 0) "$shown +$extra" else shown
                            }
                            val rowSets = rwe.items.sumOf { it.prescription.targetSets }
                            val rowSub = buildList {
                                if (rowMuscleText.isNotEmpty()) add(rowMuscleText)
                                add(localizedPluralsExercises(rwe.items.size))
                                if (rowSets > 0) add(localizedPluralsSets(rowSets))
                            }.joinToString(" · ")
                            Text(
                                text = rowSub,
                                style = ForgeNumericStyles.metricSmall,
                                color = c.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (active == null) {
                            Spacer(Modifier.width(8.dp))
                            val startRoutineDesc = stringResource(R.string.home_start_routine_desc, rwe.routine.name)
                            ForgeTooltipBox(tooltip = startRoutineDesc) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !isStarting) {
                                            vm.startRoutine(rwe.routine.id, onWorkoutStarted)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(c.surfaceSubtle),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = startRoutineDesc,
                                            tint = c.inkPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                ForgeHairline()
            }
        }

        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun HomeQuickActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    iconTint: Color = ForgeThemeTokens.colors.inkSecondary,
    tooltip: String = label,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    ForgeTooltipBox(tooltip = tooltip, modifier = modifier) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(percent = 50))
                .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(percent = 50),
        color = c.surfaceSubtle,
        border = null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = c.inkSecondary,
                maxLines = 1,
            )
        }
    }
    }
}

@Composable
private fun WeekStripRow(
    weekStatus: List<WeekDayStatus>,
    locale: java.util.Locale,
) {
    if (weekStatus.isEmpty()) return
    val c = ForgeThemeTokens.colors
    val todayLabel = stringResource(R.string.common_today)
    val trainedLabel = stringResource(R.string.common_done)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        weekStatus.forEach { day ->
            val dayOfWeek = DayOfWeek.of(day.isoDay)
            val letter = remember(day.isoDay, locale) {
                dayOfWeek.getDisplayName(TextStyle.NARROW, locale).uppercase(locale)
            }
            val fullDayName = remember(day.isoDay, locale) {
                dayOfWeek.getDisplayName(TextStyle.FULL, locale)
            }
            val dayDesc = buildString {
                append(fullDayName)
                if (day.isToday) append(", ").append(todayLabel)
                if (day.trained) append(", ").append(trainedLabel)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {
                        contentDescription = dayDesc
                        if (day.trained) {
                            stateDescription = trainedLabel
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium,
                    color = when {
                        day.isToday -> c.accent
                        day.trained -> c.inkPrimary
                        else -> c.inkMuted
                    },
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                day.trained -> c.accent
                                day.isToday -> c.inkMuted
                                else -> c.hairline
                            },
                        ),
                )
            }
        }
    }
}

@Composable
private fun formatHumanDuration(durationMs: Long): String {
    val totalMinutes = (durationMs / 60_000L).toInt()
    if (totalMinutes < 1) return stringResource(R.string.common_duration_less_min)
    if (totalMinutes < 60) return stringResource(R.string.common_duration_min, totalMinutes)
    val hours = totalMinutes / 60
    val remMins = totalMinutes % 60
    return stringResource(R.string.common_duration_hr_min, hours, remMins)
}
