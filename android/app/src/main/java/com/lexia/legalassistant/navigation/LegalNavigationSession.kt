package com.lexia.legalassistant.navigation

import com.lexia.legalassistant.data.model.ConsultationSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Singleton state holder to synchronize selected law, article, group and active history session
 * across navigation tabs (Catalog, Search, History, Chat) without corrupting Compose backstack.
 */
object LegalNavigationSession {
    data class SessionState(
        val lawId: String = "cpeum",
        val articleId: String? = null,
        val groupName: String? = null,
        val sessionId: String? = null,
        val updateTimestamp: Long = 0L
    )

    private val _currentState = MutableStateFlow(SessionState())
    val currentState = _currentState.asStateFlow()

    fun selectLaw(lawId: String) {
        _currentState.value = SessionState(
            lawId = lawId,
            articleId = null,
            groupName = null,
            sessionId = null,
            updateTimestamp = System.currentTimeMillis()
        )
    }

    fun selectArticle(lawId: String, articleId: String?) {
        _currentState.value = SessionState(
            lawId = lawId,
            articleId = articleId,
            groupName = null,
            sessionId = null,
            updateTimestamp = System.currentTimeMillis()
        )
    }

    fun selectSession(lawId: String, articleId: String?, groupName: String?) {
        _currentState.value = SessionState(
            lawId = lawId,
            articleId = articleId,
            groupName = groupName,
            sessionId = null,
            updateTimestamp = System.currentTimeMillis()
        )
    }

    /** Abre una conversación guardada del historial para continuarla en el chat. */
    fun openHistorySession(session: ConsultationSession) {
        _currentState.value = SessionState(
            lawId = session.lawId,
            articleId = session.articleId,
            groupName = session.groupName,
            sessionId = session.id,
            updateTimestamp = System.currentTimeMillis()
        )
    }

    fun clearPendingSessionId() {
        val current = _currentState.value
        if (current.sessionId != null) {
            _currentState.value = current.copy(sessionId = null)
        }
    }
}
