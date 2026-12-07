package com.forge.workout.ui.coaching

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.data.coaching.AllowEditCategory
import com.forge.workout.data.coaching.ClientTrainerView
import com.forge.workout.data.coaching.InviteTokenParser
import com.forge.workout.data.coaching.ShareCategory
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.components.forgeSwitchColors
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.theme.ForgeThemeTokens

@Composable
fun MyTrainersScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onAcceptToken: (String) -> Unit,
) {
    val vm: MyTrainersViewModel = viewModel(factory = MyTrainersViewModel.factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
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

    var showJoinDialog by rememberSaveable { mutableStateOf(false) }
    var endingTrainer by remember { mutableStateOf<ClientTrainerView?>(null) }

    Scaffold(
        containerColor = c.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.my_trainers_title),
                onBack = onBack,
                actions = {
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.tooltip_coach_join_code),
                        onClick = { showJoinDialog = true },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonAdd,
                            contentDescription = stringResource(R.string.my_trainers_join_cta),
                            tint = c.inkPrimary,
                        )
                    }
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.tooltip_coach_refresh),
                        onClick = { vm.refresh() },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.coaching_refresh),
                            tint = c.inkSecondary,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.my_trainers_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkSecondary,
            )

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

                state.trainers.isEmpty() -> {
                    ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                        ForgeEmptyBlock(
                            title = stringResource(R.string.my_trainers_empty_title),
                            description = stringResource(R.string.my_trainers_empty_desc),
                            icon = Icons.Outlined.Groups,
                            primaryActionLabel = stringResource(R.string.my_trainers_join_cta),
                            onPrimaryAction = { showJoinDialog = true },
                        )
                    }
                }

                else -> {
                    state.trainers.forEach { view ->
                        TrainerRelationshipCard(
                            view = view,
                            isMutating = view.relationship.id in state.mutatingIds,
                            onToggleShare = { cat, checked ->
                                vm.setShareFlag(view.relationship.id, cat, checked)
                            },
                            onToggleAllowEdit = { cat, checked ->
                                vm.setAllowEditFlag(view.relationship.id, cat, checked)
                            },
                            onRequestEnd = { endingTrainer = view },
                        )
                    }
                }
            }
        }
    }

    if (showJoinDialog) {
        JoinTrainerCodeDialog(
            onSubmit = { token ->
                showJoinDialog = false
                onAcceptToken(token)
            },
            onDismiss = { showJoinDialog = false },
        )
    }

    val targetToEnd = endingTrainer
    if (targetToEnd != null) {
        ForgeConfirmDialog(
            title = stringResource(R.string.my_trainers_end_confirm_title),
            message = stringResource(R.string.my_trainers_end_confirm_message, targetToEnd.displayName()),
            confirmLabel = stringResource(R.string.my_trainers_end_cta),
            isDestructive = true,
            onConfirm = {
                endingTrainer = null
                vm.endRelationship(targetToEnd.relationship.id)
            },
            onDismiss = { endingTrainer = null },
        )
    }
}

@Composable
private fun TrainerRelationshipCard(
    view: ClientTrainerView,
    isMutating: Boolean,
    onToggleShare: (ShareCategory, Boolean) -> Unit,
    onToggleAllowEdit: (AllowEditCategory, Boolean) -> Unit,
    onRequestEnd: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val scope = view.relationship.shareScope
    val bio = view.trainerProfile?.bio?.trim().orEmpty()

    ForgeSurface(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = view.displayName(),
                    style = MaterialTheme.typography.titleMedium,
                    color = c.inkPrimary,
                )
                if (bio.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = bio,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
            }
            RelationshipStatusBadge(status = view.relationship.status)
        }

        Spacer(Modifier.height(14.dp))
        ForgeHairline()
        Spacer(Modifier.height(12.dp))

        ForgeSectionLabel(title = stringResource(R.string.my_trainers_share_section))
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.my_trainers_share_hint),
            style = MaterialTheme.typography.bodySmall,
            color = c.inkMuted,
        )
        Spacer(Modifier.height(8.dp))

        ShareCategory.entries.forEach { category ->
            PermissionSwitchRow(
                label = category.localizedLabel(),
                checked = scope.isShared(category),
                enabled = !isMutating,
                onCheckedChange = { onToggleShare(category, it) },
            )
        }

        Spacer(Modifier.height(10.dp))
        ForgeHairline()
        Spacer(Modifier.height(12.dp))

        ForgeSectionLabel(title = stringResource(R.string.my_trainers_allow_edit_section))
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.my_trainers_allow_edit_hint),
            style = MaterialTheme.typography.bodySmall,
            color = c.inkMuted,
        )
        Spacer(Modifier.height(8.dp))

        AllowEditCategory.entries.forEach { category ->
            val readEnabled = when (category) {
                AllowEditCategory.ROUTINES -> scope.routines
                AllowEditCategory.EXERCISES -> scope.exercises
                AllowEditCategory.MESOCYCLES -> scope.mesocycles
            }
            PermissionSwitchRow(
                label = category.localizedLabel(),
                checked = scope.isEditable(category),
                enabled = !isMutating && readEnabled,
                onCheckedChange = { onToggleAllowEdit(category, it) },
            )
        }

        Spacer(Modifier.height(14.dp))
        ForgeTonalButton(
            text = stringResource(R.string.my_trainers_end_cta),
            icon = Icons.Outlined.DeleteOutline,
            enabled = !isMutating,
            containerColor = c.destructiveTint,
            contentColor = c.destructive,
            modifier = Modifier.fillMaxWidth(),
            onClick = onRequestEnd,
        )
    }
}

@Composable
private fun PermissionSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = ForgeThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) c.inkPrimary else c.inkMuted,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Switch(
            checked = checked,
            enabled = enabled,
            colors = forgeSwitchColors(),
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun JoinTrainerCodeDialog(
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    var rawInput by rememberSaveable { mutableStateOf("") }
    val extracted = InviteTokenParser.extractToken(rawInput)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceSheet,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.invite_join_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = c.inkPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.invite_join_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                )
                OutlinedTextField(
                    value = rawInput,
                    onValueChange = { rawInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.invite_code_label)) },
                    placeholder = { Text(stringResource(R.string.invite_code_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )
            }
        },
        confirmButton = {
            val acceptLabel = stringResource(R.string.invite_accept_cta)
            com.forge.workout.ui.components.ForgeTooltipBox(tooltip = acceptLabel) {
                Button(
                    onClick = { extracted?.let(onSubmit) },
                    enabled = extracted != null,
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.inkPrimary,
                        contentColor = c.canvas,
                    ),
                ) {
                    Text(acceptLabel)
                }
            }
        },
        dismissButton = {
            val cancelLabel = stringResource(R.string.common_cancel)
            com.forge.workout.ui.components.ForgeTooltipTextButton(
                tooltip = cancelLabel,
                onClick = onDismiss,
            ) {
                Text(cancelLabel, color = c.inkSecondary)
            }
        },
    )
}
