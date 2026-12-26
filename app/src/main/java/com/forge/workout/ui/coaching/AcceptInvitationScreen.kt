package com.forge.workout.ui.coaching

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.data.coaching.InviteTokenParser
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.theme.ForgeThemeTokens

@Composable
fun AcceptInvitationScreen(
    container: AppContainer,
    initialToken: String?,
    autoSubmit: Boolean = false,
    onBack: () -> Unit,
    onRequireLogin: () -> Unit,
    onOpenMyTrainers: () -> Unit,
) {
    val vm: AcceptInvitationViewModel = viewModel(
        key = "accept-invite-${initialToken.orEmpty()}-$autoSubmit",
        factory = AcceptInvitationViewModel.factory(container, initialToken, autoSubmit),
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val tokenInput by vm.tokenInput.collectAsStateWithLifecycle()
    val c = ForgeThemeTokens.colors

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.invite_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val s = state) {
                AcceptInvitationUiState.NeedsAuth -> {
                    ForgeSurface(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(22.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(c.accentTint),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PersonAdd,
                                    contentDescription = null,
                                    tint = c.onAccentTint,
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.invite_auth_required_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = c.inkPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.invite_auth_required_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.inkSecondary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(20.dp))
                            ForgePrimaryButton(
                                text = stringResource(R.string.account_sign_in_cta),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = onRequireLogin,
                            )
                        }
                    }
                }

                AcceptInvitationUiState.Loading -> {
                    ForgeSurface(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(28.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator(color = c.accent)
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.invite_accepting),
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.inkSecondary,
                            )
                        }
                    }
                }

                is AcceptInvitationUiState.Accepted -> {
                    ForgeSurface(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(22.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(c.accentTint),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircleOutline,
                                    contentDescription = null,
                                    tint = c.onAccentTint,
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = stringResource(
                                    if (s.result.reused) R.string.invite_reused_title else R.string.invite_accepted_title,
                                ),
                                style = MaterialTheme.typography.titleLarge,
                                color = c.inkPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.invite_accepted_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.inkSecondary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(20.dp))
                            ForgePrimaryButton(
                                text = stringResource(R.string.invite_go_my_trainers),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = onOpenMyTrainers,
                            )
                        }
                    }
                }

                is AcceptInvitationUiState.Failed -> {
                    ForgeSurface(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(22.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = c.destructive,
                                modifier = Modifier.size(36.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.invite_error_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = c.inkPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = s.message.asString(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.inkSecondary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(16.dp))
                            OutlinedTextField(
                                value = tokenInput,
                                onValueChange = vm::onTokenInputChange,
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.invite_code_label)) },
                                placeholder = { Text(stringResource(R.string.invite_code_placeholder)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = forgeFieldColors(),
                            )
                            Spacer(Modifier.height(14.dp))
                            ForgePrimaryButton(
                                text = stringResource(R.string.coaching_retry),
                                enabled = InviteTokenParser.extractToken(tokenInput) != null,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = vm::retry,
                            )
                            Spacer(Modifier.height(8.dp))
                            ForgeTonalButton(
                                text = stringResource(R.string.common_back),
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = c.canvas,
                                onClick = onBack,
                            )
                        }
                    }
                }

                AcceptInvitationUiState.Idle -> {
                    ForgeSurface(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(20.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.invite_manual_headline),
                            style = MaterialTheme.typography.titleMedium,
                            color = c.inkPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.invite_join_dialog_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                        if (!initialToken.isNullOrBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.invite_confirm_share_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.onAccentTint,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.accentTint)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = vm::onTokenInputChange,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.invite_code_label)) },
                            placeholder = { Text(stringResource(R.string.invite_code_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = forgeFieldColors(),
                        )
                        Spacer(Modifier.height(16.dp))
                        ForgePrimaryButton(
                            text = stringResource(R.string.invite_accept_cta),
                            enabled = InviteTokenParser.extractToken(tokenInput) != null,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = vm::submitCurrent,
                        )
                    }
                }
            }
        }
    }
}
