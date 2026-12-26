package com.forge.workout.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.data.ai.DEFAULT_AI_MODEL
import com.forge.workout.data.backup.ForgeBackupPayload
import com.forge.workout.data.backup.ImportMode
import com.forge.workout.data.backup.SetCounterBackupImporter
import com.forge.workout.data.backup.SetCounterImportPreview
import com.forge.workout.data.security.BoundedIo
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.export.ForgeExporters
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.model.ThemeMode
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.service.RestTimerForegroundService
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface PendingImportState {
    data class ForgeNative(val payload: ForgeBackupPayload) : PendingImportState
    data class SetCounterPwa(val preview: SetCounterImportPreview) : PendingImportState
}

class SettingsViewModel(
    private val container: AppContainer,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _pendingImport = MutableStateFlow<PendingImportState?>(null)
    val pendingImport: StateFlow<PendingImportState?> = _pendingImport.asStateFlow()

    private val _statusMessage = MutableStateFlow<UiText?>(null)
    val statusMessage: StateFlow<UiText?> = _statusMessage.asStateFlow()

    private val _aiApiKey = MutableStateFlow("")
    val aiApiKey: StateFlow<String> = _aiApiKey.asStateFlow()

    private val _aiModel = MutableStateFlow(DEFAULT_AI_MODEL)
    val aiModel: StateFlow<String> = _aiModel.asStateFlow()

    private val _localBackupCount = MutableStateFlow(0)
    val localBackupCount: StateFlow<Int> = _localBackupCount.asStateFlow()

    init {
        viewModelScope.launch {
            _aiApiKey.value = container.aiConfigStorage.getApiKey()
            _aiModel.value = container.aiConfigStorage.getModel()
            _localBackupCount.value = container.localBackupSnapshotStore.list().size
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun dismissPendingImport() {
        _pendingImport.value = null
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings(transform)
        }
    }

    fun setThemeMode(mode: ThemeMode) = update { it.copy(themeMode = mode) }

    fun setThemeColor(color: ThemeColor) = update { it.copy(themeColor = color) }

    fun setTimerPresetsFromInput(raw: String) {
        val parsed = raw.split(",", " ", ";")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 5..36000 }
            .distinct()
        if (parsed.isEmpty()) {
            _statusMessage.value = UiText.Res(R.string.settings_msg_presets_err)
            return
        }
        update { it.copy(timerPresetsSeconds = parsed) }
        _statusMessage.value = UiText.Res(R.string.settings_msg_presets_ok, parsed.size)
    }

    fun runAutoBackupNow() {
        viewModelScope.launch {
            runCatching {
                container.maintenanceScheduler.runBackupNow()
            }.onSuccess {
                _localBackupCount.value = container.localBackupSnapshotStore.list().size
                _statusMessage.value = UiText.Res(R.string.settings_auto_backup_done)
            }.onFailure { err ->
                _statusMessage.value = UiText.Res(R.string.settings_msg_export_err, err.message ?: "")
            }
        }
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        update { it.copy(language = language) }
        RestTimerForegroundService.ensureChannels(context.applicationContext, language)
    }

    fun setShowRestCountdownNotification(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings {
                it.copy(showRestCountdownNotification = enabled)
            }
            container.restTimerController.refreshServiceState()
            container.activeWorkoutNotificationCoordinator.requestSync()
        }
    }

    fun setShowActiveWorkoutNotification(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings {
                it.copy(showActiveWorkoutNotification = enabled)
            }
            container.activeWorkoutNotificationCoordinator.requestSync()
        }
    }

    fun testSound() {
        container.alertPlayer.playRestComplete(
            soundEnabled = true,
            vibrationEnabled = settings.value.vibrationEnabled,
        )
    }

    fun setWeightUnit(unit: WeightUnit) = update { it.copy(weightUnit = unit) }

    fun setDefaultBarbellFromDisplay(displayValue: Double) {
        val unit = settings.value.weightUnit
        val kg = UnitConverter.displayToKg(displayValue.coerceIn(0.0, 200.0), unit)
        update { it.copy(defaultBarbellKg = kg) }
        _statusMessage.value = UiText.Res(R.string.settings_msg_barbell_ok)
    }

    fun setAvailablePlatesKg(platesKg: List<Double>) {
        if (platesKg.isEmpty()) return
        update { it.copy(availablePlatesKg = platesKg) }
        _statusMessage.value = UiText.Res(R.string.settings_msg_plates_ok)
    }

    fun exportForgeBackupToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val jsonText = container.backupManager.exportJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonText.toByteArray(Charsets.UTF_8))
                    } ?: error(context.getString(R.string.settings_msg_open_dest_err))
                }
            }.onSuccess {
                _statusMessage.value = UiText.Res(R.string.settings_msg_export_ok)
            }.onFailure { err ->
                _statusMessage.value = UiText.Res(R.string.settings_msg_export_err, err.message ?: "")
            }
        }
    }

    fun inspectForgeBackupUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BoundedIo.readTextBounded(stream, BoundedIo.MAX_BACKUP_JSON_BYTES)
                    } ?: error(context.getString(R.string.settings_msg_read_file_err))
                }
                container.backupManager.parseBackup(raw).getOrThrow()
            }.onSuccess { payload ->
                _pendingImport.value = PendingImportState.ForgeNative(payload)
            }.onFailure { err ->
                _statusMessage.value = UiText.Res(R.string.settings_msg_invalid_forge, err.message ?: "")
            }
        }
    }

    fun inspectSetCounterBackupUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BoundedIo.readTextBounded(stream, BoundedIo.MAX_BACKUP_JSON_BYTES)
                    } ?: error(context.getString(R.string.settings_msg_read_file_err))
                }
                SetCounterBackupImporter.parseSetCounterSnapshot(raw).getOrThrow()
            }.onSuccess { preview ->
                _pendingImport.value = PendingImportState.SetCounterPwa(preview)
            }.onFailure { err ->
                _statusMessage.value = UiText.Res(R.string.settings_msg_invalid_pwa, err.message ?: "")
            }
        }
    }

    fun confirmImport(mode: ImportMode) {
        val pending = _pendingImport.value ?: return
        _pendingImport.value = null
        viewModelScope.launch {
            val payload = when (pending) {
                is PendingImportState.ForgeNative -> pending.payload
                is PendingImportState.SetCounterPwa -> pending.preview.payload
            }
            runCatching {
                if (mode == ImportMode.REPLACE_ALL) {
                    container.autoWorkoutRunner.stop(clearRest = true)
                    container.restTimerController.skip()
                    container.standaloneTimersController.stopAll()
                }
                val result = container.backupManager.restoreBackup(payload, mode)
                if (mode == ImportMode.REPLACE_ALL) {
                    val referenced = container.exerciseRepository.getAll()
                        .flatMap { it.imagePaths }
                        .toSet()
                    container.imageStorageManager.pruneOrphans(referenced)
                }
                result
            }.onSuccess { result ->
                val mesoNote = if (result.mesocyclesAdded > 0) {
                    UiText.Res(R.string.settings_msg_import_ok_blocks, result.mesocyclesAdded)
                } else {
                    UiText.Raw("")
                }
                val metricsNote = if (result.bodyweightAdded > 0 || result.measurementsAdded > 0) {
                    UiText.Res(R.string.settings_msg_import_ok_metrics, result.bodyweightAdded, result.measurementsAdded)
                } else {
                    UiText.Raw("")
                }
                _statusMessage.value = UiText.Res(
                    R.string.settings_msg_import_ok,
                    result.exercisesAdded,
                    result.routinesAdded,
                    result.sessionsAdded,
                    mesoNote,
                    metricsNote,
                )
            }.onFailure { err ->
                _statusMessage.value = UiText.Res(R.string.settings_msg_import_err, err.message ?: "")
            }
        }
    }

    fun exportSessionsCsvToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val sessions = container.workoutRepository.getCompletedSessions()
                val exById = container.exerciseRepository.getAll().associateBy { it.id }
                val csv = ForgeExporters.buildSessionsCsv(sessions, exById)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: error(context.getString(R.string.settings_msg_open_dest_err))
                }
            }.onSuccess {
                _statusMessage.value = UiText.Res(R.string.settings_msg_csv_ok)
            }.onFailure { err ->
                _statusMessage.value = UiText.Res(R.string.settings_msg_csv_err, err.message ?: "")
            }
        }
    }

    fun exportRoutinesReportToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val routines = container.routineRepository.getAllWithExercises()
                val report = ForgeExporters.buildRoutinesReportTxt(routines, settings.value)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(report.toByteArray(Charsets.UTF_8))
                    } ?: error(context.getString(R.string.settings_msg_open_dest_err))
                }
            }.onSuccess {
                _statusMessage.value = UiText.Res(R.string.settings_msg_txt_ok)
            }.onFailure { err ->
                _statusMessage.value = UiText.Res(R.string.settings_msg_txt_err, err.message ?: "")
            }
        }
    }

    fun checkAndPrepareScheduleIcsExport(suggestedName: String, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val hasScheduled = container.routineRepository.getAllWithExercises()
                .any { !it.routine.isArchived && it.routine.scheduledDays.isNotEmpty() }
            if (!hasScheduled) {
                _statusMessage.value = UiText.Res(R.string.settings_msg_ics_empty)
            } else {
                withContext(Dispatchers.Main.immediate) {
                    onReady(suggestedName)
                }
            }
        }
    }

    fun exportScheduleIcsToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val routines = container.routineRepository.getAllWithExercises()
                val hasScheduled = routines.any { !it.routine.isArchived && it.routine.scheduledDays.isNotEmpty() }
                check(hasScheduled) { context.getString(R.string.settings_msg_ics_empty) }
                val ics = ForgeExporters.buildScheduleIcs(routines)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(ics.toByteArray(Charsets.UTF_8))
                    } ?: error(context.getString(R.string.settings_msg_open_dest_err))
                }
            }.onSuccess {
                _statusMessage.value = UiText.Res(R.string.settings_msg_ics_ok)
            }.onFailure { err ->
                _statusMessage.value = if (err is IllegalStateException) {
                    err.message?.let { UiText.Raw(it) } ?: UiText.Res(R.string.settings_msg_ics_empty)
                } else {
                    UiText.Res(R.string.settings_msg_ics_err, err.message ?: "")
                }
            }
        }
    }

    fun pruneOrphanPhotos() {
        viewModelScope.launch {
            runCatching {
                val referenced = container.exerciseRepository.getAll()
                    .flatMap { it.imagePaths }
                    .toSet()
                container.imageStorageManager.pruneOrphans(referenced)
            }.onSuccess { deleted ->
                _statusMessage.value = if (deleted == 0) {
                    UiText.Res(R.string.settings_msg_photos_none)
                } else {
                    UiText.Res(R.string.settings_msg_photos_removed, deleted)
                }
            }.onFailure { err ->
                _statusMessage.value = UiText.Res(R.string.settings_msg_photos_err, err.message ?: "")
            }
        }
    }

    fun saveAiApiKey(key: String) {
        viewModelScope.launch {
            val trimmed = key.trim()
            container.aiConfigStorage.setApiKey(trimmed)
            _aiApiKey.value = trimmed
            _statusMessage.value = UiText.Res(R.string.settings_ai_saved)
        }
    }

    fun clearAiApiKey() {
        viewModelScope.launch {
            container.aiConfigStorage.clearApiKey()
            _aiApiKey.value = ""
            _statusMessage.value = UiText.Res(R.string.settings_ai_key_cleared)
        }
    }

    fun setAiModel(model: String) {
        viewModelScope.launch {
            container.aiConfigStorage.setModel(model)
            _aiModel.value = container.aiConfigStorage.getModel()
            _statusMessage.value = UiText.Res(R.string.settings_ai_saved)
        }
    }

    fun clearAiHistory() {
        viewModelScope.launch {
            container.aiAssistantController.clearAll()
            _statusMessage.value = UiText.Res(R.string.settings_ai_history_cleared)
        }
    }

    fun resetAllLocalData() {
        viewModelScope.launch {
            runCatching {
                container.autoWorkoutRunner.stop(clearRest = true)
                container.restTimerController.skip()
                container.standaloneTimersController.stopAll()
                container.backupManager.resetAllLocalData()
                container.imageStorageManager.deleteAllImages()
                container.localBackupSnapshotStore.clearAll()
                container.aiAssistantController.clearAll()
                runCatching {
                    java.io.File(container.localizedContext().cacheDir, "exports").deleteRecursively()
                }
                container.wearWorkoutSyncBridge.clearSnapshot()
            }.onSuccess {
                _statusMessage.value = UiText.Res(R.string.settings_msg_reset_ok)
            }.onFailure { err ->
                _statusMessage.value = UiText.Res(R.string.settings_msg_reset_err, err.message ?: "")
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(container) as T
                }
            }
    }
}
