package com.forge.workout

import android.content.Intent
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.data.coaching.InviteTokenParser
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.IdleSessionPolicy
import com.forge.workout.service.RestTimerForegroundService
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.OledDimHost
import kotlinx.coroutines.delay
import com.forge.workout.ui.i18n.ForgeLocale
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.navigation.ForgeAppShell
import com.forge.workout.ui.theme.ForgeTheme
import java.util.Locale

class MainActivity : ComponentActivity() {

    private var openWorkoutSignal by mutableIntStateOf(0)
    private var incomingShareText by mutableStateOf<String?>(null)
    private var pendingAuthCallbackUri by mutableStateOf<String?>(null)
    private var pendingInviteRaw by mutableStateOf<String?>(null)

    @Volatile
    private var syncedLanguage: AppLanguage? = null

    private var cachedLocale: Locale? = null
    private var cachedUiMode: Int = -1
    private var cachedDensityDpi: Int = -1
    private var cachedFontScale: Float = -1f
    private var cachedLocalizedResources: Resources? = null

    override fun getResources(): Resources {
        val baseRes = super.getResources()
        if (baseContext == null) return baseRes

        val lang = syncedLanguage
            ?: (application as? ForgeApplication)?.container?.currentLanguage
            ?: AppLanguage.SYSTEM
        val targetLocale = ForgeLocale.resolveLocale(lang)
        val baseCfg = baseRes.configuration
        if (baseCfg.locales[0] == targetLocale) {
            return baseRes
        }

        val existing = cachedLocalizedResources
        if (
            existing != null &&
            cachedLocale == targetLocale &&
            cachedUiMode == baseCfg.uiMode &&
            cachedDensityDpi == baseCfg.densityDpi &&
            cachedFontScale == baseCfg.fontScale
        ) {
            return existing
        }

        val localizedCfg = Configuration(baseCfg).apply {
            setLocale(targetLocale)
        }
        val created = super.createConfigurationContext(localizedCfg).resources
        cachedLocale = targetLocale
        cachedUiMode = baseCfg.uiMode
        cachedDensityDpi = baseCfg.densityDpi
        cachedFontScale = baseCfg.fontScale
        cachedLocalizedResources = created
        return created
    }

