package com.forge.workout.ui.coaching

import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.data.coaching.CoachClientView
import com.forge.workout.data.coaching.ShareCategory
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.theme.ForgeThemeTokens

@Composable
fun CoachClientsScreen(
    container: AppContainer,
    onOpenClient: (String) -> Unit,
    onOpenInvitations: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwitchToAthlete: () -> Unit,
) {
    val vm: CoachClientsViewModel = viewModel(factory = CoachClientsViewModel.factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val c = ForgeThemeTokens.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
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
                    text = stringResource(R.string.nav_coach_clients),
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
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.coaching_refresh),
                        tint = c.inkSecondary,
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

        Spacer(Modifier.height(20.dp))

        when {
            state.isLoading -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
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

            state.clients.isEmpty() -> {
                ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                    ForgeEmptyBlock(
                        title = stringResource(R.string.coach_clients_empty_title),
                        description = stringResource(R.string.coach_clients_empty_desc),
                        icon = Icons.Outlined.Groups,
                        primaryActionLabel = stringResource(R.string.coach_clients_empty_cta),
                        onPrimaryAction = onOpenInvitations,
                    )
                }
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.clients.forEach { client ->
                        ClientRowCard(
                            client = client,
                            onClick = { onOpenClient(client.relationship.clientUserId) },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ClientRowCard(
    client: CoachClientView,
    onClick: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val name = client.profile?.displayName?.trim()?.takeIf { it.isNotEmpty() }
        ?: stringResource(R.string.coach_unnamed_client, client.relationship.clientUserId.take(6))
    val initial = name.firstOrNull()?.uppercaseChar()?.toString() ?: "C"
    val sharedCount = ShareCategory.entries.count { client.relationship.shareScope.isShared(it) }

    ForgeSurface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(18.dp),
        tooltip = stringResource(R.string.tooltip_coach_client_row),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(c.accentTint),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = c.accent,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = pluralStringResource(
                        R.plurals.coach_shared_categories_count,
                        sharedCount,
                        sharedCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                )
            }
            RelationshipStatusBadge(status = client.relationship.status)
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = c.inkMuted,
            )
        }
    }
}
