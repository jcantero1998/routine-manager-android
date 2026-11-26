package com.forge.workout.data.coaching

import android.content.Context
import com.forge.workout.data.auth.AuthUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

interface AppModeStorage {
    fun getAppView(): AppView
    fun setAppView(view: AppView)
}

class SharedPrefsAppModeStorage(context: Context) : AppModeStorage {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun getAppView(): AppView =
        AppView.fromWire(prefs.getString(KEY_APP_VIEW, null))

    override fun setAppView(view: AppView) {
        prefs.edit().putString(KEY_APP_VIEW, view.wireName).apply()
    }

    private companion object {
        const val PREFS_NAME = "forge_app_mode"
        const val KEY_APP_VIEW = "app_view"
    }
}

class InMemoryAppModeStorage(initialView: AppView = AppView.CLIENT) : AppModeStorage {
    private var current: AppView = initialView
    override fun getAppView(): AppView = current
    override fun setAppView(view: AppView) {
        current = view
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppModeManager(
    currentUser: StateFlow<AuthUser?>,
    observeIsTrainer: (String) -> Flow<Boolean>,
    private val storage: AppModeStorage,
    scope: CoroutineScope,
) {
    val canSwitchToTrainer: StateFlow<Boolean> = currentUser
        .flatMapLatest { user ->
            if (user == null) flowOf(false) else observeIsTrainer(user.id)
        }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, false)

    private val _appView = MutableStateFlow(AppView.CLIENT)
    val appView: StateFlow<AppView> = _appView.asStateFlow()

    init {
        scope.launch {
            var initializedUserId: String? = null
            combine(currentUser, canSwitchToTrainer) { user, isTrainer -> user to isTrainer }
                .collect { (user, isTrainer) ->
                    if (user == null || !isTrainer) {
                        if (_appView.value != AppView.CLIENT) {
                            _appView.value = AppView.CLIENT
                            storage.setAppView(AppView.CLIENT)
                        } else if (user == null) {
                            storage.setAppView(AppView.CLIENT)
                        }
                        if (user == null) {
                            initializedUserId = null
                        }
                    } else if (initializedUserId != user.id) {
                        initializedUserId = user.id
                        _appView.value = storage.getAppView()
                    }
                }
        }
    }

    fun setAppView(view: AppView) {
        if (view == AppView.TRAINER && !canSwitchToTrainer.value) {
            return
        }
        _appView.value = view
        storage.setAppView(view)
    }

    fun toggle() {
        val next = if (_appView.value == AppView.TRAINER) AppView.CLIENT else AppView.TRAINER
        setAppView(next)
    }
}