    override fun getAssets(): AssetManager = getResources().assets

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIntent(intent)
        }

        val container = (application as ForgeApplication).container

        setContent {
            val mainVm: MainViewModel = viewModel(factory = MainViewModel.factory(container))
            val settings by mainVm.settings.collectAsStateWithLifecycle()
            val activeSession by mainVm.activeSession.collectAsStateWithLifecycle()
            val sessionBootChecked by mainVm.sessionBootChecked.collectAsStateWithLifecycle()
            val restState by mainVm.restTimerState.collectAsStateWithLifecycle()
            val pendingRecovery by mainVm.pendingRecovery.collectAsStateWithLifecycle()
            val pendingShareText by mainVm.pendingSharedRoutineText.collectAsStateWithLifecycle()
            val pendingPasswordRecovery by mainVm.pendingPasswordRecovery.collectAsStateWithLifecycle()
            val pendingInviteToken by mainVm.pendingInviteToken.collectAsStateWithLifecycle()
            val authFeedback by mainVm.authFeedback.collectAsStateWithLifecycle()

            LaunchedEffect(incomingShareText) {
                val raw = incomingShareText ?: return@LaunchedEffect
                mainVm.onIncomingSharedRoutineText(raw)
                incomingShareText = null
            }

            LaunchedEffect(pendingAuthCallbackUri) {
                val uri = pendingAuthCallbackUri ?: return@LaunchedEffect
                mainVm.handleAuthCallbackUri(uri)
                pendingAuthCallbackUri = null
            }

            LaunchedEffect(pendingInviteRaw) {
                val raw = pendingInviteRaw ?: return@LaunchedEffect
                mainVm.onIncomingInviteText(raw)
                pendingInviteRaw = null
            }

            val outerConfig = LocalConfiguration.current
            syncedLanguage = settings.language
            val localizedConfig = remember(outerConfig, settings.language) {
                Configuration(resources.configuration)
            }
            val appLocale = remember(outerConfig, settings.language) {
                ForgeLocale.resolveLocale(settings.language)
            }

            CompositionLocalProvider(
                LocalConfiguration provides localizedConfig,
                LocalAppLocale provides appLocale,
            ) {
                val resolvedAuthFeedback = authFeedback?.asString()
                LaunchedEffect(authFeedback, resolvedAuthFeedback) {
                    if (authFeedback != null && resolvedAuthFeedback != null) {
                        android.widget.Toast.makeText(
                            this@MainActivity,
                            resolvedAuthFeedback,
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                        mainVm.consumeAuthFeedback()
                    }
                }
                ForgeTheme(
                    themeMode = settings.themeMode,
                    themeColor = settings.themeColor,
                ) {
                    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
                    var showIdlePrompt by remember { mutableStateOf(false) }

                    LaunchedEffect(activeSession?.session?.id, pendingRecovery) {
                        val hasActive = activeSession != null && pendingRecovery == null
                        if (!hasActive) {
                            showIdlePrompt = false
                            return@LaunchedEffect
                        }
                        while (true) {
                            delay(IdleSessionPolicy.CHECK_INTERVAL_MS)
                            if (IdleSessionPolicy.shouldPrompt(true, lastInteractionMs, System.currentTimeMillis())) {
                                showIdlePrompt = true
                            }
                        }
                    }

                    OledDimHost(
                        enabled = settings.oledDimEnabled,
                        dimAfterSeconds = settings.oledDimAfterSeconds,
                        onUserInteraction = { lastInteractionMs = System.currentTimeMillis() },
                    ) {
                        ForgeAppShell(
                            container = container,
                            activeSession = activeSession,
                            sessionBootChecked = sessionBootChecked,
                            restTimerState = restState,
                            openWorkoutSignal = openWorkoutSignal,
                            onConsumedOpenWorkoutSignal = { openWorkoutSignal = 0 },
                            onDismissRecoveryForIntent = { mainVm.dismissRecoveryPrompt() },
                            pendingSharedRoutineText = pendingShareText,
                            onConsumedSharedRoutineText = mainVm::consumeSharedRoutineText,
                            pendingPasswordRecovery = pendingPasswordRecovery,
                            onConsumedPasswordRecovery = mainVm::consumePasswordRecovery,
                            pendingInviteToken = pendingInviteToken,
                            onConsumedInviteToken = mainVm::consumePendingInviteToken,
                        )
                    }

                    if (showIdlePrompt && activeSession != null) {
                        ForgeConfirmDialog(
                            title = stringResource(R.string.idle_session_title),
                            message = stringResource(R.string.idle_session_message),
                            confirmLabel = stringResource(R.string.idle_session_continue),
                            dismissLabel = stringResource(R.string.idle_session_finish),
                            isDestructive = false,
                            dismissible = false,
                            onConfirm = {
                                lastInteractionMs = System.currentTimeMillis()
                                showIdlePrompt = false
                            },
                            onDismiss = {
                                showIdlePrompt = false
                                mainVm.finishIdleSession()
                            },
                        )
                    }

                    val recovery = pendingRecovery
                    var confirmingDiscardRecovery by remember(recovery?.session?.id) { mutableStateOf(false) }

                    if (recovery != null) {
                        val title = recovery.session.routineNameSnapshot.ifBlank {
                            stringResource(R.string.common_free_workout)
                        }
                        val elapsed = UnitConverter.formatDurationMs(recovery.session.netDurationMs())
                        if (!confirmingDiscardRecovery) {
                            ForgeConfirmDialog(
                                title = stringResource(R.string.recovery_found_title),
                                message = stringResource(
                                    R.string.recovery_found_message,
                                    title,
                                    elapsed,
                                    recovery.totalCompletedSets,
                                    recovery.totalSets,
                                ),
                                confirmLabel = stringResource(R.string.recovery_resume),
                                dismissLabel = stringResource(R.string.recovery_discard),
                                isDestructive = false,
                                dismissible = false,
                                onConfirm = {
                                    mainVm.dismissRecoveryPrompt()
                                    openWorkoutSignal += 1
                                },
                                onDismiss = {
                                    confirmingDiscardRecovery = true
                                },
                            )
                        } else {
                            ForgeConfirmDialog(
                                title = stringResource(R.string.recovery_discard_title),
                                message = stringResource(
                                    R.string.recovery_discard_message,
                                    recovery.totalCompletedSets,
                                    title,
                                ),
                                confirmLabel = stringResource(R.string.recovery_discard_forever),
                                dismissLabel = stringResource(R.string.recovery_keep),
                                isDestructive = true,
                                dismissible = false,
                                onConfirm = {
                                    confirmingDiscardRecovery = false
                                    mainVm.discardPendingRecovery()
                                },
                                onDismiss = {
                                    confirmingDiscardRecovery = false
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(RestTimerForegroundService.EXTRA_OPEN_WORKOUT, false)) {
            openWorkoutSignal += 1
            intent.removeExtra(RestTimerForegroundService.EXTRA_OPEN_WORKOUT)
        }
        if (intent.action == Intent.ACTION_VIEW) {
            val dataString = intent.dataString
            if (!dataString.isNullOrBlank()) {
                when {
                    dataString.startsWith("com.forge.workout://auth") -> {
                        pendingAuthCallbackUri = dataString
                        intent.data = null
                    }
                    dataString.startsWith("com.forge.workout://invite") ||
                        dataString.contains("/invite") ||
                        InviteTokenParser.extractToken(dataString) != null -> {
                        pendingInviteRaw = dataString
                        intent.data = null
                    }
                    dataString.contains("#share=") -> {
                        incomingShareText = dataString
                        intent.data = null
                    }
                }
            }
        }
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
                ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
            if (!shared.isNullOrBlank()) {
                when {
                    shared.contains("#share=") -> incomingShareText = shared
                    shared.startsWith("com.forge.workout://invite") ||
                        shared.contains("/invite") ||
                        InviteTokenParser.extractToken(shared) != null -> {
                        pendingInviteRaw = shared
                    }
                }
            }
            intent.removeExtra(Intent.EXTRA_TEXT)
        }
    }
}
