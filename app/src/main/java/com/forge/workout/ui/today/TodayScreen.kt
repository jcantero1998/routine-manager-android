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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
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
import com.forge.workout.ui.components.ForgeHeroCard
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedActiveTimerSummary
import com.forge.workout.ui.i18n.localizedPluralsExercises
import com.forge.workout.ui.i18n.localizedPluralsSets
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.time.format.DateTimeFormatter
import java.util.Date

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
    val mesoRoutine = mesoToday?.routineId?.let { rId ->
        state.allActiveRoutines.firstOrNull { it.routine.id == rId }
    }
    val heroRoutine = mesoRoutine ?: state.scheduledTodayRoutines.firstOrNull() ?: state.fallbackRoutines.firstOrNull()
    val isScheduledToday = mesoRoutine != null || state.scheduledTodayRoutines.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))

        // Brand & Athletic Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(listOf(c.heroStart, c.accent)),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_brand_dumbbell),
                        contentDescription = stringResource(R.string.app_name),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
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
                        text = stringResource(R.string.nav_home),
                        style = MaterialTheme.typography.displaySmall,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
                        tint = c.accent,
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

        Spacer(Modifier.height(22.dp))

        if (state.isLoading) {
            return
        }

        // 1. Single Hero Spotlight
        when {
            active != null -> {
                ForgeHeroCard(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = RoundedCornerShape(percent = 50),
                        color = Color.White.copy(alpha = 0.18f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active.session.status == SessionStatus.PAUSED) {
                                            Color.White.copy(alpha = 0.65f)
                                        } else {
                                            Color.White
                                        },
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
                                color = Color.White,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = active.session.routineNameSnapshot.ifBlank { stringResource(R.string.common_empty_workout) },
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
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
                        color = Color.White.copy(alpha = 0.88f),
                    )
                    Spacer(Modifier.height(20.dp))
                    ForgePrimaryButton(
                        text = stringResource(R.string.home_continue_workout),
                        icon = Icons.Default.PlayArrow,
                        onClick = { onWorkoutStarted(false) },
                        containerColor = Color.White,
                        contentColor = c.heroStart,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            heroRoutine != null -> {
                ForgeHeroCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenRoutine(heroRoutine.routine.id) },
                ) {
                    Surface(
                        shape = RoundedCornerShape(percent = 50),
                        color = Color.White.copy(alpha = 0.18f),
                    ) {
                        Text(
                            text = when {
                                mesoToday != null && mesoRoutine != null ->
                                    stringResource(
                                        R.string.home_today_meso_badge,
                                        mesoToday.mesocycle.name.uppercase(locale),
                                        mesoToday.weekIndex + 1,
                                    )
                                isScheduledToday -> stringResource(R.string.home_today_badge)
                                else -> stringResource(R.string.home_up_next_badge)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = heroRoutine.routine.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    val exNames = heroRoutine.items.take(3).joinToString(" · ") { it.exercise.name }
                    val exCountStr = localizedPluralsExercises(heroRoutine.items.size)
                    Text(
                        text = if (exNames.isNotEmpty()) "$exCountStr · $exNames" else exCountStr,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.86f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(20.dp))
                    ForgePrimaryButton(
                        text = stringResource(R.string.home_start_workout),
                        icon = Icons.Default.PlayArrow,
                        onClick = { vm.startRoutine(heroRoutine.routine.id, onWorkoutStarted) },
                        containerColor = Color.White,
                        contentColor = c.heroStart,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            else -> {
                ForgeHeroCard(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = RoundedCornerShape(percent = 50),
                        color = Color.White.copy(alpha = 0.18f),
                    ) {
                        Text(
                            text = stringResource(R.string.home_get_started_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.home_ready_to_train),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.home_ready_to_train_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.86f),
                    )
                    Spacer(Modifier.height(20.dp))
                    ForgePrimaryButton(
                        text = stringResource(R.string.home_load_starter_pack),
                        onClick = vm::loadStarterPack,
                        containerColor = Color.White,
                        contentColor = c.heroStart,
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
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onCreateRoutine)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                        Text(
                            text = stringResource(R.string.home_empty_workout_short),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.84f),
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
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenOnboarding)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Weekly Momentum Strip
        if (state.allActiveRoutines.isNotEmpty() || state.weekWorkoutCount > 0 || state.currentStreak > 0) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HomeStatTile(
                    value = state.weekWorkoutCount.toString(),
                    label = stringResource(R.string.home_stat_week),
                    accentValue = true,
                    modifier = Modifier.weight(1f),
                )
                HomeStatTile(
                    value = state.currentStreak.toString(),
                    label = stringResource(R.string.home_stat_streak),
                    accentValue = false,
                    modifier = Modifier.weight(1f),
                )
                HomeStatTile(
                    value = state.totalRoutinesCount.toString(),
                    label = stringResource(R.string.home_stat_routines),
                    accentValue = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 2. Quick Empty Workout Action Row & Active Block Hint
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
            Spacer(Modifier.height(14.dp))
            ForgeSurface(
                onClick = { vm.startFreeWorkout { onWorkoutStarted(false) } },
                containerColor = c.surfaceSheet,
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.accentTint),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.home_start_empty_workout),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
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
            }
        }

        // 3. Elevated Quick Routine Cards
        val quickRoutines = state.allActiveRoutines
            .filter { it.routine.id != heroRoutine?.routine?.id }
            .ifEmpty { state.allActiveRoutines }
            .take(4)

        if (quickRoutines.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            ForgeSectionLabel(
                title = stringResource(R.string.home_routines_section),
                actionLabel = stringResource(R.string.common_all),
                onActionClick = onOpenRoutinesTab,
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                quickRoutines.forEach { rwe ->
                    val scheduledToday = state.todayDate.dayOfWeek.value in rwe.routine.scheduledDays
                    ForgeSurface(
                        onClick = { onOpenRoutine(rwe.routine.id) },
                        containerColor = c.surfaceSheet,
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.accentTint),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_brand_dumbbell),
                                    contentDescription = null,
                                    tint = c.accent,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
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
                                        Surface(
                                            shape = RoundedCornerShape(percent = 50),
                                            color = c.accentTint,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.common_today),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.accent,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = localizedPluralsExercises(rwe.items.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkSecondary,
                                )
                            }
                            if (active == null) {
                                Spacer(Modifier.width(10.dp))
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(c.accent)
                                        .clickable { vm.startRoutine(rwe.routine.id, onWorkoutStarted) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = stringResource(R.string.home_start_routine_desc, rwe.routine.name),
                                        tint = c.onAccent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Recent Activity Card
        val last = state.lastSession
        if (last != null) {
            Spacer(Modifier.height(24.dp))
            ForgeSectionLabel(title = stringResource(R.string.home_recent_section))
            Spacer(Modifier.height(10.dp))
            ForgeSurface(
                onClick = { onOpenSessionDetail(last.session.id) },
                containerColor = c.surfaceSheet,
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                        val dateStr = DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
                            .format(Date(last.session.startedAt))
                        val setStr = localizedPluralsSets(last.totalCompletedSets)
                        val summary = buildString {
                            append(dateStr)
                            append(" · ")
                            append(UnitConverter.formatDurationMs(last.session.netDurationMs()))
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
            }
        }

        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun HomeStatTile(
    value: String,
    label: String,
    accentValue: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    ForgeSurface(
        modifier = modifier,
        containerColor = c.surfaceSheet,
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Text(
            text = value,
            style = ForgeNumericStyles.metricMedium,
            fontWeight = FontWeight.Bold,
            color = if (accentValue) c.accent else c.inkPrimary,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
