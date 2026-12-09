package com.forge.workout.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedPluralsExercises
import com.forge.workout.ui.theme.ForgeThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateRoutineFromSessionSheet(
    title: String,
    subtitle: String,
    name: String,
    onNameChange: (String) -> Unit,
    exerciseNames: List<String>,
    error: String?,
    isCreating: Boolean,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_close),
                    onClick = onDismiss,
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.common_close),
                        tint = c.inkSecondary,
                    )
                }
            }

            if (exerciseNames.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceSubtle)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkAdd,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${localizedPluralsExercises(exerciseNames.size)} · ${exerciseNames.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.summary_save_routine_name_label).uppercase(locale),
                style = MaterialTheme.typography.labelSmall,
                color = c.inkMuted,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = name,
                onValueChange = onNameChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.summary_save_routine_name_placeholder),
                        color = c.inkMuted,
                    )
                },
                singleLine = true,
                enabled = !isCreating,
                isError = error != null,
                supportingText = error?.let { msg -> { Text(msg) } },
                trailingIcon = if (name.isNotEmpty() && !isCreating) {
                    {
                        IconButton(onClick = { onNameChange("") }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.common_clear),
                                tint = c.inkSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else null,
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { onConfirm() },
                ),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.surfaceSubtle,
                    unfocusedContainerColor = c.surfaceSubtle,
                    disabledContainerColor = c.surfaceSubtle,
                    focusedBorderColor = c.accent,
                    unfocusedBorderColor = c.inkPrimary.copy(alpha = 0.08f),
                    disabledBorderColor = c.hairline,
                    errorBorderColor = c.destructive,
                    cursorColor = c.accent,
                    focusedTextColor = c.inkPrimary,
                    unfocusedTextColor = c.inkPrimary,
                    disabledTextColor = c.inkMuted,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(20.dp))
            ForgePrimaryButton(
                text = confirmLabel,
                icon = Icons.Default.Check,
                enabled = name.isNotBlank() && !isCreating,
                loading = isCreating,
                onClick = onConfirm,
                modifier = Modifier.fillMaxWidth(),
            )

            if (secondaryLabel != null && onSecondary != null) {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onSecondary,
                    enabled = !isCreating,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = secondaryLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = c.inkSecondary,
                    )
                }
            }
        }
    }
}
