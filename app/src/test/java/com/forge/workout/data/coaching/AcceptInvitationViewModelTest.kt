package com.forge.workout.data.coaching

import com.forge.workout.data.auth.AuthState
import com.forge.workout.data.auth.AuthUser
import com.forge.workout.ui.coaching.AcceptInvitationUiState
import com.forge.workout.ui.coaching.AcceptInvitationViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AcceptInvitationViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `deep link invitation does not auto-submit until user confirms`() = runTest {
        val authFlow = MutableStateFlow<AuthState>(AuthState.SignedIn(AuthUser("u-1", "u1@forge.fit")))
        val calls = mutableListOf<String>()

        val vm = AcceptInvitationViewModel(
            authState = authFlow,
            acceptInvitationFn = { tok ->
                calls += tok
                AcceptInvitationResult(relationshipId = "rel-1", reused = false)
            },
            initialRawToken = "AbCdEfGh123456_xy",
            autoSubmit = false,
        )

        advanceUntilIdle()
        assertTrue("Invitation must not auto-redeem from deep link", calls.isEmpty())
        assertEquals(AcceptInvitationUiState.Idle, vm.uiState.value)

        vm.submitCurrent()
        advanceUntilIdle()
        assertEquals(listOf("AbCdEfGh123456_xy"), calls)
        assertTrue(vm.uiState.value is AcceptInvitationUiState.Accepted)
    }

    @Test
    fun `explicit manual dialog flow with autoSubmit true redeems immediately`() = runTest {
        val authFlow = MutableStateFlow<AuthState>(AuthState.SignedIn(AuthUser("u-1", "u1@forge.fit")))
        val calls = mutableListOf<String>()

        val vm = AcceptInvitationViewModel(
            authState = authFlow,
            acceptInvitationFn = { tok ->
                calls += tok
                AcceptInvitationResult(relationshipId = "rel-2", reused = false)
            },
            initialRawToken = "AbCdEfGh123456_xy",
            autoSubmit = true,
        )

        advanceUntilIdle()
        assertEquals(listOf("AbCdEfGh123456_xy"), calls)
        assertTrue(vm.uiState.value is AcceptInvitationUiState.Accepted)
    }
}
