package com.forge.workout.ui.mesocycles

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.mesocycle.MesocycleProgressionEngine
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import java.text.DateFormat
import java.util.Date

@Composable
fun MesocyclesListScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenMesocycle: (String) -> Unit,
    onCreateMesocycle: () -> Unit,
) {
    val allMesos by container.mesocycleRepository.observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val completedSessions by container.workoutRepository.observeCompletedSessions()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by container.settingsRepository.settingsFlow
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    var showArchived by remember { mutableStateOf(false) }

    val hasArchived = allMesos.any { it.isArchived }
    val visible = remember(allMesos, showArchived) {
        if (showArchived) allMesos else allMesos.filterNot { it.isArchived }
    }
    val dateFormat = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.meso_list_title),
                onBack = onBack,
                actions = {
                    ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.tooltip_meso_create),
                        onClick = onCreateMesocycle,
                    ) {
                        Icon(Icons.Default.Add, stringResource(R.string.meso_create_desc), tint = c.inkPrimary)
                    }
                },
            )
        },
    ) { padding ->
        if (visible.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ForgeEmptyBlock(
                    icon = Icons.Outlined.DateRange,
                    title = stringResource(R.string.meso_empty_title),
                    description = stringResource(R.string.meso_empty_desc),
                    primaryActionLabel = stringResource(R.string.meso_create_btn),
                    primaryActionTooltip = stringResource(R.string.tooltip_meso_create),
                    onPrimaryAction = onCreateMesocycle,
                )
                if (hasArchived && !showArchived) {
                    Spacer(Modifier.height(10.dp))
                    val showArchLabel = stringResource(R.string.meso_show_archived_blocks)
                    com.forge.workout.ui.components.ForgeTooltipTextButton(
                        tooltip = showArchLabel,
                        onClick = { showArchived = true },
                    ) {
                        Text(showArchLabel, color = c.accent)
                    }
                }
            }
            return@Scaffold
        }

        val sessionModels = remember(completedSessions) { completedSessions.map { it.session } }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (hasArchived) {
                item(key = "arch_toggle") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        val toggleLabel = if (showArchived) stringResource(R.string.meso_hide_archived) else stringResource(R.string.meso_show_archived)
                        com.forge.workout.ui.components.ForgeTooltipTextButton(
                            tooltip = toggleLabel,
                            onClick = { showArchived = !showArchived },
                        ) {
                            Text(
                                text = toggleLabel,
                                color = c.accent,
                            )
                        }
                    }
                }
            }

            items(visible, key = { it.id }) { meso ->
                val curWeek = MesocycleProgressionEngine.currentWeekIndex(meso)
                val adherence = remember(meso, sessionModels) {
                    MesocycleProgressionEngine.computeAdherence(meso, sessionModels)
                }

                ForgeSurface(
                    onClick = { onOpenMesocycle(meso.id) },
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(16.dp),
                    tooltip = stringResource(R.string.tooltip_meso_row),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = meso.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            val badge = when {
                                meso.isArchived -> stringResource(R.string.common_archived)
                                curWeek != null -> stringResource(R.string.meso_week_of_total, curWeek + 1, meso.weekCount)
                                else -> stringResource(R.string.common_weeks_short, meso.weekCount)
                            }
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (curWeek != null && !meso.isArchived) c.accent else c.inkSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (curWeek != null && !meso.isArchived) c.accentTint else c.canvas)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }

                        val startText = meso.startDate?.let {
                            stringResource(R.string.meso_starts_on, dateFormat.format(Date(it)))
                        } ?: stringResource(R.string.meso_unscheduled_template)
                        val progText = meso.progression.mode.localizedLabel(settings.weightUnit)
                        Text(
                            text = "$startText · $progText",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )

                        if (adherence.plannedDays > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.meso_adherence_summary, adherence.completedDays, adherence.plannedDays),
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.inkSecondary,
                                )
                                Text(
                                    text = "${(adherence.ratio * 100).toInt()}%",
                                    style = ForgeNumericStyles.metricSmall,
                                    color = c.accent,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { adherence.ratio.toFloat().coerceIn(0f, 1f) },
                                color = c.accent,
                                trackColor = c.hairline,
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}
