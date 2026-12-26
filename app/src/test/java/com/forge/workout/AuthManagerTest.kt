package com.forge.workout

import com.forge.workout.data.auth.AuthCallbackOutcome
import com.forge.workout.data.auth.AuthManager
import com.forge.workout.data.auth.AuthSession
import com.forge.workout.data.auth.AuthState
import com.forge.workout.data.auth.AuthTokenStorage
import com.forge.workout.data.auth.OkHttpSupabaseAuthApi
import com.forge.workout.data.auth.PkceUtils
import com.forge.workout.data.auth.SignUpResult
import com.forge.workout.data.sync.CONFLICT_REMOTE_NEWER
import com.forge.workout.data.sync.PushStatus
import com.forge.workout.data.sync.SupabaseSyncTransport
import com.forge.workout.data.sync.SyncOutboxItem
import com.forge.workout.data.sync.SyncOutboxStore
import com.forge.workout.data.sync.SyncTable
import com.forge.workout.data.sync.outboxKey
import java.net.URI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AuthManagerTest {

    private val publishableKey = "sb_publishable_test_key_12345"
    private lateinit var server: MockWebServer
    private lateinit var storage: InMemoryTokenStorage
    private lateinit var authScope: CoroutineScope
    private lateinit var authManager: AuthManager
    private lateinit var client: OkHttpClient
    private val recordedRequests = mutableListOf<RecordedRequest>()
    private var fakeClockSec = 1_700_000_000L

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        storage = InMemoryTokenStorage()
        client = OkHttpClient()
        authScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val baseUrl = server.url("/").toString().trimEnd('/')
        val api = OkHttpSupabaseAuthApi(
            httpClient = client,
            rawBaseUrl = baseUrl,
            publishableKey = publishableKey,
            clockSec = { fakeClockSec },
        )
        authManager = AuthManager(
            api = api,
            storage = storage,
            scope = authScope,
            clockSec = { fakeClockSec },
        )
        recordedRequests.clear()
    }

    @After
    fun tearDown() {
        authScope.cancel()
        server.shutdown()
    }

    @Test
    fun signInAndSignUpFlows_persistSessionAndHandleConfirmationPending() = runBlocking {
        // 1. Password sign-in
        server.enqueue(jsonResponse(200, sessionJson("jwt-1", "ref-1", 3600, "u-1", "test@forge.fit")))
        val user = authManager.signInWithPassword("test@forge.fit", "secret123")
        assertEquals("u-1", user.id)
        assertTrue(authManager.authState.value is AuthState.SignedIn)
        assertNotNull(storage.loadSession())
        recordAllServed(1)

        // 2. Sign-up awaiting confirmation
        server.enqueue(jsonResponse(200, """{"id":"u-2","email":"new@forge.fit"}"""))
        val res = authManager.signUpWithPassword("new@forge.fit", "secret123")
        assertEquals(SignUpResult.AwaitingConfirmation("new@forge.fit"), res)
        recordAllServed(1)

        assertNeverSentPublishableKeyAsBearer()
    }

    @Test
    fun pkceOAuthAndRecoveryDeepLinks_parseAndExchangeCorrectly() = runBlocking {
        val oauthUrl = authManager.prepareGoogleSignInUrl()
        val storedVerifier = storage.loadPkceVerifier()!!
        val expectedChallenge = PkceUtils.computeCodeChallenge(storedVerifier)
        assertTrue(oauthUrl.contains("provider=google"))
        assertTrue(oauthUrl.contains("code_challenge=$expectedChallenge"))
        assertTrue(URI.create(oauthUrl).rawQuery.contains("code_challenge_method=S256"))

        server.enqueue(jsonResponse(200, sessionJson("jwt-pkce", "ref-pkce", 3600, "u-google", "g@forge.fit")))
        val outcome = authManager.handleCallbackUri("com.forge.workout://auth/callback?code=auth-code-99")
        assertTrue(outcome is AuthCallbackOutcome.SignedIn)
        val req = server.takeRequest()
        recordedRequests += req
        assertTrue(req.path!!.contains("/auth/v1/token?grant_type=pkce"))
        assertTrue(req.body.readUtf8().contains(storedVerifier))

        // Recovery via URL fragment requires a matching initiated sendPasswordReset()
        server.enqueue(jsonResponse(200, ""))
        authManager.sendPasswordReset("g@forge.fit")
        recordedRequests += server.takeRequest()

        server.enqueue(jsonResponse(200, """{"id":"u-google","email":"g@forge.fit"}"""))
        val recOutcome = authManager.handleCallbackUri(
            "com.forge.workout://auth/reset#access_token=jwt-rec&refresh_token=ref-rec&expires_in=3600&type=recovery",
        )
        assertTrue(recOutcome is AuthCallbackOutcome.PasswordRecovery)
        recordedRequests += server.takeRequest()

        assertNeverSentPublishableKeyAsBearer()
    }

    @Test
    fun unsolicitedImplicitAndExpiredPkceCallbacks_areRejectedWithoutPersistingSession() = runBlocking {
        // 1. Implicit fragment without type=recovery must be rejected with zero network calls.
        val reqsBefore = server.requestCount
        val implicit = authManager.handleCallbackUri(
            "com.forge.workout://auth#access_token=atk&refresh_token=ref&expires_in=3600",
        )
        assertTrue(implicit is AuthCallbackOutcome.Failed)
        assertEquals(reqsBefore, server.requestCount)
        assertEquals(null, storage.loadSession())

        // 2. Recovery fragment without prior sendPasswordReset must fail.
        val uninitiatedRec = authManager.handleCallbackUri(
            "com.forge.workout://auth/reset#access_token=atk&refresh_token=ref&expires_in=3600&type=recovery",
        )
        assertTrue(uninitiatedRec is AuthCallbackOutcome.Failed)
        assertEquals(reqsBefore, server.requestCount)
        assertEquals(null, storage.loadSession())

        // 3. Recovery fragment whose /auth/v1/user email doesn't match initiated email must fail.
        server.enqueue(jsonResponse(200, ""))
        authManager.sendPasswordReset("victim@forge.fit")
        recordedRequests += server.takeRequest()

        server.enqueue(jsonResponse(200, """{"id":"u-atk","email":"attacker@forge.fit"}"""))
        val mismatchedRec = authManager.handleCallbackUri(
            "com.forge.workout://auth/reset#access_token=atk&refresh_token=ref&expires_in=3600&type=recovery",
        )
        assertTrue(mismatchedRec is AuthCallbackOutcome.Failed)
        recordedRequests += server.takeRequest()
        assertEquals(null, storage.loadSession())

        // 4. Expired PKCE verifier must fail without hitting token endpoint.
        authManager.prepareGoogleSignInUrl()
        fakeClockSec += AuthManager.PKCE_TTL_SEC + 1
        val reqsBeforePkce = server.requestCount
        val expiredPkce = authManager.handleCallbackUri("com.forge.workout://auth/callback?code=code-1")
        assertTrue(expiredPkce is AuthCallbackOutcome.Failed)
        assertEquals(reqsBeforePkce, server.requestCount)
        assertEquals(null, storage.loadSession())
    }

    @Test
    fun concurrentTokenRefresh_serializesSingleHttpCallAndTransportRetries401WithUserIdFilter() = runBlocking {
        server.enqueue(jsonResponse(200, sessionJson("jwt-old", "ref-old", 30, "u-sync", "s@forge.fit")))
        authManager.signInWithPassword("s@forge.fit", "secret123")
        recordedRequests += server.takeRequest()

        // 5 concurrent refreshes must invoke /token?grant_type=refresh_token ONLY ONCE
        server.enqueue(jsonResponse(200, sessionJson("jwt-fresh", "ref-fresh", 3600, "u-sync", "s@forge.fit")))
        val tokens = (1..5).map {
            async(Dispatchers.IO) { authManager.getValidAccessToken(forceRefresh = false) }
        }.awaitAll()
        assertTrue(tokens.all { it == "jwt-fresh" })
        recordedRequests += server.takeRequest()
        assertEquals(0, server.requestCount - recordedRequests.size)

        // SupabaseSyncTransport pull includes &user_id=eq.u-sync and retries 401 once
        val baseUrl = server.url("/").toString().trimEnd('/')
        val transport = SupabaseSyncTransport(client, baseUrl, publishableKey, authManager)

        server.enqueue(jsonResponse(401, """{"message":"jwt expired"}"""))
        server.enqueue(jsonResponse(200, sessionJson("jwt-2", "ref-2", 3600, "u-sync", "s@forge.fit")))
        server.enqueue(jsonResponse(200, "[]"))

        val pullResult = transport.pull(SyncTable.EXERCISES, since = 500L)
        assertTrue(pullResult.rows.isEmpty())

        val firstPull = server.takeRequest().also { recordedRequests += it }
        val refreshReq = server.takeRequest().also { recordedRequests += it }
        val retryPull = server.takeRequest().also { recordedRequests += it }
        assertTrue(firstPull.path!!.contains("user_id=eq.u-sync"))
        assertTrue(firstPull.path!!.contains("updated_at=gt.500"))
        assertEquals("Bearer jwt-fresh", firstPull.getHeader("Authorization"))
        assertTrue(refreshReq.path!!.contains("grant_type=refresh_token"))
        assertEquals("Bearer jwt-2", retryPull.getHeader("Authorization"))

        // CONFLICT_REMOTE_NEWER push error classifies cleanly as FATAL
        server.enqueue(jsonResponse(409, """{"code":"P0001","message":"conflict_remote_newer"}"""))
        val pushResults = transport.push(
            listOf(
                SyncOutboxItem(
                    outboxKey = outboxKey(SyncTable.EXERCISES, "ex-1"),
                    table = SyncTable.EXERCISES,
                    entityId = "ex-1",
                    op = SyncOutboxStore.OP_UPSERT,
                    payloadJson = """{"id":"ex-1","updatedAt":100}""",
                    updatedAt = 100L,
                    deletedAt = null,
                    enqueuedAt = 100L,
                ),
            ),
        )
        recordedRequests += server.takeRequest()
        assertEquals(PushStatus.FATAL, pushResults.single().status)
        assertEquals(CONFLICT_REMOTE_NEWER, pushResults.single().error)

        assertNeverSentPublishableKeyAsBearer()
    }

    private fun recordAllServed(count: Int) {
        repeat(count) {
            recordedRequests += server.takeRequest()
        }
    }

    private fun assertNeverSentPublishableKeyAsBearer() {
        for (req in recordedRequests) {
            val authHeader = req.getHeader("Authorization").orEmpty()
            assertFalse("Authorization leaked publishable key: $authHeader", authHeader.contains("sb_publishable_"))
        }
    }

    private fun jsonResponse(code: Int, body: String): MockResponse =
        MockResponse().setResponseCode(code).addHeader("Content-Type", "application/json").setBody(body)

    private fun sessionJson(
        accessToken: String,
        refreshToken: String,
        expiresIn: Long,
        userId: String,
        email: String,
    ): String = """
        {
          "access_token": "$accessToken",
          "refresh_token": "$refreshToken",
          "expires_in": $expiresIn,
          "user": { "id": "$userId", "email": "$email" }
        }
    """.trimIndent()

    private class InMemoryTokenStorage : AuthTokenStorage {
        private var session: AuthSession? = null
        private var verifier: String? = null
        private var pkceExpiresAt: Long? = null
        private var pendingRecovery: Pair<String, Long>? = null
        override suspend fun loadSession(): AuthSession? = session
        override suspend fun saveSession(session: AuthSession) { this.session = session }
        override suspend fun loadPkceVerifier(): String? = verifier
        override suspend fun savePkceVerifier(verifier: String?) { this.verifier = verifier }
        override suspend fun savePkceExpiresAt(expiresAtEpochSec: Long?) { this.pkceExpiresAt = expiresAtEpochSec }
        override suspend fun loadPkceExpiresAt(): Long? = pkceExpiresAt
        override suspend fun savePendingRecovery(email: String?, expiresAtEpochSec: Long?) {
            this.pendingRecovery = if (email != null && expiresAtEpochSec != null) email to expiresAtEpochSec else null
        }
        override suspend fun loadPendingRecovery(): Pair<String, Long>? = pendingRecovery
        override suspend fun clearSession() {
            this.session = null
            this.verifier = null
            this.pkceExpiresAt = null
            this.pendingRecovery = null
        }
    }
}
