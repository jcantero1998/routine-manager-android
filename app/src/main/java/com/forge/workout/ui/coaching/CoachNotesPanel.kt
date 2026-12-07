package com.forge.workout.ui.coaching

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.data.coaching.CoachNote
import com.forge.workout.ui.components.ForgeConfirmDialog
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.util.Date

@Composable
fun CoachNotesPanel(
    title: String,
    notes: List<CoachNote>,
    isLoading: Boolean,
    isSubmitting: Boolean,
    deletingIds: Set<String>,
    onAddNote: (String) -> Unit,
    onDeleteNote: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    var draft by rememberSaveable { mutableStateOf("") }
    var deleteCandidate by remember { mutableStateOf<CoachNote?>(null) }
    var pendingClearCount by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(isSubmitting, notes.size) {
        val prevCount = pendingClearCount
        if (!isSubmitting && prevCount != null) {
            if (notes.size > prevCount) {
                draft = ""
            }
            pendingClearCount = null
        }
    }

    ForgeSurface(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.EditNote,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(20.dp),
            )
            ForgeSectionLabel(title = title)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.coach_notes_private_hint),
            style = MaterialTheme.typography.bodySmall,
            color = c.inkMuted,
        )
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it.take(2000) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.coach_notes_input_label)) },
            placeholder = { Text(stringResource(R.string.coach_notes_input_hint)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(14.dp),
            colors = forgeFieldColors(),
        )
        Spacer(Modifier.height(10.dp))
        ForgeTonalButton(
            text = stringResource(R.string.coach_notes_add_cta),
            enabled = !isSubmitting && draft.trim().isNotEmpty(),
            loading = isSubmitting,
            modifier = Modifier.fillMaxWidth(),
            containerColor = c.canvas,
            onClick = {
                val clean = draft.trim()
                if (clean.isNotEmpty() && !isSubmitting) {
                    pendingClearCount = notes.size
                    onAddNote(clean)
                }
            },
        )

        Spacer(Modifier.height(14.dp))
        ForgeHairline()
        Spacer(Modifier.height(12.dp))

        when {
            isLoading -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(
                        color = c.accent,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }

            notes.isEmpty() -> {
                Text(
                    text = stringResource(R.string.coach_notes_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                )
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    notes.forEachIndexed { idx, note ->
                        if (idx > 0) ForgeHairline()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = note.body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.inkPrimary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = DateFormat.getDateTimeInstance(
                                        DateFormat.MEDIUM,
                                        DateFormat.SHORT,
                                        locale,
                                    ).format(Date(note.createdAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.inkMuted,
                                )
                            }
                            com.forge.workout.ui.components.ForgeTooltipIconButton(
                                tooltip = stringResource(R.string.tooltip_coach_delete_item),
                                onClick = { deleteCandidate = note },
                                enabled = note.id !in deletingIds,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.coach_notes_delete_aria),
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
        ForgeConfirmDialog(
            title = stringResource(R.string.coach_notes_delete_confirm_title),
            message = stringResource(R.string.coach_notes_delete_confirm_message),
            confirmLabel = stringResource(R.string.common_delete),
            isDestructive = true,
            onConfirm = {
                deleteCandidate = null
                onDeleteNote(target.id)
            },
            onDismiss = { deleteCandidate = null },
        )
    }
}
