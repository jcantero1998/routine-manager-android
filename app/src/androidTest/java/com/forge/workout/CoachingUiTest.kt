package com.forge.workout

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forge.workout.data.auth.AuthSession
import com.forge.workout.data.auth.AuthUser
import com.forge.workout.data.auth.TrainerProfile
import com.forge.workout.data.auth.UserProfile
import com.forge.workout.data.coaching.AcceptInvitationResult
import com.forge.workout.data.coaching.ClientDataSnapshot
import com.forge.workout.data.coaching.ClientTrainerView
import com.forge.workout.data.coaching.CoachClientView
import com.forge.workout.data.coaching.CoachNote
import com.forge.workout.data.coaching.CoachingApi
import com.forge.workout.data.coaching.CoachingErrorCode
import com.forge.workout.data.coaching.CoachingException
import com.forge.workout.data.coaching.CoachingInvitation
import com.forge.workout.data.coaching.CoachingRelationship
import com.forge.workout.data.coaching.RelationshipStatus
import com.forge.workout.data.coaching.ShareScope
import com.forge.workout.data.coaching.ShareScopeAllowEdit
import com.forge.workout.data.local.UserProfileEntity
import com.forge.workout.domain.model.AppLanguage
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
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CoachingUiTest {

    private class FakeCoachingApi : CoachingApi {
        val invitations = mutableListOf<CoachingInvitation>()
        val clients = mutableListOf<CoachClientView>()
        val trainers = mutableListOf<ClientTrainerView>()
        val snapshots = mutableMapOf<String, ClientDataSnapshot>()
        val notes = mutableListOf<CoachNote>()

        override suspend fun createInvitation(expiresInDays: Int, maxUses: Int): CoachingInvitation {
            val inv = CoachingInvitation(
                id = "inv-${invitations.size + 1}",
                trainerUserId = "coach-uid",
                token = "tok_test_generated_${invitations.size + 1}",
                expiresAt = System.currentTimeMillis() + expiresInDays * 86_400_000L,
                maxUses = maxUses,
                currentUses = 0,
                usedByUserId = null,
                usedAt = null,
                createdAt = System.currentTimeMillis(),
            )
            invitations.add(0, inv)
            return inv
        }

        override suspend fun listMyInvitations(): List<CoachingInvitation> = invitations.toList()
        override suspend fun revokeInvitation(invitationId: String) {
            invitations.removeAll { it.id == invitationId }
        }

        override suspend fun acceptInvitation(token: String): AcceptInvitationResult {
            if (token == "invalid_expired_tok") {
                throw CoachingException(CoachingErrorCode.EXPIRED, "expired")
            }
            return AcceptInvitationResult(relationshipId = "rel-joined-1", reused = false)
        }

        override suspend fun listMyClients(): List<CoachClientView> = clients.toList()
        override suspend fun listMyTrainers(): List<ClientTrainerView> = trainers.toList()

        override suspend fun updateShareScope(relationshipId: String, shareScope: ShareScope): CoachingRelationship {
            val idx = trainers.indexOfFirst { it.relationship.id == relationshipId }
            val updated = trainers[idx].relationship.copy(shareScope = shareScope)
            trainers[idx] = trainers[idx].copy(relationship = updated)
            return updated
        }

        override suspend fun updateRelationshipStatus(
            relationshipId: String,
            status: RelationshipStatus,
        ): CoachingRelationship {
            val idx = clients.indexOfFirst { it.relationship.id == relationshipId }
            val updated = clients[idx].relationship.copy(status = status)
            clients[idx] = clients[idx].copy(relationship = updated)
            return updated
        }

        override suspend fun endRelationship(relationshipId: String): CoachingRelationship {
            val idx = trainers.indexOfFirst { it.relationship.id == relationshipId }
            val rel = if (idx >= 0) trainers.removeAt(idx).relationship else clients.removeAt(
                clients.indexOfFirst { it.relationship.id == relationshipId },
            ).relationship
            return rel.copy(status = RelationshipStatus.ENDED)
        }

        override suspend fun loadClientData(clientUserId: String): ClientDataSnapshot =
            snapshots[clientUserId] ?: ClientDataSnapshot()

        override suspend fun listNotes(clientUserId: String, sessionId: String?): List<CoachNote> =
            notes.filter { it.clientUserId == clientUserId && it.sessionId == sessionId }

        override suspend fun createNote(clientUserId: String, sessionId: String?, body: String): CoachNote {
            val note = CoachNote(
                id = "note-${notes.size + 1}",
                trainerUserId = "coach-uid",
                clientUserId = clientUserId,
                sessionId = sessionId,
                body = body,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                deletedAt = null,
            )
            notes.add(0, note)
            return note
        }

        override suspend fun deleteNote(noteId: String) {
            notes.removeAll { it.id == noteId }
        }

        override suspend fun createClientRoutine(clientUserId: String, routine: RoutineWithExercises): RoutineWithExercises {
            val snap = snapshots[clientUserId] ?: ClientDataSnapshot()
            snapshots[clientUserId] = snap.copy(routines = snap.routines + routine)
            return routine
        }

        override suspend fun updateClientRoutine(clientUserId: String, routine: RoutineWithExercises): RoutineWithExercises {
            val snap = snapshots[clientUserId] ?: ClientDataSnapshot()
            snapshots[clientUserId] = snap.copy(
                routines = snap.routines.map { if (it.routine.id == routine.routine.id) routine else it },
            )
            return routine
        }

        override suspend fun deleteClientRoutine(clientUserId: String, routine: RoutineWithExercises) {
            val snap = snapshots[clientUserId] ?: ClientDataSnapshot()
            snapshots[clientUserId] = snap.copy(
                routines = snap.routines.filterNot { it.routine.id == routine.routine.id },
            )
        }

        override suspend fun createClientExercise(clientUserId: String, exercise: Exercise): Exercise = exercise
        override suspend fun updateClientExercise(clientUserId: String, exercise: Exercise): Exercise = exercise
        override suspend fun deleteClientExercise(clientUserId: String, exercise: Exercise) = Unit
        override suspend fun createClientMesocycle(clientUserId: String, mesocycle: Mesocycle): Mesocycle = mesocycle
        override suspend fun updateClientMesocycle(clientUserId: String, mesocycle: Mesocycle): Mesocycle = mesocycle
        override suspend fun deleteClientMesocycle(clientUserId: String, mesocycle: Mesocycle) = Unit
        override suspend fun reorderClientMesocycles(clientUserId: String, changed: List<Mesocycle>): List<Mesocycle> = changed
    }

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var app: ForgeApplication
    private lateinit var enCtx: Context
    private lateinit var fakeApi: FakeCoachingApi

    private fun str(resId: Int, vararg args: Any): String = enCtx.getString(resId, *args)

    @Before
    fun setUp() {
        fakeApi = FakeCoachingApi()
        runBlocking {
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            app = ctx.applicationContext as ForgeApplication
            val c = app.container
            c.syncBootstrap.setPausedForTest(true)
            c.setCoachingApiForTest(fakeApi)
            c.authManager.setSessionForTest(null)
            c.syncMetadataStorage.setLastSyncedUserId(null)
            c.syncMetadataStorage.clearSeededUsers()
            c.backupManager.resetAllLocalData()
            c.settingsRepository.updateSettings { it.copy(language = AppLanguage.EN) }
            c.loadStarterCatalog(includeSampleRoutines = true)
            enCtx = c.localizedContext(AppLanguage.EN)

            val now = System.currentTimeMillis()
            c.syncMetadataStorage.markUserSeeded("coach-uid")
            c.authManager.setSessionForTest(
                AuthSession(
                    accessToken = "fake-jwt",
                    refreshToken = "fake-ref",
                    expiresAtEpochSec = now / 1000L + 3600L,
                    user = AuthUser("coach-uid", "coach@forge.fit"),
                ),
            )
            c.database.userProfileDao().upsert(
                UserProfileEntity(
                    id = "coach-uid",
                    displayName = "Coach Carlos",
                    isTrainer = false,
                    profileCreatedAt = now,
                    profileUpdatedAt = now,
                ),
            )
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.nav_home), ignoreCase = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    @After
    fun tearDown() {
        runBlocking {
            app.container.setCoachingApiForTest(null)
            app.container.authManager.setSessionForTest(null)
            app.container.syncMetadataStorage.setLastSyncedUserId(null)
            app.container.syncMetadataStorage.clearSeededUsers()
            app.container.syncBootstrap.setPausedForTest(false)
        }
    }

    @Test
    fun clientFlow_trainerActivationMyTrainersPermissionsAndInviteRedeem() {
        fakeApi.trainers.add(
            ClientTrainerView(
                relationship = CoachingRelationship(
                    id = "rel-tr-1",
                    trainerUserId = "mentor-1",
                    clientUserId = "coach-uid",
                    status = RelationshipStatus.ACTIVE,
                    shareScope = ShareScope.DEFAULT.copy(
                        allowEdit = ShareScopeAllowEdit(routines = true, exercises = false, mesocycles = false),
                    ),
                    startedAt = 1000L,
                    acceptedAt = 1000L,
                    endedAt = null,
                    updatedAt = 1000L,
                    deletedAt = null,
                ),
                profile = UserProfile(id = "mentor-1", displayName = "Elena"),
                trainerProfile = TrainerProfile(id = "mentor-1", businessName = "Atlas Coaching", bio = "Strength"),
            ),
        )

        // Open Settings -> Account
        composeRule.onNode(hasContentDescription(str(R.string.home_settings_desc))).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("coach@forge.fit").performClick()
        composeRule.waitForIdle()

        // Enable "I am a trainer" toggle & save trainer profile
        composeRule.onNodeWithText(str(R.string.account_trainer_toggle_title)).performScrollTo()
        composeRule.onNode(
            androidx.compose.ui.test.SemanticsMatcher.expectValue(
                androidx.compose.ui.semantics.SemanticsProperties.Role,
                androidx.compose.ui.semantics.Role.Switch,
            ),
        ).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(str(R.string.account_trainer_business_label))
            .performScrollTo()
            .performTextReplacement("Forge Lab Coaching")
        Espresso.closeSoftKeyboard()
        composeRule.onNodeWithText(str(R.string.account_trainer_save_cta))
            .performScrollTo()
            .performClick()

        composeRule.waitUntil(5_000) {
            app.container.appModeManager.canSwitchToTrainer.value
        }

        // Open My Trainers from Account
        composeRule.onNodeWithText(str(R.string.my_trainers_title))
            .performScrollTo()
            .performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Atlas Coaching").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Atlas Coaching").assertIsDisplayed()

        // Disable "Routines" read sharing and verify allowEdit.routines auto-disables
        val switches = composeRule.onAllNodes(
            androidx.compose.ui.test.SemanticsMatcher.expectValue(
                androidx.compose.ui.semantics.SemanticsProperties.Role,
                androidx.compose.ui.semantics.Role.Switch,
            ),
        )
        switches.onFirst().performClick()
        composeRule.waitForIdle()
        val updatedScope = fakeApi.trainers.first().relationship.shareScope
        assertFalse(updatedScope.routines)
        assertFalse(updatedScope.allowEdit.routines)

        // Join trainer dialog -> submit invite code -> accepted screen
        composeRule.onNode(hasContentDescription(str(R.string.my_trainers_join_cta))).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(str(R.string.invite_code_label))
            .performTextReplacement("com.forge.workout://invite/AbCdEfGh123456")
        Espresso.closeSoftKeyboard()
        composeRule.onNodeWithText(str(R.string.invite_accept_cta)).performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.invite_accepted_title)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.invite_accepted_title)).assertIsDisplayed()
    }

    @Test
    fun trainerPortalFlow_invitationsClientDetailNotesAndCatalogEdit() {
        val now = System.currentTimeMillis()
        runBlocking {
            app.container.database.userProfileDao().upsert(
                UserProfileEntity(
                    id = "coach-uid",
                    displayName = "Coach Carlos",
                    isTrainer = true,
                    trainerBusinessName = "Iron Peak",
                    profileCreatedAt = now,
                    profileUpdatedAt = now,
                    trainerCreatedAt = now,
                    trainerUpdatedAt = now,
                ),
            )
        }
        val ex = Exercise(id = "cex-1", name = "Romanian Deadlift", kind = ExerciseKind.WEIGHT_REPS, createdAt = now, updatedAt = now)
        val sess = WorkoutSessionWithDetails(
            session = WorkoutSession(
                id = "csess-1",
                routineNameSnapshot = "Lower A",
                status = SessionStatus.COMPLETED,
                startedAt = now - 3_600_000L,
                endedAt = now - 1_200_000L,
            ),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry(
                        id = "ce-1",
                        sessionId = "csess-1",
                        exerciseId = "cex-1",
                        position = 0,
                        exerciseNameSnapshot = "Romanian Deadlift",
                        exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                    ),
                    sets = listOf(
                        LoggedSet(
                            id = "cst-1",
                            sessionEntryId = "ce-1",
                            position = 0,
                            weightKg = 110.0,
                            reps = 8,
                            completedAt = now - 2_000_000L,
                        ),
                    ),
                ),
            ),
        )
        fakeApi.clients.add(
            CoachClientView(
                relationship = CoachingRelationship(
                    id = "rel-c1",
                    trainerUserId = "coach-uid",
                    clientUserId = "athlete-1",
                    status = RelationshipStatus.ACTIVE,
                    shareScope = ShareScope(
                        routines = true,
                        exercises = true,
                        mesocycles = true,
                        sessions = true,
                        bodyweight = true,
                        measurements = false,
                        allowEdit = ShareScopeAllowEdit(routines = true, exercises = false, mesocycles = false),
                    ),
                    startedAt = now - 10_000L,
                    acceptedAt = now - 10_000L,
                    endedAt = null,
                    updatedAt = now,
                    deletedAt = null,
                ),
                profile = UserProfile(id = "athlete-1", displayName = "Sofia Morales"),
            ),
        )
        fakeApi.snapshots["athlete-1"] = ClientDataSnapshot(
            exercises = listOf(ex),
            bodyweight = listOf(BodyweightEntry(id = "cbw-1", takenAt = now - 86_400_000L, weightKg = 64.2)),
            sessions = listOf(sess),
        )

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.app_mode_coach_chip)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.app_mode_coach_chip)).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Sofia Morales").fetchSemanticsNodes().isNotEmpty()
        }

        // Open Invitations tab and generate an invitation
        composeRule.onNodeWithText(str(R.string.nav_coach_invitations)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(str(R.string.coach_invite_generate_cta)).performClick()
        composeRule.waitUntil(5_000) { fakeApi.invitations.size == 1 }
        composeRule.onAllNodesWithText(str(R.string.coach_invite_copy_cta)).assertCountEquals(1)

        // Switch back to Clients tab & open Sofia Morales
        composeRule.onNodeWithText(str(R.string.nav_coach_clients)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sofia Morales").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("64.2 kg").fetchSemanticsNodes().isNotEmpty()
        }

        // Add general coach note
        composeRule.onNodeWithText(str(R.string.coach_notes_input_label))
            .performScrollTo()
            .performTextReplacement("Keep eccentric controlled")
        Espresso.closeSoftKeyboard()
        composeRule.onNodeWithText(str(R.string.coach_notes_add_cta)).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Keep eccentric controlled").fetchSemanticsNodes().isNotEmpty()
        }

        // Check Metrics tab: bodyweight shown, measurements not shared
        composeRule.onNodeWithText(str(R.string.coach_tab_metrics))
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(str(R.string.coach_share_off_measurements))
            .performScrollTo()
            .assertIsDisplayed()

        // Switch to Routines tab and create a client routine
        composeRule.onNodeWithText(str(R.string.coaching_share_routines))
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(str(R.string.coach_routine_new_cta))
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(str(R.string.routine_builder_name_label))
            .performTextReplacement("Lower Strength")
        Espresso.closeSoftKeyboard()
        composeRule.onNodeWithText(str(R.string.common_save)).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Lower Strength").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, fakeApi.snapshots["athlete-1"]?.routines?.size)

        // Open Sessions -> tap Lower A -> verify session detail & add session note
        composeRule.onNodeWithText(str(R.string.coaching_share_sessions))
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Lower A")
            .performScrollTo()
            .performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Romanian Deadlift").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Romanian Deadlift").assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.coach_notes_input_label))
            .performScrollTo()
            .performTextReplacement("Strong lockout")
        Espresso.closeSoftKeyboard()
        composeRule.onNodeWithText(str(R.string.coach_notes_add_cta)).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Strong lockout").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(fakeApi.notes.any { it.sessionId == "csess-1" && it.body == "Strong lockout" })
    }
}
