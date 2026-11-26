package com.forge.workout.data.coaching

import com.forge.workout.data.auth.AuthManager
import com.forge.workout.data.auth.TrainerProfile
import com.forge.workout.data.auth.UserProfile
import com.forge.workout.data.sync.PwaSyncCodec
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.RoutineExerciseDetail
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import java.io.IOException
import java.net.URLEncoder
import java.security.SecureRandom
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class SupabaseCoachingApi(
    private val httpClient: OkHttpClient,
    rawBaseUrl: String,
    private val publishableKey: String,
    private val authManager: AuthManager,
) : CoachingApi {

    private val baseUrl = rawBaseUrl.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val random = SecureRandom()

    // -------------------------------------------------------------------------
    // Invitations
    // -------------------------------------------------------------------------

    override suspend fun createInvitation(expiresInDays: Int, maxUses: Int): CoachingInvitation {
        val uid = requireUserId()
        val nowMs = System.currentTimeMillis()
        val safeDays = expiresInDays.coerceIn(1, 365)
        val safeUses = maxUses.coerceIn(1, 100)
        val expiresAtIso = Instant.ofEpochMilli(nowMs + safeDays * DAY_MS).toString()
        val token = generateUrlSafeToken(32)

        val body = buildJsonObject {
            put("trainer_user_id", uid)
            put("token", token)
            put("expires_at", expiresAtIso)
            put("max_uses", safeUses)
        }.toString()

        val respBody = executeRest(
            method = "POST",
            pathAndQuery = "/rest/v1/coaching_invitations",
            bodyJson = body,
            prefer = "return=representation",
        )
        val rows = parseJsonArray(respBody)
        val obj = rows.firstOrNull()?.let { it as? JsonObject }
            ?: throw CoachingException(CoachingErrorCode.SERVER, "Missing created invitation payload")
        return parseInvitation(obj)
            ?: throw CoachingException(CoachingErrorCode.SERVER, "Malformed created invitation payload")
    }

    override suspend fun listMyInvitations(): List<CoachingInvitation> {
        val uid = requireUserId()
        val respBody = executeRest(
            method = "GET",
            pathAndQuery = "/rest/v1/coaching_invitations" +
                "?select=id,trainer_user_id,token,expires_at,max_uses,current_uses,used_by_user_id,used_at,created_at" +
                "&trainer_user_id=eq.${enc(uid)}&order=created_at.desc&limit=50",
        )
        return parseJsonArray(respBody).mapNotNull { el ->
            (el as? JsonObject)?.let(::parseInvitation)
        }
    }

    override suspend fun revokeInvitation(invitationId: String) {
        requireUserId()
        executeRest(
            method = "DELETE",
            pathAndQuery = "/rest/v1/coaching_invitations?id=eq.${enc(invitationId)}",
            prefer = "return=minimal",
        )
    }

    override suspend fun acceptInvitation(token: String): AcceptInvitationResult {
        val clean = token.trim()
        if (clean.isEmpty()) {
            throw CoachingException(CoachingErrorCode.MISSING_TOKEN, "Missing invitation token")
        }
        requireUserId()
        val body = buildJsonObject {
            put("token", clean)
        }.toString()

        val raw = executeEdgeFunction(
            path = "/functions/v1/accept-invitation",
            bodyJson = body,
        )
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: throw CoachingException(CoachingErrorCode.SERVER, "Invalid accept-invitation response")
        val relationshipId = obj["relationship_id"]?.strSafe()
            ?: throw CoachingException(CoachingErrorCode.SERVER, "Missing relationship_id")
        val reused = (obj["reused"] as? JsonPrimitive)?.booleanOrNull ?: false
        return AcceptInvitationResult(relationshipId = relationshipId, reused = reused)
    }

    // -------------------------------------------------------------------------
    // Relationships & Roster
    // -------------------------------------------------------------------------

    override suspend fun listMyClients(): List<CoachClientView> {
        val uid = requireUserId()
        val raw = executeRest(
            method = "GET",
            pathAndQuery = "/rest/v1/coaching_relationships" +
                "?select=$RELATIONSHIP_SELECT" +
                "&trainer_user_id=eq.${enc(uid)}&status=neq.ended&deleted_at=is.null&order=started_at.desc",
        )
        val rels = parseJsonArray(raw).mapNotNull { (it as? JsonObject)?.let(::parseRelationship) }
        if (rels.isEmpty()) return emptyList()

        val clientIds = rels.map { it.clientUserId }.distinct()
        val profiles = fetchProfilesMap(clientIds)
        return rels.map { rel ->
            CoachClientView(
                relationship = rel,
                profile = profiles[rel.clientUserId],
            )
        }
    }

    override suspend fun listMyTrainers(): List<ClientTrainerView> = coroutineScope {
        val uid = requireUserId()
        val raw = executeRest(
            method = "GET",
            pathAndQuery = "/rest/v1/coaching_relationships" +
                "?select=$RELATIONSHIP_SELECT" +
                "&client_user_id=eq.${enc(uid)}&status=neq.ended&deleted_at=is.null&order=started_at.desc",
        )
        val rels = parseJsonArray(raw).mapNotNull { (it as? JsonObject)?.let(::parseRelationship) }
        if (rels.isEmpty()) return@coroutineScope emptyList()

        val trainerIds = rels.map { it.trainerUserId }.distinct()
        val profilesDeferred = async { fetchProfilesMap(trainerIds) }
        val trainerProfilesDeferred = async { fetchTrainerProfilesMap(trainerIds) }
        val profiles = profilesDeferred.await()
        val trainerProfiles = trainerProfilesDeferred.await()

        rels.map { rel ->
            ClientTrainerView(
                relationship = rel,
                profile = profiles[rel.trainerUserId],
                trainerProfile = trainerProfiles[rel.trainerUserId],
            )
        }
    }

    override suspend fun updateShareScope(
        relationshipId: String,
        shareScope: ShareScope,
    ): CoachingRelationship {
        requireUserId()
        val nowMs = System.currentTimeMillis()
        val body = buildJsonObject {
            put("share_scope", encodeShareScope(shareScope))
            put("updated_at", nowMs)
        }.toString()

        val raw = executeRest(
            method = "PATCH",
            pathAndQuery = "/rest/v1/coaching_relationships?id=eq.${enc(relationshipId)}&select=$RELATIONSHIP_SELECT",
            bodyJson = body,
            prefer = "return=representation",
        )
        return parseSingleRelationshipResponse(raw)
    }

    override suspend fun updateRelationshipStatus(
        relationshipId: String,
        status: RelationshipStatus,
    ): CoachingRelationship {
        requireUserId()
        val nowMs = System.currentTimeMillis()
        val body = buildJsonObject {
            put("status", status.wireName)
            put("updated_at", nowMs)
        }.toString()

        val raw = executeRest(
            method = "PATCH",
            pathAndQuery = "/rest/v1/coaching_relationships?id=eq.${enc(relationshipId)}&select=$RELATIONSHIP_SELECT",
            bodyJson = body,
            prefer = "return=representation",
        )
        return parseSingleRelationshipResponse(raw)
    }

    override suspend fun endRelationship(relationshipId: String): CoachingRelationship {
        requireUserId()
        val nowMs = System.currentTimeMillis()
        val body = buildJsonObject {
            put("status", "ended")
            put("ended_at", Instant.ofEpochMilli(nowMs).toString())
            put("updated_at", nowMs)
        }.toString()

        val raw = executeRest(
            method = "PATCH",
            pathAndQuery = "/rest/v1/coaching_relationships?id=eq.${enc(relationshipId)}&select=$RELATIONSHIP_SELECT",
            bodyJson = body,
            prefer = "return=representation",
        )
        return parseSingleRelationshipResponse(raw)
    }

    // -------------------------------------------------------------------------
    // Client Remote Snapshot (direct PostgREST read, never stored in Room)
    // -------------------------------------------------------------------------

    override suspend fun loadClientData(clientUserId: String): ClientDataSnapshot = coroutineScope {
        requireUserId()
        val exercisesDef = async { fetchClientTableRows("exercises", clientUserId) }
        val routinesDef = async { fetchClientTableRows("routines", clientUserId) }
        val mesocyclesDef = async { fetchClientTableRows("mesocycles", clientUserId) }
        val sessionsDef = async { fetchClientTableRows("sessions", clientUserId) }
        val bodyweightDef = async { fetchClientTableRows("bodyweight", clientUserId) }
        val measurementsDef = async { fetchClientTableRows("measurements", clientUserId) }

        val exercises = exercisesDef.await().mapNotNull { (dataObj, updatedAt) ->
            PwaSyncCodec.decodeExercise(dataObj, fallbackUpdatedAt = updatedAt)
        }
        val exercisesById = exercises.associateBy { it.id }

        val routines = routinesDef.await().mapNotNull { (dataObj, updatedAt) ->
            val decoded = PwaSyncCodec.decodeRoutine(
                obj = dataObj,
                exercisesById = exercisesById,
                fallbackUpdatedAt = updatedAt,
            ) ?: return@mapNotNull null
            val details = decoded.prescriptions.map { rx ->
                val ex = exercisesById[rx.exerciseId] ?: Exercise(
                    id = rx.exerciseId,
                    name = "",
                )
                RoutineExerciseDetail(prescription = rx, exercise = ex)
            }
            RoutineWithExercises(routine = decoded.routine, items = details)
        }
        val routineNamesById = routines.associate { it.routine.id to it.routine.name }

        val mesocycles = mesocyclesDef.await().mapNotNull { (dataObj, updatedAt) ->
            PwaSyncCodec.decodeMesocycle(dataObj, fallbackUpdatedAt = updatedAt)
        }

        val sessions = sessionsDef.await().mapNotNull { (dataObj, updatedAt) ->
            val bundle = PwaSyncCodec.decodeSession(
                obj = dataObj,
                routineNamesById = routineNamesById,
                exercisesById = exercisesById,
                fallbackUpdatedAt = updatedAt,
            ) ?: return@mapNotNull null
            WorkoutSessionWithDetails(
                session = bundle.session,
                entries = bundle.entries.map { eb -> SessionEntryWithSets(eb.entry, eb.sets) },
            )
        }.sortedByDescending { it.session.startedAt }

        val bodyweight = bodyweightDef.await().mapNotNull { (dataObj, updatedAt) ->
            PwaSyncCodec.decodeBodyweight(dataObj, fallbackUpdatedAt = updatedAt)
        }.sortedByDescending { it.takenAt }

        val measurements = measurementsDef.await().mapNotNull { (dataObj, updatedAt) ->
            PwaSyncCodec.decodeMeasurement(dataObj, fallbackUpdatedAt = updatedAt)
        }.sortedByDescending { it.takenAt }

        ClientDataSnapshot(
            routines = routines,
            exercises = exercises,
            mesocycles = mesocycles,
            sessions = sessions,
            bodyweight = bodyweight,
            measurements = measurements,
        )
    }

    private suspend fun fetchClientTableRows(
        tableName: String,
        clientUserId: String,
    ): List<Pair<JsonObject, Long>> {
        val raw = executeRest(
            method = "GET",
            pathAndQuery = "/rest/v1/$tableName" +
                "?select=data,updated_at,deleted_at&user_id=eq.${enc(clientUserId)}&deleted_at=is.null&limit=1000",
        )
        return parseJsonArray(raw).mapNotNull { el ->
            val row = el as? JsonObject ?: return@mapNotNull null
            if (row["deleted_at"] != null && row["deleted_at"] !is JsonNull) return@mapNotNull null
            val dataObj = row["data"] as? JsonObject ?: return@mapNotNull null
            if (dataObj["deletedAt"] != null && dataObj["deletedAt"] !is JsonNull) return@mapNotNull null
            val updatedAt = parseEpochMillis(row["updated_at"]) ?: 0L
            dataObj to updatedAt
        }
    }

    // -------------------------------------------------------------------------
    // Coach Notes
    // -------------------------------------------------------------------------

    override suspend fun listNotes(clientUserId: String, sessionId: String?): List<CoachNote> {
        requireUserId()
        val sessionFilter = if (sessionId.isNullOrBlank()) {
            "&session_id=is.null"
        } else {
            "&session_id=eq.${enc(sessionId)}"
        }
        val raw = executeRest(
            method = "GET",
            pathAndQuery = "/rest/v1/coach_notes" +
                "?select=$NOTE_SELECT&client_user_id=eq.${enc(clientUserId)}$sessionFilter&deleted_at=is.null" +
                "&order=created_at.desc&limit=200",
        )
        return parseJsonArray(raw).mapNotNull { (it as? JsonObject)?.let(::parseNote) }
    }

    override suspend fun createNote(
        clientUserId: String,
        sessionId: String?,
        body: String,
    ): CoachNote {
        val uid = requireUserId()
        val trimmed = body.trim()
        require(trimmed.isNotEmpty()) { "Note body cannot be empty" }
        val payload = buildJsonObject {
            put("trainer_user_id", uid)
            put("client_user_id", clientUserId)
            if (sessionId.isNullOrBlank()) {
                put("session_id", JsonNull)
            } else {
                put("session_id", sessionId)
            }
            put("body", trimmed)
        }.toString()

        val raw = executeRest(
            method = "POST",
            pathAndQuery = "/rest/v1/coach_notes?select=$NOTE_SELECT",
            bodyJson = payload,
            prefer = "return=representation",
        )
        val obj = parseJsonArray(raw).firstOrNull()?.let { it as? JsonObject }
            ?: throw CoachingException(CoachingErrorCode.SERVER, "Missing created note")
        return parseNote(obj)
            ?: throw CoachingException(CoachingErrorCode.SERVER, "Malformed created note")
    }

    override suspend fun deleteNote(noteId: String) {
        requireUserId()
        val nowIso = Instant.ofEpochMilli(System.currentTimeMillis()).toString()
        val payload = buildJsonObject {
            put("deleted_at", nowIso)
        }.toString()

        val raw = executeRest(
            method = "PATCH",
            pathAndQuery = "/rest/v1/coach_notes?id=eq.${enc(noteId)}&select=id",
            bodyJson = payload,
            prefer = "return=representation",
        )
        if (parseJsonArray(raw).isEmpty()) {
            throw CoachingException(CoachingErrorCode.FORBIDDEN, "Unable to delete note")
        }
    }

    // -------------------------------------------------------------------------
    // Trainer-Managed Catalog CRUD
    // -------------------------------------------------------------------------

    override suspend fun createClientRoutine(
        clientUserId: String,
        routine: RoutineWithExercises,
    ): RoutineWithExercises {
        requireUserId()
        val now = System.currentTimeMillis()
        val stamped = routine.copy(
            routine = routine.routine.copy(
                createdAt = routine.routine.createdAt.takeIf { it > 0L } ?: now,
                updatedAt = now,
            ),
        )
        val encoded = PwaSyncCodec.encodeRoutine(stamped)
        val payload = buildUpsertEntityBody(
            id = stamped.routine.id,
            userId = clientUserId,
            data = encoded,
            updatedAt = now,
        )
        executeRest(
            method = "POST",
            pathAndQuery = "/rest/v1/routines?select=id",
            bodyJson = payload,
            prefer = "return=representation",
        )
        return stamped
    }

    override suspend fun updateClientRoutine(
        clientUserId: String,
        routine: RoutineWithExercises,
    ): RoutineWithExercises {
        requireUserId()
        val now = System.currentTimeMillis()
        val stamped = routine.copy(
            routine = routine.routine.copy(updatedAt = now),
        )
        val encoded = PwaSyncCodec.encodeRoutine(stamped)
        val payload = buildJsonObject {
            put("data", encoded)
            put("updated_at", now)
        }.toString()
        val raw = executeRest(
            method = "PATCH",
            pathAndQuery = "/rest/v1/routines?id=eq.${enc(stamped.routine.id)}&user_id=eq.${enc(clientUserId)}&select=id",
            bodyJson = payload,
            prefer = "return=representation",
        )
        if (parseJsonArray(raw).isEmpty()) {
            throw CoachingException(CoachingErrorCode.FORBIDDEN, "Not allowed to edit client routine")
        }
        return stamped
    }

    override suspend fun deleteClientRoutine(clientUserId: String, routine: RoutineWithExercises) {
        requireUserId()
        val now = System.currentTimeMillis()
        val stamped = routine.copy(routine = routine.routine.copy(updatedAt = now))
        val encoded = PwaSyncCodec.encodeRoutine(stamped, deletedAt = now)
        val payload = buildJsonObject {
            put("data", encoded)
            put("updated_at", now)
            put("deleted_at", now)
        }.toString()
        val raw = executeRest(
            method = "PATCH",
            pathAndQuery = "/rest/v1/routines?id=eq.${enc(stamped.routine.id)}&user_id=eq.${enc(clientUserId)}&select=id",
            bodyJson = payload,
            prefer = "return=representation",
        )
        if (parseJsonArray(raw).isEmpty()) {
            throw CoachingException(CoachingErrorCode.FORBIDDEN, "Not allowed to delete client routine")
        }
    }

    override suspend fun createClientExercise(clientUserId: String, exercise: Exercise): Exercise {
        requireUserId()
        val now = System.currentTimeMillis()
        val stamped = exercise.copy(
            createdAt = exercise.createdAt.takeIf { it > 0L } ?: now,
            updatedAt = now,
        )
        val encoded = PwaSyncCodec.encodeExercise(stamped)
        val payload = buildUpsertEntityBody(
            id = stamped.id,
            userId = clientUserId,
            data = encoded,
            updatedAt = now,
        )
        executeRest(
            method = "POST",
            pathAndQuery = "/rest/v1/exercises?select=id",
            bodyJson = payload,
            prefer = "return=representation",
        )
        return stamped
    }

    override suspend fun updateClientExercise(clientUserId: String, exercise: Exercise): Exercise {
        requireUserId()
        val now = System.currentTimeMillis()
        val stamped = exercise.copy(updatedAt = now)
        val encoded = PwaSyncCodec.encodeExercise(stamped)
        val payload = buildJsonObject {
            put("data", encoded)
            put("updated_at", now)
        }.toString()
        val raw = executeRest(
            method = "PATCH",
            pathAndQuery = "/rest/v1/exercises?id=eq.${enc(stamped.id)}&user_id=eq.${enc(clientUserId)}&select=id",
            bodyJson = payload,
            prefer = "return=representation",
        )
        if (parseJsonArray(raw).isEmpty()) {
            throw CoachingException(CoachingErrorCode.FORBIDDEN, "Not allowed to edit client exercise")
        }
        return stamped
    }

    override suspend fun deleteClientExercise(clientUserId: String, exercise: Exercise) {
        requireUserId()
        val now = System.currentTimeMillis()
        val stamped = exercise.copy(updatedAt = now)
        val encoded = PwaSyncCodec.encodeExercise(stamped, deletedAt = now)
        val payload = buildJsonObject {
            put("data", encoded)
            put("updated_at", now)
            put("deleted_at", now)
        }.toString()
        val raw = executeRest(
            method = "PATCH",
            pathAndQuery = "/rest/v1/exercises?id=eq.${enc(stamped.id)}&user_id=eq.${enc(clientUserId)}&select=id",
            bodyJson = payload,
            prefer = "return=representation",
        )
        if (parseJsonArray(raw).isEmpty()) {
            throw CoachingException(CoachingErrorCode.FORBIDDEN, "Not allowed to delete client exercise")
        }
    }

    override suspend fun createClientMesocycle(clientUserId: String, mesocycle: Mesocycle): Mesocycle {
        requireUserId()
        val now = System.currentTimeMillis()
        val stamped = mesocycle.copy(
            createdAt = mesocycle.createdAt.takeIf { it > 0L } ?: now,
            updatedAt = now,
        )
        val encoded = PwaSyncCodec.encodeMesocycle(stamped)
        val payload = buildUpsertEntityBody(
            id = stamped.id,
            userId = clientUserId,
            data = encoded,
            updatedAt = now,
        )
        executeRest(
            method = "POST",
            pathAndQuery = "/rest/v1/mesocycles?select=id",
            bodyJson = payload,
            prefer = "return=representation",
        )
        return stamped
    }

    override suspend fun updateClientMesocycle(clientUserId: String, mesocycle: Mesocycle): Mesocycle {
        requireUserId()
        val now = System.currentTimeMillis()
        val stamped = mesocycle.copy(updatedAt = now)
        val encoded = PwaSyncCodec.encodeMesocycle(stamped)
        val payload = buildJsonObject {
            put("data", encoded)
            put("updated_at", now)
        }.toString()
        val raw = executeRest(
            method = "PATCH",
            pathAndQuery = "/rest/v1/mesocycles?id=eq.${enc(stamped.id)}&user_id=eq.${enc(clientUserId)}&select=id",
            bodyJson = payload,
            prefer = "return=representation",
        )
        if (parseJsonArray(raw).isEmpty()) {
            throw CoachingException(CoachingErrorCode.FORBIDDEN, "Not allowed to edit client mesocycle")
        }
        return stamped
    }

    override suspend fun deleteClientMesocycle(clientUserId: String, mesocycle: Mesocycle) {
        requireUserId()
        val now = System.currentTimeMillis()
        val stamped = mesocycle.copy(updatedAt = now)
        val encoded = PwaSyncCodec.encodeMesocycle(stamped, deletedAt = now)
        val payload = buildJsonObject {
            put("data", encoded)
            put("updated_at", now)
            put("deleted_at", now)
        }.toString()
        val raw = executeRest(
            method = "PATCH",
            pathAndQuery = "/rest/v1/mesocycles?id=eq.${enc(stamped.id)}&user_id=eq.${enc(clientUserId)}&select=id",
            bodyJson = payload,
            prefer = "return=representation",
        )
        if (parseJsonArray(raw).isEmpty()) {
            throw CoachingException(CoachingErrorCode.FORBIDDEN, "Not allowed to delete client mesocycle")
        }
    }

    override suspend fun reorderClientMesocycles(
        clientUserId: String,
        changed: List<Mesocycle>,
    ): List<Mesocycle> {
        if (changed.isEmpty()) return emptyList()
        return changed.map { updateClientMesocycle(clientUserId, it) }
    }

    // -------------------------------------------------------------------------
    // Profiles batch lookup
    // -------------------------------------------------------------------------

    private suspend fun fetchProfilesMap(userIds: List<String>): Map<String, UserProfile> {
        if (userIds.isEmpty()) return emptyMap()
        val inList = userIds.distinct().joinToString(",") { enc(it) }
        val raw = executeRest(
            method = "GET",
            pathAndQuery = "/rest/v1/profiles?select=user_id,data,updated_at,deleted_at&user_id=in.($inList)&deleted_at=is.null",
        )
        val result = LinkedHashMap<String, UserProfile>()
        for (el in parseJsonArray(raw)) {
            val row = el as? JsonObject ?: continue
            val userId = row["user_id"]?.strSafe() ?: continue
            val dataObj = row["data"] as? JsonObject ?: continue
            val updatedAt = parseEpochMillis(row["updated_at"]) ?: 0L
            val decoded = PwaSyncCodec.decodeProfile(dataObj, fallbackUpdatedAt = updatedAt) ?: continue
            result[userId] = decoded
        }
        return result
    }

    private suspend fun fetchTrainerProfilesMap(userIds: List<String>): Map<String, TrainerProfile> {
        if (userIds.isEmpty()) return emptyMap()
        val inList = userIds.distinct().joinToString(",") { enc(it) }
        val raw = executeRest(
            method = "GET",
            pathAndQuery = "/rest/v1/trainer_profiles?select=user_id,data,updated_at,deleted_at&user_id=in.($inList)&deleted_at=is.null",
        )
        val result = LinkedHashMap<String, TrainerProfile>()
        for (el in parseJsonArray(raw)) {
            val row = el as? JsonObject ?: continue
            val userId = row["user_id"]?.strSafe() ?: continue
            val dataObj = row["data"] as? JsonObject ?: continue
            val updatedAt = parseEpochMillis(row["updated_at"]) ?: 0L
            val decoded = PwaSyncCodec.decodeTrainerProfile(dataObj, fallbackUpdatedAt = updatedAt) ?: continue
            result[userId] = decoded
        }
        return result
    }

    // -------------------------------------------------------------------------
    // HTTP execution (apikey + Authorization Bearer <userJwt>, 1x 401 refresh)
    // -------------------------------------------------------------------------

    private suspend fun executeRest(
        method: String,
        pathAndQuery: String,
        bodyJson: String? = null,
        prefer: String? = null,
    ): String {
        val url = "$baseUrl$pathAndQuery"
        return executeAuthenticated(url = url, method = method, bodyJson = bodyJson, prefer = prefer) { code, rawBody ->
            mapRestError(code, rawBody)
        }
    }

    private suspend fun executeEdgeFunction(
        path: String,
        bodyJson: String,
    ): String {
        val url = "$baseUrl$path"
        return executeAuthenticated(url = url, method = "POST", bodyJson = bodyJson, prefer = null) { code, rawBody ->
            mapEdgeFunctionError(code, rawBody)
        }
    }

    private suspend fun executeAuthenticated(
        url: String,
        method: String,
        bodyJson: String?,
        prefer: String?,
        errorMapper: (Int, String) -> CoachingException,
    ): String {
        var token = authManager.getValidAccessToken(forceRefresh = false)
            ?: throw CoachingException(CoachingErrorCode.UNAUTHORIZED, "Not authenticated")

        for (attempt in 0..1) {
            val builder = Request.Builder()
                .url(url)
                .header("apikey", publishableKey)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
            if (prefer != null) {
                builder.header("Prefer", prefer)
            }
            if (bodyJson != null) {
                builder.header("Content-Type", "application/json; charset=utf-8")
            }

            val reqBody = bodyJson?.toRequestBody(jsonMediaType)
            when (method) {
                "GET" -> builder.get()
                "POST" -> builder.post(reqBody ?: "".toRequestBody(jsonMediaType))
                "PATCH" -> builder.patch(reqBody ?: "".toRequestBody(jsonMediaType))
                "DELETE" -> builder.delete()
                else -> error("Unsupported HTTP method $method")
            }

            val response = try {
                withContext(Dispatchers.IO) {
                    httpClient.newCall(builder.build()).execute()
                }
            } catch (e: IOException) {
                throw CoachingException(CoachingErrorCode.NETWORK, e.message ?: "Network error", e)
            }

            var shouldRetry401 = false
            val bodyOrNull: String? = response.use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                when {
                    resp.isSuccessful -> rawBody
                    resp.code == 401 && attempt == 0 -> {
                        shouldRetry401 = true
                        null
                    }
                    else -> throw errorMapper(resp.code, rawBody)
                }
            }

            if (bodyOrNull != null) return bodyOrNull
            if (shouldRetry401) {
                token = authManager.getValidAccessToken(forceRefresh = true)
                    ?: throw CoachingException(CoachingErrorCode.UNAUTHORIZED, "Session expired")
            }
        }
        throw CoachingException(CoachingErrorCode.UNAUTHORIZED, "Session expired")
    }

    private fun mapRestError(code: Int, rawBody: String): CoachingException {
        val msg = extractErrorText(rawBody).ifBlank { "HTTP $code" }
        val errorCode = when (code) {
            401 -> CoachingErrorCode.UNAUTHORIZED
            403 -> CoachingErrorCode.FORBIDDEN
            404 -> CoachingErrorCode.NOT_FOUND
            in 500..599 -> CoachingErrorCode.SERVER
            else -> CoachingErrorCode.UNKNOWN
        }
        return CoachingException(errorCode, msg)
    }

    private fun mapEdgeFunctionError(code: Int, rawBody: String): CoachingException {
        val obj = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
        val serverCode = obj?.get("error")?.strSafe()
        val mapped = when (serverCode) {
            "not_found" -> CoachingErrorCode.NOT_FOUND
            "expired" -> CoachingErrorCode.EXPIRED
            "exhausted" -> CoachingErrorCode.EXHAUSTED
            "self_invitation" -> CoachingErrorCode.SELF_INVITATION
            "unauthorized" -> CoachingErrorCode.UNAUTHORIZED
            "missing_token" -> CoachingErrorCode.MISSING_TOKEN
            else -> when (code) {
                401 -> CoachingErrorCode.UNAUTHORIZED
                403 -> CoachingErrorCode.FORBIDDEN
                404 -> CoachingErrorCode.NOT_FOUND
                in 500..599 -> CoachingErrorCode.SERVER
                else -> CoachingErrorCode.UNKNOWN
            }
        }
        val message = obj?.get("message")?.strSafe()
            ?: serverCode
            ?: "HTTP $code"
        return CoachingException(mapped, message)
    }

    private fun requireUserId(): String =
        authManager.currentUser.value?.id?.takeIf { it.isNotBlank() }
            ?: throw CoachingException(CoachingErrorCode.UNAUTHORIZED, "Not signed in")

    // -------------------------------------------------------------------------
    // JSON codecs & parsers
    // -------------------------------------------------------------------------

    private fun parseSingleRelationshipResponse(raw: String): CoachingRelationship {
        val rows = parseJsonArray(raw)
        if (rows.isEmpty()) {
            throw CoachingException(CoachingErrorCode.FORBIDDEN, "Relationship update rejected")
        }
        val obj = rows.first() as? JsonObject
            ?: throw CoachingException(CoachingErrorCode.SERVER, "Malformed relationship row")
        return parseRelationship(obj)
            ?: throw CoachingException(CoachingErrorCode.SERVER, "Malformed relationship fields")
    }

    private fun parseInvitation(obj: JsonObject): CoachingInvitation? {
        val id = obj["id"]?.strSafe() ?: return null
        val trainerId = obj["trainer_user_id"]?.strSafe() ?: return null
        val token = obj["token"]?.strSafe() ?: return null
        val expiresAt = parseEpochMillis(obj["expires_at"]) ?: return null
        val createdAt = parseEpochMillis(obj["created_at"]) ?: 0L
        return CoachingInvitation(
            id = id,
            trainerUserId = trainerId,
            token = token,
            expiresAt = expiresAt,
            maxUses = obj["max_uses"]?.intSafe() ?: 1,
            currentUses = obj["current_uses"]?.intSafe() ?: 0,
            usedByUserId = obj["used_by_user_id"]?.strSafe(),
            usedAt = parseEpochMillis(obj["used_at"]),
            createdAt = createdAt,
        )
    }

    private fun parseRelationship(obj: JsonObject): CoachingRelationship? {
        val id = obj["id"]?.strSafe() ?: return null
        val trainerId = obj["trainer_user_id"]?.strSafe() ?: return null
        val clientId = obj["client_user_id"]?.strSafe() ?: return null
        val startedAt = parseEpochMillis(obj["started_at"]) ?: 0L
        val updatedAt = parseEpochMillis(obj["updated_at"]) ?: startedAt
        return CoachingRelationship(
            id = id,
            trainerUserId = trainerId,
            clientUserId = clientId,
            status = RelationshipStatus.fromWire(obj["status"]?.strSafe()),
            shareScope = decodeShareScope(obj["share_scope"]),
            startedAt = startedAt,
            acceptedAt = parseEpochMillis(obj["accepted_at"]),
            endedAt = parseEpochMillis(obj["ended_at"]),
            updatedAt = updatedAt,
            deletedAt = parseEpochMillis(obj["deleted_at"]),
        )
    }

    private fun parseNote(obj: JsonObject): CoachNote? {
        val id = obj["id"]?.strSafe() ?: return null
        val trainerId = obj["trainer_user_id"]?.strSafe() ?: return null
        val clientId = obj["client_user_id"]?.strSafe() ?: return null
        val body = obj["body"]?.strSafe() ?: return null
        val createdAt = parseEpochMillis(obj["created_at"]) ?: 0L
        val updatedAt = parseEpochMillis(obj["updated_at"]) ?: createdAt
        return CoachNote(
            id = id,
            trainerUserId = trainerId,
            clientUserId = clientId,
            sessionId = obj["session_id"]?.strSafe(),
            body = body,
            createdAt = createdAt,
            updatedAt = updatedAt,
            deletedAt = parseEpochMillis(obj["deleted_at"]),
        )
    }

    private fun encodeShareScope(scope: ShareScope): JsonObject = buildJsonObject {
        put("routines", scope.routines)
        put("exercises", scope.exercises)
        put("mesocycles", scope.mesocycles)
        put("sessions", scope.sessions)
        put("bodyweight", scope.bodyweight)
        put("measurements", scope.measurements)
        put(
            "allowEdit",
            buildJsonObject {
                put("routines", scope.allowEdit.routines)
                put("exercises", scope.allowEdit.exercises)
                put("mesocycles", scope.allowEdit.mesocycles)
            },
        )
    }

    private fun decodeShareScope(el: JsonElement?): ShareScope {
        val obj = el as? JsonObject ?: return ShareScope.DEFAULT
        val allowObj = obj["allowEdit"] as? JsonObject
        val routines = obj["routines"]?.boolSafe() ?: ShareScope.DEFAULT.routines
        val exercises = obj["exercises"]?.boolSafe() ?: ShareScope.DEFAULT.exercises
        val mesocycles = obj["mesocycles"]?.boolSafe() ?: ShareScope.DEFAULT.mesocycles
        return ShareScope(
            routines = routines,
            exercises = exercises,
            mesocycles = mesocycles,
            sessions = obj["sessions"]?.boolSafe() ?: ShareScope.DEFAULT.sessions,
            bodyweight = obj["bodyweight"]?.boolSafe() ?: ShareScope.DEFAULT.bodyweight,
            measurements = obj["measurements"]?.boolSafe() ?: ShareScope.DEFAULT.measurements,
            allowEdit = ShareScopeAllowEdit(
                routines = routines && (allowObj?.get("routines")?.boolSafe() ?: false),
                exercises = exercises && (allowObj?.get("exercises")?.boolSafe() ?: false),
                mesocycles = mesocycles && (allowObj?.get("mesocycles")?.boolSafe() ?: false),
            ),
        )
    }

    private fun buildUpsertEntityBody(
        id: String,
        userId: String,
        data: JsonObject,
        updatedAt: Long,
    ): String = buildJsonObject {
        put("id", id)
        put("user_id", userId)
        put("data", data)
        put("updated_at", updatedAt)
        put("deleted_at", JsonNull)
    }.toString()

    private fun parseJsonArray(raw: String): JsonArray {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return JsonArray(emptyList())
        return runCatching { json.parseToJsonElement(trimmed).jsonArray }
            .getOrElse {
                throw CoachingException(CoachingErrorCode.SERVER, "Expected JSON array response", it)
            }
    }

    private fun extractErrorText(rawBody: String): String {
        val obj = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull() ?: return rawBody.take(160)
        return obj["message"]?.strSafe()
            ?: obj["error_description"]?.strSafe()
            ?: obj["error"]?.strSafe()
            ?: obj["hint"]?.strSafe()
            ?: rawBody.take(160)
    }

    private fun parseEpochMillis(el: JsonElement?): Long? {
        if (el == null || el is JsonNull) return null
        val p = el as? JsonPrimitive ?: return null
        p.longOrNull?.let { return it }
        val str = if (p.isString) p.content.trim() else return null
        if (str.isEmpty()) return null
        str.toLongOrNull()?.let { return it }
        return runCatching { Instant.parse(str).toEpochMilli() }.getOrNull()
    }

    private fun generateUrlSafeToken(length: Int): String = buildString(length) {
        repeat(length) {
            append(TOKEN_ALPHABET[random.nextInt(TOKEN_ALPHABET.length)])
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun JsonElement.strSafe(): String? {
        val p = this as? JsonPrimitive ?: return null
        return if (p.isString) p.content else null
    }

    private fun JsonElement.boolSafe(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
    private fun JsonElement.intSafe(): Int? = (this as? JsonPrimitive)?.intOrNull

    private companion object {
        const val DAY_MS = 86_400_000L
        const val TOKEN_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        const val RELATIONSHIP_SELECT =
            "id,trainer_user_id,client_user_id,status,share_scope,started_at,accepted_at,ended_at,updated_at,deleted_at"
        const val NOTE_SELECT =
            "id,trainer_user_id,client_user_id,session_id,body,created_at,updated_at,deleted_at"
    }
}
