package com.forge.workout

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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
import com.forge.workout.data.ai.ToolMessage
import com.forge.workout.domain.model.AppLanguage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AssistantUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var app: ForgeApplication
    private lateinit var enCtx: Context

    private fun str(resId: Int, vararg args: Any): String = enCtx.getString(resId, *args)

    @Before
    fun setUp() {
        runBlocking {
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            app = ctx.applicationContext as ForgeApplication
            val c = app.container
            c.syncBootstrap.setPausedForTest(true)
            c.authManager.setSessionForTest(null)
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
            app.container.setAiChatClientForTest(null)
            app.container.aiAssistantController.clearAll()
            app.container.aiConfigStorage.clearApiKey()
            app.container.aiConfigStorage.setModel(DEFAULT_AI_MODEL)
            app.container.syncBootstrap.setPausedForTest(false)
        }
    }

    @Test
    fun suggestedPrompt_executesTool_rendersMarkdown_andHistoryManagesChats() {
        val fakeClient = object : AiChatClient {
            var turnIndex = 0
            override suspend fun generateContent(
                config: AiConfig,
                history: List<ChatMessage>,
                systemInstruction: String,
                tools: List<ToolDefinition>,
            ): GeminiTurn {
                turnIndex += 1
                return if (turnIndex == 1) {
                    GeminiTurn(
                        text = "",
                        toolCalls = listOf(
                            ToolCall("tc-1", "estimate_1rm", """{"weight_kg":100,"reps":5}"""),
                        ),
                    )
                } else {
                    GeminiTurn(text = "**Estimated 1RM:** 116.7 kg")
                }
            }
        }
        app.container.setAiChatClientForTest(fakeClient)

        // Open Assistant from Today header icon
        composeRule.onNode(hasContentDescription(str(R.string.home_assistant_desc))).performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.assistant_title)).fetchSemanticsNodes().isNotEmpty()
        }

        // Tap suggested 1RM chip, then tap send button
        composeRule.onNodeWithText(str(R.string.assistant_suggested_1rm)).performClick()
        composeRule.onNode(hasContentDescription(str(R.string.assistant_send_aria))).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(
                str(R.string.assistant_tool_success, "estimate_1rm"),
            ).fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Estimated 1RM: 116.7 kg")
                    .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.assistant_tool_success, "estimate_1rm")).assertIsDisplayed()
        composeRule.onNodeWithText("Estimated 1RM: 116.7 kg").assertIsDisplayed()

        // Open History screen and verify conversation is listed with ACTIVE badge
        composeRule.onNode(hasContentDescription(str(R.string.assistant_show_history))).performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.assistant_history_title)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.assistant_history_active_badge)).assertIsDisplayed()

        // Start a fresh conversation from History top bar -> returns to empty Assistant screen
        composeRule.onNode(hasContentDescription(str(R.string.assistant_new_chat))).performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.assistant_empty_title)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(str(R.string.assistant_empty_title)).assertIsDisplayed()
    }

    @Test
    fun settings_aiConfigAndModelSelector_persistToEncryptedStorage() {
        composeRule.onNode(hasContentDescription(str(R.string.home_settings_desc))).performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithText(str(R.string.settings_title)).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(str(R.string.settings_ai_key_label)).performScrollTo()
        composeRule.onNodeWithText(str(R.string.settings_ai_key_label)).performTextReplacement("AIzaMyCustomKey99")
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(str(R.string.settings_ai_clear_history)).performScrollTo()
        composeRule.onNodeWithText("gemini-2.5-pro").performScrollTo().performClick()
        composeRule.waitUntil(3_000) {
            runBlocking { app.container.aiConfigStorage.getModel() == "gemini-2.5-pro" }
        }
        composeRule.onNodeWithText(str(R.string.settings_ai_save)).performScrollTo().performClick()
        composeRule.waitUntil(3_000) {
            runBlocking { app.container.aiConfigStorage.getApiKey() == "AIzaMyCustomKey99" }
        }

        runBlocking {
            assertEquals("AIzaMyCustomKey99", app.container.aiConfigStorage.getApiKey())
            assertEquals("gemini-2.5-pro", app.container.aiConfigStorage.getModel())
        }
    }
}
