package com.forge.workout.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.data.ai.SUPPORTED_AI_MODELS
import com.forge.workout.data.auth.AuthState
import com.forge.workout.data.backup.ImportMode
import com.forge.workout.data.coaching.AppView
import com.forge.workout.data.sync.SyncStatus
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.model.ThemeMode
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSearchBar
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.components.forgeSwitchColors
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import com.forge.workout.ui.theme.forgeColorsFor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    onOpenMyTrainers: () -> Unit = {},
    onOpenTrainerPortal: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    onOpenHelp: () -> Unit = {},
    onOpenOnboarding: () -> Unit = {},
) {
    val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container))
    val settings by vm.settings.collectAsStateWithLifecycle()
    val pendingImport by vm.pendingImport.collectAsStateWithLifecycle()
    val statusMessage by vm.statusMessage.collectAsStateWithLifecycle()
    val aiApiKey by vm.aiApiKey.collectAsStateWithLifecycle()
    val aiModel by vm.aiModel.collectAsStateWithLifecycle()
    val localBackupCount by vm.localBackupCount.collectAsStateWithLifecycle()
    val authState by container.authManager.authState.collectAsStateWithLifecycle()
    val syncState by container.syncOrchestrator.state.collectAsStateWithLifecycle()
    val canSwitchToTrainer by container.appModeManager.canSwitchToTrainer.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val resolvedStatusMessage = statusMessage?.asString()

    LaunchedEffect(statusMessage, resolvedStatusMessage) {
        if (statusMessage != null && resolvedStatusMessage != null) {
            snackbarHostState.showSnackbar(resolvedStatusMessage)
            vm.clearStatusMessage()
        }
    }

    var barbellText by remember(settings.defaultBarbellKg, settings.weightUnit) {
        mutableStateOf(
            UnitConverter.formatDecimal(
                UnitConverter.kgToDisplay(settings.defaultBarbellKg, settings.weightUnit),
                1,
            ),
        )
    }
    var platesText by remember(settings.availablePlatesKg, settings.weightUnit) {
        mutableStateOf(
            settings.availablePlatesKg.joinToString(", ") { kg ->
                UnitConverter.formatDecimal(UnitConverter.kgToDisplay(kg, settings.weightUnit), 2)
            },
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        vm.update { it.copy(notificationsEnabled = granted) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) vm.exportForgeBackupToUri(context, uri)
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) vm.exportSessionsCsvToUri(context, uri)
    }

    val exportReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) vm.exportRoutinesReportToUri(context, uri)
    }

    val exportIcsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar"),
    ) { uri ->
        if (uri != null) vm.exportScheduleIcsToUri(context, uri)
    }

    var showResetStep1 by rememberSaveable { mutableStateOf(false) }
    var showResetStep2 by rememberSaveable { mutableStateOf(false) }
    var showClearAiHistoryConfirm by rememberSaveable { mutableStateOf(false) }
    var aiKeyInput by rememberSaveable(aiApiKey) { mutableStateOf(aiApiKey) }
    var showApiKey by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var presetsText by remember(settings.timerPresetsSeconds) {
        mutableStateOf(settings.timerPresetsSeconds.joinToString(", "))
    }

    val restoreForgeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) vm.inspectForgeBackupUri(context, uri)
    }

    val importSetCounterLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) vm.inspectSetCounterBackupUri(context, uri)
    }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(title = stringResource(R.string.settings_title), onBack = onBack)
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            val secAccountLabel = stringResource(R.string.settings_section_account)
            val secAppearanceLabel = stringResource(R.string.settings_section_appearance)
            val secUnitsLabel = stringResource(R.string.settings_section_units)
            val secWorkoutLabel = stringResource(R.string.settings_section_workout_rest)
            val secAlertsLabel = stringResource(R.string.settings_section_alerts)
            val secTimersLabel = stringResource(R.string.settings_section_timers_handsfree)
            val secStatsLabel = stringResource(R.string.settings_section_statistics)
            val secDataLabel = stringResource(R.string.settings_section_data)
            val secAiLabel = stringResource(R.string.settings_section_ai)
            val secHelpLabel = stringResource(R.string.settings_section_help)
            val secMaintLabel = stringResource(R.string.settings_section_maintenance)

            fun matchesSection(vararg terms: String): Boolean {
                val q = searchQuery.trim()
                if (q.isEmpty()) return true
                return terms.any { UnitConverter.matchesSearch(it, q) }
            }

            val showAccount = matchesSection(secAccountLabel, "cuenta", "account", "sync", "trainer", "entrenador", "supabase")
            val showAppearance = matchesSection(secAppearanceLabel, "theme", "tema", "palette", "paleta", "color", "oled", "language", "idioma")
            val showUnits = matchesSection(secUnitsLabel, "unit", "unidad", "kg", "lb", "barbell", "barra", "plates", "discos")
            val showWorkout = matchesSection(secWorkoutLabel, "rest", "descanso", "warmup", "calentamiento", "cooldown", "unilateral", "dialog", "set", "serie", "screen", "pantalla")
            val showAlerts = matchesSection(secAlertsLabel, "sound", "sonido", "vibr", "notif")
            val showTimers = matchesSection(secTimersLabel, "timer", "crono", "presets", "tabata", "voice", "voz", "tts", "pace", "ritmo")
            val showStats = matchesSection(secStatsLabel, "stat", "estad", "1rm", "e1rm", "bw", "week", "semana")
            val showData = matchesSection(secDataLabel, "data", "datos", "backup", "copia", "export", "import", "csv", "ics", "json")
            val showAi = matchesSection(secAiLabel, "ai", "ia", "gemini", "assistant", "asistente", "chat", "model")
            val showHelp = matchesSection(secHelpLabel, "help", "ayuda", "guide", "guia", "onboarding", "wizard", "tutorial", "inicio")
            val showMaint = matchesSection(secMaintLabel, "maint", "manten", "photo", "foto", "gc", "reset", "borrar", "backup", "copia")
            val anyMatched = showAccount || showAppearance || showUnits || showWorkout ||
                showAlerts || showTimers || showStats || showData || showAi || showHelp || showMaint

            ForgeSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = stringResource(R.string.settings_search_hint),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))

            if (searchQuery.isNotBlank() && !anyMatched) {
                ForgeEmptyBlock(
                    title = stringResource(R.string.settings_search_empty_title),
                    description = stringResource(R.string.settings_search_empty_desc, searchQuery.trim()),
                    icon = Icons.Outlined.SearchOff,
                    primaryActionLabel = stringResource(R.string.settings_clear_search),
                    onPrimaryAction = {
                        focusManager.clearFocus()
                        searchQuery = ""
                    },
                )
            }

            if (showAccount) {
            // 0. Account & Cloud Sync
            ForgeSectionLabel(title = secAccountLabel)
            ForgeSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAccount),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val isError = authState is AuthState.SignedIn &&
                            (syncState.status == SyncStatus.ERROR || syncState.fatalCount > 0)
                        Icon(
                            imageVector = when {
                                isError -> Icons.Outlined.WarningAmber
                                authState is AuthState.SignedIn && syncState.status == SyncStatus.IDLE -> Icons.Outlined.CloudDone
                                else -> Icons.Outlined.CloudSync
                            },
                            contentDescription = null,
                            tint = if (isError) c.destructive else c.accent,
                        )
                        Column {
                            when (val auth = authState) {
                                is AuthState.SignedIn -> {
                                    Text(
                                        text = auth.user.email.ifBlank {
                                            stringResource(R.string.settings_section_account)
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(
                                            when (syncState.status) {
                                                SyncStatus.SYNCING -> R.string.account_sync_status_syncing
                                                SyncStatus.ERROR -> R.string.account_sync_status_error
                                                SyncStatus.IDLE -> R.string.account_sync_status_idle
                                                SyncStatus.DISABLED -> R.string.account_sync_status_disabled
                                            },
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isError) c.destructive else c.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                else -> {
                                    Text(
                                        text = stringResource(R.string.settings_account_signed_out_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_account_signed_out_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    if (authState is AuthState.SignedIn) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = c.inkMuted,
                        )
                    } else {
                        ForgeTonalChip(
                            label = stringResource(R.string.settings_account_sign_in),
                            selected = true,
                            onClick = onOpenAccount,
                        )
                    }
                }
            }
            if (authState is AuthState.SignedIn) {
                Spacer(Modifier.height(12.dp))
                ForgeSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenMyTrainers),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Groups,
                                contentDescription = null,
                                tint = c.accent,
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.my_trainers_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.settings_my_trainers_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = c.inkMuted,
                        )
                    }
                    if (canSwitchToTrainer) {
                        Spacer(Modifier.height(10.dp))
                        ForgeTonalButton(
                            text = stringResource(R.string.account_trainer_open_portal),
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = c.canvas,
                            onClick = {
                                container.appModeManager.setAppView(AppView.TRAINER)
                                onOpenTrainerPortal()
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            }

            if (showAppearance) {
            // 1. Appearance
            ForgeSectionLabel(title = stringResource(R.string.settings_section_appearance))
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeMode.entries.forEach { mode ->
                    ForgeTonalChip(
                        label = mode.localizedLabel(),
                        selected = settings.themeMode == mode,
                        onClick = { vm.setThemeMode(mode) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.settings_theme_color_label),
                style = MaterialTheme.typography.titleSmall,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeColor.entries.forEach { palette ->
                    val selected = settings.themeColor == palette
                    val swatchColor = forgeColorsFor(darkTheme = c.isDark, themeColor = palette).accent
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.setThemeColor(palette)
                            },
                        shape = RoundedCornerShape(percent = 50),
                        color = if (selected) c.accentTint else c.surfaceSubtle,
                        border = null,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor),
                            )
                            Text(
                                text = palette.localizedLabel(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) c.onAccentTint else c.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            SettingsToggleRow(
                title = stringResource(R.string.settings_oled_dim_title),
                subtitle = stringResource(R.string.settings_oled_dim_sub),
                checked = settings.oledDimEnabled,
                onCheckedChange = { v -> vm.update { it.copy(oledDimEnabled = v) } },
            )
            if (settings.oledDimEnabled) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(30, 60, 120, 300).forEach { sec ->
                        ForgeTonalChip(
                            label = if (sec < 60) {
                                stringResource(R.string.common_seconds_short, sec)
                            } else {
                                stringResource(R.string.common_minutes_short, sec / 60)
                            },
                            selected = settings.oledDimAfterSeconds == sec,
                            onClick = { vm.update { it.copy(oledDimAfterSeconds = sec) } },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            ForgeHairline()
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.settings_language_label),
                style = MaterialTheme.typography.titleSmall,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppLanguage.entries.forEach { lang ->
                    ForgeTonalChip(
                        label = lang.localizedLabel(),
                        selected = settings.language == lang,
                        onClick = { vm.setLanguage(context, lang) },
                    )
                }
            }

            Spacer(Modifier.height(26.dp))
            }

            if (showUnits) {
            // 2. Units & Equipment
            ForgeSectionLabel(title = stringResource(R.string.settings_section_units))
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WeightUnit.entries.forEach { unit ->
                    ForgeTonalChip(
                        label = unit.localizedLabel(),
                        selected = settings.weightUnit == unit,
                        onClick = { vm.setWeightUnit(unit) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val parsedBarbell = barbellText.trim().replace(',', '.').toDoubleOrNull()
                OutlinedTextField(
                    value = barbellText,
                    onValueChange = { barbellText = it },
                    label = { Text(stringResource(R.string.settings_default_barbell, settings.weightUnit.symbol)) },
                    textStyle = ForgeNumericStyles.metricSmall,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (parsedBarbell != null && parsedBarbell >= 0.0) {
                                focusManager.clearFocus()
                                vm.setDefaultBarbellFromDisplay(parsedBarbell)
                            }
                        },
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                ForgeTonalButton(
                    text = stringResource(R.string.common_apply),
                    enabled = parsedBarbell != null && parsedBarbell >= 0.0,
                    onClick = {
                        focusManager.clearFocus()
                        parsedBarbell?.let { vm.setDefaultBarbellFromDisplay(it) }
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val parsedPlates = platesText
                    .split(",", " ")
                    .mapNotNull { it.trim().replace(',', '.').toDoubleOrNull() }
                    .filter { it > 0.0 }
                    .map { UnitConverter.displayToKg(it, settings.weightUnit) }
                    .distinct()
                    .sortedDescending()
                OutlinedTextField(
                    value = platesText,
                    onValueChange = { platesText = it },
                    label = { Text(stringResource(R.string.settings_available_plates, settings.weightUnit.symbol)) },
                    placeholder = {
                        Text(
                            if (settings.weightUnit == WeightUnit.LB) {
                                "45, 35, 25, 10, 5, 2.5"
                            } else {
                                "25, 20, 15, 10, 5, 2.5, 1.25"
                            },
                        )
                    },
                    textStyle = ForgeNumericStyles.metricSmall,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (parsedPlates.isNotEmpty()) {
                                focusManager.clearFocus()
                                vm.setAvailablePlatesKg(parsedPlates)
                            }
                        },
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                ForgeTonalButton(
                    text = stringResource(R.string.common_apply),
                    enabled = parsedPlates.isNotEmpty(),
                    onClick = {
                        focusManager.clearFocus()
                        vm.setAvailablePlatesKg(parsedPlates)
                    },
                )
            }

            Spacer(Modifier.height(26.dp))
            }

            if (showWorkout) {
            // 3. Workout & Rest Timer
            ForgeSectionLabel(title = stringResource(R.string.settings_section_workout_rest))
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.settings_default_rest),
                style = MaterialTheme.typography.titleSmall,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    30 to stringResource(R.string.common_seconds_short, 30),
                    60 to stringResource(R.string.common_seconds_short, 60),
                    90 to stringResource(R.string.common_seconds_short, 90),
                    120 to stringResource(R.string.common_minutes_short, 2),
                    180 to stringResource(R.string.common_minutes_short, 3),
                ).forEach { (sec, label) ->
                    ForgeTonalChip(
                        label = label,
                        selected = settings.defaultRestSeconds == sec,
                        onClick = { vm.update { it.copy(defaultRestSeconds = sec) } },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.settings_warmup_rest),
                style = MaterialTheme.typography.titleSmall,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    0 to stringResource(R.string.common_none),
                    30 to stringResource(R.string.common_seconds_short, 30),
                    60 to stringResource(R.string.common_seconds_short, 60),
                    -1 to stringResource(R.string.settings_warmup_rest_same),
                ).forEach { (sec, label) ->
                    ForgeTonalChip(
                        label = label,
                        selected = settings.warmupRestSeconds == sec,
                        onClick = { vm.update { it.copy(warmupRestSeconds = sec) } },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.settings_pre_finish_cue),
                style = MaterialTheme.typography.titleSmall,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    0 to stringResource(R.string.common_off),
                    5 to stringResource(R.string.common_seconds_short, 5),
                    10 to stringResource(R.string.common_seconds_short, 10),
                    15 to stringResource(R.string.common_seconds_short, 15),
                ).forEach { (sec, label) ->
                    ForgeTonalChip(
                        label = label,
                        selected = settings.preWarningSeconds == sec,
                        onClick = { vm.update { it.copy(preWarningSeconds = sec) } },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            SettingsToggleRow(
                title = stringResource(R.string.settings_auto_rest_title),
                subtitle = stringResource(R.string.settings_auto_rest_sub),
                checked = settings.autoRestTimer,
                onCheckedChange = { v -> vm.update { it.copy(autoRestTimer = v) } },
            )
            ForgeHairline()
            SettingsToggleRow(
                title = stringResource(R.string.settings_auto_close_rest_title),
                subtitle = stringResource(R.string.settings_auto_close_rest_sub),
                checked = settings.autoCloseRest,
                onCheckedChange = { v -> vm.update { it.copy(autoCloseRest = v) } },
            )
            ForgeHairline()
            SettingsToggleRow(
                title = stringResource(R.string.settings_auto_open_set_title),
                subtitle = stringResource(R.string.settings_auto_open_set_sub),
                checked = settings.autoOpenSetDialog,
                onCheckedChange = { v -> vm.update { it.copy(autoOpenSetDialog = v) } },
            )
            ForgeHairline()
            SettingsToggleRow(
                title = stringResource(R.string.settings_warmup_title),
                subtitle = stringResource(R.string.settings_warmup_sub),
                checked = settings.warmupScreenEnabled,
                onCheckedChange = { v -> vm.update { it.copy(warmupScreenEnabled = v) } },
            )
            ForgeHairline()
            SettingsToggleRow(
                title = stringResource(R.string.settings_cooldown_title),
                subtitle = stringResource(R.string.settings_cooldown_sub),
                checked = settings.cooldownScreenEnabled,
                onCheckedChange = { v -> vm.update { it.copy(cooldownScreenEnabled = v) } },
            )
            ForgeHairline()
            SettingsToggleRow(
                title = stringResource(R.string.settings_keep_screen_on_title),
                subtitle = stringResource(R.string.settings_keep_screen_on_sub),
                checked = settings.keepScreenOn,
                onCheckedChange = { v -> vm.update { it.copy(keepScreenOn = v) } },
            )
            ForgeHairline()
            SettingsToggleRow(
                title = stringResource(R.string.settings_unilateral_title),
                subtitle = stringResource(R.string.settings_unilateral_sub),
                checked = settings.unilateralHalfSets,
                onCheckedChange = { v -> vm.update { it.copy(unilateralHalfSets = v) } },
            )

            if (settings.unilateralHalfSets) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.settings_rest_between_sides),
                    style = MaterialTheme.typography.titleSmall,
                    color = c.inkPrimary,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        0 to stringResource(R.string.common_none),
                        15 to stringResource(R.string.common_seconds_short, 15),
                        30 to stringResource(R.string.common_seconds_short, 30),
                        45 to stringResource(R.string.common_seconds_short, 45),
                    ).forEach { (sec, label) ->
                        ForgeTonalChip(
                            label = label,
                            selected = settings.unilateralHalfRestSeconds == sec,
                            onClick = { vm.update { it.copy(unilateralHalfRestSeconds = sec) } },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            Spacer(Modifier.height(26.dp))
            }

            if (showAlerts) {
            // 4. Alerts
            ForgeSectionLabel(title = stringResource(R.string.settings_section_alerts))
            Spacer(Modifier.height(4.dp))
            SettingsToggleRow(
                title = stringResource(R.string.settings_timer_sound_title),
                subtitle = stringResource(R.string.settings_timer_sound_sub),
                checked = settings.soundEnabled,
                onCheckedChange = { v -> vm.update { it.copy(soundEnabled = v) } },
            )
            ForgeHairline()
            SettingsToggleRow(
                title = stringResource(R.string.settings_vibration_title),
                subtitle = stringResource(R.string.settings_vibration_sub),
                checked = settings.vibrationEnabled,
                onCheckedChange = { v -> vm.update { it.copy(vibrationEnabled = v) } },
            )
            ForgeHairline()
            SettingsToggleRow(
                title = stringResource(R.string.settings_bg_notif_title),
                subtitle = stringResource(R.string.settings_bg_notif_sub),
                checked = settings.notificationsEnabled,
                onCheckedChange = { enable ->
                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            vm.update { it.copy(notificationsEnabled = true) }
                        } else {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    } else {
                        vm.update { it.copy(notificationsEnabled = enable) }
                    }
                },
            )

            Spacer(Modifier.height(26.dp))
            }

            if (showTimers) {
            // 5. Timers & Hands-Free
            ForgeSectionLabel(title = stringResource(R.string.settings_section_timers_handsfree))
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = presetsText,
                    onValueChange = { presetsText = it },
                    label = { Text(stringResource(R.string.settings_timer_presets_label)) },
                    placeholder = { Text("30, 60, 90, 120, 180") },
                    textStyle = ForgeNumericStyles.metricSmall,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (presetsText.isNotBlank()) {
                                focusManager.clearFocus()
                                vm.setTimerPresetsFromInput(presetsText)
                            }
                        },
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                ForgeTonalButton(
                    text = stringResource(R.string.common_apply),
                    enabled = presetsText.isNotBlank(),
                    onClick = {
                        focusManager.clearFocus()
                        vm.setTimerPresetsFromInput(presetsText)
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.settings_prep_countdown),
                style = MaterialTheme.typography.titleSmall,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    0 to stringResource(R.string.common_off),
                    3 to stringResource(R.string.common_seconds_short, 3),
                    5 to stringResource(R.string.common_seconds_short, 5),
                    10 to stringResource(R.string.common_seconds_short, 10),
                ).forEach { (sec, label) ->
                    ForgeTonalChip(
                        label = label,
                        selected = settings.prepCountdownSeconds == sec,
                        onClick = { vm.update { it.copy(prepCountdownSeconds = sec) } },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            SettingsToggleRow(
                title = stringResource(R.string.settings_interval_beep_title),
                subtitle = stringResource(R.string.settings_interval_beep_sub),
                checked = settings.intervalBeepEnabled,
                onCheckedChange = { v -> vm.update { it.copy(intervalBeepEnabled = v) } },
            )
            if (settings.intervalBeepEnabled) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        15 to stringResource(R.string.common_seconds_short, 15),
                        30 to stringResource(R.string.common_seconds_short, 30),
                        60 to stringResource(R.string.common_minutes_short, 1),
                        120 to stringResource(R.string.common_minutes_short, 2),
                    ).forEach { (sec, label) ->
                        ForgeTonalChip(
                            label = label,
                            selected = settings.intervalBeepSeconds == sec,
                            onClick = { vm.update { it.copy(intervalBeepSeconds = sec) } },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            ForgeHairline()
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.settings_auto_pace),
                style = MaterialTheme.typography.titleSmall,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(2, 3, 4, 5).forEach { sec ->
                    ForgeTonalChip(
                        label = stringResource(R.string.common_seconds_short, sec),
                        selected = settings.autoSecondsPerRep == sec,
                        onClick = { vm.update { it.copy(autoSecondsPerRep = sec) } },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            SettingsToggleRow(
                title = stringResource(R.string.settings_voice_cues_title),
                subtitle = stringResource(R.string.settings_voice_cues_sub),
                checked = settings.autoVoiceCues,
                onCheckedChange = { v -> vm.update { it.copy(autoVoiceCues = v) } },
            )
            ForgeHairline()
            SettingsToggleRow(
                title = stringResource(R.string.settings_countdown_ticks_title),
                subtitle = stringResource(R.string.settings_countdown_ticks_sub),
                checked = settings.autoCountdownCues,
                onCheckedChange = { v -> vm.update { it.copy(autoCountdownCues = v) } },
            )

            Spacer(Modifier.height(26.dp))
            }

            if (showStats) {
            // 6. Statistics
            ForgeSectionLabel(title = stringResource(R.string.settings_section_statistics))
            Spacer(Modifier.height(4.dp))
            SettingsToggleRow(
                title = stringResource(R.string.settings_norm_weight_title),
                subtitle = stringResource(R.string.settings_norm_weight_sub),
                checked = settings.showEffectiveWeight,
                onCheckedChange = { v -> vm.update { it.copy(showEffectiveWeight = v) } },
            )
            ForgeHairline()
            SettingsToggleRow(
                title = stringResource(R.string.settings_include_bw_title),
                subtitle = stringResource(R.string.settings_include_bw_sub),
                checked = settings.includeBodyweightInE1rm,
                enabled = settings.showEffectiveWeight,
                onCheckedChange = { v -> vm.update { it.copy(includeBodyweightInE1rm = v) } },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.settings_week_starts_on),
                style = MaterialTheme.typography.titleSmall,
                color = c.inkPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForgeTonalChip(
                    label = stringResource(R.string.settings_week_monday),
                    selected = settings.firstDayOfWeek == 1,
                    onClick = { vm.update { it.copy(firstDayOfWeek = 1) } },
                )
                ForgeTonalChip(
                    label = stringResource(R.string.settings_week_sunday),
                    selected = settings.firstDayOfWeek == 7,
                    onClick = { vm.update { it.copy(firstDayOfWeek = 7) } },
                )
            }

            Spacer(Modifier.height(28.dp))
            }

            if (showData) {
            // 7. Data & Backup
            ForgeSectionLabel(title = stringResource(R.string.settings_section_data))
            Spacer(Modifier.height(12.dp))
            ForgePrimaryButton(
                text = stringResource(R.string.settings_export_forge),
                icon = Icons.Outlined.Upload,
                onClick = {
                    val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    exportLauncher.launch("forge-backup-$dateStamp.json")
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            ForgeTonalButton(
                text = stringResource(R.string.settings_restore_forge),
                icon = Icons.Outlined.Download,
                onClick = { restoreForgeLauncher.launch(arrayOf("application/json", "*/*")) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            ForgeTonalButton(
                text = stringResource(R.string.settings_import_setcounter),
                icon = Icons.Outlined.HistoryEdu,
                onClick = { importSetCounterLauncher.launch(arrayOf("application/json", "*/*")) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            ForgeTonalButton(
                text = stringResource(R.string.settings_export_csv),
                icon = Icons.Outlined.TableChart,
                onClick = {
                    val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    exportCsvLauncher.launch("forge-sessions-$dateStamp.csv")
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            ForgeTonalButton(
                text = stringResource(R.string.settings_export_txt),
                icon = Icons.Outlined.Description,
                onClick = {
                    val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    exportReportLauncher.launch("forge-routines-$dateStamp.txt")
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            ForgeTonalButton(
                text = stringResource(R.string.settings_export_ics),
                icon = Icons.Outlined.CalendarMonth,
                onClick = {
                    val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    vm.checkAndPrepareScheduleIcsExport("forge-schedule-$dateStamp.ics") { fileName ->
                        exportIcsLauncher.launch(fileName)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(26.dp))
            }

            if (showAi) {
            // 7b. AI Training Assistant
            ForgeSectionLabel(title = stringResource(R.string.settings_section_ai))
            ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_ai_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = aiKeyInput,
                    onValueChange = { aiKeyInput = it },
                    label = { Text(stringResource(R.string.settings_ai_key_label)) },
                    placeholder = { Text(stringResource(R.string.settings_ai_key_placeholder)) },
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = stringResource(
                                    if (showApiKey) R.string.settings_ai_hide_key else R.string.settings_ai_show_key,
                                ),
                                tint = c.inkSecondary,
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            vm.saveAiApiKey(aiKeyInput)
                        },
                    ),
                    singleLine = true,
                    colors = forgeFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_ai_key_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ForgePrimaryButton(
                        text = stringResource(R.string.settings_ai_save),
                        onClick = {
                            focusManager.clearFocus()
                            vm.saveAiApiKey(aiKeyInput)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (aiApiKey.isNotBlank()) {
                        ForgeTonalButton(
                            text = stringResource(R.string.settings_ai_clear_key),
                            containerColor = c.canvas,
                            onClick = {
                                focusManager.clearFocus()
                                aiKeyInput = ""
                                vm.clearAiApiKey()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                ForgeHairline()
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.settings_ai_model_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = c.inkPrimary,
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SUPPORTED_AI_MODELS.forEach { modelId ->
                        ForgeTonalChip(
                            label = modelId,
                            selected = aiModel == modelId,
                            onClick = { vm.setAiModel(modelId) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            ForgeTonalButton(
                text = stringResource(R.string.settings_ai_open_chat),
                icon = Icons.Outlined.AutoAwesome,
                onClick = onOpenAssistant,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            ForgeTonalButton(
                text = stringResource(R.string.settings_ai_clear_history),
                icon = Icons.Outlined.DeleteSweep,
                onClick = { showClearAiHistoryConfirm = true },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(26.dp))
            }

            if (showHelp) {
            // 7c. Help & Setup
            ForgeSectionLabel(title = stringResource(R.string.settings_section_help))
            Spacer(Modifier.height(12.dp))
            ForgeTonalButton(
                text = stringResource(R.string.settings_open_help),
                icon = Icons.Outlined.HelpOutline,
                onClick = onOpenHelp,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            ForgeTonalButton(
                text = stringResource(R.string.settings_open_onboarding),
                icon = Icons.Outlined.PlayCircleOutline,
                onClick = onOpenOnboarding,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(26.dp))
            }

            if (showMaint) {
            // 8. Maintenance
            ForgeSectionLabel(title = stringResource(R.string.settings_section_maintenance))
            Spacer(Modifier.height(4.dp))
            SettingsToggleRow(
                title = stringResource(R.string.settings_auto_backup_title),
                subtitle = stringResource(R.string.settings_auto_backup_sub, localBackupCount),
                checked = settings.autoBackupEnabled,
                onCheckedChange = { v -> vm.update { it.copy(autoBackupEnabled = v) } },
            )
            if (settings.autoBackupEnabled) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(1, 3, 7, 14, 30).forEach { days ->
                        ForgeTonalChip(
                            label = stringResource(R.string.settings_days_short, days),
                            selected = settings.autoBackupIntervalDays == days,
                            onClick = { vm.update { it.copy(autoBackupIntervalDays = days) } },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                ForgeTonalButton(
                    text = stringResource(R.string.settings_auto_backup_now),
                    onClick = vm::runAutoBackupNow,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
            }
            ForgeHairline()
            SettingsToggleRow(
                title = stringResource(R.string.settings_gc_auto_title),
                subtitle = stringResource(R.string.settings_gc_auto_sub),
                checked = settings.gcAutoEnabled,
                onCheckedChange = { v -> vm.update { it.copy(gcAutoEnabled = v) } },
            )
            Spacer(Modifier.height(10.dp))
            ForgeTonalButton(
                text = stringResource(R.string.settings_clean_photos),
                onClick = vm::pruneOrphanPhotos,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            ForgeTonalButton(
                text = stringResource(R.string.settings_reset_all),
                icon = Icons.Outlined.DeleteForever,
                containerColor = c.destructiveTint,
                contentColor = c.destructive,
                onClick = { showResetStep1 = true },
                modifier = Modifier.fillMaxWidth(),
            )
            }

            Spacer(Modifier.height(32.dp))
        }
    }

    pendingImport?.let { pending ->
        val (title, summaryText) = when (pending) {
            is PendingImportState.ForgeNative -> {
                val p = pending.payload
                stringResource(R.string.settings_dialog_restore_forge_title) to
                    stringResource(
                        R.string.settings_dialog_restore_forge_summary,
                        p.exercises.size,
                        p.routines.size,
                        p.sessions.size,
                        p.mesocycles.size,
                        p.bodyweight.size,
                        p.measurements.size,
                    )
            }

            is PendingImportState.SetCounterPwa -> {
                val p = pending.preview
                stringResource(R.string.settings_dialog_import_pwa_title) to
                    stringResource(
                        R.string.settings_dialog_import_pwa_summary,
                        p.exerciseCount,
                        p.routineCount,
                        p.sessionCount,
                        p.mesocycleCount,
                        p.bodyweightCount,
                        p.measurementCount,
                    )
            }
        }

        AlertDialog(
            onDismissRequest = vm::dismissPendingImport,
            containerColor = c.surfaceSheet,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(title, style = MaterialTheme.typography.titleLarge, color = c.inkPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(summaryText, style = MaterialTheme.typography.bodyMedium, color = c.inkSecondary)
                    Text(
                        text = stringResource(R.string.settings_dialog_import_mode_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkMuted,
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ForgeTonalButton(
                        text = stringResource(R.string.settings_dialog_merge),
                        onClick = { vm.confirmImport(ImportMode.MERGE_ADD_MISSING) },
                    )
                    Button(
                        onClick = { vm.confirmImport(ImportMode.REPLACE_ALL) },
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.inkPrimary,
                            contentColor = c.canvas,
                        ),
                    ) {
                        Text(stringResource(R.string.settings_dialog_replace_all))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissPendingImport) {
                    Text(stringResource(R.string.common_cancel), color = c.inkSecondary)
                }
            },
        )
    }

    if (showResetStep1) {
        ForgeConfirmDialog(
            title = stringResource(R.string.settings_reset_step1_title),
            message = stringResource(R.string.settings_reset_step1_msg),
            confirmLabel = stringResource(R.string.common_continue),
            isDestructive = true,
            onConfirm = {
                showResetStep1 = false
                showResetStep2 = true
            },
            onDismiss = { showResetStep1 = false },
        )
    }

    if (showResetStep2) {
        ForgeConfirmDialog(
            title = stringResource(R.string.settings_reset_step2_title),
            message = stringResource(R.string.settings_reset_step2_msg),
            confirmLabel = stringResource(R.string.settings_reset_step2_confirm),
            isDestructive = true,
            onConfirm = {
                showResetStep2 = false
                vm.resetAllLocalData()
            },
            onDismiss = { showResetStep2 = false },
        )
    }

    if (showClearAiHistoryConfirm) {
        ForgeConfirmDialog(
            title = stringResource(R.string.settings_ai_clear_history_title),
            message = stringResource(R.string.settings_ai_clear_history_msg),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                showClearAiHistoryConfirm = false
                vm.clearAiHistory()
            },
            onDismiss = { showClearAiHistoryConfirm = false },
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    val c = ForgeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { next ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(next)
                },
            )
            .padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) c.inkPrimary else c.inkMuted,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) c.inkSecondary else c.inkMuted,
            )
        }
        Spacer(Modifier.width(4.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = forgeSwitchColors(),
        )
    }
}
