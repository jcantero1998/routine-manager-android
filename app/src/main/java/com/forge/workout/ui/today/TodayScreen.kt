package com.forge.workout.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.data.auth.AuthState
import com.forge.workout.data.coaching.AppView
import com.forge.workout.data.sync.SyncStatus
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeHeroCard
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalChip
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
) {
    val vm: TodayViewModel = viewModel(factory = TodayViewModel.factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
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
                if (canSwitchToTrainer) {
                    ForgeTonalChip(
                        label = stringResource(R.string.app_mode_coach_chip),
                        selected = false,
                        onClick = {
                            container.appModeManager.setAppView(AppView.TRAINER)
                            onOpenCoachPortal()
                        },
                    )
                    Spacer(Modifier.width(4.dp))
                }
                if (authState is AuthState.SignedIn &&
                    (syncState.status == SyncStatus.SYNCING ||
                        syncState.status == SyncStatus.ERROR ||
                        syncState.pendingCount > 0 ||
                        syncState.fatalCount > 0)
                ) {
                    val hasError = syncState.status == SyncStatus.ERROR || syncState.fatalCount > 0
                    IconButton(
                        onClick = onOpenAccount,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = if (hasError) Icons.Outlined.WarningAmber else Icons.Outlined.CloudSync,
                            contentDescription = stringResource(R.string.home_sync_desc),
                            tint = if (hasError) c.destructive else c.accent,
                        )
                    }
                }
                IconButton(
                    onClick = onOpenAssistant,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = stringResource(R.string.home_assistant_desc),
                        tint = c.inkSecondary,
                    )
                }
                IconButton(
                    onClick = onOpenTimers,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Timer,
                        contentDescription = stringResource(R.string.home_timers_desc),
                        tint = c.inkSecondary,
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.home_settings_desc),
                        tint = c.inkSecondary,
                    )
                }
            }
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
                ForgeHeroCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active.session.status == SessionStatus.PAUSED) c.inkMuted else c.accent,
                                ),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = stringResource(
                                if (active.session.status == SessionStatus.PAUSED) {
                                    R.string.home_workout_paused_badge
                                } else {
                                    R.string.home_workout_in_progress_badge
                                },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active.session.status == SessionStatus.PAUSED) c.inkSecondary else c.accent,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = active.session.routineNameSnapshot.ifBlank { stringResource(R.string.common_empty_workout) },
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            R.string.home_sets_of_total,
                            active.totalCompletedSets,
                            active.totalSets,
                            UnitConverter.formatDurationMs(active.session.netDurationMs()),
                        ),
                        style = ForgeNumericStyles.metricSmall,
                        color = c.inkSecondary,
                    )
                    Spacer(Modifier.height(20.dp))
                    ForgePrimaryButton(
                        text = stringResource(R.string.home_continue_workout),
                        icon = Icons.Default.PlayArrow,
                        onClick = { onWorkoutStarted(false) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            heroRoutine != null -> {
                ForgeHeroCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenRoutine(heroRoutine.routine.id) },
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
                    val muscleNames = heroRoutine.items
                        .flatMap { it.exercise.muscleGroups }
                        .distinct()
                        .take(3)
                        .map { it.localizedLabel() }
                    val totalSets = heroRoutine.items.sumOf { it.prescription.targetSets }
                    val exCountStr = localizedPluralsExercises(heroRoutine.items.size)
                    val setCountStr = localizedPluralsSets(totalSets)
                    val heroMeta = buildList {
                        if (muscleNames.isNotEmpty()) add(muscleNames.joinToString(", "))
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
                        text = stringResource(R.string.home_start_workout),
                        icon = Icons.Default.PlayArrow,
                        onClick = { vm.startRoutine(heroRoutine.routine.id, onWorkoutStarted) },
                        modifier = Modifier.fillMaxWidth(),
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
                        text = stringResource(R.string.home_load_starter_pack),
                        onClick = vm::loadStarterPack,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    ) {
                        Text(
                            text = stringResource(R.string.home_create_routine),
                            style = MaterialTheme.typography.labelLarge,
                            color = c.inkPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onCreateRoutine)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                        Text(
                            text = stringResource(R.string.home_empty_workout_short),
                            style = MaterialTheme.typography.labelLarge,
                            color = c.inkSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { vm.startFreeWorkout { onWorkoutStarted(false) } }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.onboarding_open_from_home),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.accent,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenOnboarding)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.startFreeWorkout { onWorkoutStarted(false) } }
                    .padding(vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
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
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.inkMuted,
                    modifier = Modifier.size(20.dp),
                )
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
                    contentDescription = stringResource(R.string.home_open_last_session_desc),
                    tint = c.inkMuted,
                    modifier = Modifier.size(20.dp),
                )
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
            )
            Spacer(Modifier.height(8.dp))
            ForgeHairline()
            quickRoutines.forEach { rwe ->
                val scheduledToday = state.todayDate.dayOfWeek.value in rwe.routine.scheduledDays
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
                        val rowMuscles = rwe.items
                            .flatMap { it.exercise.muscleGroups }
                            .distinct()
                            .take(2)
                            .map { it.localizedLabel() }
                        val rowSets = rwe.items.sumOf { it.prescription.targetSets }
                        val rowSub = buildList {
                            if (rowMuscles.isNotEmpty()) add(rowMuscles.joinToString(", "))
                            add(localizedPluralsExercises(rwe.items.size))
                            if (rowSets > 0) add(localizedPluralsSets(rowSets))
                        }.joinToString(" · ")
                        Text(
                            text = rowSub,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (active == null) {
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(c.surfaceSubtle)
                                .clickable { vm.startRoutine(rwe.routine.id, onWorkoutStarted) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = stringResource(R.string.home_start_routine_desc, rwe.routine.name),
                                tint = c.inkPrimary,
                                modifier = Modifier.size(18.dp),
                            )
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
private fun WeekStripRow(
    weekStatus: List<WeekDayStatus>,
    locale: java.util.Locale,
) {
    if (weekStatus.isEmpty()) return
    val c = ForgeThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        weekStatus.forEach { day ->
            val letter = remember(day.isoDay, locale) {
                DayOfWeek.of(day.isoDay)
                    .getDisplayName(TextStyle.NARROW, locale)
                    .uppercase(locale)
            }
            Column(
                modifier = Modifier.weight(1f),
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
