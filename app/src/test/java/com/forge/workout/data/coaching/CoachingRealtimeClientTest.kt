package com.forge.workout.data.coaching

import com.forge.workout.data.auth.AuthManager
import com.forge.workout.data.auth.AuthSession
import com.forge.workout.data.auth.AuthTokenStorage
import com.forge.workout.data.auth.OkHttpSupabaseAuthApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CoachingRealtimeClientTest {

    @Test
    fun `parses postgres_changes frames for relationships, invitations, notes, and client tables`() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val ok = OkHttpClient()
        val auth = AuthManager(
            api = OkHttpSupabaseAuthApi(ok, "https://example.supabase.co", "key"),
            storage = object : AuthTokenStorage {
                override suspend fun loadSession(): AuthSession? = null
                override suspend fun saveSession(session: AuthSession) = Unit
                override suspend fun clearSession() = Unit
                override suspend fun savePkceVerifier(verifier: String?) = Unit
                override suspend fun loadPkceVerifier(): String? = null
            },
            scope = scope,
        )
        val client = CoachingRealtimeClient(
            httpClient = ok,
            rawBaseUrl = "https://example.supabase.co",
            publishableKey = "key",
            authManager = auth,
            scope = scope,
        )
        try {
            val rel = client.parseEvent(
                """{"event":"postgres_changes","payload":{"data":{"table":"coaching_relationships","record":{"id":"r1"}}}}""",
            )
            assertTrue(rel is CoachingRealtimeEvent.RelationshipsChanged)

            val inv = client.parseEvent(
                """{"event":"postgres_changes","payload":{"data":{"table":"coaching_invitations","record":{"id":"i1"}}}}""",
            )
            assertTrue(inv is CoachingRealtimeEvent.InvitationsChanged)

            val note = client.parseEvent(
                """{"event":"postgres_changes","payload":{"data":{"table":"coach_notes","record":{"client_user_id":"cli-9"}}}}""",
            )
            assertEquals(CoachingRealtimeEvent.NotesChanged("cli-9"), note)

            val routine = client.parseEvent(
                """{"event":"postgres_changes","payload":{"data":{"table":"routines","record":{"user_id":"cli-9"}}}}""",
            )
            assertEquals(CoachingRealtimeEvent.ClientDataChanged("cli-9"), routine)

            assertNull(client.parseEvent("""{"event":"phx_reply","payload":{"status":"ok"}}"""))
        } finally {
            scope.cancel()
        }
    }
}
