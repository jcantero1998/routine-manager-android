package com.forge.workout.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.util.ExerciseCatalogSearch
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.components.ForgeEmptyBlock
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgeImeBackHandler
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSearchBar
import com.forge.workout.ui.components.ForgeTonalChip
import com.forge.workout.ui.components.ForgeTooltipIconButton
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.i18n.labelResId
import com.forge.workout.ui.i18n.localizedLabel
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExercisePickerSheet(
    title: String,
    exercises: List<Exercise>,
    multiSelect: Boolean,
    suggestedIds: Set<String> = emptySet(),
    catalogTemplates: List<ExerciseCatalogTemplate> = emptyList(),
    onImportCatalogTemplates: (suspend (List<ExerciseCatalogTemplate>) -> List<Exercise>)? = null,
    onConfirmSelection: (List<Exercise>) -> Unit,
    onCreateNewExercise: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = ForgeThemeTokens.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.isImeVisible
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var selectedMuscle by remember { mutableStateOf<MuscleGroup?>(null) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedCatalogIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isImporting by remember { mutableStateOf(false) }

    fun hideIme() {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && isImeVisible) {
            hideIme()
        }
    }

    val resources = androidx.compose.ui.platform.LocalResources.current
    val locale = LocalAppLocale.current
    val isSpanish = remember(locale) { locale.language.equals("es", ignoreCase = true) }

    val existingNormalizedNames = remember(exercises) {
        exercises.mapTo(mutableSetOf()) { UnitConverter.normalizeSearch(it.name) }
    }

    val availableMuscles = remember(exercises, catalogTemplates, locale, resources) {
        (exercises.flatMap { it.muscleGroups } + catalogTemplates.flatMap { it.muscleGroups })
            .flatMap { m ->
                if (m.isSubMuscle) listOf(m.broadGroup, m) else listOf(m)
            }
            .distinct()
            .sortedBy { resources.getString(it.labelResId()).lowercase(locale) }
    }

    val filtered = remember(exercises, query, selectedMuscle) {
        exercises.filter { ex ->
            val qOk = UnitConverter.matchesSearch(ex.name, query)
            val mOk = selectedMuscle == null || ex.muscleGroups.any { it.matchesFilter(selectedMuscle!!) }
            qOk && mOk
        }.sortedWith(
            compareByDescending<Exercise> { it.id in suggestedIds }
                .thenBy { it.name.lowercase() }
        )
    }

    val filteredCatalog = remember(
        catalogTemplates,
        onImportCatalogTemplates,
        query,
        selectedMuscle,
        existingNormalizedNames,
        isSpanish,
    ) {
        if (onImportCatalogTemplates == null || catalogTemplates.isEmpty()) {
            emptyList()
        } else {
            ExerciseCatalogSearch.search(
                templates = catalogTemplates,
                query = query,
                isSpanish = isSpanish,
                muscleFilter = selectedMuscle,
                excludeNormalizedNames = existingNormalizedNames,
            )
        }
    }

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
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onCreateNewExercise != null) {
                        com.forge.workout.ui.components.ForgeTooltipBox(
                            tooltip = stringResource(R.string.exercises_new_desc),
                        ) {
                            TextButton(onClick = onCreateNewExercise) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.accent)
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.common_create), color = c.accent)
                            }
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

            Spacer(Modifier.height(8.dp))

            ForgeSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.exercises_search_hint),
                modifier = Modifier.fillMaxWidth(),
            )

            if (availableMuscles.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ForgeTonalChip(
                        label = stringResource(R.string.common_all),
                        selected = selectedMuscle == null,
                        onClick = {
                            hideIme()
                            selectedMuscle = null
                        },
                    )
                    availableMuscles.forEach { m ->
                        ForgeTonalChip(
                            label = m.localizedLabel(),
                            selected = selectedMuscle == m,
                            onClick = {
                                hideIme()
                                selectedMuscle = if (selectedMuscle == m) null else m
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            if (filtered.isEmpty() && filteredCatalog.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    ForgeEmptyBlock(
                        title = stringResource(R.string.exercises_not_found_title),
                        description = stringResource(R.string.exercises_not_found_desc),
                        primaryActionLabel = if (query.isNotEmpty() || selectedMuscle != null) stringResource(R.string.exercises_clear_filters) else null,
                        onPrimaryAction = if (query.isNotEmpty() || selectedMuscle != null) {
                            {
                                query = ""
                                selectedMuscle = null
                            }
                        } else {
                            null
                        },
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    if (filtered.isNotEmpty() && filteredCatalog.isNotEmpty()) {
                        item(key = "header_your_exercises") {
                            Text(
                                text = stringResource(R.string.ex_picker_your_exercises),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = c.inkSecondary,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                            )
                        }
                    }

                    itemsIndexed(filtered, key = { _, ex -> ex.id }) { idx, ex ->
                        val isSelected = ex.id in selectedIds
                        val isSuggested = ex.id in suggestedIds

                        com.forge.workout.ui.components.ForgeTooltipBox(
                            tooltip = stringResource(R.string.tooltip_exercise_picker_row),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isImporting) {
                                        hideIme()
                                        if (multiSelect) {
                                            selectedIds = if (isSelected) selectedIds - ex.id else selectedIds + ex.id
                                        } else {
                                            onConfirmSelection(listOf(ex))
                                        }
                                    }
                                    .padding(vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = ex.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isSuggested) {
                                        Text(
                                            text = stringResource(R.string.ex_picker_alternative_badge),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = c.accent,
                                        )
                                    }
                                }
                                val sub = buildList {
                                    if (ex.muscleGroups.isNotEmpty()) {
                                        add(ex.muscleGroups.take(2).map { it.localizedLabel() }.joinToString(", "))
                                    }
                                    if (ex.equipment.isNotEmpty()) add(ex.equipment.first().localizedLabel())
                                }.joinToString(" · ")
                                if (sub.isNotEmpty()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            if (multiSelect) {
                                Spacer(Modifier.width(12.dp))
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) c.accent else c.surfaceSubtle),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = c.onAccent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                        }
                        if (idx < filtered.lastIndex) ForgeHairline()
                    }

                    if (filteredCatalog.isNotEmpty() && onImportCatalogTemplates != null) {
                        item(key = "header_from_catalog") {
                            Column(modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) {
                                Text(
                                    text = stringResource(R.string.ex_picker_from_catalog),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.accent,
                                )
                                Text(
                                    text = stringResource(R.string.ex_picker_from_catalog_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkMuted,
                                )
                            }
                        }

                        itemsIndexed(filteredCatalog, key = { _, tpl -> "cat_${tpl.id}" }) { idx, tpl ->
                            val isSelected = tpl.id in selectedCatalogIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isImporting) {
                                        hideIme()
                                        if (multiSelect) {
                                            selectedCatalogIds = if (isSelected) {
                                                selectedCatalogIds - tpl.id
                                            } else {
                                                selectedCatalogIds + tpl.id
                                            }
                                        } else {
                                            isImporting = true
                                            coroutineScope.launch {
                                                try {
                                                    val imported = onImportCatalogTemplates(listOf(tpl))
                                                    if (imported.isNotEmpty()) {
                                                        onConfirmSelection(imported)
                                                    }
                                                } finally {
                                                    isImporting = false
                                                }
                                            }
                                        }
                                    }
                                    .padding(vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tpl.localizedName(isSpanish),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = buildList {
                                        if (tpl.muscleGroups.isNotEmpty()) {
                                            add(tpl.muscleGroups.take(2).map { it.localizedLabel() }.joinToString(", "))
                                        }
                                        if (tpl.equipment.isNotEmpty()) add(tpl.equipment.first().localizedLabel())
                                    }.joinToString(" · ")
                                    if (sub.isNotEmpty()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                if (multiSelect) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) c.accent else c.surfaceSubtle),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Default.Check else Icons.Default.Add,
                                            contentDescription = null,
                                            tint = if (isSelected) c.onAccent else c.inkSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = c.accent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            if (idx < filteredCatalog.lastIndex) ForgeHairline()
                        }
                    }
                }
            }

            if (multiSelect) {
                Spacer(Modifier.height(8.dp))
                val chosenList = remember(selectedIds, exercises) {
                    exercises.filter { it.id in selectedIds }
                }
                val chosenCatalogList = remember(selectedCatalogIds, catalogTemplates) {
                    catalogTemplates.filter { it.id in selectedCatalogIds }
                }
                val totalChosen = chosenList.size + chosenCatalogList.size
                ForgePrimaryButton(
                    text = if (totalChosen == 0) {
                        stringResource(R.string.ex_picker_select_exercises)
                    } else {
                        stringResource(R.string.ex_picker_add_n_selected, totalChosen)
                    },
                    enabled = totalChosen > 0 && !isImporting,
                    loading = isImporting,
                    icon = Icons.Default.Check,
                    onClick = {
                        if (chosenCatalogList.isEmpty() || onImportCatalogTemplates == null) {
                            onConfirmSelection(chosenList)
                        } else {
                            isImporting = true
                            coroutineScope.launch {
                                try {
                                    val imported = onImportCatalogTemplates(chosenCatalogList)
                                    onConfirmSelection(chosenList + imported)
                                } finally {
                                    isImporting = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
