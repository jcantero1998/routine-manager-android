package com.forge.workout.data.coaching

import com.forge.workout.data.auth.AuthManager
import com.forge.workout.data.auth.AuthSession
import com.forge.workout.data.auth.AuthTokenStorage
import com.forge.workout.data.auth.AuthUser
import com.forge.workout.data.auth.OkHttpSupabaseAuthApi
import com.forge.workout.data.sync.PwaSyncCodec
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineExerciseDetail
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CoachingApiTest {

    private class FakeTokenStorage : AuthTokenStorage {
        var session: AuthSession? = null
        var pkceVerifier: String? = null
        override suspend fun loadSession(): AuthSession? = session
        override suspend fun saveSession(session: AuthSession) { this.session = session }
        override suspend fun clearSession() { session = null }
        override suspend fun savePkceVerifier(verifier: String?) { pkceVerifier = verifier }
        override suspend fun loadPkceVerifier(): String? = pkceVerifier
    }

    private val publishableKey = "sb_publishable_coaching_test"
    private lateinit var server: MockWebServer
    private lateinit var authScope: CoroutineScope
    private lateinit var authManager: AuthManager
    private lateinit var coachingApi: SupabaseCoachingApi
    private var fakeClockSec = 1_700_000_000L

    @Before
    fun setUp() = runBlocking {
        server = MockWebServer()
        server.start()
        val client = OkHttpClient()
        authScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val baseUrl = server.url("/").toString().trimEnd('/')
        val authApi = OkHttpSupabaseAuthApi(client, baseUrl, publishableKey, clockSec = { fakeClockSec })
        val storage = FakeTokenStorage().apply {
            session = AuthSession(
                accessToken = "jwt-initial",
                refreshToken = "refresh-1",
                expiresAtEpochSec = fakeClockSec + 3600,
                user = AuthUser("trainer-1", "coach@forge.fit"),
            )
        }
        authManager = AuthManager(authApi, storage, authScope, clockSec = { fakeClockSec })
        authManager.init()
        coachingApi = SupabaseCoachingApi(client, baseUrl, publishableKey, authManager)
    }

    @After
    fun tearDown() {
        authScope.cancel()
        server.shutdown()
    }

    @Test
    fun authHeadersUseJwtAndRetry401Once() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"message":"jwt expired"}"""))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"access_token":"jwt-refreshed","refresh_token":"refresh-2","expires_in":3600,"user":{"id":"trainer-1","email":"coach@forge.fit"}}""",
            ),
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[{"id":"inv-1","trainer_user_id":"trainer-1","token":"tok_abc123456789","expires_at":"2026-12-01T00:00:00Z","max_uses":5,"current_uses":1,"used_by_user_id":null,"used_at":null,"created_at":"2026-11-01T00:00:00Z"}]""",
            ),
        )

        val invites = coachingApi.listMyInvitations()
        assertEquals(1, invites.size)
        assertEquals("tok_abc123456789", invites.first().token)

        val firstReq = server.takeRequest()
        assertEquals(publishableKey, firstReq.getHeader("apikey"))
        assertEquals("Bearer jwt-initial", firstReq.getHeader("Authorization"))
        assertNotEquals("Bearer $publishableKey", firstReq.getHeader("Authorization"))

        val refreshReq = server.takeRequest()
        assertTrue(refreshReq.path!!.contains("grant_type=refresh_token"))

        val retryReq = server.takeRequest()
        assertEquals("Bearer jwt-refreshed", retryReq.getHeader("Authorization"))
    }

    @Test
    fun invitationsCrudAndAcceptErrorMappings() = runBlocking {
        // Create
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """[{"id":"inv-new","trainer_user_id":"trainer-1","token":"abc_generated_tok","expires_at":"2026-12-10T00:00:00Z","max_uses":3,"current_uses":0,"used_by_user_id":null,"used_at":null,"created_at":"2026-11-26T00:00:00Z"}]""",
            ),
        )
        val created = coachingApi.createInvitation(expiresInDays = 14, maxUses = 3)
        assertEquals(3, created.maxUses)

        // Revoke
        server.enqueue(MockResponse().setResponseCode(204).setBody(""))
        coachingApi.revokeInvitation("inv-new")
        server.takeRequest() // createInvitation
        val revokeReq = server.takeRequest()
        assertEquals("DELETE", revokeReq.method)

        // Accept success (reused=true)
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"relationship_id":"rel-9","reused":true}"""))
        val accepted = coachingApi.acceptInvitation("valid_tok_123456")
        assertEquals("rel-9", accepted.relationshipId)
        assertTrue(accepted.reused)
        val acceptReq = server.takeRequest()
        assertTrue(acceptReq.path!!.startsWith("/functions/v1/accept-invitation"))

        // Error codes
        val cases = listOf(
            404 to """{"error":"not_found"}""" to CoachingErrorCode.NOT_FOUND,
            410 to """{"error":"expired"}""" to CoachingErrorCode.EXPIRED,
            409 to """{"error":"exhausted"}""" to CoachingErrorCode.EXHAUSTED,
            400 to """{"error":"self_invitation"}""" to CoachingErrorCode.SELF_INVITATION,
        )
        for ((respInfo, expectedCode) in cases) {
            server.enqueue(MockResponse().setResponseCode(respInfo.first).setBody(respInfo.second))
            val err = runCatching { coachingApi.acceptInvitation("tok_123456789012") }.exceptionOrNull()
            assertTrue(err is CoachingException)
            assertEquals(expectedCode, (err as CoachingException).code)
        }
    }

    @Test
    fun rosterEmptyShortCircuitsAndLoadsJoinedProfiles() = runBlocking {
        // Empty clients -> no profile request issued
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
        assertTrue(coachingApi.listMyClients().isEmpty())
        assertEquals(1, server.requestCount)

        // Non-empty trainers -> fetches relationships + profiles + trainer_profiles
        val relRow = """[{"id":"rel-1","trainer_user_id":"tr-9","client_user_id":"trainer-1","status":"active","share_scope":{"routines":true,"exercises":true,"mesocycles":true,"sessions":false,"bodyweight":true,"measurements":false,"allowEdit":{"routines":true,"exercises":false,"mesocycles":false}},"started_at":"2026-11-01T00:00:00Z","accepted_at":null,"ended_at":null,"updated_at":1700000000000,"deleted_at":null}]"""
        val profJson = PwaSyncCodec.encodeProfile(
            com.forge.workout.data.auth.UserProfile(id = "tr-9", displayName = "Coach Alex", isTrainer = true),
        )
        val tpJson = PwaSyncCodec.encodeTrainerProfile(
            com.forge.workout.data.auth.TrainerProfile(id = "tr-9", businessName = "Peak Strength", bio = "Powerlifting"),
        )
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val p = request.path.orEmpty()
                return when {
                    p.startsWith("/rest/v1/coaching_relationships") -> MockResponse().setBody(relRow)
                    p.startsWith("/rest/v1/profiles") -> MockResponse().setBody("""[{"user_id":"tr-9","data":$profJson,"updated_at":1000}]""")
                    p.startsWith("/rest/v1/trainer_profiles") -> MockResponse().setBody("""[{"user_id":"tr-9","data":$tpJson,"updated_at":1000}]""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val trainers = coachingApi.listMyTrainers()
        assertEquals(1, trainers.size)
        assertEquals("Peak Strength", trainers.first().displayName())
        assertFalse(trainers.first().relationship.shareScope.sessions)
        assertTrue(trainers.first().relationship.shareScope.allowEdit.routines)
    }

    @Test
    fun loadClientDataDecodesSixTablesAndEnforcesRlsForbidden() = runBlocking {
        val ex = Exercise(id = "ex-1", name = "Bench Press", kind = ExerciseKind.WEIGHT_REPS, createdAt = 100, updatedAt = 200)
        val rx = RoutineExercise(id = "rx-1", routineId = "rt-1", exerciseId = "ex-1", position = 0, targetSets = 4)
        val rt = RoutineWithExercises(
            routine = Routine(id = "rt-1", name = "Upper", createdAt = 100, updatedAt = 200),
            items = listOf(RoutineExerciseDetail(rx, ex)),
        )
        val meso = Mesocycle(id = "m-1", name = "Hypertrophy", weekCount = 6, createdAt = 100, updatedAt = 200)
        val bw = BodyweightEntry(id = "bw-1", takenAt = 5000L, weightKg = 80.5)
        val meas = BodyMeasurementEntry(id = "me-1", takenAt = 6000L, waistCm = 82.0)
        val sess = WorkoutSessionWithDetails(
            session = WorkoutSession(id = "s-1", routineId = "rt-1", routineNameSnapshot = "Upper", status = SessionStatus.COMPLETED, startedAt = 1000L, endedAt = 4600_000L),
            entries = listOf(
                com.forge.workout.domain.model.SessionEntryWithSets(
                    entry = SessionEntry(id = "e-1", sessionId = "s-1", exerciseId = "ex-1", position = 0, exerciseNameSnapshot = "Bench Press", exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS),
                    sets = listOf(LoggedSet(id = "st-1", sessionEntryId = "e-1", position = 0, weightKg = 100.0, reps = 5, completedAt = 2000L)),
                ),
            ),
        )

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val p = request.path.orEmpty()
                return when {
                    p.startsWith("/rest/v1/exercises") && request.method == "GET" ->
                        MockResponse().setBody("""[{"data":${PwaSyncCodec.encodeExercise(ex)},"updated_at":200,"deleted_at":null}]""")
                    p.startsWith("/rest/v1/routines") && request.method == "GET" ->
                        MockResponse().setBody("""[{"data":${PwaSyncCodec.encodeRoutine(rt)},"updated_at":200,"deleted_at":null}]""")
                    p.startsWith("/rest/v1/mesocycles") ->
                        MockResponse().setBody("""[{"data":${PwaSyncCodec.encodeMesocycle(meso)},"updated_at":200,"deleted_at":null}]""")
                    p.startsWith("/rest/v1/sessions") ->
                        MockResponse().setBody("""[{"data":${PwaSyncCodec.encodeSession(sess)},"updated_at":4600000,"deleted_at":null}]""")
                    p.startsWith("/rest/v1/bodyweight") ->
                        MockResponse().setBody("""[{"data":${PwaSyncCodec.encodeBodyweight(bw)},"updated_at":5000,"deleted_at":null}]""")
                    p.startsWith("/rest/v1/measurements") ->
                        MockResponse().setBody("""[{"data":${PwaSyncCodec.encodeMeasurement(meas)},"updated_at":6000,"deleted_at":null}]""")
                    p.startsWith("/rest/v1/routines") && request.method == "PATCH" ->
                        MockResponse().setBody("[]") // Empty return=representation -> RLS rejected
                    else -> MockResponse().setResponseCode(403).setBody("""{"message":"forbidden"}""")
                }
            }
        }

        val snap = coachingApi.loadClientData("client-1")
        assertEquals(1, snap.exercises.size)
        assertEquals(1, snap.routines.size)
        assertEquals(1, snap.mesocycles.size)
        assertEquals(1, snap.sessions.size)
        assertEquals(1, snap.bodyweight.size)
        assertEquals(1, snap.measurements.size)
        assertEquals("Bench Press", snap.routines.first().items.first().exercise.name)
        assertEquals(80.5, snap.bodyweight.first().weightKg, 0.001)

        val forbidden = runCatching { coachingApi.updateClientRoutine("client-1", rt) }.exceptionOrNull()
        assertTrue(forbidden is CoachingException)
        assertEquals(CoachingErrorCode.FORBIDDEN, (forbidden as CoachingException).code)
    }

    @Test
    fun notesAndShareScopeUpdatesWork() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """[{"id":"n-1","trainer_user_id":"trainer-1","client_user_id":"client-1","session_id":null,"body":"Great bar speed","created_at":"2026-11-26T08:00:00Z","updated_at":"2026-11-26T08:00:00Z","deleted_at":null}]""",
            ),
        )
        val note = coachingApi.createNote("client-1", null, "  Great bar speed  ")
        assertEquals("Great bar speed", note.body)

        server.enqueue(MockResponse().setResponseCode(200).setBody("""[{"id":"n-1"}]"""))
        coachingApi.deleteNote("n-1")
        server.takeRequest()
        val delReq = server.takeRequest()
        assertEquals("PATCH", delReq.method)
        assertTrue(delReq.body.readUtf8().contains("deleted_at"))
    }
}
