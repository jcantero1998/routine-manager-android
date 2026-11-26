package com.forge.workout.data.coaching

import com.forge.workout.data.auth.AuthUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppModeManagerTest {

    @Test
    fun blocksTrainerModeWhenNotTrainerAndAutoDowngrades() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val userFlow = MutableStateFlow<AuthUser?>(null)
        val isTrainerFlow = MutableStateFlow(false)
        val storage = InMemoryAppModeStorage(AppView.TRAINER)

        val manager = AppModeManager(
            currentUser = userFlow,
            observeIsTrainer = { isTrainerFlow },
            storage = storage,
            scope = scope,
        )
        yield()

        // Signed out -> forced CLIENT
        assertFalse(manager.canSwitchToTrainer.value)
        assertEquals(AppView.CLIENT, manager.appView.value)
        manager.setAppView(AppView.TRAINER)
        assertEquals(AppView.CLIENT, manager.appView.value)

        // Signed in as non-trainer -> blocked
        userFlow.value = AuthUser("u1", "u1@example.com")
        yield()
        assertFalse(manager.canSwitchToTrainer.value)
        manager.setAppView(AppView.TRAINER)
        assertEquals(AppView.CLIENT, manager.appView.value)

        // Becomes trainer -> can switch and persists
        isTrainerFlow.value = true
        yield()
        assertTrue(manager.canSwitchToTrainer.value)
        manager.setAppView(AppView.TRAINER)
        assertEquals(AppView.TRAINER, manager.appView.value)
        assertEquals(AppView.TRAINER, storage.getAppView())

        // Revoking trainer flag -> auto-downgrades to CLIENT
        isTrainerFlow.value = false
        yield()
        assertFalse(manager.canSwitchToTrainer.value)
        assertEquals(AppView.CLIENT, manager.appView.value)
        assertEquals(AppView.CLIENT, storage.getAppView())

        // Re-enabled & switched, then sign out -> auto-downgrades
        isTrainerFlow.value = true
        yield()
        manager.setAppView(AppView.TRAINER)
        assertEquals(AppView.TRAINER, manager.appView.value)
        userFlow.value = null
        yield()
        assertEquals(AppView.CLIENT, manager.appView.value)

        scope.cancel()
    }
}
