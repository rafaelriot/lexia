package com.lexia.legalassistant.data.repository

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import com.lexia.legalassistant.data.model.ConsultationSession
import com.lexia.legalassistant.data.model.LegalCitation
import com.lexia.legalassistant.data.model.RagMessage
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object ConsultationHistoryRepository {
    private const val PREFS_NAME = "lexia_consultation_history"
    private const val KEY_SESSIONS = "saved_sessions"
    private const val MAX_MESSAGES_PER_SESSION = 40

    val sessions = mutableStateListOf<ConsultationSession>()
    private var isInitialized = false

    fun getSessionsForUser(userId: String): List<ConsultationSession> {
        if (userId.isBlank()) return emptyList()
        return sessions.filter { it.userId == userId }
    }

    fun getSessionsCountForUser(userId: String): Int {
        if (userId.isBlank()) return 0
        return sessions.count { it.userId == userId }
    }

    /** Devuelve la sesión únicamente si pertenece a [userId]. */
    fun getSessionById(sessionId: String, userId: String): ConsultationSession? {
        if (sessionId.isBlank() || userId.isBlank()) return null
        return sessions.firstOrNull { it.id == sessionId && it.userId == userId }
    }

    fun init(context: Context) {
        if (isInitialized) return
        isInitialized = true
        loadFromPrefs(context)
    }

    private fun loadFromPrefs(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val jsonStr = prefs.getString(KEY_SESSIONS, null)
            sessions.clear()
            if (!jsonStr.isNullOrBlank()) {
                val array = JSONArray(jsonStr)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    sessions.add(parseSession(obj))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            sessions.clear()
        }
    }

    /**
     * Registra o actualiza una consulta de chat guardando también el hilo completo de [messages]
     * para que el usuario pueda reanudar exactamente la misma conversación desde el Historial.
     * Devuelve el `sessionId` guardado.
     */
    fun saveChatTurn(
        context: Context,
        sessionId: String?,
        userId: String,
        lawId: String,
        articleId: String?,
        groupName: String?,
        lastQuery: String,
        lastAiAnswer: String,
        isVoice: Boolean,
        messages: List<RagMessage>
    ): String {
        init(context)
        val owner = userId.ifBlank { "guest" }
        val trimmedMessages = messages.takeLast(MAX_MESSAGES_PER_SESSION)
        val lawTag = LegalArticlesRepository.getLawById(lawId).shortName
        val article = articleId?.let { LegalArticlesRepository.getArticleById(it) }
        val nowDate = "Hoy · ${SimpleDateFormat("HH:mm 'hrs'", Locale.getDefault()).format(Date())}"
        val nowMs = System.currentTimeMillis()

        val existingIndex = if (!sessionId.isNullOrBlank()) {
            sessions.indexOfFirst { it.id == sessionId && it.userId == owner }
        } else {
            -1
        }

        val resolvedId: String
        if (existingIndex >= 0) {
            val old = sessions[existingIndex]
            resolvedId = old.id
            val updated = old.copy(
                queriesCount = trimmedMessages.count { it.isUser }.coerceAtLeast(old.queriesCount + 1),
                date = nowDate,
                lawTag = lawTag,
                lawId = lawId,
                articleId = articleId ?: old.articleId,
                groupName = groupName ?: old.groupName,
                lastQueryText = lastQuery,
                aiAnswerExcerpt = lastAiAnswer.take(160),
                isVoice = old.isVoice || isVoice,
                timestampMillis = nowMs,
                messages = trimmedMessages
            )
            sessions.removeAt(existingIndex)
            sessions.add(0, updated)
        } else {
            resolvedId = "ses_${nowMs}_${(100..999).random()}"
            val title = when {
                article != null -> "${article.articleNumber}: ${article.topicTitle.take(38)}"
                groupName != null -> "Capítulo: $groupName"
                lastQuery.length > 5 -> lastQuery.take(48).let { if (lastQuery.length > 48) "$it..." else it }
                else -> "Consulta sobre $lawTag"
            }
            val newSession = ConsultationSession(
                id = resolvedId,
                userId = owner,
                title = title,
                date = nowDate,
                queriesCount = trimmedMessages.count { it.isUser }.coerceAtLeast(1),
                chunksCount = article?.chunks?.size ?: 1,
                lawTag = lawTag,
                lawId = lawId,
                articleId = articleId,
                groupName = groupName,
                lastQueryText = lastQuery,
                aiAnswerExcerpt = lastAiAnswer.take(160),
                isVoice = isVoice,
                timestampMillis = nowMs,
                messages = trimmedMessages
            )
            sessions.add(0, newSession)
        }

        saveToPrefs(context)
        return resolvedId
    }

    /**
     * Registra una consulta rápida (ej. desde la pantalla Buscar) reconstruyendo un par de mensajes
     * iniciales para que también pueda abrirse y continuarse en el chat.
     */
    fun recordConsultation(
        context: Context,
        query: String,
        aiAnswer: String,
        lawId: String,
        articleId: String?,
        groupName: String?,
        isVoice: Boolean,
        userId: String = "guest"
    ): String {
        val nowTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val article = articleId?.let { LegalArticlesRepository.getArticleById(it) }
        val seedMessages = listOf(
            RagMessage(
                id = UUID.randomUUID().toString(),
                isUser = true,
                senderName = "Tú",
                text = query,
                timestamp = nowTime,
                isVoiceRecording = isVoice,
                transcribedText = if (isVoice) query else null
            ),
            RagMessage(
                id = UUID.randomUUID().toString(),
                isUser = false,
                senderName = "LexIA",
                text = article?.let { "${it.lawShortName} · ${it.articleNumber} — ${it.topicTitle}\n\n${it.readableText.take(600)}" }
                    ?: aiAnswer,
                timestamp = nowTime,
                citation = article?.let {
                    LegalCitation(
                        articleTitle = "${it.lawShortName} · ${it.articleNumber}",
                        excerpt = it.readableText.take(260),
                        reformDate = it.lastReformDate,
                        citationPath = "${it.lawShortName} > ${it.articleNumber}",
                        articleId = it.id,
                        lawId = it.lawId
                    )
                }
            )
        )

        return saveChatTurn(
            context = context,
            sessionId = null,
            userId = userId,
            lawId = lawId,
            articleId = articleId,
            groupName = groupName,
            lastQuery = query,
            lastAiAnswer = aiAnswer,
            isVoice = isVoice,
            messages = seedMessages
        )
    }

    /** Elimina una sesión verificando que pertenezca al usuario [userId]. */
    fun deleteSession(context: Context, sessionId: String, userId: String? = null) {
        val removed = if (userId.isNullOrBlank()) {
            sessions.removeAll { it.id == sessionId }
        } else {
            sessions.removeAll { it.id == sessionId && it.userId == userId }
        }
        if (removed) {
            saveToPrefs(context)
        }
    }

    fun clearAll(context: Context) {
        sessions.clear()
        saveToPrefs(context)
    }

    fun clearForUser(context: Context, userId: String) {
        if (userId.isBlank()) return
        sessions.removeAll { it.userId == userId }
        saveToPrefs(context)
    }

    /** Utilidad para pruebas unitarias en memoria sin Context. */
    internal fun resetForTest() {
        sessions.clear()
        isInitialized = true
    }

    private fun saveToPrefs(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val array = JSONArray()
            for (s in sessions) {
                array.put(serializeSession(s))
            }
            prefs.edit().putString(KEY_SESSIONS, array.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    internal fun serializeSession(s: ConsultationSession): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("userId", s.userId)
        put("title", s.title)
        put("date", s.date)
        put("queriesCount", s.queriesCount)
        put("chunksCount", s.chunksCount)
        put("lawTag", s.lawTag)
        put("lawId", s.lawId)
        put("articleId", s.articleId ?: "")
        put("groupName", s.groupName ?: "")
        put("lastQueryText", s.lastQueryText)
        put("aiAnswerExcerpt", s.aiAnswerExcerpt)
        put("isVoice", s.isVoice)
        put("timestampMillis", s.timestampMillis)
        val msgsArr = JSONArray()
        s.messages.takeLast(MAX_MESSAGES_PER_SESSION).forEach { m ->
            val mObj = JSONObject().apply {
                put("id", m.id)
                put("isUser", m.isUser)
                put("senderName", m.senderName)
                put("text", m.text)
                put("timestamp", m.timestamp)
                put("isVoiceRecording", m.isVoiceRecording)
                put("voiceDurationSeconds", m.voiceDurationSeconds)
                put("transcribedText", m.transcribedText ?: "")
                m.citation?.let { c ->
                    put("citation", JSONObject().apply {
                        put("articleTitle", c.articleTitle)
                        put("excerpt", c.excerpt)
                        put("similarityScore", c.similarityScore.toDouble())
                        put("reformDate", c.reformDate)
                        put("citationPath", c.citationPath)
                        put("articleId", c.articleId ?: "")
                        put("lawId", c.lawId ?: "")
                    })
                }
            }
            msgsArr.put(mObj)
        }
        put("messages", msgsArr)
    }

    internal fun parseSession(obj: JSONObject): ConsultationSession {
        val msgs = mutableListOf<RagMessage>()
        val msgsArr = obj.optJSONArray("messages")
        if (msgsArr != null) {
            for (j in 0 until msgsArr.length()) {
                val mObj = msgsArr.optJSONObject(j) ?: continue
                val citObj = mObj.optJSONObject("citation")
                val citation = citObj?.let { c ->
                    LegalCitation(
                        articleTitle = c.optString("articleTitle", ""),
                        excerpt = c.optString("excerpt", ""),
                        similarityScore = c.optDouble("similarityScore", 0.95).toFloat(),
                        reformDate = c.optString("reformDate", "DOF Vigente"),
                        citationPath = c.optString("citationPath", ""),
                        articleId = c.optString("articleId", "").takeIf { it.isNotBlank() },
                        lawId = c.optString("lawId", "").takeIf { it.isNotBlank() }
                    )
                }
                msgs.add(
                    RagMessage(
                        id = mObj.optString("id", UUID.randomUUID().toString()),
                        isUser = mObj.optBoolean("isUser", false),
                        senderName = mObj.optString("senderName", "LexIA"),
                        text = mObj.optString("text", ""),
                        timestamp = mObj.optString("timestamp", ""),
                        citation = citation,
                        isVoiceRecording = mObj.optBoolean("isVoiceRecording", false),
                        voiceDurationSeconds = mObj.optInt("voiceDurationSeconds", 0),
                        transcribedText = mObj.optString("transcribedText", "").takeIf { it.isNotBlank() }
                    )
                )
            }
        }

        val lastQuery = obj.optString("lastQueryText", "")
        val aiExcerpt = obj.optString("aiAnswerExcerpt", "")
        // Compatibilidad con sesiones guardadas antes de esta actualización (sin array messages)
        if (msgs.isEmpty() && (lastQuery.isNotBlank() || aiExcerpt.isNotBlank())) {
            if (lastQuery.isNotBlank()) {
                msgs.add(
                    RagMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = true,
                        senderName = "Tú",
                        text = lastQuery,
                        timestamp = obj.optString("date", "")
                    )
                )
            }
            if (aiExcerpt.isNotBlank()) {
                msgs.add(
                    RagMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        senderName = "LexIA",
                        text = aiExcerpt,
                        timestamp = obj.optString("date", "")
                    )
                )
            }
        }

        return ConsultationSession(
            id = obj.optString("id", UUID.randomUUID().toString()),
            userId = obj.optString("userId", "guest"),
            title = obj.optString("title", "Consulta Jurídica"),
            date = obj.optString("date", "Hoy"),
            queriesCount = obj.optInt("queriesCount", 1),
            chunksCount = obj.optInt("chunksCount", 1),
            lawTag = obj.optString("lawTag", "CPEUM"),
            lawId = obj.optString("lawId", "cpeum"),
            articleId = obj.optString("articleId", "").takeIf { it.isNotBlank() },
            groupName = obj.optString("groupName", "").takeIf { it.isNotBlank() },
            lastQueryText = lastQuery,
            aiAnswerExcerpt = aiExcerpt,
            isVoice = obj.optBoolean("isVoice", false),
            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
            messages = msgs
        )
    }
}
