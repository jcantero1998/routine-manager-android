package com.forge.workout.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.ui.components.ForgeAccentButton
import com.forge.workout.ui.components.ForgeTooltipBox
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.theme.ForgeThemeTokens

/**
 * Compact, non-blocking first-run banner shown at the top of the active workout until dismissed
 * or until the user completes their first set.
 */
@Composable
fun WorkoutTipCard(
    onDismiss: () -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    ForgeTooltipBox(
        tooltip = stringResource(R.string.tooltip_workout_guide_banner),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.surfaceSubtle)
                .clickable(role = Role.Button, onClick = onOpenGuide)
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Lightbulb,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.workout_tip_banner),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${stringResource(R.string.workout_tip_more)} →",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = c.accent,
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
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Full "how it works" guide, reachable from the tip banner or the workout menu at any time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutGuideSheet(onDismiss: () -> Unit) {
    val c = ForgeThemeTokens.colors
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
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.workout_guide_title),
                style = MaterialTheme.typography.headlineSmall,
                color = c.inkPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(20.dp))
            val steps = listOf(
                R.string.workout_guide_step1_title to R.string.workout_guide_step1_body,
                R.string.workout_guide_step2_title to R.string.workout_guide_step2_body,
                R.string.workout_guide_step3_title to R.string.workout_guide_step3_body,
                R.string.workout_guide_step4_title to R.string.workout_guide_step4_body,
            )
            steps.forEachIndexed { idx, (titleRes, bodyRes) ->
                Row(verticalAlignment = Alignment.Top) {
                    NumberBadge(number = idx + 1)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(titleRes),
                            style = MaterialTheme.typography.titleMedium,
                            color = c.inkPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(bodyRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.inkSecondary,
                        )
                    }
                }
                if (idx < steps.lastIndex) Spacer(Modifier.height(18.dp))
            }
            Spacer(Modifier.height(26.dp))
            ForgeAccentButton(
                text = stringResource(R.string.workout_guide_cta),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun NumberBadge(number: Int) {
    val c = ForgeThemeTokens.colors
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(c.accent),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$number",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = c.onAccent,
        )
    }
}
