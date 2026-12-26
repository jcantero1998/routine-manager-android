package com.forge.workout.ui.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.data.ai.AiErrorCode
import com.forge.workout.data.ai.AssistantMessage
import com.forge.workout.data.ai.AssistantStatus
import com.forge.workout.data.ai.ToolMessage
import com.forge.workout.data.ai.UserMessage
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.theme.ForgeThemeTokens

private val SUGGESTION_RES_IDS = listOf(
    R.string.assistant_suggested_1rm,
    R.string.assistant_suggested_routine,
    R.string.assistant_suggested_sets,
    R.string.assistant_suggested_history,
)

@Composable
fun AssistantScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val vm: AssistantViewModel = viewModel(factory = AssistantViewModel.factory(container))
    val messages by vm.messages.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val errorDetail by vm.errorDetail.collectAsStateWithLifecycle()
    val iterationLimitHit by vm.iterationLimitHit.collectAsStateWithLifecycle()
    val pendingToolApproval by vm.pendingToolApproval.collectAsStateWithLifecycle()
    val activeConversation by vm.activeConversation.collectAsStateWithLifecycle()
    val isOnline by vm.isOnline.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.refreshConnectivity()
    }

    val c = ForgeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    var draft by rememberSaveable { mutableStateOf("") }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, status) {
        if (messages.isNotEmpty()) {
            val targetIndex = messages.lastIndex + (if (status != AssistantStatus.IDLE) 1 else 0)
            listState.animateScrollToItem(targetIndex)
        }
    }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.assistant_title),
                onBack = onBack,
                actions = {
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.tooltip_assistant_new_chat),
                        onClick = {
                            draft = ""
                            vm.startNewConversation()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = stringResource(R.string.assistant_new_chat),
                            tint = c.inkPrimary,
                        )
                    }
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.tooltip_assistant_history),
                        onClick = onOpenHistory,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = stringResource(R.string.assistant_show_history),
                            tint = c.inkSecondary,
                        )
                    }
                    if (messages.isNotEmpty()) {
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_assistant_delete_chat),
                            onClick = { showDeleteConfirm = true },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.assistant_delete_active),
                                tint = c.destructive,
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            if (!isOnline) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    color = c.surfaceSubtle,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.assistant_offline_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (messages.isEmpty()) {
                    AssistantEmptyState(
                        onPickSuggestion = { suggestion ->
                            draft = suggestion
                        },
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            when (msg) {
                                is UserMessage -> UserBubble(msg.text)
                                is AssistantMessage -> {
                                    if (msg.text.isNotBlank()) {
                                        AssistantBubble(msg.text)
                                    }
                                }
                                is ToolMessage -> ToolOutcomePill(msg)
                            }
                        }
                        if (status != AssistantStatus.IDLE) {
                            item(key = "status-row") {
                                StatusRow(status)
                            }
                        }
                    }
                }
            }

            if (error != null || iterationLimitHit) {
                val bannerText = when {
                    iterationLimitHit -> stringResource(R.string.assistant_error_iteration_limit)
                    error == AiErrorCode.INVALID_KEY -> stringResource(R.string.assistant_error_invalid_key)
                    error == AiErrorCode.RATE_LIMIT -> stringResource(R.string.assistant_error_rate_limit)
                    error == AiErrorCode.NETWORK -> stringResource(R.string.assistant_error_network)
                    error == AiErrorCode.TIMEOUT -> stringResource(R.string.assistant_error_timeout)
                    error == AiErrorCode.SERVER -> stringResource(R.string.assistant_error_server)
                    else -> stringResource(R.string.assistant_error_unknown, errorDetail.orEmpty())
                }
                val lastUserPrompt = (messages.lastOrNull { it is UserMessage } as? UserMessage)?.text
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    color = c.destructiveTint,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = c.destructive,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.destructive,
                            modifier = Modifier.weight(1f),
                        )
                        if (error != null && isOnline && status == AssistantStatus.IDLE && !lastUserPrompt.isNullOrBlank()) {
                            com.forge.workout.ui.components.ForgeTooltipIconButton(
                                tooltip = stringResource(R.string.common_retry),
                                onClick = {
                                    vm.dismissError()
                                    vm.send(lastUserPrompt)
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.common_retry),
                                    tint = c.destructive,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.assistant_error_dismiss),
                            onClick = vm::dismissError,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.assistant_error_dismiss),
                                tint = c.destructive,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            ForgeHairline()
            val canSend = status == AssistantStatus.IDLE && isOnline && draft.trim().isNotEmpty()
            val submitDraft: () -> Unit = {
                if (canSend) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val clean = draft
                    draft = ""
                    vm.send(clean)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.canvas)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    enabled = status == AssistantStatus.IDLE,
                    placeholder = { Text(stringResource(R.string.assistant_input_placeholder)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = { submitDraft() },
                    ),
                    maxLines = 4,
                    shape = RoundedCornerShape(20.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                com.forge.workout.ui.components.ForgeTooltipBox(
                    tooltip = stringResource(
                        if (status != AssistantStatus.IDLE) R.string.tooltip_assistant_stop else R.string.tooltip_assistant_send,
                    ),
                ) {
                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(enabled = canSend, role = Role.Button, onClick = submitDraft),
                        color = if (canSend) c.inkPrimary else c.surfaceSubtle,
                        shape = CircleShape,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (status != AssistantStatus.IDLE) {
                                CircularProgressIndicator(
                                    color = c.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(R.string.assistant_send_aria),
                                    tint = if (canSend) c.canvas else c.inkMuted,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        val target = activeConversation
        ForgeConfirmDialog(
            title = stringResource(R.string.assistant_delete_confirm_title),
            message = stringResource(R.string.assistant_delete_confirm),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                target?.let { vm.deleteConversation(it.id) }
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }

    val approval = pendingToolApproval
    if (approval != null) {
        ForgeConfirmDialog(
            title = stringResource(R.string.assistant_destructive_confirm_title),
            message = stringResource(R.string.assistant_destructive_confirm_msg, approval.toolName),
            confirmLabel = stringResource(R.string.common_confirm),
            dismissLabel = stringResource(R.string.common_cancel),
            isDestructive = true,
            dismissible = false,
            onConfirm = { vm.resolveToolApproval(true) },
            onDismiss = { vm.resolveToolApproval(false) },
        )
    }
}

@Composable
private fun AssistantEmptyState(
    onPickSuggestion: (String) -> Unit,
) {
    val c = ForgeThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(c.heroStart, c.heroEnd))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.assistant_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            color = c.inkPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.assistant_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = c.inkSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.assistant_suggested_title),
            style = MaterialTheme.typography.labelSmall,
            color = c.inkMuted,
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SUGGESTION_RES_IDS.forEach { resId ->
                val text = stringResource(resId)
                ForgeSurface(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = c.surfaceSubtle,
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    tooltip = stringResource(R.string.tooltip_assistant_suggestion),
                    onClick = { onPickSuggestion(text) },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.inkPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UserBubble(text: String) {
    val c = ForgeThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
            color = c.inkPrimary,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = c.canvas,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun AssistantBubble(text: String) {
    val c = ForgeThemeTokens.colors
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500L)
            copied = false
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
    ) {
        ForgeSurface(
            modifier = Modifier.widthIn(max = 330.dp),
            cornerRadius = 18.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.assistant_role_assistant),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent,
                    )
                }
                com.forge.workout.ui.components.ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_copy),
                    onClick = {
                        clipboard.setText(AnnotatedString(text))
                        copied = true
                    },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Default.Check else Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(if (copied) R.string.common_copied else R.string.common_copy),
                        tint = if (copied) c.accent else c.inkMuted,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            SelectionContainer {
                MarkdownText(markdown = text)
            }
        }
    }
}

@Composable
private fun ToolOutcomePill(msg: ToolMessage) {
    val c = ForgeThemeTokens.colors
    val label = if (msg.result.ok) {
        stringResource(R.string.assistant_tool_success, msg.toolName)
    } else {
        stringResource(R.string.assistant_tool_error, msg.toolName, msg.result.error.orEmpty())
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(percent = 50),
            color = if (msg.result.ok) c.accentTint else c.destructiveTint,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (msg.result.ok) Icons.Outlined.CheckCircleOutline else Icons.Outlined.Info,
                    contentDescription = null,
                    tint = if (msg.result.ok) c.onAccentTint else c.destructive,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (msg.result.ok) c.onAccentTint else c.destructive,
                )
            }
        }
    }
}

@Composable
private fun StatusRow(status: AssistantStatus) {
    val c = ForgeThemeTokens.colors
    val labelRes = when (status) {
        AssistantStatus.THINKING -> R.string.assistant_thinking
        AssistantStatus.TOOL_RUNNING -> R.string.assistant_tool_running
        AssistantStatus.IDLE -> return
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CircularProgressIndicator(
            color = c.accent,
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
        )
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodySmall,
            color = c.inkSecondary,
        )
    }
}
