package com.forge.workout

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.data.auth.AuthCallbackOutcome
import com.forge.workout.data.backup.ImportMode
import com.forge.workout.data.backup.LegacyMigrationCodec
import com.forge.workout.data.backup.LegacyMigrationUriResult
import com.forge.workout.data.backup.LegacyTwaDetector
import com.forge.workout.data.backup.SetCounterBackupImporter
import com.forge.workout.data.backup.SetCounterImportPreview
import com.forge.workout.data.coaching.InviteTokenParser
import com.forge.workout.data.security.BoundedIo
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.ui.account.toUiText
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(
    private val container: AppContainer,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val activeSession: StateFlow<WorkoutSessionWithDetails?> =
        container.workoutRepository.observeActiveSession()
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val restTimerState: StateFlow<ActiveRestTimerState> =
        container.restTimerController.stateFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, ActiveRestTimerState())

    private val _pendingRecovery = MutableStateFlow<WorkoutSessionWithDetails?>(null)
    val pendingRecovery: StateFlow<WorkoutSessionWithDetails?> = _pendingRecovery.asStateFlow()

    private val _pendingSharedRoutineText = MutableStateFlow<String?>(null)
    val pendingSharedRoutineText: StateFlow<String?> = _pendingSharedRoutineText.asStateFlow()

    private val _pendingPasswordRecovery = MutableStateFlow(false)
    val pendingPasswordRecovery: StateFlow<Boolean> = _pendingPasswordRecovery.asStateFlow()

    private val _pendingInviteToken = MutableStateFlow<String?>(null)
    val pendingInviteToken: StateFlow<String?> = _pendingInviteToken.asStateFlow()

    private val _authFeedback = MutableStateFlow<UiText?>(null)
    val authFeedback: StateFlow<UiText?> = _authFeedback.asStateFlow()

    private val _sessionBootChecked = MutableStateFlow(false)
    val sessionBootChecked: StateFlow<Boolean> = _sessionBootChecked.asStateFlow()

    private val _legacyMigrationBootChecked = MutableStateFlow(false)
    val legacyMigrationBootChecked: StateFlow<Boolean> = _legacyMigrationBootChecked.asStateFlow()

    private val _showLegacyMigrationPrompt = MutableStateFlow(false)
    val showLegacyMigrationPrompt: StateFlow<Boolean> = _showLegacyMigrationPrompt.asStateFlow()

    private val _pendingLegacyImport = MutableStateFlow<SetCounterImportPreview?>(null)
    val pendingLegacyImport: StateFlow<SetCounterImportPreview?> = _pendingLegacyImport.asStateFlow()

    private val _pendingOpenLogin = MutableStateFlow(false)
    val pendingOpenLogin: StateFlow<Boolean> = _pendingOpenLogin.asStateFlow()

    private var bootCheckCompleted = false
    private var hasObservedDbSession = false
    private var legacyMigrationChecked = false
    private var legacyMigrationCheckJob: Job? = null
    private var legacyMigrationResolved = false

    init {
        checkUnfinishedSessionOnBoot()
        viewModelScope.launch {
            container.workoutRepository.observeActiveSession().collect { current ->
                if (current != null) {
                    hasObservedDbSession = true
                } else if (bootCheckCompleted && hasObservedDbSession) {
                    _pendingRecovery.value = null
                }
            }
        }
    }

    private fun checkUnfinishedSessionOnBoot() {
        if (bootCheckCompleted) return
        viewModelScope.launch {
            val active = container.workoutRepository.getActiveSession()
            bootCheckCompleted = true
            _sessionBootChecked.value = true
            if (active != null) {
                hasObservedDbSession = true
                _pendingRecovery.value = active
            }
            container.restTimerController.reattachOnBoot(hasActiveSession = active != null)
        }
    }

    fun dismissRecoveryPrompt() {
        _pendingRecovery.value = null
    }

    fun discardPendingRecovery() {
        val pending = _pendingRecovery.value ?: return
        _pendingRecovery.value = null
        viewModelScope.launch {
            container.autoWorkoutRunner.stop(clearRest = false)
            container.restTimerController.skip()
            container.workoutEngine.discardWorkout(pending.session.id)
        }
    }

    fun finishIdleSession() {
        val sessionId = activeSession.value?.session?.id ?: return
        viewModelScope.launch {
            container.autoWorkoutRunner.stop(clearRest = true)
            container.restTimerController.skip()
            container.workoutEngine.finishWorkout(sessionId)
        }
    }

    fun onIncomingSharedRoutineText(text: String) {
        if (text.contains("#share=")) {
            _pendingSharedRoutineText.value = text
        }
    }

    fun consumeSharedRoutineText() {
        _pendingSharedRoutineText.value = null
    }

    fun onIncomingInviteText(raw: String) {
        val token = InviteTokenParser.extractToken(raw)
        if (!token.isNullOrBlank()) {
            _pendingInviteToken.value = token
        }
    }

    fun consumePendingInviteToken() {
        _pendingInviteToken.value = null
    }

    fun handleAuthCallbackUri(rawUri: String) {
        viewModelScope.launch {
            when (val outcome = container.authManager.handleCallbackUri(rawUri)) {
                is AuthCallbackOutcome.SignedIn -> {
                    _authFeedback.value = UiText.Res(R.string.auth_callback_signed_in)
                }
                is AuthCallbackOutcome.PasswordRecovery -> {
                    _pendingPasswordRecovery.value = true
                }
                is AuthCallbackOutcome.Failed -> {
                    _authFeedback.value = outcome.code.toUiText()
                }
                AuthCallbackOutcome.Ignored -> Unit
            }
        }
    }

    fun consumePasswordRecovery() {
        _pendingPasswordRecovery.value = false
    }

    fun consumeAuthFeedback() {
        _authFeedback.value = null
    }

    fun checkLegacyMigrationOnBoot(context: Context) {
        if (legacyMigrationChecked || legacyMigrationResolved) {
            _legacyMigrationBootChecked.value = true
            return
        }
        legacyMigrationChecked = true
        val appContext = context.applicationContext
        legacyMigrationCheckJob = viewModelScope.launch {
            try {
                val handled = container.settingsRepository.isLegacyMigrationHandled()
                if (handled || legacyMigrationResolved) return@launch

                val isDbEmpty = withContext(Dispatchers.IO) {
                    container.exerciseRepository.getAll().isEmpty() &&
                        container.routineRepository.getAllWithExercises().isEmpty() &&
                        container.workoutRepository.getCompletedSessions().isEmpty() &&
                        container.workoutRepository.getActiveSession() == null
                }
                val isSignedIn = container.authManager.currentUser.value != null
                val installInfo = withContext(Dispatchers.IO) {
                    LegacyTwaDetector.inspectInstallState(appContext)
                }
                val shouldPrompt = LegacyTwaDetector.shouldPromptLegacyMigration(
                    firstInstallTime = installInfo.firstInstallTime,
                    lastUpdateTime = installInfo.lastUpdateTime,
                    hasLegacyTwaPrefs = installInfo.hasLegacyTwaPrefs,
                    isNativeDbEmpty = isDbEmpty,
                    alreadyHandled = handled,
                    isSignedIn = isSignedIn,
                )
                if (legacyMigrationResolved) return@launch
                if (shouldPrompt) {
                    _showLegacyMigrationPrompt.value = true
                } else {
                    container.settingsRepository.setLegacyMigrationHandled(true)
                }
            } finally {
                _legacyMigrationBootChecked.value = true
            }
        }
    }

    fun dismissLegacyMigrationPrompt() {
        legacyMigrationResolved = true
        _legacyMigrationBootChecked.value = true
        legacyMigrationCheckJob?.cancel()
        _showLegacyMigrationPrompt.value = false
        viewModelScope.launch {
            container.settingsRepository.setLegacyMigrationHandled(true)
        }
    }

    fun openLoginFromLegacyMigration() {
        legacyMigrationResolved = true
        _legacyMigrationBootChecked.value = true
        legacyMigrationCheckJob?.cancel()
        _showLegacyMigrationPrompt.value = false
        _pendingLegacyImport.value = null
        _pendingOpenLogin.value = true
        viewModelScope.launch {
            container.settingsRepository.setLegacyMigrationHandled(true)
        }
    }

    fun consumePendingOpenLogin() {
        _pendingOpenLogin.value = false
    }

    fun handleLegacyMigrationCallbackUri(rawUri: String) {
        when (val decoded = LegacyMigrationCodec.decodeCallbackUri(rawUri)) {
            is LegacyMigrationUriResult.Data -> {
                SetCounterBackupImporter.parseSetCounterSnapshot(decoded.rawSnapshotJson)
                    .onSuccess { preview ->
                        legacyMigrationResolved = true
                        _legacyMigrationBootChecked.value = true
                        legacyMigrationCheckJob?.cancel()
                        _showLegacyMigrationPrompt.value = false
                        _pendingLegacyImport.value = preview
                    }
                    .onFailure {
                        _authFeedback.value = UiText.Res(R.string.legacy_migration_invalid_payload)
                    }
            }
            LegacyMigrationUriResult.Empty -> {
                legacyMigrationResolved = true
                _legacyMigrationBootChecked.value = true
                legacyMigrationCheckJob?.cancel()
                _showLegacyMigrationPrompt.value = false
                _authFeedback.value = UiText.Res(R.string.legacy_migration_no_data_found)
                viewModelScope.launch {
                    container.settingsRepository.setLegacyMigrationHandled(true)
                }
            }
            LegacyMigrationUriResult.CloudAccount -> {
                openLoginFromLegacyMigration()
            }
            is LegacyMigrationUriResult.Invalid -> {
                _authFeedback.value = UiText.Res(R.string.legacy_migration_invalid_payload)
            }
        }
    }

    fun inspectLegacyBackupFileUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BoundedIo.readTextBounded(stream, BoundedIo.MAX_BACKUP_JSON_BYTES)
                    } ?: error("Unable to read file")
                }
                SetCounterBackupImporter.parseSetCounterSnapshot(raw).getOrThrow()
            }.onSuccess { preview ->
                legacyMigrationResolved = true
                _legacyMigrationBootChecked.value = true
                legacyMigrationCheckJob?.cancel()
                _showLegacyMigrationPrompt.value = false
                _pendingLegacyImport.value = preview
            }.onFailure {
                _authFeedback.value = UiText.Res(R.string.legacy_migration_invalid_payload)
            }
        }
    }

    fun confirmLegacyImport() {
        val preview = _pendingLegacyImport.value ?: return
        legacyMigrationResolved = true
        _legacyMigrationBootChecked.value = true
        legacyMigrationCheckJob?.cancel()
        _pendingLegacyImport.value = null
        _showLegacyMigrationPrompt.value = false
        viewModelScope.launch {
            runCatching {
                val result = container.backupManager.restoreBackup(preview.payload, ImportMode.REPLACE_ALL)
                container.settingsRepository.updateSettings { it.copy(onboardingCompleted = true) }
                container.settingsRepository.setLegacyMigrationHandled(true)
                result
            }.onSuccess { result ->
                _authFeedback.value = UiText.Res(
                    R.string.legacy_migration_success,
                    result.exercisesAdded,
                    result.routinesAdded,
                    result.sessionsAdded,
                )
            }.onFailure {
                _authFeedback.value = UiText.Res(R.string.legacy_migration_invalid_payload)
            }
        }
    }

    fun cancelLegacyImport() {
        _pendingLegacyImport.value = null
        _showLegacyMigrationPrompt.value = true
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(container) as T
                }
            }
    }
}
