package com.forge.workout.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.data.auth.AuthErrorCode
import com.forge.workout.data.auth.AuthException
import com.forge.workout.data.auth.AuthState
import com.forge.workout.data.auth.TrainerProfile
import com.forge.workout.data.auth.UserProfile
import com.forge.workout.data.coaching.AppView
import com.forge.workout.data.local.UserProfileEntity
import com.forge.workout.data.sync.CONFLICT_REMOTE_NEWER
import com.forge.workout.data.sync.RealtimeUiState
import com.forge.workout.data.sync.SyncOutboxItem
import com.forge.workout.data.sync.SyncTable
import com.forge.workout.data.sync.SyncUiState
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AccountViewModel(
    private val container: AppContainer,
) : ViewModel() {

    val authState: StateFlow<AuthState> = container.authManager.authState

    val syncState: StateFlow<SyncUiState> = container.syncOrchestrator.state

    val realtimeState: StateFlow<RealtimeUiState> = container.realtimeClient.state

    val canSwitchToTrainer: StateFlow<Boolean> = container.appModeManager.canSwitchToTrainer

    val fatalItems: StateFlow<List<SyncOutboxItem>> = container.syncOrchestrator.outboxFatals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tableCursors: StateFlow<Map<SyncTable, Long>> = container.syncOrchestrator.tableCursors
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    @OptIn(ExperimentalCoroutinesApi::class)
    val userProfile: StateFlow<UserProfileEntity?> = container.authManager.currentUser
        .flatMapLatest { user ->
            if (user == null) {
                flowOf(null)
            } else {
                container.database.userProfileDao().observeById(user.id)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<UiText?>(null)
    val statusMessage: StateFlow<UiText?> = _statusMessage.asStateFlow()

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun saveDisplayName(rawName: String) {
        val user = (authState.value as? AuthState.SignedIn)?.user ?: return
        val trimmed = rawName.trim()
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val now = System.currentTimeMillis()
                val dao = container.database.userProfileDao()
                val existing = dao.getById(user.id)
                val createdAt = existing?.profileCreatedAt?.takeIf { it > 0L } ?: now
                val entity = existing?.copy(
                    displayName = trimmed,
                    profileCreatedAt = createdAt,
                    profileUpdatedAt = now,
                ) ?: UserProfileEntity(
                    id = user.id,
                    displayName = trimmed,
                    profileCreatedAt = createdAt,
                    profileUpdatedAt = now,
                )
                dao.upsert(entity)
                container.syncMutationHook.onProfileUpserted(
                    UserProfile(
                        id = entity.id,
                        displayName = entity.displayName,
                        avatarUrl = entity.avatarUrl,
                        locale = entity.locale,
                        isTrainer = entity.isTrainer,
                        createdAt = entity.profileCreatedAt,
                        updatedAt = entity.profileUpdatedAt,
                    ),
                )
                _statusMessage.value = UiText.Res(R.string.account_profile_saved)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun saveTrainerProfile(rawBusinessName: String, rawBio: String) {
        val user = (authState.value as? AuthState.SignedIn)?.user ?: return
        val businessName = rawBusinessName.trim()
        val bio = rawBio.trim().take(500)
        if (businessName.length < 2) {
            _statusMessage.value = UiText.Res(R.string.account_trainer_business_required)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val now = System.currentTimeMillis()
                val dao = container.database.userProfileDao()
                val existing = dao.getById(user.id)
                val profileCreatedAt = existing?.profileCreatedAt?.takeIf { it > 0L } ?: now
                val trainerCreatedAt = existing?.trainerCreatedAt?.takeIf { it > 0L } ?: now
                val entity = (existing ?: UserProfileEntity(id = user.id, displayName = "")).copy(
                    isTrainer = true,
                    trainerBusinessName = businessName,
                    trainerBio = bio,
                    profileCreatedAt = profileCreatedAt,
                    profileUpdatedAt = now,
                    trainerCreatedAt = trainerCreatedAt,
                    trainerUpdatedAt = now,
                )
                dao.upsert(entity)
                container.syncMutationHook.onProfileUpserted(
                    UserProfile(
                        id = entity.id,
                        displayName = entity.displayName,
                        avatarUrl = entity.avatarUrl,
                        locale = entity.locale,
                        isTrainer = true,
                        createdAt = entity.profileCreatedAt,
                        updatedAt = now,
                    ),
                )
                container.syncMutationHook.onTrainerProfileUpserted(
                    TrainerProfile(
                        id = entity.id,
                        businessName = businessName,
                        bio = bio,
                        brandColor = entity.trainerBrandColor,
                        certificationsJson = entity.trainerCertificationsJson ?: "[]",
                        createdAt = trainerCreatedAt,
                        updatedAt = now,
                    ),
                )
                _statusMessage.value = UiText.Res(R.string.account_trainer_saved)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun disableTrainerMode() {
        val user = (authState.value as? AuthState.SignedIn)?.user ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val now = System.currentTimeMillis()
                val dao = container.database.userProfileDao()
                val existing = dao.getById(user.id)
                val deletedSnapshot = existing?.let {
                    TrainerProfile(
                        id = it.id,
                        businessName = it.trainerBusinessName.orEmpty(),
                        bio = it.trainerBio.orEmpty(),
                        brandColor = it.trainerBrandColor,
                        certificationsJson = it.trainerCertificationsJson ?: "[]",
                        createdAt = it.trainerCreatedAt ?: now,
                        updatedAt = now,
                    )
                }
                val profileCreatedAt = existing?.profileCreatedAt?.takeIf { it > 0L } ?: now
                val updated = (existing ?: UserProfileEntity(id = user.id, displayName = "")).copy(
                    isTrainer = false,
                    trainerBusinessName = null,
                    trainerBio = null,
                    trainerBrandColor = null,
                    trainerCertificationsJson = null,
                    trainerCreatedAt = null,
                    trainerUpdatedAt = null,
                    profileCreatedAt = profileCreatedAt,
                    profileUpdatedAt = now,
                )
                dao.upsert(updated)
                container.appModeManager.setAppView(AppView.CLIENT)
                container.syncMutationHook.onProfileUpserted(
                    UserProfile(
                        id = updated.id,
                        displayName = updated.displayName,
                        avatarUrl = updated.avatarUrl,
                        locale = updated.locale,
                        isTrainer = false,
                        createdAt = updated.profileCreatedAt,
                        updatedAt = now,
                    ),
                )
                container.syncMutationHook.onTrainerProfileDeleted(
                    id = user.id,
                    deletedSnapshot = deletedSnapshot,
                    updatedAt = now,
                )
                _statusMessage.value = UiText.Res(R.string.account_trainer_disabled_msg)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun switchToTrainerMode() {
        container.appModeManager.setAppView(AppView.TRAINER)
    }

    fun syncNow() {
        viewModelScope.launch {
            container.syncOrchestrator.syncNow()
        }
    }

    fun reuploadLocalData() {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                container.syncBootstrap.forceReuploadAll()
                _statusMessage.value = UiText.Res(R.string.account_reupload_started)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun retryFailedUploads() {
        viewModelScope.launch {
            container.syncOrchestrator.retryFatals()
        }
    }

    fun dismissConflicts() {
        viewModelScope.launch {
            container.syncOrchestrator.discardConflicts()
        }
    }

    fun discardAllErrors() {
        viewModelScope.launch {
            container.syncOrchestrator.discardFatals()
        }
    }

    fun updatePassword(newPassword: String, confirm: String, onSuccess: () -> Unit) {
        if (newPassword.length < 8) {
            _statusMessage.value = UiText.Res(R.string.account_pw_min_length)
            return
        }
        if (newPassword != confirm) {
            _statusMessage.value = UiText.Res(R.string.account_pw_mismatch)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                container.authManager.updatePassword(newPassword)
                _statusMessage.value = UiText.Res(R.string.account_pw_updated)
                onSuccess()
            } catch (e: AuthException) {
                _statusMessage.value = e.code.toUiText()
            } catch (_: Throwable) {
                _statusMessage.value = AuthErrorCode.UNKNOWN.toUiText()
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                container.authManager.signOut()
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteAccount() {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                container.authManager.deleteAccount()
                runCatching { container.localSyncWiper.wipeAll() }
                _statusMessage.value = UiText.Res(R.string.account_deleted_msg)
            } catch (e: AuthException) {
                _statusMessage.value = e.code.toUiText()
            } catch (_: Throwable) {
                _statusMessage.value = AuthErrorCode.UNKNOWN.toUiText()
            } finally {
                _isBusy.value = false
            }
        }
    }

    companion object {
        fun isConflict(item: SyncOutboxItem): Boolean =
            item.lastError == CONFLICT_REMOTE_NEWER

        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AccountViewModel(container) as T
                }
            }
    }
}
