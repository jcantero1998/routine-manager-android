package com.forge.workout.ui.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.flowOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.forge.workout.data.coaching.AppView
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.ui.account.AccountScreen
import com.forge.workout.ui.account.LoginScreen
import com.forge.workout.ui.account.ResetPasswordScreen
import com.forge.workout.ui.account.SignUpScreen
import com.forge.workout.ui.assistant.AssistantHistoryScreen
import com.forge.workout.ui.assistant.AssistantScreen
import com.forge.workout.ui.coaching.AcceptInvitationScreen
import com.forge.workout.ui.coaching.CoachClientDetailScreen
import com.forge.workout.ui.coaching.CoachClientsScreen
import com.forge.workout.ui.coaching.CoachInvitationsScreen
import com.forge.workout.ui.coaching.CoachSessionDetailScreen
import com.forge.workout.ui.coaching.MyTrainersScreen
import com.forge.workout.R
import com.forge.workout.ui.components.ActiveWorkoutMiniBar
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.exercises.ExerciseDetailScreen
import com.forge.workout.ui.exercises.ExerciseEditScreen
import com.forge.workout.ui.exercises.ExercisesScreen
import com.forge.workout.ui.help.HelpScreen
import com.forge.workout.ui.history.HistoryCompareScreen
import com.forge.workout.ui.history.LogPastWorkoutScreen
import com.forge.workout.ui.history.SessionDetailScreen
import com.forge.workout.ui.mesocycles.MesocycleDetailScreen
import com.forge.workout.ui.mesocycles.MesocycleFormScreen
import com.forge.workout.ui.mesocycles.MesocyclesListScreen
import com.forge.workout.ui.onboarding.OnboardingScreen
import com.forge.workout.ui.progress.ExerciseProgressScreen
import com.forge.workout.ui.progress.ProgressScreen
import com.forge.workout.ui.routines.RoutineBuilderScreen
import com.forge.workout.ui.routines.RoutineDetailScreen
import com.forge.workout.ui.routines.RoutineGeneratorScreen
import com.forge.workout.ui.routines.RoutineTemplatesScreen
import com.forge.workout.ui.routines.RoutinesScreen
import com.forge.workout.ui.settings.SettingsScreen
import com.forge.workout.ui.theme.ForgeThemeTokens
import com.forge.workout.ui.timers.TimersScreen
import com.forge.workout.ui.today.TodayScreen
import com.forge.workout.ui.workout.ActiveWorkoutScreen
import com.forge.workout.ui.workout.WarmupScreen
import com.forge.workout.ui.workout.WorkoutSummaryScreen

enum class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME("home", "Home", Icons.Outlined.Home),
    ROUTINES("routines", "Routines", Icons.Outlined.Layers),
    EXERCISES("exercises", "Exercises", Icons.Outlined.FitnessCenter),
    PROGRESS("progress", "Progress", Icons.AutoMirrored.Outlined.ShowChart),
}

enum class TrainerBottomTab(
    val route: String,
    val icon: ImageVector,
) {
    CLIENTS("coach_clients", Icons.Outlined.Groups),
    INVITATIONS("coach_invitations", Icons.Outlined.MailOutline),
}

object ForgeRoutes {
    const val HOME = "home"
    const val ROUTINES = "routines"
    const val EXERCISES = "exercises"
    const val PROGRESS = "progress"

    const val EXERCISE_DETAIL = "exercise/{exerciseId}"
    const val EXERCISE_EDIT = "exercise_edit?exerciseId={exerciseId}&templateId={templateId}"
    const val ROUTINE_DETAIL = "routine/{routineId}"
    const val ROUTINE_EDIT = "routine_edit?routineId={routineId}"
    const val WORKOUT_WARMUP = "workout_warmup"
    const val WORKOUT_ACTIVE = "workout_active"
    const val WORKOUT_SUMMARY = "workout_summary/{sessionId}"
    const val HISTORY_DETAIL = "history_detail/{sessionId}"
    const val HISTORY_COMPARE = "history_compare?a={a}&b={b}"
    const val HISTORY_LOG = "history_log?routineId={routineId}"
    const val EXERCISE_PROGRESS = "exercise_progress/{exerciseId}"
    const val ROUTINE_TEMPLATES = "routine_templates"
    const val ROUTINE_GENERATOR = "routine_generator"
    const val MESOCYCLES = "mesocycles"
    const val MESOCYCLE_DETAIL = "mesocycle/{mesocycleId}"
    const val MESOCYCLE_EDIT = "mesocycle_edit?mesocycleId={mesocycleId}"
    const val TIMERS = "timers"
    const val SETTINGS = "settings"
    const val ACCOUNT = "account"
    const val AUTH_LOGIN = "auth_login"
    const val AUTH_SIGNUP = "auth_signup"
    const val AUTH_RESET = "auth_reset?recovery={recovery}"
    const val MY_TRAINERS = "my_trainers"
    const val INVITE_ACCEPT = "invite_accept?token={token}&autoSubmit={autoSubmit}"
    const val COACH_CLIENTS = "coach_clients"
    const val COACH_INVITATIONS = "coach_invitations"
    const val COACH_CLIENT_DETAIL = "coach_client/{clientId}"
    const val COACH_SESSION_DETAIL = "coach_client/{clientId}/session/{sessionId}"
    const val ASSISTANT = "assistant"
    const val ASSISTANT_HISTORY = "assistant_history"
    const val ONBOARDING = "onboarding"
    const val HELP = "help"

