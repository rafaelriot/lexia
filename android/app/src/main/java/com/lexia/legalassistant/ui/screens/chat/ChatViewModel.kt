package com.lexia.legalassistant.ui.screens.chat

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lexia.legalassistant.data.model.AiModel
import com.lexia.legalassistant.data.model.AiTrace
import com.lexia.legalassistant.data.model.ConsultationSession
import com.lexia.legalassistant.data.model.LawArticleDetail
import com.lexia.legalassistant.data.model.RagMessage
import com.lexia.legalassistant.data.model.ScopeChoice
import com.lexia.legalassistant.data.repository.ConsultationHistoryRepository
import com.lexia.legalassistant.data.repository.LegalArticlesRepository
import com.lexia.legalassistant.data.repository.TelemetryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * ChatViewModel - Manages conversation state, active history session restoration,
 * per-user isolation, asynchronous AI synthesis, and consultation history recording.
 */
class ChatViewModel : ViewModel() {

    private val _messages = MutableStateFlow<List<RagMessage>>(emptyList())
    val messages: StateFlow<List<RagMessage>> = _messages.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _isGeneratingResponse = MutableStateFlow(false)
    val isGeneratingResponse: StateFlow<Boolean> = _isGeneratingResponse.asStateFlow()

    private val _lastTrace = MutableStateFlow<AiTrace?>(null)
    val lastTrace: StateFlow<AiTrace?> = _lastTrace.asStateFlow()

    private var activeOwnerUserId: String? = null

    /**
     * Garantiza aislamiento total entre cuentas: si cambia el usuario autenticado,
     * limpia los mensajes y la sesión activa en memoria.
     */
    fun syncActiveUser(userId: String) {
        if (activeOwnerUserId != null && activeOwnerUserId != userId) {
            _messages.value = emptyList()
            _activeSessionId.value = null
            _lastTrace.value = null
        }
        activeOwnerUserId = userId
    }

    /** Restaura una conversación guardada del Historial para continuarla en el chat. */
    fun loadSession(session: ConsultationSession) {
        activeOwnerUserId = session.userId
        _activeSessionId.value = session.id
        _messages.value = session.messages
    }

    /** Inicia un hilo nuevo en blanco sin borrar las sesiones guardadas en el Historial. */
    fun startNewConversation() {
        _messages.value = emptyList()
        _activeSessionId.value = null
        _lastTrace.value = null
    }

    /** Appends a user message to the feed. */
    fun appendUserMessage(
        query: String,
        senderName: String,
        isVoice: Boolean = false,
        voiceFile: File? = null,
        voiceDuration: Int = 3
    ): RagMessage {
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val userMsg = if (isVoice) {
            RagMessage(
                id = UUID.randomUUID().toString(),
                isUser = true,
                senderName = senderName,
                text = query,
                timestamp = time,
                isVoiceRecording = true,
                voiceDurationSeconds = voiceDuration,
                voiceAudioWaveform = listOf(0.3f, 0.7f, 0.4f, 0.9f, 0.6f, 1.0f, 0.5f, 0.8f, 0.4f, 0.6f),
                audioFilePath = voiceFile?.absolutePath,
                transcribedText = query
            )
        } else {
            RagMessage(
                id = UUID.randomUUID().toString(),
                isUser = true,
                senderName = senderName,
                text = query,
                timestamp = time
            )
        }
        _messages.value = _messages.value + userMsg
        return userMsg
    }

    /** Executes RAG search + LLM generation within [viewModelScope] and persists the full thread. */
    fun generateAiResponse(
        context: Context,
        userQuery: String,
        scope: ScopeChoice,
        lawId: String,
        activeArticle: LawArticleDetail?,
        activeGroupName: String?,
        aiModel: AiModel,
        isVoice: Boolean = false,
        activeUserId: String = "guest",
        onCompleted: (RagMessage) -> Unit = {}
    ) {
        activeOwnerUserId = activeUserId
        viewModelScope.launch {
            _isGeneratingResponse.value = true
            try {
                val response = LegalArticlesRepository.queryConstitutionalRag(
                    userQuery = userQuery,
                    scope = scope,
                    lawId = lawId,
                    activeArticle = activeArticle,
                    activeGroupName = activeGroupName,
                    aiModel = aiModel
                )
                _lastTrace.value = response.aiTrace
                val updatedFeed = _messages.value + response
                _messages.value = updatedFeed

                val savedId = ConsultationHistoryRepository.saveChatTurn(
                    context = context,
                    sessionId = _activeSessionId.value,
                    userId = activeUserId,
                    lawId = lawId,
                    articleId = activeArticle?.id ?: response.citation?.articleId,
                    groupName = activeGroupName,
                    lastQuery = userQuery,
                    lastAiAnswer = response.text,
                    isVoice = isVoice,
                    messages = updatedFeed
                )
                _activeSessionId.value = savedId

                TelemetryRepository.trackConsultation(
                    userId = activeUserId,
                    eventType = "chat_query",
                    lawId = lawId,
                    articleId = activeArticle?.id ?: response.citation?.articleId,
                    queryText = userQuery,
                    searchMode = if (aiModel.isOfflineCapable) "LOCAL" else "AI",
                    aiModel = aiModel.name,
                    isVoice = isVoice
                )

                onCompleted(response)
            } finally {
                _isGeneratingResponse.value = false
            }
        }
    }

    fun clearMessages() {
        startNewConversation()
    }
}
