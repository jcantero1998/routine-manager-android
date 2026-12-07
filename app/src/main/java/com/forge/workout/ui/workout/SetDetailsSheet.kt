package com.forge.workout.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.ForgeTooltipTextButton
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.theme.ForgeThemeTokens

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SetDetailsSheet(
    set: LoggedSet,
    setIndex: Int,
    totalSets: Int,
    isUnilateral: Boolean,
    defaultRestSeconds: Int,
    onSave: (SetType, Side, Double?, Int?, Int?, String) -> Unit,
    onClearHalfSet: (() -> Unit)? = null,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = ForgeThemeTokens.colors
    val isImeVisible = WindowInsets.isImeVisible

    var setType by remember(set.id) { mutableStateOf(set.setType) }
    var side by remember(set.id) { mutableStateOf(set.side) }
    var rpe by remember(set.id) { mutableStateOf(set.rpe) }
    var rir by remember(set.id) { mutableStateOf(set.rir) }
    var restText by remember(set.id) { mutableStateOf(set.restOverrideSeconds?.toString().orEmpty()) }
    var notes by remember(set.id) { mutableStateOf(set.notes) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSheet,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !isImeVisible),
    ) {
        ForgeImeBackHandler()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.set_details_title, setIndex + 1),
                    style = MaterialTheme.typography.titleLarge,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onMoveUp != null) {
                        ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.set_details_move_up_desc),
                            onClick = onMoveUp,
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = stringResource(R.string.set_details_move_up_desc), tint = c.inkSecondary)
                        }
                    }
                    if (onMoveDown != null) {
                        ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.set_details_move_down_desc),
                            onClick = onMoveDown,
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = stringResource(R.string.set_details_move_down_desc), tint = c.inkSecondary)
                        }
                    }
                    if (onDelete != null && totalSets > 1) {
                        ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.set_details_delete_desc),
                            onClick = onDelete,
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.set_details_delete_desc), tint = c.destructive)
                        }
                    }
                    ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.common_close),
                        onClick = onDismiss,
                    ) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), tint = c.inkSecondary)
                    }
                }
            }

            Column {
                Text(stringResource(R.string.set_details_type), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SetType.entries.forEach { type ->
                        val typeTip = when (type) {
                            SetType.WARMUP -> stringResource(R.string.tooltip_set_type_warmup)
                            SetType.WORKING -> stringResource(R.string.tooltip_set_type_working)
                            SetType.DROPSET -> stringResource(R.string.tooltip_set_type_dropset)
                            SetType.FAILURE -> stringResource(R.string.tooltip_set_type_failure)
                        }
                        ForgeTooltipBox(tooltip = typeTip) {
                            ForgeTonalChip(
                                label = type.localizedLabel(),
                                selected = setType == type,
                                onClick = { setType = type },
                            )
                        }
                    }
                }
            }

            if (isUnilateral) {
                Column {
                    Text(stringResource(R.string.set_details_side), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Side.entries.forEach { s ->
                            ForgeTonalChip(
                                label = s.localizedLabel(),
                                selected = side == s,
                                onClick = { side = s },
                            )
                        }
                    }
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_rpe)) {
                        Text(stringResource(R.string.set_details_rpe), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                    }
                    if (rpe != null) {
                        ForgeTooltipTextButton(
                            tooltip = stringResource(R.string.common_clear),
                            onClick = { rpe = null },
                        ) { Text(stringResource(R.string.common_clear), color = c.accent) }
                    }
                }
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(6.0, 6.5, 7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0).forEach { value ->
                        val label = if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
                        ForgeTonalChip(
                            label = label,
                            selected = rpe == value,
                            onClick = { rpe = if (rpe == value) null else value },
                        )
                    }
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ForgeTooltipBox(tooltip = stringResource(R.string.tooltip_rir)) {
                        Text(stringResource(R.string.set_details_rir), style = MaterialTheme.typography.titleSmall, color = c.inkPrimary)
                    }
                    if (rir != null) {
                        ForgeTooltipTextButton(
                            tooltip = stringResource(R.string.common_clear),
                            onClick = { rir = null },
                        ) { Text(stringResource(R.string.common_clear), color = c.accent) }
                    }
                }
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (0..5).forEach { value ->
                        ForgeTonalChip(
                            label = "$value",
                            selected = rir == value,
                            onClick = { rir = if (rir == value) null else value },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = restText,
                onValueChange = { raw -> restText = raw.filter { it.isDigit() }.take(4) },
                label = { Text(stringResource(R.string.set_details_rest_override)) },
                placeholder = { Text(stringResource(R.string.set_details_rest_default, defaultRestSeconds)) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.set_details_notes)) },
                placeholder = { Text(stringResource(R.string.set_details_notes_hint)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            if (set.isHalfCompleted && onClearHalfSet != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.set_details_first_half_logged), style = MaterialTheme.typography.bodyMedium, color = c.accent)
                    ForgeTooltipTextButton(
                        tooltip = stringResource(R.string.set_details_clear_half),
                        onClick = onClearHalfSet,
                    ) {
                        Text(stringResource(R.string.set_details_clear_half), color = c.destructive)
                    }
                }
            }

            ForgePrimaryButton(
                text = stringResource(R.string.set_details_apply),
                icon = Icons.Default.Check,
                onClick = {
                    val restVal = restText.trim().toIntOrNull()?.coerceAtLeast(0)
                    onSave(
                        setType,
                        if (isUnilateral) side else Side.BOTH,
                        rpe,
                        rir,
                        restVal,
                        notes.trim(),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (onDelete != null && totalSets > 1) {
                ForgeTonalButton(
                    text = stringResource(R.string.set_details_delete_btn),
                    icon = Icons.Default.Delete,
                    containerColor = c.destructiveTint,
                    contentColor = c.destructive,
                    onClick = onDelete,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
