package com.forge.workout.ui.coaching

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.data.coaching.CoachingInvitation
import com.forge.workout.data.coaching.InviteTokenParser
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachInvitationsScreen(
    container: AppContainer,
    onOpenSettings: () -> Unit,
    onSwitchToAthlete: () -> Unit,
) {
    val vm: CoachInvitationsViewModel = viewModel(factory = CoachInvitationsViewModel.factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val statusMessage by vm.statusMessage.collectAsStateWithLifecycle()

    val c = ForgeThemeTokens.colors
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val resolvedStatus = statusMessage?.asString()

    LaunchedEffect(statusMessage, resolvedStatus) {
        if (statusMessage != null && resolvedStatus != null) {
            snackbarHostState.showSnackbar(resolvedStatus)
            vm.clearStatusMessage()
        }
    }

    var revokingTarget by remember { mutableStateOf<CoachingInvitation?>(null) }

    Scaffold(
        containerColor = c.canvas,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.coach_portal_kicker),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkMuted,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.nav_coach_invitations),
                        style = MaterialTheme.typography.displaySmall,
                        color = c.inkPrimary,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ForgeTonalChip(
                        label = stringResource(R.string.app_mode_athlete_chip),
                        selected = false,
                        onClick = {
                            vm.switchToAthleteMode()
                            onSwitchToAthlete()
                        },
                    )
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.tooltip_coach_refresh),
                        onClick = vm::refresh,
                        enabled = !state.isLoading && !state.isCreating,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.coaching_refresh),
                            tint = if (!state.isLoading && !state.isCreating) c.inkSecondary else c.inkMuted.copy(alpha = 0.4f),
                        )
                    }
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.home_settings_desc),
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

            Spacer(Modifier.height(18.dp))

            // Create Invitation Card
            ForgeSurface(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(18.dp),
            ) {
                ForgeSectionLabel(title = stringResource(R.string.coach_invite_create_section))
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.coach_invite_create_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.coach_invite_expiry_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(7, 14, 30).forEach { days ->
                        ForgeTonalChip(
                            label = stringResource(R.string.coach_invite_days_chip, days),
                            selected = state.selectedExpiryDays == days,
                            onClick = { vm.selectExpiryDays(days) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.coach_invite_max_uses_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(1, 5, 10).forEach { uses ->
                        ForgeTonalChip(
                            label = uses.toString(),
                            selected = state.selectedMaxUses == uses,
                            onClick = { vm.selectMaxUses(uses) },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                ForgePrimaryButton(
                    text = stringResource(R.string.coach_invite_generate_cta),
                    icon = Icons.Outlined.AddLink,
                    enabled = !state.isCreating,
                    loading = state.isCreating,
                    tooltip = stringResource(R.string.tooltip_coach_create_invite),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = vm::createInvitation,
                )
            }

            Spacer(Modifier.height(18.dp))
            ForgeSectionLabel(title = stringResource(R.string.coach_invite_list_section))
            Spacer(Modifier.height(10.dp))

            when {
                state.isLoading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = c.accent)
                    }
                }

                state.error != null -> {
                    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                        ForgeEmptyBlock(
                            title = state.error?.asString().orEmpty(),
                            description = stringResource(R.string.coaching_load_retry_hint),
                            icon = Icons.Outlined.WarningAmber,
                            primaryActionLabel = stringResource(R.string.coaching_retry),
                            onPrimaryAction = vm::refresh,
                        )
                    }
                }

                state.invitations.isEmpty() -> {
                    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                        ForgeEmptyBlock(
                            title = stringResource(R.string.coach_invite_empty_title),
                            description = stringResource(R.string.coach_invite_empty_desc),
                            icon = Icons.Outlined.AddLink,
                        )
                    }
                }

                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        state.invitations.forEach { invite ->
                            InvitationCard(
                                invitation = invite,
                                isRevoking = invite.id in state.revokingIds,
                                onCopy = {
                                    val link = InviteTokenParser.buildShareUrl(invite.token)
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Forge Invite", link))
                                    val copiedMsg = context.getString(R.string.coach_invite_copied_toast)
                                    coroutineScope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                                },
                                onShare = {
                                    val link = InviteTokenParser.buildShareUrl(invite.token)
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            context.getString(R.string.coach_invite_share_text, link, invite.token),
                                        )
                                    }
                                    context.startActivity(
                                        Intent.createChooser(
                                            shareIntent,
                                            context.getString(R.string.coach_invite_share_cta),
                                        ),
                                    )
                                },
                                onRevoke = { revokingTarget = invite },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    val target = revokingTarget
    if (target != null) {
        ForgeConfirmDialog(
            title = stringResource(R.string.coach_invite_revoke_confirm_title),
            message = stringResource(R.string.coach_invite_revoke_confirm_message),
            confirmLabel = stringResource(R.string.coach_invite_revoke_cta),
            isDestructive = true,
            onConfirm = {
                revokingTarget = null
                vm.revokeInvitation(target.id)
            },
            onDismiss = { revokingTarget = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InvitationCard(
    invitation: CoachingInvitation,
    isRevoking: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onRevoke: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val dateText = remember(invitation.expiresAt, locale) {
        DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(invitation.expiresAt))
    }
    val isUsable = !invitation.isExhausted() && !invitation.isExpired()
    var justCopied by remember { mutableStateOf(false) }
    LaunchedEffect(justCopied) {
        if (justCopied) {
            kotlinx.coroutines.delay(1500L)
            justCopied = false
        }
    }
    val (badgeBg, badgeFg, badgeLabelRes) = when {
        invitation.isExhausted() -> Triple(c.surfaceSubtle, c.inkMuted, R.string.coach_invite_status_exhausted)
        invitation.isExpired() -> Triple(c.destructiveTint, c.destructive, R.string.coach_invite_status_expired)
        else -> Triple(c.accentTint, c.onAccentTint, R.string.coach_invite_status_active)
    }

    ForgeSurface(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${invitation.token.take(8)}…${invitation.token.takeLast(4)}",
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                color = c.inkPrimary,
            )
            Surface(
                shape = RoundedCornerShape(percent = 50),
                color = badgeBg,
            ) {
                Text(
                    text = stringResource(badgeLabelRes),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                R.string.coach_invite_meta,
                invitation.currentUses,
                invitation.maxUses,
                dateText,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = c.inkSecondary,
        )
        Spacer(Modifier.height(12.dp))
        ForgeHairline()
        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ForgeTonalButton(
                text = stringResource(if (justCopied) R.string.common_copied else R.string.coach_invite_copy_cta),
                icon = if (justCopied) Icons.Default.Check else Icons.Outlined.ContentCopy,
                enabled = isUsable,
                containerColor = c.canvas,
                onClick = {
                    justCopied = true
                    onCopy()
                },
            )
            ForgeTonalButton(
                text = stringResource(R.string.coach_invite_share_cta),
                icon = Icons.Outlined.Share,
                enabled = isUsable,
                containerColor = c.canvas,
                onClick = onShare,
            )
            ForgeTonalButton(
                text = stringResource(R.string.coach_invite_revoke_cta),
                icon = Icons.Outlined.DeleteOutline,
                enabled = !isRevoking,
                containerColor = c.destructiveTint,
                contentColor = c.destructive,
                onClick = onRevoke,
            )
        }
    }
}
