package com.forge.workout.ui.routines

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.di.AppContainer
import com.forge.workout.R
import androidx.compose.ui.res.stringResource
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.i18n.localizedTemplateDescription
import com.forge.workout.ui.i18n.localizedTemplateName
import com.forge.workout.ui.i18n.localizedWeekdayShort
import com.forge.workout.domain.templates.RoutineTemplateProgram
import com.forge.workout.domain.templates.RoutineTemplates
import com.forge.workout.domain.util.ExerciseNameLocalizer
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSectionLabel
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RoutineTemplatesScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onApplied: () -> Unit,
) {
    val existingExercises by container.exerciseRepository.observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val c = ForgeThemeTokens.colors
    val locale = LocalAppLocale.current
    val isSpanish = remember(locale) { locale.language.equals("es", ignoreCase = true) }
    val catalog = remember { container.exerciseCatalogRepository.getAll() }

    var previewProgram by remember { mutableStateOf<RoutineTemplateProgram?>(null) }
    var isApplying by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.tpl_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "intro") {
                Text(
                    text = stringResource(R.string.tpl_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkSecondary,
                )
            }

            items(RoutineTemplates.ALL_PROGRAMS, key = { it.id }) { program ->
                ForgeSurface(
                    onClick = { previewProgram = program },
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(16.dp),
                    tooltip = stringResource(R.string.tooltip_template_card),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = localizedTemplateName(program),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = c.inkPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(R.string.tpl_card_meta, program.daysPerWeek, program.level.localizedLabel()),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.accentTint)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Text(
                            text = localizedTemplateDescription(program),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary,
                        )
                        Text(
                            text = program.routines.joinToString(" · ") {
                                ExerciseNameLocalizer.localizeDayName(it.name, isSpanish)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = c.inkMuted,
                        )
                    }
                }
            }
        }
    }

    previewProgram?.let { prog ->
        val localizedProgramName = localizedTemplateName(prog)
        val preview = remember(prog.id, existingExercises, isSpanish, catalog) {
            RoutineTemplates.previewProgram(
                program = prog,
                existingExercises = existingExercises.filterNot { it.isArchived },
                isSpanish = isSpanish,
                catalog = catalog,
            )
        }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { if (!isApplying) previewProgram = null },
            sheetState = sheetState,
            containerColor = c.surfaceSheet,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = localizedTemplateName(prog),
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.common_close),
                        onClick = { if (!isApplying) previewProgram = null },
                    ) {
                        Icon(Icons.Default.Close, stringResource(R.string.common_close), tint = c.inkSecondary)
                    }
                }

                Text(
                    text = stringResource(
                        R.string.tpl_preview_summary,
                        preview.routineCount,
                        preview.newExercises.size,
                        preview.reusedExercises.size,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkSecondary,
                )

                prog.routines.forEachIndexed { idx, day ->
                    val localizedDayName = ExerciseNameLocalizer.localizeDayName(day.name, isSpanish)
                    ForgeSectionLabel(
                        title = "$localizedDayName (${day.scheduledDays.map { localizedWeekdayShort(it) }.joinToString(", ")})",
                    )
                    Text(
                        text = day.exercises.joinToString(" · ") {
                            val exName = ExerciseNameLocalizer.localizeName(it.name, isSpanish, catalog)
                            "$exName (${it.targetSets}×${it.targetReps ?: "${it.targetTimeSeconds}s"})"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                    if (idx < prog.routines.lastIndex) ForgeHairline()
                }

                if (preview.newExercises.isNotEmpty()) {
                    ForgeSectionLabel(title = stringResource(R.string.tpl_new_exercises_header))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        preview.newExercises.forEach { exName ->
                            Text(
                                text = exName,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.inkSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.surfaceSubtle)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                ForgePrimaryButton(
                    text = if (isApplying) stringResource(R.string.tpl_adding) else stringResource(R.string.tpl_add_program),
                    icon = Icons.Default.Check,
                    enabled = !isApplying,
                    loading = isApplying,
                    tooltip = stringResource(R.string.tooltip_template_apply),
                    onClick = {
                        if (isApplying) return@ForgePrimaryButton
                        isApplying = true
                        scope.launch {
                            try {
                                RoutineTemplates.applyProgram(
                                    program = prog,
                                    exerciseRepo = container.exerciseRepository,
                                    routineRepo = container.routineRepository,
                                    folderGroup = localizedProgramName,
                                    isSpanish = isSpanish,
                                    catalog = catalog,
                                )
                                container.settingsRepository.updateSettings { it.copy(onboardingCompleted = true) }
                                withContext(Dispatchers.Main.immediate) {
                                    previewProgram = null
                                    onApplied()
                                }
                            } finally {
                                isApplying = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