    fun authReset(recovery: Boolean = false) = "auth_reset?recovery=$recovery"
    fun inviteAccept(token: String? = null, autoSubmit: Boolean = false): String =
        if (!token.isNullOrBlank()) {
            "invite_accept?token=${Uri.encode(token)}&autoSubmit=$autoSubmit"
        } else {
            "invite_accept?autoSubmit=false"
        }
    fun coachClientDetail(clientId: String) = "coach_client/${Uri.encode(clientId)}"
    fun coachSessionDetail(clientId: String, sessionId: String) =
        "coach_client/${Uri.encode(clientId)}/session/${Uri.encode(sessionId)}"

    fun mesocycleDetail(id: String) = "mesocycle/${Uri.encode(id)}"
    fun mesocycleEdit(id: String? = null) =
        if (id != null) "mesocycle_edit?mesocycleId=${Uri.encode(id)}" else "mesocycle_edit"

    fun exerciseDetail(id: String) = "exercise/${Uri.encode(id)}"
    fun exerciseEdit(id: String? = null, templateId: String? = null): String {
        val params = buildList {
            if (id != null) add("exerciseId=${Uri.encode(id)}")
            if (templateId != null) add("templateId=${Uri.encode(templateId)}")
        }
        return if (params.isEmpty()) "exercise_edit" else "exercise_edit?${params.joinToString("&")}"
    }
    fun routineDetail(id: String) = "routine/${Uri.encode(id)}"
    fun routineEdit(id: String? = null) =
        if (id != null) "routine_edit?routineId=${Uri.encode(id)}" else "routine_edit"
    fun workoutSummary(sessionId: String) = "workout_summary/${Uri.encode(sessionId)}"
    fun historyDetail(sessionId: String) = "history_detail/${Uri.encode(sessionId)}"
    fun historyCompare(a: String, b: String) = "history_compare?a=${Uri.encode(a)}&b=${Uri.encode(b)}"
    fun historyLog(routineId: String? = null) =
        if (routineId != null) "history_log?routineId=${Uri.encode(routineId)}" else "history_log"
    fun exerciseProgress(exerciseId: String) = "exercise_progress/${Uri.encode(exerciseId)}"
}

private const val KEY_CREATED_EXERCISE_ID = "created_exercise_id"

