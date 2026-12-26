package com.forge.workout.data.ai

import com.forge.workout.data.ai.tools.AiToolDeps
import com.forge.workout.data.ai.tools.AiToolsRegistry
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PendingToolApproval(
    val callId: String,
    val toolName: String,
    val argsJson: String,
)

class AiAssistantController(
    private val chatClientProvider: () -> AiChatClient,
    private val configStorage: AiConfigStorage,
    private val conversationStorage: AiConversationStorage,
    private val toolsRegistry: AiToolsRegistry,
    private val deps: AiToolDeps,
    private val scope: CoroutineScope,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    private val loadMutex = Mutex()
    @Volatile
    private var loaded = false

    private val _state = MutableStateFlow(ConversationsState())

    val conversations: StateFlow<List<Conversation>> = _state
        .map { s -> s.conversations.sortedByDescending { it.updatedAt } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val activeId: StateFlow<String?> = _state
        .map { it.activeId }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val activeConversation: StateFlow<Conversation?> = _state
        .map { s -> s.activeId?.let { id -> s.conversations.firstOrNull { it.id == id } } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val messages: StateFlow<List<ChatMessage>> = _state
        .map { s -> s.activeId?.let { id -> s.conversations.firstOrNull { it.id == id }?.messages }.orEmpty() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _status = MutableStateFlow(AssistantStatus.IDLE)
    val status: StateFlow<AssistantStatus> = _status.asStateFlow()

    private val _error = MutableStateFlow<AiErrorCode?>(null)
    val error: StateFlow<AiErrorCode?> = _error.asStateFlow()

    private val _errorDetail = MutableStateFlow<String?>(null)
    val errorDetail: StateFlow<String?> = _errorDetail.asStateFlow()

    private val _iterationLimitHit = MutableStateFlow(false)
    val iterationLimitHit: StateFlow<Boolean> = _iterationLimitHit.asStateFlow()

    private val _pendingToolApproval = MutableStateFlow<PendingToolApproval?>(null)
    val pendingToolApproval: StateFlow<PendingToolApproval?> = _pendingToolApproval.asStateFlow()

    private var approvalDeferred: CompletableDeferred<Boolean>? = null

    private val _navigationEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val navigationEvents: SharedFlow<String> = _navigationEvents.asSharedFlow()

    init {
        scope.launch { ensureLoaded() }
    }

    suspend fun ensureLoaded() {
        if (loaded) return
        loadMutex.withLock {
            if (loaded) return@withLock
            _state.value = conversationStorage.load()
            loaded = true
        }
    }

    fun emitNavigation(target: String) {
        _navigationEvents.tryEmit(target)
    }

    fun dismissError() {
        _error.value = null
        _errorDetail.value = null
        _iterationLimitHit.value = false
    }

    fun resolveToolApproval(approved: Boolean) {
        val deferred = approvalDeferred
        approvalDeferred = null
        _pendingToolApproval.value = null
        deferred?.complete(approved)
    }

    private fun cancelPendingApproval() {
        val deferred = approvalDeferred
        approvalDeferred = null
        _pendingToolApproval.value = null
        deferred?.complete(false)
    }

    fun startNewConversation() {
        cancelPendingApproval()
        scope.launch {
            ensureLoaded()
            _state.value = _state.value.copy(activeId = null)
            dismissError()
            persistCurrentState()
        }
    }

    fun selectConversation(id: String) {
        cancelPendingApproval()
        scope.launch {
            ensureLoaded()
            if (_state.value.conversations.any { it.id == id }) {
                _state.value = _state.value.copy(activeId = id)
                dismissError()
                persistCurrentState()
            }
        }
    }

    fun deleteConversation(id: String) {
        cancelPendingApproval()
        scope.launch {
            ensureLoaded()
            val cur = _state.value
            _state.value = cur.copy(
                conversations = cur.conversations.filterNot { it.id == id },
                activeId = if (cur.activeId == id) null else cur.activeId,
            )
            persistCurrentState()
        }
    }

    fun renameConversation(id: String, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        scope.launch {
            ensureLoaded()
            val cur = _state.value
            _state.value = cur.copy(
                conversations = cur.conversations.map { conv ->
                    if (conv.id == id) conv.copy(title = clean.take(TITLE_MAX_LENGTH * 2)) else conv
                },
            )
            persistCurrentState()
        }
    }

    suspend fun clearAll() {
        cancelPendingApproval()
        ensureLoaded()
        _state.value = ConversationsState()
        dismissError()
        persistCurrentState()
    }

    fun clearAllAsync() {
        scope.launch { clearAll() }
    }

    suspend fun send(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || _status.value != AssistantStatus.IDLE) return

        ensureLoaded()
        dismissError()

        val convId = ensureActiveConversation(trimmed)
        val userMsg = UserMessage(
            id = UUID.randomUUID().toString(),
            text = trimmed,
            createdAt = nowMs(),
        )
        appendMessages(convId, listOf(userMsg))
        _status.value = AssistantStatus.THINKING

        val config = AiConfig(
            apiKey = configStorage.getApiKey(),
            model = configStorage.getModel(),
        )
        val toolList = toolsRegistry.list()
        val client = chatClientProvider()

        try {
            var iterations = 0
            while (iterations < MAX_TOOL_ITERATIONS) {
                iterations += 1
                val systemPrompt = buildSystemPrompt()
                val currentMessages = _state.value.conversations
                    .firstOrNull { it.id == convId }?.messages.orEmpty()

                val turn = client.generateContent(config, currentMessages, systemPrompt, toolList)
                val assistantMsg = AssistantMessage(
                    id = UUID.randomUUID().toString(),
                    text = turn.text,
                    toolCalls = turn.toolCalls,
                    providerContentJson = turn.providerContentJson,
                    createdAt = nowMs(),
                )
                appendMessages(convId, listOf(assistantMsg))

                if (turn.toolCalls.isEmpty()) {
                    _status.value = AssistantStatus.IDLE
                    persistCurrentState()
                    return
                }

                _status.value = AssistantStatus.TOOL_RUNNING
                val toolMsgs = mutableListOf<ToolMessage>()
                for (call in turn.toolCalls) {
                    val result = if (call.name in AiToolsRegistry.DESTRUCTIVE_TOOL_NAMES) {
                        val deferred = CompletableDeferred<Boolean>()
                        approvalDeferred = deferred
                        _pendingToolApproval.value = PendingToolApproval(
                            callId = call.id,
                            toolName = call.name,
                            argsJson = call.argsJson,
                        )
                        val approved = try {
                            deferred.await()
                        } finally {
                            if (approvalDeferred === deferred) {
                                approvalDeferred = null
                                _pendingToolApproval.value = null
                            }
                        }
                        if (!approved) {
                            ToolResult(ok = false, error = "Destructive action was cancelled by the user.")
                        } else {
                            toolsRegistry.execute(call.name, call.argsJson)
                        }
                    } else {
                        toolsRegistry.execute(call.name, call.argsJson)
                    }
                    toolMsgs += ToolMessage(
                        id = UUID.randomUUID().toString(),
                        callId = call.id,
                        toolName = call.name,
                        providerCallId = call.providerCallId,
                        result = result,
                        createdAt = nowMs(),
                    )
                }
                appendMessages(convId, toolMsgs)
                _status.value = AssistantStatus.THINKING
            }

            _iterationLimitHit.value = true
            _status.value = AssistantStatus.IDLE
            persistCurrentState()
        } catch (e: AiClientException) {
            _status.value = AssistantStatus.IDLE
            _error.value = e.code
            _errorDetail.value = e.message
            persistCurrentState()
        } catch (e: CancellationException) {
            _status.value = AssistantStatus.IDLE
            throw e
        } catch (t: Throwable) {
            _status.value = AssistantStatus.IDLE
            _error.value = AiErrorCode.UNKNOWN
            _errorDetail.value = t.message
            persistCurrentState()
        } finally {
            cancelPendingApproval()
        }
    }

    private suspend fun buildSystemPrompt(): String {
        val isEs = deps.isSpanishLanguage()
        val settings = deps.settingsRepo.getSettings()
        val routinesCount = deps.routineRepo.getAllWithExercises().count { !it.routine.isArchived }
        val exercisesCount = deps.exerciseRepo.getAll().count { !it.isArchived }
        val today = LocalDate.now()
        val jsDay = today.dayOfWeek.value % 7 // 0=Sunday .. 6=Saturday
        val isoDate = today.toString()
        val unit = settings.weightUnit.symbol

        return if (isEs) {
            listOf(
                "Eres el asistente de Routine Manager, una app local-first para gestionar entrenamientos de fuerza.",
                "Hoy es $isoDate (dia de la semana $jsDay; convencion Date.getDay(): 0=domingo, 6=sabado).",
                "El primer dia de la semana configurado es ${if (settings.firstDayOfWeek == 7) "domingo" else "lunes"}.",
                "El usuario tiene $routinesCount rutinas activas y $exercisesCount ejercicios activos.",
                "Unidad de peso preferida: $unit.",
                "",
                "Reglas generales:",
                "- Responde en español, claro y directo. Manten respuestas cortas (1-3 frases) salvo que pidan detalle.",
                "- Cuando el usuario pregunta sobre sus datos, usa SIEMPRE las tools en lugar de inventar.",
                "- Para dias de la semana convierte nombres a numeros 0-6 (0=domingo, 6=sabado) antes de llamar.",
                "- Si vas a añadir ejercicios a una rutina y alguno no existe, pregunta antes si crearlo.",
                "- Tras ejecutar una accion, confirma brevemente lo hecho.",
                "",
                "Operaciones DESTRUCTIVAS (delete_routine, delete_exercise, delete_session, discard_workout, reset_settings, delete_bodyweight_entry, restore_backup, delete_backup, clear_all_data):",
                "- NUNCA las llames con confirm:true sin haber pedido confirmacion explicita en el chat.",
                "- Ofrece alternativa no destructiva (archive_routine, archive_exercise) cuando exista.",
                "- Para clear_all_data pide DOBLE confirmacion porque no se puede deshacer.",
            ).joinToString("\n")
        } else {
            listOf(
                "You are the assistant for Routine Manager, a local-first strength training app.",
                "Today is $isoDate (weekday $jsDay; Date.getDay() convention: 0=Sunday, 6=Saturday).",
                "Configured first day of the week is ${if (settings.firstDayOfWeek == 7) "Sunday" else "Monday"}.",
                "The user has $routinesCount active routines and $exercisesCount active exercises.",
                "Preferred weight unit: $unit.",
                "",
                "General rules:",
                "- Reply in English, clear and direct. Keep answers short (1-3 sentences) unless detail is requested.",
                "- Always call tools for user data instead of guessing.",
                "- Convert weekday names to 0-6 numbers (0=Sunday, 6=Saturday) before calling tools.",
                "- If adding exercises to a routine and any is missing, ask before creating it.",
                "- Confirm actions briefly after executing them.",
                "",
                "DESTRUCTIVE operations (delete_routine, delete_exercise, delete_session, discard_workout, reset_settings, delete_bodyweight_entry, restore_backup, delete_backup, clear_all_data):",
                "- NEVER pass confirm:true without explicit confirmation in chat.",
                "- Offer non-destructive alternatives (archive_routine, archive_exercise) when available.",
                "- Ask for DOUBLE confirmation for clear_all_data.",
            ).joinToString("\n")
        }
    }

    private fun ensureActiveConversation(firstUserText: String): String {
        val current = _state.value
        val existingId = current.activeId
        if (existingId != null) {
            val active = current.conversations.firstOrNull { it.id == existingId }
            if (active != null) {
                if (active.title.isBlank()) {
                    val titled = active.copy(title = titleFromText(firstUserText))
                    _state.value = current.copy(
                        conversations = current.conversations.map { if (it.id == existingId) titled else it },
                    )
                }
                return existingId
            }
        }
        val newId = UUID.randomUUID().toString()
        val ts = nowMs()
        val conv = Conversation(
            id = newId,
            title = titleFromText(firstUserText),
            createdAt = ts,
            updatedAt = ts,
            messages = emptyList(),
        )
        _state.value = current.copy(
            conversations = current.conversations + conv,
            activeId = newId,
        )
        return newId
    }

    private fun appendMessages(convId: String, newMessages: List<ChatMessage>) {
        if (newMessages.isEmpty()) return
        val ts = nowMs()
        val cur = _state.value
        _state.value = cur.copy(
            conversations = cur.conversations.map { c ->
                if (c.id == convId) {
                    c.copy(messages = c.messages + newMessages, updatedAt = ts)
                } else {
                    c
                }
            },
        )
    }

    private suspend fun persistCurrentState() {
        conversationStorage.save(trimForPersistence(_state.value))
    }

    internal fun trimForPersistence(state: ConversationsState): ConversationsState {
        val trimmedMsgs = state.conversations.map { c ->
            if (c.messages.size <= MAX_MESSAGES_PER_CONVERSATION) {
                c
            } else {
                c.copy(messages = c.messages.takeLast(MAX_MESSAGES_PER_CONVERSATION))
            }
        }
        if (trimmedMsgs.size <= MAX_CONVERSATIONS) {
            return ConversationsState(conversations = trimmedMsgs, activeId = state.activeId)
        }
        val kept = trimmedMsgs.sortedByDescending { it.updatedAt }.take(MAX_CONVERSATIONS).toMutableList()
        val activeId = state.activeId
        if (activeId != null && kept.none { it.id == activeId }) {
            trimmedMsgs.firstOrNull { it.id == activeId }?.let { active ->
                kept[kept.lastIndex] = active
            }
        }
        return ConversationsState(conversations = kept, activeId = activeId)
    }

    private fun titleFromText(text: String): String {
        val normalized = text.replace(Regex("\\s+"), " ").trim()
        if (normalized.isEmpty()) return ""
        if (normalized.length <= TITLE_MAX_LENGTH) return normalized
        return normalized.take(TITLE_MAX_LENGTH - 1).trimEnd() + "…"
    }

    companion object {
        const val MAX_CONVERSATIONS = 30
        const val MAX_MESSAGES_PER_CONVERSATION = 100
        const val MAX_TOOL_ITERATIONS = 8
        const val TITLE_MAX_LENGTH = 60
    }
}
