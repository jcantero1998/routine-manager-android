package com.forge.workout.ui.exercises

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.theme.ForgeThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MuscleGroupSelector(
    selectedMuscles: Collection<MuscleGroup>,
    onToggleMuscle: (MuscleGroup) -> Unit,
    modifier: Modifier = Modifier,
    showPrimaryHint: Boolean = true,
) {
    val c = ForgeThemeTokens.colors
    val selectedSubCount = selectedMuscles.count { it.isSubMuscle }
    var userToggled by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(selectedSubCount > 0) }
    if (selectedSubCount > 0 && !userToggled && !expanded) {
        expanded = true
    }

    Column(modifier = modifier.fillMaxWidth()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MuscleGroup.broadGroups.forEach { muscle ->
                ForgeTonalChip(
                    label = muscle.localizedLabel(),
                    selected = muscle in selectedMuscles,
                    onClick = { onToggleMuscle(muscle) },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        com.forge.workout.ui.components.ForgeTooltipBox(
            tooltip = stringResource(R.string.tooltip_muscle_group_header),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) {
                        userToggled = true
                        expanded = !expanded
                    }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (selectedSubCount > 0) {
                            "${stringResource(R.string.exercises_specific_muscles_toggle)} ($selectedSubCount)"
                        } else {
                            stringResource(R.string.exercises_specific_muscles_toggle)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = if (selectedSubCount > 0) c.accent else c.inkPrimary,
                    )
                    if (!expanded) {
                        Text(
                            text = stringResource(R.string.exercises_specific_muscles_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkMuted,
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = c.inkSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            FlowRow(
                modifier = Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MuscleGroup.subMuscles.forEach { sub ->
                    ForgeTonalChip(
                        label = sub.localizedLabel(),
                        selected = sub in selectedMuscles,
                        onClick = { onToggleMuscle(sub) },
                    )
                }
            }
        }

        if (showPrimaryHint && selectedMuscles.size >= 2) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.exercises_primary_muscle_hint),
                style = MaterialTheme.typography.bodySmall,
                color = c.inkMuted,
            )
        }
    }
}
