package com.forge.workout.data.coaching

import com.forge.workout.data.auth.TrainerProfile
import com.forge.workout.data.auth.UserProfile
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.WorkoutSessionWithDetails

enum class AppView(val wireName: String) {
    CLIENT("client"),
    TRAINER("trainer");

    companion object {
        fun fromWire(raw: String?): AppView = when (raw) {
            "trainer" -> TRAINER
            else -> CLIENT
        }
    }
}

enum class RelationshipStatus(val wireName: String) {
    PENDING("pending"),
    ACTIVE("active"),
    PAUSED("paused"),
    ENDED("ended");

    companion object {
        fun fromWire(raw: String?): RelationshipStatus = when (raw) {
            "pending" -> PENDING
            "paused" -> PAUSED
            "ended" -> ENDED
            else -> ACTIVE
        }
    }
}

enum class ShareCategory {
    ROUTINES,
    EXERCISES,
    MESOCYCLES,
    SESSIONS,
    BODYWEIGHT,
    MEASUREMENTS,
}

enum class AllowEditCategory {
    ROUTINES,
    EXERCISES,
    MESOCYCLES,
}

data class ShareScopeAllowEdit(
    val routines: Boolean = false,
    val exercises: Boolean = false,
    val mesocycles: Boolean = false,
)

data class ShareScope(
    val routines: Boolean = true,
    val exercises: Boolean = true,
    val mesocycles: Boolean = true,
    val sessions: Boolean = true,
    val bodyweight: Boolean = true,
    val measurements: Boolean = true,
    val allowEdit: ShareScopeAllowEdit = ShareScopeAllowEdit(),
) {
    fun isShared(category: ShareCategory): Boolean = when (category) {
        ShareCategory.ROUTINES -> routines
        ShareCategory.EXERCISES -> exercises
        ShareCategory.MESOCYCLES -> mesocycles
        ShareCategory.SESSIONS -> sessions
        ShareCategory.BODYWEIGHT -> bodyweight
        ShareCategory.MEASUREMENTS -> measurements
    }

    fun isEditable(category: AllowEditCategory): Boolean = when (category) {
        AllowEditCategory.ROUTINES -> routines && allowEdit.routines
        AllowEditCategory.EXERCISES -> exercises && allowEdit.exercises
        AllowEditCategory.MESOCYCLES -> mesocycles && allowEdit.mesocycles
    }

    fun withReadFlag(category: ShareCategory, enabled: Boolean): ShareScope = when (category) {
        ShareCategory.ROUTINES -> copy(
            routines = enabled,
            allowEdit = if (enabled) allowEdit else allowEdit.copy(routines = false),
        )
        ShareCategory.EXERCISES -> copy(
            exercises = enabled,
            allowEdit = if (enabled) allowEdit else allowEdit.copy(exercises = false),
        )
        ShareCategory.MESOCYCLES -> copy(
            mesocycles = enabled,
            allowEdit = if (enabled) allowEdit else allowEdit.copy(mesocycles = false),
        )
        ShareCategory.SESSIONS -> copy(sessions = enabled)
        ShareCategory.BODYWEIGHT -> copy(bodyweight = enabled)
        ShareCategory.MEASUREMENTS -> copy(measurements = enabled)
    }

    fun withAllowEditFlag(category: AllowEditCategory, enabled: Boolean): ShareScope = when (category) {
        AllowEditCategory.ROUTINES -> copy(
            allowEdit = allowEdit.copy(routines = enabled && routines),
        )
        AllowEditCategory.EXERCISES -> copy(
            allowEdit = allowEdit.copy(exercises = enabled && exercises),
        )
        AllowEditCategory.MESOCYCLES -> copy(
            allowEdit = allowEdit.copy(mesocycles = enabled && mesocycles),
        )
    }

    companion object {
        val DEFAULT = ShareScope()
    }
}

data class CoachingRelationship(
    val id: String,
    val trainerUserId: String,
    val clientUserId: String,
    val status: RelationshipStatus,
    val shareScope: ShareScope,
    val startedAt: Long,
    val acceptedAt: Long?,
    val endedAt: Long?,
    val updatedAt: Long,
    val deletedAt: Long?,
)

data class CoachingInvitation(
    val id: String,
    val trainerUserId: String,
    val token: String,
    val expiresAt: Long,
    val maxUses: Int,
    val currentUses: Int,
    val usedByUserId: String?,
    val usedAt: Long?,
    val createdAt: Long,
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = expiresAt <= nowMs
    fun isExhausted(): Boolean = currentUses >= maxUses
    fun isUsable(nowMs: Long = System.currentTimeMillis()): Boolean = !isExpired(nowMs) && !isExhausted()
}

data class CoachNote(
    val id: String,
    val trainerUserId: String,
    val clientUserId: String,
    val sessionId: String?,
    val body: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
)

data class CoachClientView(
    val relationship: CoachingRelationship,
    val profile: UserProfile?,
)

data class ClientTrainerView(
    val relationship: CoachingRelationship,
    val profile: UserProfile?,
    val trainerProfile: TrainerProfile?,
) {
    fun displayName(): String {
        val biz = trainerProfile?.businessName?.trim().orEmpty()
        if (biz.isNotEmpty()) return biz
        val name = profile?.displayName?.trim().orEmpty()
        if (name.isNotEmpty()) return name
        return relationship.trainerUserId.take(8)
    }
}

data class ClientDataSnapshot(
    val routines: List<RoutineWithExercises> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
    val mesocycles: List<Mesocycle> = emptyList(),
    val sessions: List<WorkoutSessionWithDetails> = emptyList(),
    val bodyweight: List<BodyweightEntry> = emptyList(),
    val measurements: List<BodyMeasurementEntry> = emptyList(),
)

data class AcceptInvitationResult(
    val relationshipId: String,
    val reused: Boolean,
)

enum class CoachingErrorCode {
    NOT_FOUND,
    EXPIRED,
    EXHAUSTED,
    SELF_INVITATION,
    UNAUTHORIZED,
    MISSING_TOKEN,
    FORBIDDEN,
    NETWORK,
    SERVER,
    UNKNOWN,
}

class CoachingException(
    val code: CoachingErrorCode,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

object InviteTokenParser {
    private val RAW_TOKEN_REGEX = Regex("^[A-Za-z0-9_-]{12,128}$")
    private val URL_INVITE_REGEX = Regex("(?:com\\.forge\\.workout://invite/|/invite/)([A-Za-z0-9_-]{6,128})")
    private val QUERY_TOKEN_REGEX = Regex("[?&]token=([A-Za-z0-9_-]{6,128})")

    fun extractToken(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (RAW_TOKEN_REGEX.matches(trimmed)) {
            return trimmed
        }
        val queryMatch = QUERY_TOKEN_REGEX.find(trimmed)
        if (queryMatch != null && trimmed.contains("invite")) {
            return queryMatch.groupValues[1]
        }
        val urlMatch = URL_INVITE_REGEX.find(trimmed)
        if (urlMatch != null) {
            return urlMatch.groupValues[1]
        }
        return null
    }

    fun buildShareUrl(token: String): String = "com.forge.workout://invite/$token"
}