@Composable
fun ForgeAppShell(
    container: AppContainer,
    activeSession: WorkoutSessionWithDetails?,
    restTimerState: ActiveRestTimerState,
    openWorkoutSignal: Int,
    onConsumedOpenWorkoutSignal: () -> Unit = {},
    openRoutinesSignal: Int = 0,
    onConsumedOpenRoutinesSignal: () -> Unit = {},
    onDismissRecoveryForIntent: () -> Unit = {},
    pendingSharedRoutineText: String? = null,
    onConsumedSharedRoutineText: () -> Unit = {},
    pendingPasswordRecovery: Boolean = false,
    onConsumedPasswordRecovery: () -> Unit = {},
    pendingInviteToken: String? = null,
    onConsumedInviteToken: () -> Unit = {},
    sessionBootChecked: Boolean = true,
    legacyMigrationBootChecked: Boolean = true,
    suppressOnboarding: Boolean = false,
    pendingOpenLogin: Boolean = false,
    onConsumedOpenLogin: () -> Unit = {},
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    var progressSelectedSegment by rememberSaveable { mutableIntStateOf(0) }
    var isHomeHeroVisible by remember { mutableStateOf(false) }
    val appView by container.appModeManager.appView.collectAsStateWithLifecycle()
    val canSwitchToTrainer by container.appModeManager.canSwitchToTrainer.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    val loadedSettings by container.settingsRepository.settingsFlow
        .collectAsStateWithLifecycle(initialValue = null)
    // Only observe COUNT(*) emptiness while onboarding has not yet been completed so normal
    // sessions never subscribe to full Room tables at the navigation root.
    val libraryEmptyFlow = remember(loadedSettings?.onboardingCompleted) {
        if (loadedSettings?.onboardingCompleted == false) container.isLibraryEmptyFlow else flowOf(false)
    }
    val isLibraryEmpty by libraryEmptyFlow.collectAsStateWithLifecycle(initialValue = null)
    var autoPromptedOnboarding by rememberSaveable { mutableStateOf(false) }
    var onboardingAutoOpened by rememberSaveable { mutableStateOf(false) }
    var bootResolved by rememberSaveable { mutableStateOf(false) }
    var awaitingInitialOnboardingRoute by remember { mutableStateOf(false) }

    LaunchedEffect(
        loadedSettings,
        isLibraryEmpty,
        activeSession,
        sessionBootChecked,
        legacyMigrationBootChecked,
        currentRoute,
        pendingInviteToken,
        pendingPasswordRecovery,
        pendingSharedRoutineText,
        suppressOnboarding,
        bootResolved,
    ) {
        val s = loadedSettings ?: return@LaunchedEffect
        val empty = isLibraryEmpty ?: return@LaunchedEffect
        if (!sessionBootChecked || !legacyMigrationBootChecked) return@LaunchedEffect

        val isEmpty = empty && activeSession == null
        val needsOnboarding = !s.onboardingCompleted && isEmpty

        if (!needsOnboarding) {
            autoPromptedOnboarding = false
            if (awaitingInitialOnboardingRoute) {
                awaitingInitialOnboardingRoute = false
            }
            if (onboardingAutoOpened && currentRoute == ForgeRoutes.ONBOARDING) {
                onboardingAutoOpened = false
                navController.popBackStack(ForgeRoutes.HOME, inclusive = false)
            }
            if (!bootResolved) {
                bootResolved = true
            }
        } else if (
            !suppressOnboarding &&
            !autoPromptedOnboarding &&
            currentRoute != ForgeRoutes.ONBOARDING &&
            currentRoute != ForgeRoutes.AUTH_LOGIN &&
            pendingInviteToken.isNullOrBlank() &&
            !pendingPasswordRecovery &&
            pendingSharedRoutineText.isNullOrBlank()
        ) {
            autoPromptedOnboarding = true
            onboardingAutoOpened = true
            if (!bootResolved) {
                awaitingInitialOnboardingRoute = true
            }
            navController.navigate(ForgeRoutes.ONBOARDING) {
                popUpTo(ForgeRoutes.HOME) { inclusive = false }
                launchSingleTop = true
            }
        } else if (!bootResolved) {
            if (!awaitingInitialOnboardingRoute || currentRoute == ForgeRoutes.ONBOARDING || suppressOnboarding) {
                awaitingInitialOnboardingRoute = false
                bootResolved = true
            }
        }
    }

    val clientTabRoutes = remember { BottomTab.entries.map { it.route }.toSet() }
    val trainerTabRoutes = remember { TrainerBottomTab.entries.map { it.route }.toSet() }
    val isTrainerBar = currentRoute in trainerTabRoutes && canSwitchToTrainer
    val isClientBar = currentRoute in clientTabRoutes
    val showBottomChrome = isTrainerBar || isClientBar

    var previousRoute by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(currentRoute) {
        val prev = previousRoute
        previousRoute = currentRoute
        if (prev?.startsWith("coach_") == true && currentRoute in clientTabRoutes) {
            container.appModeManager.setAppView(AppView.CLIENT)
        }
    }

    val openTrainerPortal: () -> Unit = {
        container.appModeManager.setAppView(AppView.TRAINER)
        navController.navigate(ForgeRoutes.COACH_CLIENTS) {
            popUpTo(ForgeRoutes.HOME) { inclusive = false }
            launchSingleTop = true
        }
    }

    LaunchedEffect(openWorkoutSignal, activeSession, sessionBootChecked) {
        if (openWorkoutSignal > 0 && sessionBootChecked) {
            if (activeSession != null) {
                onDismissRecoveryForIntent()
                navController.navigate(ForgeRoutes.WORKOUT_ACTIVE) {
                    launchSingleTop = true
                }
            }
            onConsumedOpenWorkoutSignal()
        }
    }

    LaunchedEffect(openRoutinesSignal) {
        if (openRoutinesSignal > 0) {
            navController.navigate(ForgeRoutes.ROUTINES) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = false
            }
            onConsumedOpenRoutinesSignal()
        }
    }

    LaunchedEffect(pendingSharedRoutineText) {
        if (!pendingSharedRoutineText.isNullOrBlank()) {
            navController.navigate(ForgeRoutes.ROUTINES) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = false
            }
        }
    }

    LaunchedEffect(pendingPasswordRecovery) {
        if (pendingPasswordRecovery) {
            navController.navigate(ForgeRoutes.authReset(recovery = true)) {
                launchSingleTop = true
            }
            onConsumedPasswordRecovery()
        }
    }

    LaunchedEffect(pendingInviteToken) {
        val tok = pendingInviteToken
        if (!tok.isNullOrBlank()) {
            navController.navigate(ForgeRoutes.inviteAccept(tok, autoSubmit = false)) {
                launchSingleTop = true
            }
            onConsumedInviteToken()
        }
    }

    LaunchedEffect(pendingOpenLogin) {
        if (pendingOpenLogin) {
            navController.navigate(ForgeRoutes.AUTH_LOGIN) {
                launchSingleTop = true
            }
            onConsumedOpenLogin()
        }
    }

    LaunchedEffect(appView, currentRoute) {
        if (appView == AppView.CLIENT && currentRoute?.startsWith("coach_") == true) {
            navController.navigate(ForgeRoutes.HOME) {
                popUpTo(ForgeRoutes.HOME) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(container) {
        container.aiAssistantController.navigationEvents.collect { target ->
            when (target) {
                "dashboard" -> navController.navigate(ForgeRoutes.HOME) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = false
                }
                "routines" -> navController.navigate(ForgeRoutes.ROUTINES) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                "exercises" -> navController.navigate(ForgeRoutes.EXERCISES) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                "history" -> {
                    progressSelectedSegment = 0
                    navController.navigate(ForgeRoutes.PROGRESS) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                "metrics" -> {
                    progressSelectedSegment = 2
                    navController.navigate(ForgeRoutes.PROGRESS) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                "timer" -> navController.navigate(ForgeRoutes.TIMERS) {
                    launchSingleTop = true
                }
                "settings" -> navController.navigate(ForgeRoutes.SETTINGS) {
                    launchSingleTop = true
                }
                "workout_active" -> navController.navigate(ForgeRoutes.WORKOUT_ACTIVE) {
                    launchSingleTop = true
                }
            }
        }
    }

    val c = ForgeThemeTokens.colors

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
        containerColor = c.canvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomChrome) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.canvas)
                        .navigationBarsPadding(),
                ) {
                    val showMiniBar = activeSession != null && (currentRoute != ForgeRoutes.HOME || !isHomeHeroVisible)
                    AnimatedVisibility(
                        visible = showMiniBar,
                        enter = expandVertically(
                            expandFrom = Alignment.Bottom,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ) + slideInVertically(
                            initialOffsetY = { -it / 2 },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ) + fadeIn(animationSpec = tween(200)),
                        exit = shrinkVertically(
                            shrinkTowards = Alignment.Bottom,
                            animationSpec = tween(180),
                        ) + slideOutVertically(
                            targetOffsetY = { -it / 2 },
                            animationSpec = tween(180),
                        ) + fadeOut(animationSpec = tween(150)),
                    ) {
                        val sessionForBar = activeSession
                        if (sessionForBar != null) {
                            ActiveWorkoutMiniBar(
                                sessionDetails = sessionForBar,
                                restState = restTimerState,
                                onResumeClick = {
                                    navController.navigate(ForgeRoutes.WORKOUT_ACTIVE) {
                                        launchSingleTop = true
                                    }
                                },
                            )
                        }
                    }
                    ForgeHairline(color = c.hairline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isTrainerBar) {
                            TrainerBottomTab.entries.forEach { tab ->
                                val selected = navBackStackEntry?.destination?.hierarchy?.any {
                                    it.route == tab.route
                                } == true
                                val trainerTabTooltip = stringResource(
                                    when (tab) {
                                        TrainerBottomTab.CLIENTS -> R.string.tooltip_nav_coach_clients
                                        TrainerBottomTab.INVITATIONS -> R.string.tooltip_nav_coach_invitations
                                    },
                                )
                                ForgeTooltipBox(
                                    tooltip = trainerTabTooltip,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .selectable(
                                                selected = selected,
                                                role = Role.Tab,
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = ripple(bounded = true, color = c.accent),
                                                onClick = {
                                                    if (!selected) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    navController.navigate(tab.route) {
                                                        popUpTo(ForgeRoutes.COACH_CLIENTS) {
                                                            saveState = true
                                                        }
                                                        launchSingleTop = true
                                                        restoreState = tab.route != ForgeRoutes.COACH_CLIENTS
                                                    }
                                                },
                                            )
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        val tabLabel = tab.localizedLabel()
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = null,
                                            tint = if (selected) c.accent else c.inkMuted,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = tabLabel,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) c.accent else c.inkMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        } else {
                            BottomTab.entries.forEach { tab ->
                                val selected = navBackStackEntry?.destination?.hierarchy?.any {
                                    it.route == tab.route
                                } == true
                                val tabTooltip = stringResource(
                                    when (tab) {
                                        BottomTab.HOME -> R.string.tooltip_nav_home
                                        BottomTab.ROUTINES -> R.string.tooltip_nav_routines
                                        BottomTab.EXERCISES -> R.string.tooltip_nav_exercises
                                        BottomTab.PROGRESS -> R.string.tooltip_nav_progress
                                    },
                                )
                                ForgeTooltipBox(
                                    tooltip = tabTooltip,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .selectable(
                                                selected = selected,
                                                role = Role.Tab,
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = ripple(bounded = true, color = c.accent),
                                                onClick = {
                                                    if (!selected) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    navController.navigate(tab.route) {
                                                        popUpTo(navController.graph.findStartDestination().id) {
                                                            saveState = true
                                                        }
                                                        launchSingleTop = true
                                                        restoreState = !selected && tab.route != ForgeRoutes.HOME
                                                    }
                                                },
                                            )
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        val tabLabel = tab.localizedLabel()
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = null,
                                            tint = if (selected) c.accent else c.inkMuted,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = tabLabel,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) c.accent else c.inkMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ForgeRoutes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(
                route = ForgeRoutes.HOME,
                exitTransition = {
                    if (targetState.destination.route == ForgeRoutes.ONBOARDING && onboardingAutoOpened) {
                        ExitTransition.None
                    } else {
                        null
                    }
                },
            ) {
                TodayScreen(
                    container = container,
                    onOpenSettings = { navController.navigate(ForgeRoutes.SETTINGS) },
                    onOpenAccount = { navController.navigate(ForgeRoutes.ACCOUNT) },
                    onOpenCoachPortal = openTrainerPortal,
                    onOpenTimers = { navController.navigate(ForgeRoutes.TIMERS) },
                    onOpenAssistant = { navController.navigate(ForgeRoutes.ASSISTANT) },
                    onOpenOnboarding = {
                        onboardingAutoOpened = false
                        navController.navigate(ForgeRoutes.ONBOARDING)
                    },
                    onOpenMesocycle = { mId -> navController.navigate(ForgeRoutes.mesocycleDetail(mId)) },
                    onOpenRoutinesTab = {
                        navController.navigate(ForgeRoutes.ROUTINES) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = false
                        }
                    },
                    onOpenRoutine = { id -> navController.navigate(ForgeRoutes.routineDetail(id)) },
                    onCreateRoutine = { navController.navigate(ForgeRoutes.routineEdit(null)) },
                    onOpenSessionDetail = { id -> navController.navigate(ForgeRoutes.historyDetail(id)) },
                    onWorkoutStarted = { withWarmup ->
                        val dest = if (withWarmup) ForgeRoutes.WORKOUT_WARMUP else ForgeRoutes.WORKOUT_ACTIVE
                        navController.navigate(dest) { launchSingleTop = true }
                    },
                    restState = restTimerState,
                    onActiveHeroVisibleChanged = { isHomeHeroVisible = it },
                )
            }

            composable(ForgeRoutes.ROUTINES) {
                RoutinesScreen(
                    container = container,
                    onOpenRoutine = { id -> navController.navigate(ForgeRoutes.routineDetail(id)) },
                    onCreateRoutine = { navController.navigate(ForgeRoutes.routineEdit(null)) },
                    onEditRoutine = { id -> navController.navigate(ForgeRoutes.routineEdit(id)) },
                    onWorkoutStarted = { withWarmup ->
                        val dest = if (withWarmup) ForgeRoutes.WORKOUT_WARMUP else ForgeRoutes.WORKOUT_ACTIVE
                        navController.navigate(dest) { launchSingleTop = true }
                    },
                    onOpenTemplates = { navController.navigate(ForgeRoutes.ROUTINE_TEMPLATES) },
                    onOpenGenerator = { navController.navigate(ForgeRoutes.ROUTINE_GENERATOR) },
                    onOpenMesocycles = { navController.navigate(ForgeRoutes.MESOCYCLES) },
                    initialShareText = pendingSharedRoutineText,
                    onConsumedShareText = onConsumedSharedRoutineText,
                )
            }

            composable(ForgeRoutes.EXERCISES) {
                ExercisesScreen(
                    container = container,
                    onOpenExercise = { id -> navController.navigate(ForgeRoutes.exerciseDetail(id)) },
                    onCreateExercise = { navController.navigate(ForgeRoutes.exerciseEdit(null)) },
                    onCreateFromTemplate = { tplId ->
                        navController.navigate(ForgeRoutes.exerciseEdit(templateId = tplId))
                    },
                )
            }

            composable(ForgeRoutes.PROGRESS) {
                ProgressScreen(
                    container = container,
                    selectedSegment = progressSelectedSegment,
                    onSelectSegment = { progressSelectedSegment = it },
                    onOpenExerciseProgress = { id -> navController.navigate(ForgeRoutes.exerciseProgress(id)) },
                    onOpenSession = { id -> navController.navigate(ForgeRoutes.historyDetail(id)) },
                    onCompareSessions = { a, b -> navController.navigate(ForgeRoutes.historyCompare(a, b)) },
                    onLogPastWorkout = { navController.navigate(ForgeRoutes.historyLog(null)) },
                )
            }

            composable(
                route = ForgeRoutes.EXERCISE_DETAIL,
                arguments = listOf(navArgument("exerciseId") { type = NavType.StringType }),
            ) { entry ->
                val exId = entry.arguments?.getString("exerciseId").orEmpty()
                ExerciseDetailScreen(
                    exerciseId = exId,
                    container = container,
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(ForgeRoutes.exerciseEdit(id)) },
                    onOpenProgress = { id -> navController.navigate(ForgeRoutes.exerciseProgress(id)) },
                    onOpenAlternative = { id -> navController.navigate(ForgeRoutes.exerciseDetail(id)) },
                    onOpenRoutine = { id -> navController.navigate(ForgeRoutes.routineDetail(id)) },
                    onDuplicated = { copyId ->
                        navController.navigate(ForgeRoutes.exerciseDetail(copyId)) {
                            popUpTo(ForgeRoutes.EXERCISE_DETAIL) { inclusive = true }
                        }
                    },
                )
            }

            composable(
                route = ForgeRoutes.EXERCISE_EDIT,
                arguments = listOf(
                    navArgument("exerciseId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("templateId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val exId = entry.arguments?.getString("exerciseId")
                val tplId = entry.arguments?.getString("templateId")
                ExerciseEditScreen(
                    exerciseId = exId,
                    templateId = tplId,
                    container = container,
                    onBack = { navController.popBackStack() },
                    onSaved = { savedId ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            KEY_CREATED_EXERCISE_ID,
                            savedId,
                        )
                        navController.popBackStack()
                    },
                )
            }

            composable(
                route = ForgeRoutes.ROUTINE_DETAIL,
                arguments = listOf(navArgument("routineId") { type = NavType.StringType }),
            ) { entry ->
                val rtId = entry.arguments?.getString("routineId").orEmpty()
                RoutineDetailScreen(
                    routineId = rtId,
                    container = container,
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(ForgeRoutes.routineEdit(id)) },
                    onOpenExercise = { id -> navController.navigate(ForgeRoutes.exerciseDetail(id)) },
                    onDuplicated = { copyId ->
                        navController.navigate(ForgeRoutes.routineDetail(copyId)) {
                            popUpTo(ForgeRoutes.ROUTINE_DETAIL) { inclusive = true }
                        }
                    },
                    onStartWorkout = { withWarmup ->
                        val dest = if (withWarmup) ForgeRoutes.WORKOUT_WARMUP else ForgeRoutes.WORKOUT_ACTIVE
                        navController.navigate(dest) { launchSingleTop = true }
                    },
                    onLogPastWorkout = { rId ->
                        navController.navigate(ForgeRoutes.historyLog(rId))
                    },
                )
            }

            composable(
                route = ForgeRoutes.ROUTINE_EDIT,
                arguments = listOf(navArgument("routineId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }),
            ) { entry ->
                val rtId = entry.arguments?.getString("routineId")
                val createdExId by entry.savedStateHandle
                    .getStateFlow<String?>(KEY_CREATED_EXERCISE_ID, null)
                    .collectAsStateWithLifecycle()

                RoutineBuilderScreen(
                    routineId = rtId,
                    newlyCreatedExerciseId = createdExId,
                    onConsumedNewExerciseId = {
                        entry.savedStateHandle[KEY_CREATED_EXERCISE_ID] = null
                    },
                    container = container,
                    onBack = { navController.popBackStack() },
                    onCreateNewExercise = { navController.navigate(ForgeRoutes.exerciseEdit(null)) },
                    onSaved = { savedId ->
                        if (rtId == null) {
                            navController.navigate(ForgeRoutes.routineDetail(savedId)) {
                                popUpTo(ForgeRoutes.ROUTINE_EDIT) { inclusive = true }
                            }
                        } else {
                            navController.popBackStack()
                        }
                    },
                )
            }

            composable(ForgeRoutes.WORKOUT_WARMUP) {
                WarmupScreen(
                    container = container,
                    onContinueToWorkout = {
                        navController.navigate(ForgeRoutes.WORKOUT_ACTIVE) {
                            popUpTo(ForgeRoutes.WORKOUT_WARMUP) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onCancelWorkout = { navController.popBackStack() },
                )
            }

            composable(ForgeRoutes.WORKOUT_ACTIVE) { entry ->
                val createdExId by entry.savedStateHandle
                    .getStateFlow<String?>(KEY_CREATED_EXERCISE_ID, null)
                    .collectAsStateWithLifecycle()

                ActiveWorkoutScreen(
                    container = container,
                    newlyCreatedExerciseId = createdExId,
                    onConsumedNewExerciseId = {
                        entry.savedStateHandle[KEY_CREATED_EXERCISE_ID] = null
                    },
                    onMinimize = { navController.popBackStack() },
                    onOpenWarmup = { navController.navigate(ForgeRoutes.WORKOUT_WARMUP) },
                    onWorkoutFinished = { sessionId ->
                        navController.navigate(ForgeRoutes.workoutSummary(sessionId)) {
                            popUpTo(ForgeRoutes.WORKOUT_ACTIVE) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onWorkoutDiscarded = { navController.popBackStack() },
                    onCreateNewExercise = { navController.navigate(ForgeRoutes.exerciseEdit(null)) },
                    onOpenExerciseDetail = { exId -> navController.navigate(ForgeRoutes.exerciseDetail(exId)) },
                )
            }

            composable(
                route = ForgeRoutes.WORKOUT_SUMMARY,
                arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
            ) { entry ->
                val sId = entry.arguments?.getString("sessionId").orEmpty()
                WorkoutSummaryScreen(
                    sessionId = sId,
                    container = container,
                    onDone = {
                        navController.navigate(ForgeRoutes.HOME) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = false
                            }
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = ForgeRoutes.HISTORY_DETAIL,
                arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
            ) { entry ->
                val sId = entry.arguments?.getString("sessionId").orEmpty()
                SessionDetailScreen(
                    sessionId = sId,
                    container = container,
                    onBack = { navController.popBackStack() },
                    onRepeated = {
                        navController.navigate(ForgeRoutes.WORKOUT_ACTIVE) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = ForgeRoutes.HISTORY_COMPARE,
                arguments = listOf(
                    navArgument("a") { type = NavType.StringType; defaultValue = "" },
                    navArgument("b") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { entry ->
                val a = entry.arguments?.getString("a").orEmpty()
                val b = entry.arguments?.getString("b").orEmpty()
                HistoryCompareScreen(
                    sessionAId = a,
                    sessionBId = b,
                    container = container,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = ForgeRoutes.HISTORY_LOG,
                arguments = listOf(
                    navArgument("routineId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val rId = entry.arguments?.getString("routineId")
                LogPastWorkoutScreen(
                    routineId = rId,
                    container = container,
                    onBack = { navController.popBackStack() },
                    onSaved = { newSessionId ->
                        navController.navigate(ForgeRoutes.historyDetail(newSessionId)) {
                            popUpTo(ForgeRoutes.HISTORY_LOG) { inclusive = true }
                        }
                    },
                )
            }

            composable(
                route = ForgeRoutes.EXERCISE_PROGRESS,
                arguments = listOf(navArgument("exerciseId") { type = NavType.StringType }),
            ) { entry ->
                val exId = entry.arguments?.getString("exerciseId").orEmpty()
                ExerciseProgressScreen(
                    exerciseId = exId,
                    container = container,
                    onBack = { navController.popBackStack() },
                    onOpenSession = { sId -> navController.navigate(ForgeRoutes.historyDetail(sId)) },
                )
            }

            composable(ForgeRoutes.ROUTINE_TEMPLATES) {
                RoutineTemplatesScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onApplied = {
                        val cameFromOnboarding =
                            navController.previousBackStackEntry?.destination?.route == ForgeRoutes.ONBOARDING
                        if (cameFromOnboarding) {
                            onboardingAutoOpened = false
                            navController.navigate(ForgeRoutes.ROUTINES) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = false
                                }
                                launchSingleTop = true
                            }
                        } else {
                            navController.popBackStack()
                        }
                    },
                )
            }

            composable(ForgeRoutes.ROUTINE_GENERATOR) {
                RoutineGeneratorScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onSaved = {
                        val cameFromOnboarding =
                            navController.previousBackStackEntry?.destination?.route == ForgeRoutes.ONBOARDING
                        if (cameFromOnboarding) {
                            onboardingAutoOpened = false
                            navController.navigate(ForgeRoutes.ROUTINES) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = false
                                }
                                launchSingleTop = true
                            }
                        } else {
                            navController.popBackStack()
                        }
                    },
                )
            }

            composable(ForgeRoutes.MESOCYCLES) {
                MesocyclesListScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onOpenMesocycle = { mId -> navController.navigate(ForgeRoutes.mesocycleDetail(mId)) },
                    onCreateMesocycle = { navController.navigate(ForgeRoutes.mesocycleEdit(null)) },
                )
            }

            composable(
                route = ForgeRoutes.MESOCYCLE_DETAIL,
                arguments = listOf(navArgument("mesocycleId") { type = NavType.StringType }),
            ) { entry ->
                val mId = entry.arguments?.getString("mesocycleId").orEmpty()
                MesocycleDetailScreen(
                    mesocycleId = mId,
                    container = container,
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(ForgeRoutes.mesocycleEdit(id)) },
                    onWorkoutStarted = { withWarmup ->
                        val dest = if (withWarmup) ForgeRoutes.WORKOUT_WARMUP else ForgeRoutes.WORKOUT_ACTIVE
                        navController.navigate(dest) { launchSingleTop = true }
                    },
                )
            }

            composable(
                route = ForgeRoutes.MESOCYCLE_EDIT,
                arguments = listOf(
                    navArgument("mesocycleId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val mId = entry.arguments?.getString("mesocycleId")
                MesocycleFormScreen(
                    mesocycleId = mId,
                    container = container,
                    onBack = { navController.popBackStack() },
                    onSaved = { savedId ->
                        if (mId == null) {
                            navController.navigate(ForgeRoutes.mesocycleDetail(savedId)) {
                                popUpTo(ForgeRoutes.MESOCYCLE_EDIT) { inclusive = true }
                            }
                        } else {
                            navController.popBackStack()
                        }
                    },
                )
            }

            composable(ForgeRoutes.TIMERS) {
                TimersScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(ForgeRoutes.SETTINGS) {
                SettingsScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onOpenAccount = { navController.navigate(ForgeRoutes.ACCOUNT) },
                    onOpenMyTrainers = { navController.navigate(ForgeRoutes.MY_TRAINERS) },
                    onOpenTrainerPortal = openTrainerPortal,
                    onOpenAssistant = { navController.navigate(ForgeRoutes.ASSISTANT) },
                    onOpenHelp = { navController.navigate(ForgeRoutes.HELP) },
                    onOpenOnboarding = {
                        onboardingAutoOpened = false
                        navController.navigate(ForgeRoutes.ONBOARDING)
                    },
                )
            }

            composable(ForgeRoutes.ACCOUNT) {
                AccountScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onOpenLogin = { navController.navigate(ForgeRoutes.AUTH_LOGIN) },
                    onOpenSignUp = { navController.navigate(ForgeRoutes.AUTH_SIGNUP) },
                    onOpenMyTrainers = { navController.navigate(ForgeRoutes.MY_TRAINERS) },
                    onOpenInviteAccept = { navController.navigate(ForgeRoutes.inviteAccept(null)) },
                    onOpenTrainerPortal = openTrainerPortal,
                )
            }

            composable(ForgeRoutes.MY_TRAINERS) {
                MyTrainersScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onAcceptToken = { token ->
                        navController.navigate(ForgeRoutes.inviteAccept(token, autoSubmit = true))
                    },
                )
            }

            composable(
                route = ForgeRoutes.INVITE_ACCEPT,
                arguments = listOf(
                    navArgument("token") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("autoSubmit") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                ),
            ) { entry ->
                val tok = entry.arguments?.getString("token")
                val autoSubmit = entry.arguments?.getBoolean("autoSubmit") ?: false
                AcceptInvitationScreen(
                    container = container,
                    initialToken = tok,
                    autoSubmit = autoSubmit,
                    onBack = { navController.popBackStack() },
                    onRequireLogin = { navController.navigate(ForgeRoutes.AUTH_LOGIN) },
                    onOpenMyTrainers = {
                        navController.navigate(ForgeRoutes.MY_TRAINERS) {
                            popUpTo(ForgeRoutes.INVITE_ACCEPT) { inclusive = true }
                        }
                    },
                )
            }

            composable(ForgeRoutes.COACH_CLIENTS) {
                CoachClientsScreen(
                    container = container,
                    onOpenClient = { clientId ->
                        navController.navigate(ForgeRoutes.coachClientDetail(clientId))
                    },
                    onOpenInvitations = {
                        navController.navigate(ForgeRoutes.COACH_INVITATIONS) {
                            popUpTo(ForgeRoutes.COACH_CLIENTS) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenSettings = { navController.navigate(ForgeRoutes.SETTINGS) },
                    onSwitchToAthlete = {
                        navController.navigate(ForgeRoutes.HOME) {
                            popUpTo(ForgeRoutes.HOME) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(ForgeRoutes.COACH_INVITATIONS) {
                CoachInvitationsScreen(
                    container = container,
                    onOpenSettings = { navController.navigate(ForgeRoutes.SETTINGS) },
                    onSwitchToAthlete = {
                        navController.navigate(ForgeRoutes.HOME) {
                            popUpTo(ForgeRoutes.HOME) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = ForgeRoutes.COACH_CLIENT_DETAIL,
                arguments = listOf(navArgument("clientId") { type = NavType.StringType }),
            ) { entry ->
                val clientId = entry.arguments?.getString("clientId").orEmpty()
                CoachClientDetailScreen(
                    container = container,
                    clientId = clientId,
                    onBack = { navController.popBackStack() },
                    onOpenSession = { cId, sId ->
                        navController.navigate(ForgeRoutes.coachSessionDetail(cId, sId))
                    },
                )
            }

            composable(
                route = ForgeRoutes.COACH_SESSION_DETAIL,
                arguments = listOf(
                    navArgument("clientId") { type = NavType.StringType },
                    navArgument("sessionId") { type = NavType.StringType },
                ),
            ) { entry ->
                val clientId = entry.arguments?.getString("clientId").orEmpty()
                val sessionId = entry.arguments?.getString("sessionId").orEmpty()
                CoachSessionDetailScreen(
                    container = container,
                    clientId = clientId,
                    sessionId = sessionId,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(ForgeRoutes.AUTH_LOGIN) {
                LoginScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onOpenSignUp = {
                        navController.navigate(ForgeRoutes.AUTH_SIGNUP) {
                            popUpTo(ForgeRoutes.AUTH_LOGIN) { inclusive = true }
                        }
                    },
                    onOpenResetPassword = { navController.navigate(ForgeRoutes.authReset(recovery = false)) },
                    onSignedIn = {
                        if (
                            !navController.popBackStack(ForgeRoutes.INVITE_ACCEPT, inclusive = false) &&
                            !navController.popBackStack(ForgeRoutes.ACCOUNT, inclusive = false)
                        ) {
                            navController.navigate(ForgeRoutes.ACCOUNT) {
                                popUpTo(ForgeRoutes.AUTH_LOGIN) { inclusive = true }
                            }
                        }
                    },
                )
            }

            composable(ForgeRoutes.AUTH_SIGNUP) {
                SignUpScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onOpenLogin = {
                        navController.navigate(ForgeRoutes.AUTH_LOGIN) {
                            popUpTo(ForgeRoutes.AUTH_SIGNUP) { inclusive = true }
                        }
                    },
                    onSignedIn = {
                        if (
                            !navController.popBackStack(ForgeRoutes.INVITE_ACCEPT, inclusive = false) &&
                            !navController.popBackStack(ForgeRoutes.ACCOUNT, inclusive = false)
                        ) {
                            navController.navigate(ForgeRoutes.ACCOUNT) {
                                popUpTo(ForgeRoutes.AUTH_SIGNUP) { inclusive = true }
                            }
                        }
                    },
                )
            }

            composable(
                route = ForgeRoutes.AUTH_RESET,
                arguments = listOf(
                    navArgument("recovery") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                ),
            ) { entry ->
                val recoveryMode = entry.arguments?.getBoolean("recovery") ?: false
                ResetPasswordScreen(
                    container = container,
                    recoveryMode = recoveryMode,
                    onBack = { navController.popBackStack() },
                    onCompleted = {
                        if (!navController.popBackStack(ForgeRoutes.ACCOUNT, inclusive = false)) {
                            navController.navigate(ForgeRoutes.ACCOUNT) {
                                popUpTo(ForgeRoutes.HOME) { inclusive = false }
                            }
                        }
                    },
                )
            }

            composable(ForgeRoutes.ASSISTANT) {
                AssistantScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onOpenHistory = { navController.navigate(ForgeRoutes.ASSISTANT_HISTORY) },
                )
            }

            composable(ForgeRoutes.ASSISTANT_HISTORY) {
                AssistantHistoryScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onConversationOpened = { navController.popBackStack() },
                )
            }

            composable(ForgeRoutes.HELP) {
                HelpScreen(onBack = { navController.popBackStack() })
            }

            composable(
                route = ForgeRoutes.ONBOARDING,
                enterTransition = {
                    if (onboardingAutoOpened) EnterTransition.None else null
                },
            ) {
                OnboardingScreen(
                    container = container,
                    onBack = {
                        onboardingAutoOpened = false
                        navController.popBackStack(ForgeRoutes.HOME, inclusive = false)
                    },
                    onOpenGenerator = { navController.navigate(ForgeRoutes.ROUTINE_GENERATOR) },
                    onOpenTemplates = { navController.navigate(ForgeRoutes.ROUTINE_TEMPLATES) },
                    onOpenAccount = { navController.navigate(ForgeRoutes.ACCOUNT) },
                    onOpenHelp = { navController.navigate(ForgeRoutes.HELP) },
                    onCompletedRoutine = { rId ->
                        onboardingAutoOpened = false
                        navController.navigate(ForgeRoutes.routineDetail(rId)) {
                            popUpTo(ForgeRoutes.ONBOARDING) { inclusive = true }
                        }
                    },
                    onCompletedDashboard = {
                        onboardingAutoOpened = false
                        navController.popBackStack(ForgeRoutes.HOME, inclusive = false)
                    },
                )
            }
        }
        }
        if (!bootResolved) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(c.canvas),
            )
        }
    }
}
