package com.forge.workout

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
import com.forge.workout.data.local.SyncOutboxEntity
import com.forge.workout.data.sync.CONFLICT_REMOTE_NEWER
import com.forge.workout.data.sync.SyncTable
import com.forge.workout.data.sync.outboxKey
import com.forge.workout.domain.model.AppLanguage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountSyncUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var app: ForgeApplication
    private lateinit var enCtx: Context

    private fun str(resId: Int, vararg args: Any): String =
        enCtx.getString(resId, *args)

    @Before
    fun cleanState() {
        runBlocking {
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            app = ctx.applicationContext as ForgeApplication
            val c = app.container
            c.syncBootstrap.setPausedForTest(true)
            c.authManager.setSessionForTest(null)
            c.syncMetadataStorage.setLastSyncedUserId(null)
            c.syncMetadataStorage.clearSeededUsers()
            c.backupManager.resetAllLocalData()
            c.settingsRepository.updateSettings {
                it.copy(language = AppLanguage.EN)
            }
            c.loadStarterCatalog(includeSampleRoutines = true)
            enCtx = c.localizedContext(AppLanguage.EN)
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription(str(R.string.home_settings_desc))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    @After
    fun cleanUpSession() {
        runBlocking {
            app.container.authManager.setSessionForTest(null)
            app.container.syncMetadataStorage.setLastSyncedUserId(null)
            app.container.syncMetadataStorage.clearSeededUsers()
            app.container.syncBootstrap.setPausedForTest(false)
        }
    }

    @Test
    fun settingsToAccountSignedOutAndAuthValidationFlows_workWithoutNetwork() {
        composeRule.onNode(hasContentDescription(str(R.string.home_settings_desc)))
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(str(R.string.settings_account_signed_out_title))
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(str(R.string.account_signed_out_headline))
            .assertIsDisplayed()

        // Navigate to Sign in and test inline email validation
        composeRule.onNodeWithText(str(R.string.account_sign_in_cta)).performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(str(R.string.auth_login_title)).onFirst().assertIsDisplayed()

        composeRule.onNodeWithText(str(R.string.auth_email_label)).performTextReplacement("bad-email")
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNode(hasText(str(R.string.auth_login_title)) and hasClickAction())
            .performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.auth_invalid_email_inline))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.auth_invalid_email_inline)).assertIsDisplayed()

        // Switch to Reset Password
        composeRule.onNodeWithText(str(R.string.auth_forgot_password)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(str(R.string.auth_reset_title)).assertIsDisplayed()
    }

    @Test
    fun signedInAccountScreen_showsProfileConflictsDiagnosticsAndSignOut() {
        val fakeUserId = "test-user-001"
        runBlocking {
            val c = app.container
            c.syncMetadataStorage.markUserSeeded(fakeUserId)
            c.syncMetadataStorage.setLastSyncedUserId(fakeUserId)
            c.database.syncOutboxDao().upsert(
                SyncOutboxEntity(
                    outboxKey = outboxKey(SyncTable.EXERCISES, "ex-conflict"),
                    tableName = SyncTable.EXERCISES.wireName,
                    entityId = "ex-conflict",
                    op = "upsert",
                    payloadJson = """{"id":"ex-conflict"}""",
                    updatedAt = 100L,
                    deletedAt = null,
                    enqueuedAt = 100L,
                    attempts = 1,
                    lastError = CONFLICT_REMOTE_NEWER,
                    fatal = true,
                ),
            )
            c.authManager.setSessionForTest(
                AuthSession(
                    accessToken = "fake-jwt",
                    refreshToken = "fake-refresh",
                    expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + 7200L,
                    user = AuthUser(id = fakeUserId, email = "athlete@forge.fit"),
                ),
            )
        }
        composeRule.waitForIdle()

        composeRule.onNode(hasContentDescription(str(R.string.home_settings_desc)))
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("athlete@forge.fit").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Edit Display Name
        composeRule.onNodeWithText(str(R.string.account_display_name_label))
            .performTextReplacement("Carlos Lift")
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(str(R.string.account_save_profile))
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        // Verify Conflicts & Diagnostics section
        composeRule.onNodeWithText(str(R.string.account_conflicts_section), ignoreCase = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.account_discard_conflicts))
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(str(R.string.account_diagnostics_toggle))
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        // Sign out flow (scroll bottom danger zone into view so Sign Out clears Snackbar/bottom bar)
        composeRule.onNodeWithText(str(R.string.account_delete_account))
            .performScrollTo()
        composeRule.onNodeWithText(str(R.string.account_sign_out))
            .performScrollTo()
            .performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.account_sign_out_confirm_title))
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(str(R.string.account_sign_out_confirm_title)).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.account_sign_out)).let { nodes ->
            nodes[nodes.fetchSemanticsNodes().lastIndex].performClick()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(str(R.string.account_signed_out_headline)).assertIsDisplayed()
    }
}
