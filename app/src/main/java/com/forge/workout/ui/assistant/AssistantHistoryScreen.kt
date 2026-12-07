package com.forge.workout.ui.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.forge.workout.data.ai.Conversation
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.util.Date

@Composable
fun AssistantHistoryScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onConversationOpened: () -> Unit,
) {
    val vm: AssistantViewModel = viewModel(factory = AssistantViewModel.factory(container))
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val activeId by vm.activeId.collectAsStateWithLifecycle()
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    var deleteCandidate by remember { mutableStateOf<Conversation?>(null) }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.assistant_history_title),
                onBack = onBack,
                actions = {
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.tooltip_assistant_new_chat),
                        onClick = {
                            vm.startNewConversation()
                            onConversationOpened()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = stringResource(R.string.assistant_new_chat),
                            tint = c.inkPrimary,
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (conversations.isEmpty()) {
                ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                    ForgeEmptyBlock(
                        title = stringResource(R.string.assistant_history_empty_title),
                        description = stringResource(R.string.assistant_history_empty_desc),
                        icon = Icons.Outlined.ChatBubbleOutline,
                        primaryActionLabel = stringResource(R.string.assistant_history_start_cta),
                        onPrimaryAction = {
                            vm.startNewConversation()
                            onConversationOpened()
                        },
                    )
                }
            } else {
                conversations.forEach { conv ->
                    val title = conv.title.trim().ifEmpty {
                        stringResource(R.string.assistant_history_untitled)
                    }
                    val dateStr = DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
                        .format(Date(conv.updatedAt))
                    val countStr = pluralStringResource(
                        R.plurals.plural_messages,
                        conv.messages.size,
                        conv.messages.size,
                    )
                    ForgeSurface(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                        tooltip = stringResource(R.string.tooltip_assistant_conversation_row),
                        onClick = {
                            vm.selectConversation(conv.id)
                            onConversationOpened()
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (conv.id == activeId) {
                                        Text(
                                            text = stringResource(R.string.assistant_history_active_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = c.onAccentTint,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(percent = 50))
                                                .background(c.accentTint)
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "$dateStr · $countStr",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkSecondary,
                                )
                            }
                            com.forge.workout.ui.components.ForgeTooltipIconButton(
                                tooltip = stringResource(R.string.common_delete),
                                onClick = { deleteCandidate = conv },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.common_delete),
                                    tint = c.destructive,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val target = deleteCandidate
    if (target != null) {
        val displayTitle = target.title.trim().ifEmpty {
            stringResource(R.string.assistant_history_untitled)
        }
        ForgeConfirmDialog(
            title = stringResource(R.string.assistant_history_delete_confirm_title),
            message = stringResource(R.string.assistant_history_delete_confirm, displayTitle),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                deleteCandidate = null
                vm.deleteConversation(target.id)
            },
            onDismiss = { deleteCandidate = null },
        )
    }
}
