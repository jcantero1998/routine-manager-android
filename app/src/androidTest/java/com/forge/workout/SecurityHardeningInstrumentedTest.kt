package com.forge.workout

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.security.NetworkSecurityPolicy
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.content.FileProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forge.workout.data.ai.AiChatClient
import com.forge.workout.data.ai.AiConfig
import com.forge.workout.data.ai.ChatMessage
import com.forge.workout.data.ai.DEFAULT_AI_MODEL
import com.forge.workout.data.ai.GeminiTurn
import com.forge.workout.data.ai.ToolCall
import com.forge.workout.data.ai.ToolDefinition
import com.forge.workout.data.auth.AuthSession
import com.forge.workout.data.auth.AuthState
import com.forge.workout.data.auth.AuthUser
import com.forge.workout.data.coaching.AcceptInvitationResult
import com.forge.workout.data.coaching.ClientDataSnapshot
import com.forge.workout.data.coaching.ClientTrainerView
import com.forge.workout.data.coaching.CoachClientView
import com.forge.workout.data.coaching.CoachNote
import com.forge.workout.data.coaching.CoachingApi
import com.forge.workout.data.coaching.CoachingInvitation
import com.forge.workout.data.coaching.CoachingRelationship
import com.forge.workout.data.coaching.RelationshipStatus
import com.forge.workout.data.coaching.ShareScope
import com.forge.workout.data.security.KeystoreAesGcmCipher
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.service.RestTimerAlarmReceiver
import com.forge.workout.widget.ActiveWorkoutWidgetActionReceiver
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecurityHardeningInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var app: ForgeApplication
    private lateinit var targetContext: Context
    private lateinit var enCtx: Context

    private fun str(resId: Int, vararg args: Any): String = enCtx.getString(resId, *args)

    private fun deliverNewIntent(uriString: String) {
        val incoming = Intent(Intent.ACTION_VIEW, Uri.parse(uriString))
        composeRule.activityRule.scenario.onActivity { activity ->
            val originalIntent = activity.intent
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(activity, incoming)
            activity.intent = originalIntent
        }
    }

    private fun isFlagSecureSet(): Boolean {
        var secured = false
        composeRule.activityRule.scenario.onActivity { activity ->
            secured = (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        }
        return secured
    }

    @Before
    fun setUp() {
        runBlocking {
            targetContext = InstrumentationRegistry.getInstrumentation().targetContext
            app = targetContext.applicationContext as ForgeApplication
            val c = app.container
            c.syncBootstrap.setPausedForTest(true)
            c.setCoachingApiForTest(null)
            c.setAiChatClientForTest(null)
            c.authManager.setSessionForTest(null)
            c.syncMetadataStorage.setLastSyncedUserId(null)
            c.syncMetadataStorage.clearSeededUsers()
            c.backupManager.resetAllLocalData()
            c.aiAssistantController.clearAll()
            c.aiConfigStorage.clearApiKey()
            c.aiConfigStorage.setModel(DEFAULT_AI_MODEL)
            c.settingsRepository.updateSettings { it.copy(language = AppLanguage.EN) }
            c.loadStarterCatalog(includeSampleRoutines = true)
            enCtx = c.localizedContext(AppLanguage.EN)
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
            val c = app.container
            c.setCoachingApiForTest(null)
            c.setAiChatClientForTest(null)
            c.authManager.setSessionForTest(null)
            c.authTokenStorage.clearSession()
            c.syncMetadataStorage.setLastSyncedUserId(null)
            c.syncMetadataStorage.clearSeededUsers()
            c.aiAssistantController.clearAll()
            c.aiConfigStorage.clearApiKey()
            c.aiConfigStorage.setModel(DEFAULT_AI_MODEL)
            c.syncBootstrap.setPausedForTest(false)
        }
    }

    @Test
    fun unsolicitedOAuthImplicitDeepLink_isRejectedWithoutOverwritingSession() {
        val nowSec = System.currentTimeMillis() / 1000L
        runBlocking {
            app.container.authManager.setSessionForTest(
                AuthSession(
                    accessToken = "victim-jwt",
                    refreshToken = "victim-refresh",
                    expiresAtEpochSec = nowSec + 3600L,
                    user = AuthUser(id = "victim-uid", email = "victim@forge.fit"),
                ),
            )
        }

        deliverNewIntent(
            "com.forge.workout://auth/callback#access_token=attacker_jwt&refresh_token=attacker_ref&expires_in=3600",
        )
        composeRule.waitForIdle()

        val stateAfterAttack = app.container.authManager.authState.value
        assertTrue(stateAfterAttack is AuthState.SignedIn)
        assertEquals("victim-uid", (stateAfterAttack as AuthState.SignedIn).user.id)
        val persistedToken = runBlocking { app.container.authTokenStorage.loadSession()?.accessToken }
        assertNotEquals("attacker_jwt", persistedToken)
        assertEquals("victim-jwt", persistedToken)

        // Signed-out unsolicited recovery implicit link without initiating sendPasswordReset().
        runBlocking { app.container.authManager.setSessionForTest(null) }
        deliverNewIntent(
            "com.forge.workout://auth/reset#access_token=attacker_jwt&refresh_token=attacker_ref&type=recovery",
        )
        composeRule.waitForIdle()
        assertEquals(AuthState.SignedOut, app.container.authManager.authState.value)
    }

    @Test
    fun coachingInviteDeepLink_doesNotAutoAcceptUntilExplicitConfirmation() {
        val acceptedTokens = mutableListOf<String>()
        val fakeApi = object : CoachingApi {
            override suspend fun createInvitation(expiresInDays: Int, maxUses: Int): CoachingInvitation =
                error("unused")
            override suspend fun listMyInvitations(): List<CoachingInvitation> = emptyList()
            override suspend fun revokeInvitation(invitationId: String) = Unit
            override suspend fun acceptInvitation(token: String): AcceptInvitationResult {
                acceptedTokens.add(token)
                return AcceptInvitationResult(relationshipId = "rel-1", reused = false)
            }
            override suspend fun listMyClients(): List<CoachClientView> = emptyList()
            override suspend fun listMyTrainers(): List<ClientTrainerView> = emptyList()
            override suspend fun updateShareScope(relationshipId: String, shareScope: ShareScope): CoachingRelationship =
                error("unused")
            override suspend fun updateRelationshipStatus(
                relationshipId: String,
                status: RelationshipStatus,
            ): CoachingRelationship = error("unused")
            override suspend fun endRelationship(relationshipId: String): CoachingRelationship = error("unused")
            override suspend fun loadClientData(clientUserId: String): ClientDataSnapshot = ClientDataSnapshot()
            override suspend fun listNotes(clientUserId: String, sessionId: String?): List<CoachNote> = emptyList()
            override suspend fun createNote(clientUserId: String, sessionId: String?, body: String): CoachNote =
                error("unused")
            override suspend fun deleteNote(noteId: String) = Unit
            override suspend fun createClientRoutine(
                clientUserId: String,
                routine: RoutineWithExercises,
            ): RoutineWithExercises = routine
            override suspend fun updateClientRoutine(
                clientUserId: String,
                routine: RoutineWithExercises,
            ): RoutineWithExercises = routine
            override suspend fun deleteClientRoutine(clientUserId: String, routine: RoutineWithExercises) = Unit
            override suspend fun createClientExercise(clientUserId: String, exercise: Exercise): Exercise = exercise
            override suspend fun updateClientExercise(clientUserId: String, exercise: Exercise): Exercise = exercise
            override suspend fun deleteClientExercise(clientUserId: String, exercise: Exercise) = Unit
            override suspend fun createClientMesocycle(clientUserId: String, mesocycle: Mesocycle): Mesocycle = mesocycle
            override suspend fun updateClientMesocycle(clientUserId: String, mesocycle: Mesocycle): Mesocycle = mesocycle
            override suspend fun deleteClientMesocycle(clientUserId: String, mesocycle: Mesocycle) = Unit
            override suspend fun reorderClientMesocycles(
                clientUserId: String,
                changed: List<Mesocycle>,
            ): List<Mesocycle> = changed
        }

        val nowSec = System.currentTimeMillis() / 1000L
        runBlocking {
            app.container.setCoachingApiForTest(fakeApi)
            app.container.syncMetadataStorage.markUserSeeded("client-uid")
            app.container.authManager.setSessionForTest(
                AuthSession(
                    accessToken = "client-jwt",
                    refreshToken = "client-ref",
                    expiresAtEpochSec = nowSec + 3600L,
                    user = AuthUser(id = "client-uid", email = "client@forge.fit"),
                ),
            )
        }

        deliverNewIntent("com.forge.workout://invite/tok_deeplink_csrf_123")

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.invite_confirm_share_notice))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.invite_confirm_share_notice)).assertIsDisplayed()
        assertTrue("Invite deep link must not auto-accept", acceptedTokens.isEmpty())

        composeRule.onNodeWithText(str(R.string.invite_accept_cta)).performScrollTo().performClick()
        composeRule.waitUntil(5_000) { acceptedTokens.size == 1 }
        assertEquals(listOf("tok_deeplink_csrf_123"), acceptedTokens)
    }

    @Test
    fun destructiveAiTool_requiresNativeApprovalDialogBeforeMutatingRoom() {
        assertTrue(runBlocking { app.container.routineRepository.getAllWithExercises().isNotEmpty() })

        var callCount = 0
        val fakeClient = object : AiChatClient {
            override suspend fun generateContent(
                config: AiConfig,
                history: List<ChatMessage>,
                systemInstruction: String,
                tools: List<ToolDefinition>,
            ): GeminiTurn {
                callCount += 1
                return if (callCount % 2 == 1) {
                    GeminiTurn(
                        text = "",
                        toolCalls = listOf(
                            ToolCall("tc-del-$callCount", "clear_all_data", """{"confirm":true}"""),
                        ),
                    )
                } else {
                    GeminiTurn(text = "Finished turn $callCount")
                }
            }
        }
        app.container.setAiChatClientForTest(fakeClient)

        composeRule.onNodeWithText(str(R.string.home_assistant_desc)).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.assistant_title)).fetchSemanticsNodes().isNotEmpty()
        }

        // First attempt: user cancels destructive confirmation dialog -> data remains intact.
        composeRule.onNode(hasSetTextAction()).performTextInput("wipe")
        composeRule.onNode(hasContentDescription(str(R.string.assistant_send_aria))).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.assistant_destructive_confirm_title))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(runBlocking { app.container.routineRepository.getAllWithExercises().isNotEmpty() })

        composeRule.onNodeWithText(str(R.string.common_cancel)).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.assistant_destructive_confirm_title))
                .fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodesWithText("Finished turn 2").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(runBlocking { app.container.routineRepository.getAllWithExercises().isNotEmpty() })

        // Second attempt: user explicitly confirms -> destructive tool executes.
        composeRule.onNode(hasSetTextAction()).performTextInput("wipe again")
        composeRule.onNode(hasContentDescription(str(R.string.assistant_send_aria))).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.assistant_destructive_confirm_title))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.common_confirm)).performClick()
        composeRule.waitUntil(5_000) {
            runBlocking { app.container.routineRepository.getAllWithExercises().isEmpty() }
        }
    }

    @Test
    fun settingsScreen_revealingApiKey_togglesWindowFlagSecure() {
        composeRule.onNode(hasContentDescription(str(R.string.home_settings_desc))).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.settings_title)).fetchSemanticsNodes().isNotEmpty()
        }
        assertFalse(isFlagSecureSet())

        composeRule.onNodeWithText(str(R.string.settings_ai_key_label)).performScrollTo()
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(str(R.string.settings_ai_clear_history)).performScrollTo()
        composeRule.waitForIdle()

        composeRule.onNode(hasContentDescription(str(R.string.settings_ai_show_key))).performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodes(hasContentDescription(str(R.string.settings_ai_hide_key)))
                .fetchSemanticsNodes().isNotEmpty() && isFlagSecureSet()
        }
        assertTrue(isFlagSecureSet())

        composeRule.onNode(hasContentDescription(str(R.string.settings_ai_hide_key))).performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodes(hasContentDescription(str(R.string.settings_ai_show_key)))
                .fetchSemanticsNodes().isNotEmpty() && !isFlagSecureSet()
        }
        assertFalse(isFlagSecureSet())
    }

    @Test
    fun keystoreAesGcmCipher_roundTripsWithRandomizedIvAndEncryptedAuthStorageHidesPlaintext() {
        val testAlias = "forge_test_security_aes"
        val cipher = KeystoreAesGcmCipher(testAlias, "SecurityTest")
        try {
            val secret = "sensitive-token-value"
            val ct1 = cipher.encrypt(secret)
            val ct2 = cipher.encrypt(secret)
            assertTrue(ct1.isNotBlank() && ct2.isNotBlank())
            assertNotEquals("Randomized IV must produce distinct ciphertexts", ct1, ct2)
            assertEquals(secret, cipher.decrypt(ct1))
            assertEquals(secret, cipher.decrypt(ct2))
        } finally {
            runCatching {
                val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                if (ks.containsAlias(testAlias)) ks.deleteEntry(testAlias)
            }
        }

        val pkceVerifier = "pkce-secret-verifier-123"
        val recoveryEmail = "secret@example.com"
        runBlocking {
            app.container.authTokenStorage.savePkceVerifier(pkceVerifier)
            app.container.authTokenStorage.savePendingRecovery(recoveryEmail, System.currentTimeMillis() / 1000L + 600L)
            val rawPrefs = targetContext
                .getSharedPreferences("forge_auth_secure", Context.MODE_PRIVATE)
                .all
                .values
                .joinToString("\n")
            assertFalse(rawPrefs.contains(pkceVerifier))
            assertFalse(rawPrefs.contains(recoveryEmail))
            app.container.authTokenStorage.clearSession()
        }
    }

    @Test
    fun localSyncWiper_clearsAuxiliaryImagesBackupsAiHistoryAndExports() {
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val pngBytes = ByteArrayOutputStream().use { baos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
        bitmap.recycle()

        val exportsDir = File(targetContext.cacheDir, "exports").apply { mkdirs() }
        val exportFile = File(exportsDir, "leak-check.csv").apply { writeText("a,b\n1,2\n") }

        runBlocking {
            val importedName = app.container.imageStorageManager.importFromBytes(pngBytes).getOrThrow()
            val importedFile = app.container.imageStorageManager.fileFor(importedName)
            assertTrue(importedFile.exists())

            app.container.localBackupSnapshotStore.create("""{"schemaVersion":2}""")
            app.container.aiConfigStorage.setApiKey("AIzaWipeTestKey")
            assertTrue(app.container.localBackupSnapshotStore.list().isNotEmpty())
            assertTrue(exportFile.exists())

            app.container.localSyncWiper.wipeAll()

            assertFalse(importedFile.exists())
            assertTrue(app.container.localBackupSnapshotStore.list().isEmpty())
            assertTrue(app.container.aiConfigStorage.getApiKey().isEmpty())
            assertTrue(app.container.aiAssistantController.conversations.value.isEmpty())
            val remainingExports = exportsDir.listFiles().orEmpty()
            assertTrue(remainingExports.isEmpty())
        }
    }

    @Test
    fun manifestNetworkSecurityAndImageStorage_enforceHardening() {
        val nsp = NetworkSecurityPolicy.getInstance()
        assertFalse(nsp.isCleartextTrafficPermitted)
        assertFalse(nsp.isCleartextTrafficPermitted("example.com"))

        val pm = targetContext.packageManager
        @Suppress("DEPRECATION")
        val widgetActionReceiver = pm.getReceiverInfo(
            ComponentName(targetContext, ActiveWorkoutWidgetActionReceiver::class.java),
            0,
        )
        assertFalse(widgetActionReceiver.exported)

        @Suppress("DEPRECATION")
        val alarmReceiver = pm.getReceiverInfo(
            ComponentName(targetContext, RestTimerAlarmReceiver::class.java),
            0,
        )
        assertFalse(alarmReceiver.exported)

        @Suppress("DEPRECATION")
        val fileProvider = pm.getProviderInfo(
            ComponentName(targetContext, FileProvider::class.java),
            0,
        )
        assertFalse(fileProvider.exported)
        assertTrue(fileProvider.grantUriPermissions)

        val storage = app.container.imageStorageManager
        assertTrue(runCatching { storage.fileFor("../escape.png") }.isFailure)
        assertNull(storage.resolveModel("../escape.png"))
        assertNull(storage.resolveModel("http://evil.example/a.png"))
        assertEquals("https://cdn.example/a.png", storage.resolveModel("https://cdn.example/a.png"))
    }
}
