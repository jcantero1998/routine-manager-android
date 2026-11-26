package com.forge.workout.data.coaching

import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.RoutineWithExercises

interface CoachingApi {
    suspend fun createInvitation(expiresInDays: Int = 14, maxUses: Int = 1): CoachingInvitation
    suspend fun listMyInvitations(): List<CoachingInvitation>
    suspend fun revokeInvitation(invitationId: String)
    suspend fun acceptInvitation(token: String): AcceptInvitationResult

    suspend fun listMyClients(): List<CoachClientView>
    suspend fun listMyTrainers(): List<ClientTrainerView>
    suspend fun updateShareScope(relationshipId: String, shareScope: ShareScope): CoachingRelationship
    suspend fun updateRelationshipStatus(relationshipId: String, status: RelationshipStatus): CoachingRelationship
    suspend fun endRelationship(relationshipId: String): CoachingRelationship

    suspend fun loadClientData(clientUserId: String): ClientDataSnapshot

    suspend fun listNotes(clientUserId: String, sessionId: String? = null): List<CoachNote>
    suspend fun createNote(clientUserId: String, sessionId: String? = null, body: String): CoachNote
    suspend fun deleteNote(noteId: String)

    suspend fun createClientRoutine(clientUserId: String, routine: RoutineWithExercises): RoutineWithExercises
    suspend fun updateClientRoutine(clientUserId: String, routine: RoutineWithExercises): RoutineWithExercises
    suspend fun deleteClientRoutine(clientUserId: String, routine: RoutineWithExercises)

    suspend fun createClientExercise(clientUserId: String, exercise: Exercise): Exercise
    suspend fun updateClientExercise(clientUserId: String, exercise: Exercise): Exercise
    suspend fun deleteClientExercise(clientUserId: String, exercise: Exercise)

    suspend fun createClientMesocycle(clientUserId: String, mesocycle: Mesocycle): Mesocycle
    suspend fun updateClientMesocycle(clientUserId: String, mesocycle: Mesocycle): Mesocycle
    suspend fun deleteClientMesocycle(clientUserId: String, mesocycle: Mesocycle)
    suspend fun reorderClientMesocycles(clientUserId: String, changed: List<Mesocycle>): List<Mesocycle>
}
