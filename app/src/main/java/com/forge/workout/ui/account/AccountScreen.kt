package com.forge.workout.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.data.auth.AuthState
import com.forge.workout.data.sync.RealtimeStatus
import com.forge.workout.data.sync.SyncStatus
import com.forge.workout.data.sync.SyncTable
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.components.forgeSwitchColors
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenSignUp: () -> Unit,
    onOpenMyTrainers: () -> Unit = {},
    onOpenInviteAccept: () -> Unit = {},
    onOpenTrainerPortal: () -> Unit = {},
) {
    val vm: AccountViewModel = viewModel(factory = AccountViewModel.factory(container))
    val authState by vm.authState.collectAsStateWithLifecycle()
    val syncState by vm.syncState.collectAsStateWithLifecycle()
    val realtimeState by vm.realtimeState.collectAsStateWithLifecycle()
    val canSwitchToTrainer by vm.canSwitchToTrainer.collectAsStateWithLifecycle()
    val fatalItems by vm.fatalItems.collectAsStateWithLifecycle()
    val tableCursors by vm.tableCursors.collectAsStateWithLifecycle()
    val profile by vm.userProfile.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()
    val statusMessage by vm.statusMessage.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val snackbarHostState = remember { SnackbarHostState() }
    val resolvedStatus = statusMessage?.asString()

    LaunchedEffect(statusMessage, resolvedStatus) {
        if (statusMessage != null && resolvedStatus != null) {
            snackbarHostState.showSnackbar(resolvedStatus)
            vm.clearStatusMessage()
        }
    }

    var showReuploadConfirm by rememberSaveable { mutableStateOf(false) }
    var showSignOutConfirm by rememberSaveable { mutableStateOf(false) }
    var showDeleteStep1 by rememberSaveable { mutableStateOf(false) }
    var showDeleteStep2 by rememberSaveable { mutableStateOf(false) }
    var showChangePasswordDialog by rememberSaveable { mutableStateOf(false) }
    var showDisableTrainerConfirm by rememberSaveable { mutableStateOf(false) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        containerColor = c.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.account_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (val auth = authState) {
                is AuthState.Loading, AuthState.SignedOut -> {
                    ForgeSurface(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(20.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(c.accentTint),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudSync,
                                    contentDescription = null,
                                    tint = c.accent,
                                )
                            }
                            Text(
                                text = stringResource(R.string.account_signed_out_headline),
                                style = MaterialTheme.typography.titleMedium,
                                color = c.inkPrimary,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.account_signed_out_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.inkSecondary,
                        )
                        Spacer(Modifier.height(18.dp))
                        ForgePrimaryButton(
                            text = stringResource(R.string.account_sign_in_cta),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onOpenLogin,
                        )
                        Spacer(Modifier.height(10.dp))
                        ForgeTonalButton(
                            text = stringResource(R.string.account_sign_up_cta),
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = c.canvas,
                            onClick = onOpenSignUp,
                        )
                    }

                    Text(
                        text = stringResource(R.string.account_offline_assurance),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkMuted,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                is AuthState.SignedIn -> {
                    val email = auth.user.email
                    val currentDisplayName = profile?.displayName.orEmpty()
                    var nameInput by remember(currentDisplayName) { mutableStateOf(currentDisplayName) }
                    val initialChar = (currentDisplayName.ifBlank { email }.firstOrNull() ?: 'F')
                        .uppercaseChar()

                    // 1. Profile
                    ForgeSectionLabel(title = stringResource(R.string.account_section_profile))
                    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(c.accentTint),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = initialChar.toString(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = c.accent,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.account_signed_in_as),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.inkMuted,
                                )
                                Text(
                                    text = email.ifBlank { auth.user.id },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.inkPrimary,
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.account_display_name_label)) },
                            placeholder = { Text(stringResource(R.string.account_display_name_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                        )
                        if (nameInput.trim() != currentDisplayName) {
                            Spacer(Modifier.height(10.dp))
                            ForgeTonalButton(
                                text = stringResource(R.string.account_save_profile),
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = c.canvas,
                                onClick = { vm.saveDisplayName(nameInput) },
                            )
                        }
                    }

                    // 1b. Coaching & Trainer Profile
                    val savedIsTrainer = profile?.isTrainer == true
                    val savedBusiness = profile?.trainerBusinessName.orEmpty()
                    val savedBio = profile?.trainerBio.orEmpty()
                    var trainerToggleDraft by remember(savedIsTrainer) { mutableStateOf(savedIsTrainer) }
                    var businessInput by remember(savedBusiness) { mutableStateOf(savedBusiness) }
                    var bioInput by remember(savedBio) { mutableStateOf(savedBio) }

                    ForgeSectionLabel(title = stringResource(R.string.account_section_coaching))
                    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenMyTrainers() }
                                .padding(vertical = 4.dp),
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
                                    )
                                    Text(
                                        text = stringResource(R.string.account_my_trainers_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                    )
                                }
                            }
                            ForgeTonalChip(
                                label = stringResource(R.string.common_open),
                                selected = false,
                                onClick = onOpenMyTrainers,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        ForgeTonalButton(
                            text = stringResource(R.string.my_trainers_join_cta),
                            icon = Icons.Outlined.PersonAdd,
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = c.canvas,
                            onClick = onOpenInviteAccept,
                        )

                        Spacer(Modifier.height(14.dp))
                        ForgeHairline()
                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.account_trainer_toggle_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.inkPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.account_trainer_toggle_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkSecondary,
                                )
                            }
                            Switch(
                                checked = trainerToggleDraft,
                                enabled = !isBusy,
                                colors = forgeSwitchColors(),
                                onCheckedChange = { checked ->
                                    if (!checked && savedIsTrainer) {
                                        showDisableTrainerConfirm = true
                                    } else {
                                        trainerToggleDraft = checked
                                    }
                                },
                            )
                        }

                        if (trainerToggleDraft) {
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = businessInput,
                                onValueChange = { businessInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.account_trainer_business_label)) },
                                placeholder = { Text(stringResource(R.string.account_trainer_business_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = forgeFieldColors(),
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = bioInput,
                                onValueChange = { bioInput = it.take(500) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.account_trainer_bio_label)) },
                                placeholder = { Text(stringResource(R.string.account_trainer_bio_hint)) },
                                minLines = 2,
                                maxLines = 4,
                                shape = RoundedCornerShape(14.dp),
                                colors = forgeFieldColors(),
                            )
                            val trainerDirty = !savedIsTrainer ||
                                businessInput.trim() != savedBusiness ||
                                bioInput.trim() != savedBio
                            if (trainerDirty) {
                                Spacer(Modifier.height(10.dp))
                                ForgeTonalButton(
                                    text = stringResource(R.string.account_trainer_save_cta),
                                    enabled = !isBusy && businessInput.trim().length >= 2,
                                    modifier = Modifier.fillMaxWidth(),
                                    containerColor = c.canvas,
                                    onClick = { vm.saveTrainerProfile(businessInput, bioInput) },
                                )
                            }
                            if (canSwitchToTrainer) {
                                Spacer(Modifier.height(10.dp))
                                ForgePrimaryButton(
                                    text = stringResource(R.string.account_trainer_open_portal),
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        vm.switchToTrainerMode()
                                        onOpenTrainerPortal()
                                    },
                                )
                            }
                        }
                    }

                    // 2. Cloud Sync Status
                    ForgeSectionLabel(title = stringResource(R.string.account_section_sync))
                    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = when (syncState.status) {
                                        SyncStatus.SYNCING -> Icons.Outlined.CloudSync
                                        SyncStatus.ERROR -> Icons.Outlined.WarningAmber
                                        SyncStatus.IDLE -> Icons.Outlined.CloudDone
                                        SyncStatus.DISABLED -> Icons.Outlined.CloudOff
                                    },
                                    contentDescription = null,
                                    tint = if (syncState.status == SyncStatus.ERROR) c.destructive else c.accent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(
                                        when (syncState.status) {
                                            SyncStatus.IDLE -> R.string.account_sync_status_idle
                                            SyncStatus.SYNCING -> R.string.account_sync_status_syncing
                                            SyncStatus.ERROR -> R.string.account_sync_status_error
                                            SyncStatus.DISABLED -> R.string.account_sync_status_disabled
                                        },
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.inkPrimary,
                                )
                            }

                            ForgeTonalChip(
                                label = stringResource(
                                    when (realtimeState.status) {
                                        RealtimeStatus.CONNECTED -> R.string.account_realtime_connected
                                        RealtimeStatus.CONNECTING -> R.string.account_realtime_connecting
                                        RealtimeStatus.DISCONNECTED -> R.string.account_realtime_disconnected
                                    },
                                ),
                                selected = realtimeState.status == RealtimeStatus.CONNECTED,
                                onClick = {},
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        val formattedTime = syncState.lastSyncedAt?.let { ts ->
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.getDefault())
                                .format(Date(ts))
                        }
                        Text(
                            text = if (formattedTime != null) {
                                stringResource(R.string.account_last_synced, formattedTime)
                            } else {
                                stringResource(R.string.account_last_synced_never)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.account_pending_count, syncState.pendingCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                        if (!syncState.lastError.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = syncState.lastError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.destructive,
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ForgeTonalButton(
                                text = stringResource(R.string.account_sync_now),
                                enabled = !isBusy && syncState.status != SyncStatus.SYNCING,
                                containerColor = c.canvas,
                                onClick = vm::syncNow,
                            )
                            ForgeTonalButton(
                                text = stringResource(R.string.account_reupload_all),
                                enabled = !isBusy && syncState.status != SyncStatus.SYNCING,
                                containerColor = c.canvas,
                                onClick = { showReuploadConfirm = true },
                            )
                        }
                    }

                    // 3. Conflicts & Fatal Errors
                    if (fatalItems.isNotEmpty()) {
                        val conflicts = fatalItems.filter { AccountViewModel.isConflict(it) }
                        val nonConflictFatals = fatalItems.filterNot { AccountViewModel.isConflict(it) }

                        ForgeSectionLabel(title = stringResource(R.string.account_conflicts_section))
                        ForgeSurface(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = c.destructiveTint,
                        ) {
                            if (conflicts.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.account_conflicts_summary, conflicts.size),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.destructive,
                                )
                                conflicts.take(5).forEach { item ->
                                    Text(
                                        text = stringResource(
                                            R.string.account_conflict_item_desc,
                                            "${item.table.wireName}:${item.entityId}",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                            if (nonConflictFatals.isNotEmpty()) {
                                if (conflicts.isNotEmpty()) Spacer(Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.account_fatals_summary, nonConflictFatals.size),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.destructive,
                                )
                                nonConflictFatals.take(5).forEach { item ->
                                    Text(
                                        text = stringResource(
                                            R.string.account_fatal_item_desc,
                                            "${item.table.wireName}:${item.entityId}",
                                            item.lastError.orEmpty(),
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (nonConflictFatals.isNotEmpty()) {
                                    ForgeTonalButton(
                                        text = stringResource(R.string.account_retry_failed),
                                        onClick = vm::retryFailedUploads,
                                    )
                                }
                                if (conflicts.isNotEmpty()) {
                                    ForgeTonalButton(
                                        text = stringResource(R.string.account_discard_conflicts),
                                        onClick = vm::dismissConflicts,
                                    )
                                }
                                if (nonConflictFatals.isNotEmpty()) {
                                    ForgeTonalButton(
                                        text = stringResource(R.string.account_discard_fatals),
                                        onClick = vm::discardAllErrors,
                                    )
                                }
                            }
                        }
                    }

                    // 4. Collapsible Diagnostics
                    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDiagnostics = !showDiagnostics },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.account_diagnostics_toggle),
                                style = MaterialTheme.typography.titleSmall,
                                color = c.inkPrimary,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(
                                        if (showDiagnostics) R.string.account_diagnostics_hide
                                        else R.string.account_diagnostics_show,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.inkMuted,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = if (showDiagnostics) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = null,
                                    tint = c.inkMuted,
                                )
                            }
                        }
                        if (showDiagnostics) {
                            Spacer(Modifier.height(10.dp))
                            ForgeHairline()
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.account_diagnostics_failures, syncState.consecutiveFailures),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                            )
                            Spacer(Modifier.height(6.dp))
                            SyncTable.entries.forEach { table ->
                                val cursor = tableCursors[table] ?: 0L
                                Text(
                                    text = stringResource(
                                        R.string.account_diagnostics_cursor_row,
                                        table.wireName,
                                        cursor.toString(),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkMuted,
                                )
                            }
                        }
                    }

                    // 5. Security
                    ForgeSectionLabel(title = stringResource(R.string.account_section_security))
                    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showChangePasswordDialog = true }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LockReset,
                                contentDescription = null,
                                tint = c.inkSecondary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.account_change_password),
                                style = MaterialTheme.typography.bodyLarge,
                                color = c.inkPrimary,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        ForgeHairline()
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSignOutConfirm = true }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = null,
                                tint = c.inkSecondary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.account_sign_out),
                                style = MaterialTheme.typography.bodyLarge,
                                color = c.inkPrimary,
                            )
                        }
                    }

                    // 6. Danger Zone
                    ForgeSectionLabel(title = stringResource(R.string.account_danger_zone))
                    ForgeTonalButton(
                        text = stringResource(R.string.account_delete_account),
                        enabled = !isBusy,
                        containerColor = c.destructiveTint,
                        contentColor = c.destructive,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { showDeleteStep1 = true },
                    )
                    Spacer(Modifier.height(64.dp))
                }
            }
        }
    }

    if (showReuploadConfirm) {
        ForgeConfirmDialog(
            title = stringResource(R.string.account_reupload_confirm_title),
            message = stringResource(R.string.account_reupload_confirm_message),
            confirmLabel = stringResource(R.string.account_reupload_all),
            onConfirm = {
                showReuploadConfirm = false
                vm.reuploadLocalData()
            },
            onDismiss = { showReuploadConfirm = false },
        )
    }

    if (showSignOutConfirm) {
        ForgeConfirmDialog(
            title = stringResource(R.string.account_sign_out_confirm_title),
            message = stringResource(R.string.account_sign_out_confirm_message),
            confirmLabel = stringResource(R.string.account_sign_out),
            onConfirm = {
                showSignOutConfirm = false
                vm.signOut()
            },
            onDismiss = { showSignOutConfirm = false },
        )
    }

    if (showDeleteStep1) {
        ForgeConfirmDialog(
            title = stringResource(R.string.account_delete_step1_title),
            message = stringResource(R.string.account_delete_step1_message),
            confirmLabel = stringResource(R.string.common_continue),
            isDestructive = true,
            onConfirm = {
                showDeleteStep1 = false
                showDeleteStep2 = true
            },
            onDismiss = { showDeleteStep1 = false },
        )
    }

    if (showDeleteStep2) {
        val email = (authState as? AuthState.SignedIn)?.user?.email.orEmpty()
        ForgeConfirmDialog(
            title = stringResource(R.string.account_delete_step2_title),
            message = stringResource(R.string.account_delete_step2_message, email),
            confirmLabel = stringResource(R.string.account_delete_confirm_cta),
            isDestructive = true,
            onConfirm = {
                showDeleteStep2 = false
                vm.deleteAccount()
            },
            onDismiss = { showDeleteStep2 = false },
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            isBusy = isBusy,
            onConfirm = { pw, confirm ->
                vm.updatePassword(pw, confirm) {
                    showChangePasswordDialog = false
                }
            },
            onDismiss = { showChangePasswordDialog = false },
        )
    }

    if (showDisableTrainerConfirm) {
        ForgeConfirmDialog(
            title = stringResource(R.string.account_trainer_disable_title),
            message = stringResource(R.string.account_trainer_disable_message),
            confirmLabel = stringResource(R.string.account_trainer_disable_cta),
            isDestructive = true,
            onConfirm = {
                showDisableTrainerConfirm = false
                vm.disableTrainerMode()
            },
            onDismiss = { showDisableTrainerConfirm = false },
        )
    }
}

@Composable
private fun ChangePasswordDialog(
    isBusy: Boolean,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    var pw by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = c.surfaceSheet,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.account_change_pw_title),
                style = MaterialTheme.typography.titleLarge,
                color = c.inkPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.account_new_pw_label)) },
                    supportingText = { Text(stringResource(R.string.account_pw_min_length)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.account_confirm_pw_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(pw, confirm) },
                enabled = !isBusy,
                shape = RoundedCornerShape(percent = 50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.inkPrimary,
                    contentColor = c.canvas,
                ),
            ) {
                Text(stringResource(R.string.auth_update_password_cta))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text(stringResource(R.string.common_cancel), color = c.inkSecondary)
            }
        },
    )
}
