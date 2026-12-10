package com.forge.workout

import android.content.Intent
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.data.backup.LegacyMigrationCodec
import com.forge.workout.data.backup.LegacyTwaDetector
import com.forge.workout.data.coaching.InviteTokenParser
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.IdleSessionPolicy
import com.forge.workout.service.RestTimerForegroundService
import com.forge.workout.widget.ActiveWorkoutWidgetProvider
import com.forge.workout.ui.account.launchWebBridgeCustomTab
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.OledDimHost
import kotlinx.coroutines.delay
import com.forge.workout.ui.i18n.ForgeLocale
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.navigation.ForgeAppShell
import com.forge.workout.ui.theme.ForgeTheme
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.util.Locale

class MainActivity : ComponentActivity() {

    private var openWorkoutSignal by mutableIntStateOf(0)
    private var openRoutinesSignal by mutableIntStateOf(0)
    private var incomingShareText by mutableStateOf<String?>(null)
    private var pendingAuthCallbackUri by mutableStateOf<String?>(null)
    private var pendingInviteRaw by mutableStateOf<String?>(null)
    private var pendingMigrationCallbackUri by mutableStateOf<String?>(null)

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
        volumeControlStream = AudioManager.STREAM_MUSIC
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
            val showLegacyMigrationPrompt by mainVm.showLegacyMigrationPrompt.collectAsStateWithLifecycle()
            val pendingLegacyImport by mainVm.pendingLegacyImport.collectAsStateWithLifecycle()
            val pendingOpenLogin by mainVm.pendingOpenLogin.collectAsStateWithLifecycle()
            val legacyMigrationBootChecked by mainVm.legacyMigrationBootChecked.collectAsStateWithLifecycle()

            val legacyBackupPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri != null) {
                    mainVm.inspectLegacyBackupFileUri(this@MainActivity, uri)
                }
            }

            LaunchedEffect(Unit) {
                mainVm.checkLegacyMigrationOnBoot(this@MainActivity)
            }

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

            LaunchedEffect(pendingMigrationCallbackUri) {
                val uri = pendingMigrationCallbackUri ?: return@LaunchedEffect
                mainVm.handleLegacyMigrationCallbackUri(uri)
                pendingMigrationCallbackUri = null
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
                            legacyMigrationBootChecked = legacyMigrationBootChecked,
                            restTimerState = restState,
                            openWorkoutSignal = openWorkoutSignal,
                            onConsumedOpenWorkoutSignal = { openWorkoutSignal = 0 },
                            openRoutinesSignal = openRoutinesSignal,
                            onConsumedOpenRoutinesSignal = { openRoutinesSignal = 0 },
                            onDismissRecoveryForIntent = { mainVm.dismissRecoveryPrompt() },
                            pendingSharedRoutineText = pendingShareText,
                            onConsumedSharedRoutineText = mainVm::consumeSharedRoutineText,
                            pendingPasswordRecovery = pendingPasswordRecovery,
                            onConsumedPasswordRecovery = mainVm::consumePasswordRecovery,
                            pendingInviteToken = pendingInviteToken,
                            onConsumedInviteToken = mainVm::consumePendingInviteToken,
                            suppressOnboarding = showLegacyMigrationPrompt || pendingLegacyImport != null || pendingOpenLogin,
                            pendingOpenLogin = pendingOpenLogin,
                            onConsumedOpenLogin = mainVm::consumePendingOpenLogin,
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

                    val legacyPreview = pendingLegacyImport
                    if (legacyPreview != null) {
                        ForgeConfirmDialog(
                            title = stringResource(R.string.legacy_migration_confirm_title),
                            message = stringResource(
                                R.string.legacy_migration_confirm_message,
                                legacyPreview.exerciseCount,
                                legacyPreview.routineCount,
                                legacyPreview.sessionCount,
                            ),
                            confirmLabel = stringResource(R.string.legacy_migration_confirm_button),
                            dismissLabel = stringResource(R.string.common_cancel),
                            isDestructive = false,
                            dismissible = false,
                            onConfirm = { mainVm.confirmLegacyImport() },
                            onDismiss = { mainVm.cancelLegacyImport() },
                        )
                    } else if (showLegacyMigrationPrompt && recovery == null) {
                        val c = ForgeThemeTokens.colors
                        val bridgeUrl = LegacyMigrationCodec.buildBridgeUrl(BuildConfig.AI_CHAT_BASE_URL)
                        AlertDialog(
                            onDismissRequest = {},
                            containerColor = c.surfaceSheet,
                            shape = RoundedCornerShape(24.dp),
                            title = {
                                Text(
                                    text = stringResource(R.string.legacy_migration_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = c.inkPrimary,
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = stringResource(R.string.legacy_migration_message),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = c.inkSecondary,
                                    )
                                    Button(
                                        onClick = {
                                            val preferredBrowser = LegacyTwaDetector.readLastTwaProviderPackage(this@MainActivity)
                                            launchWebBridgeCustomTab(
                                                context = this@MainActivity,
                                                url = bridgeUrl,
                                                preferredPackage = preferredBrowser,
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(percent = 50),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = c.inkPrimary,
                                            contentColor = c.canvas,
                                        ),
                                    ) {
                                        Text(stringResource(R.string.legacy_migration_action_restore_web))
                                    }
                                    OutlinedButton(
                                        onClick = { mainVm.openLoginFromLegacyMigration() },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(percent = 50),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.legacy_migration_action_sign_in),
                                            color = c.inkPrimary,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            legacyBackupPicker.launch(arrayOf("application/json", "*/*"))
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(percent = 50),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.legacy_migration_action_import_file),
                                            color = c.inkPrimary,
                                        )
                                    }
                                }
                            },
                            confirmButton = {},
                            dismissButton = {
                                TextButton(onClick = { mainVm.dismissLegacyMigrationPrompt() }) {
                                    Text(
                                        text = stringResource(R.string.legacy_migration_action_start_fresh),
                                        color = c.inkSecondary,
                                    )
                                }
                            },
                        )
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
        if (intent.getBooleanExtra(ActiveWorkoutWidgetProvider.EXTRA_OPEN_ROUTINES, false)) {
            openRoutinesSignal += 1
            intent.removeExtra(ActiveWorkoutWidgetProvider.EXTRA_OPEN_ROUTINES)
        }
        if (intent.action == Intent.ACTION_VIEW) {
            val dataString = intent.dataString
            if (!dataString.isNullOrBlank()) {
                when {
                    dataString.startsWith("com.forge.workout://auth") -> {
                        pendingAuthCallbackUri = dataString
                        intent.data = null
                    }
                    dataString.startsWith("com.forge.workout://migrate") -> {
                        pendingMigrationCallbackUri = dataString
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
