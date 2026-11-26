package com.forge.workout.ui.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.theme.ForgeThemeTokens

private data class HelpGuideSection(
    val icon: ImageVector,
    val titleRes: Int,
    val bodyResIds: List<Int>,
)

private val HELP_SECTIONS = listOf(
    HelpGuideSection(
        icon = Icons.Outlined.FitnessCenter,
        titleRes = R.string.help_routines_title,
        bodyResIds = listOf(R.string.help_routines_p1, R.string.help_routines_p2),
    ),
    HelpGuideSection(
        icon = Icons.Outlined.PlayCircleOutline,
        titleRes = R.string.help_training_title,
        bodyResIds = listOf(R.string.help_training_p1, R.string.help_training_p2),
    ),
    HelpGuideSection(
        icon = Icons.AutoMirrored.Outlined.ShowChart,
        titleRes = R.string.help_progress_title,
        bodyResIds = listOf(R.string.help_progress_p1),
    ),
    HelpGuideSection(
        icon = Icons.Outlined.AutoAwesome,
        titleRes = R.string.help_assistant_title,
        bodyResIds = listOf(R.string.help_assistant_p1),
    ),
    HelpGuideSection(
        icon = Icons.Outlined.Groups,
        titleRes = R.string.help_coaching_title,
        bodyResIds = listOf(R.string.help_coaching_p1),
    ),
    HelpGuideSection(
        icon = Icons.Outlined.AccountCircle,
        titleRes = R.string.help_account_title,
        bodyResIds = listOf(R.string.help_account_p1),
    ),
    HelpGuideSection(
        icon = Icons.Outlined.Tune,
        titleRes = R.string.help_data_title,
        bodyResIds = listOf(R.string.help_data_p1),
    ),
)

@Composable
fun HelpScreen(
    onBack: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(title = stringResource(R.string.help_title), onBack = onBack)
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.help_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkSecondary,
            )
            HELP_SECTIONS.forEach { sec ->
                ForgeSurface(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = sec.icon,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(sec.titleRes),
                            style = MaterialTheme.typography.titleMedium,
                            color = c.inkPrimary,
                        )
                    }
                    sec.bodyResIds.forEach { pRes ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(pRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.inkSecondary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
