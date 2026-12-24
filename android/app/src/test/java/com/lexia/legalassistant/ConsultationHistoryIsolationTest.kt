package com.lexia.legalassistant

import com.lexia.legalassistant.data.model.ConsultationSession
import com.lexia.legalassistant.data.model.LegalCitation
import com.lexia.legalassistant.data.model.RagMessage
import com.lexia.legalassistant.data.model.UserRole
import com.lexia.legalassistant.data.repository.AuthRepository
import com.lexia.legalassistant.data.repository.ConsultationHistoryRepository
import com.lexia.legalassistant.ui.screens.chat.ChatViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ConsultationHistoryIsolationTest {

    @Before
    fun setUp() {
        ConsultationHistoryRepository.resetForTest()
    }

    @Test
    fun eachUserSeesOnlyTheirOwnSessions() {
        val userA = AuthRepository.stableUserId("abogado.a@correo.com")
        val userB = AuthRepository.stableUserId("abogado.b@correo.com")

        val sessionA = ConsultationSession(
            id = "ses_a_1",
            userId = userA,
            title = "Legítima defensa Art. 15",
            date = "Hoy · 10:00 hrs",
            queriesCount = 1,
            chunksCount = 1,
            lawTag = "CPF",
            lawId = "cpf",
            articleId = "cpf_15",
            lastQueryText = "¿Qué dice sobre legítima defensa?",
            aiAnswerExcerpt = "El delito se excluye cuando...",
            messages = listOf(
                RagMessage("m1", true, "Tú", "¿Qué dice sobre legítima defensa?", "10:00"),
                RagMessage("m2", false, "LexIA", "El delito se excluye cuando concurra legítima defensa.", "10:00")
            )
        )
        ConsultationHistoryRepository.sessions.add(sessionA)

        assertEquals(1, ConsultationHistoryRepository.getSessionsForUser(userA).size)
        assertTrue(ConsultationHistoryRepository.getSessionsForUser(userB).isEmpty())
        assertNotNull(ConsultationHistoryRepository.getSessionById("ses_a_1", userA))
        assertNull(ConsultationHistoryRepository.getSessionById("ses_a_1", userB))
    }

    @Test
    fun serializeAndParseSessionPreservesFullMessagesAndCitation() {
        val original = ConsultationSession(
            id = "ses_roundtrip",
            userId = "usr_123",
            title = "Artículo 16 CPEUM",
            date = "Hoy · 11:00 hrs",
            queriesCount = 2,
            chunksCount = 1,
            lawTag = "CPEUM",
            lawId = "cpeum",
            articleId = "cpeum_16",
            lastQueryText = "¿Cuándo aplica el cateo?",
            aiAnswerExcerpt = "Solo mediante orden judicial.",
            messages = listOf(
                RagMessage("u1", true, "Tú", "¿Cuándo aplica el cateo?", "11:00"),
                RagMessage(
                    id = "a1",
                    isUser = false,
                    senderName = "Gemini",
                    text = "Solo mediante orden escrita expedida por autoridad judicial.",
                    timestamp = "11:00",
                    citation = LegalCitation(
                        articleTitle = "CPEUM · Artículo 16",
                        excerpt = "Nadie puede ser molestado...",
                        articleId = "cpeum_16",
                        lawId = "cpeum"
                    )
                )
            )
        )

        val json = ConsultationHistoryRepository.serializeSession(original)
        val restored = ConsultationHistoryRepository.parseSession(json)

        assertEquals(original.id, restored.id)
        assertEquals(original.userId, restored.userId)
        assertEquals(2, restored.messages.size)
        assertEquals("¿Cuándo aplica el cateo?", restored.messages[0].text)
        assertEquals("cpeum_16", restored.messages[1].citation?.articleId)
    }

    @Test
    fun chatViewModelRestoresSessionAndClearsOnUserSwitch() {
        val vm = ChatViewModel()
        val session = ConsultationSession(
            id = "ses_chat_1",
            userId = "usr_alpha",
            title = "Consulta CPF",
            date = "Hoy",
            queriesCount = 1,
            chunksCount = 1,
            lawTag = "CPF",
            lawId = "cpf",
            messages = listOf(
                RagMessage("m1", true, "Tú", "Pregunta 1", "09:00"),
                RagMessage("m2", false, "LexIA", "Respuesta 1", "09:00")
            )
        )

        vm.loadSession(session)
        assertEquals("ses_chat_1", vm.activeSessionId.value)
        assertEquals(2, vm.messages.value.size)

        // Al cambiar a otro usuario se limpia todo en memoria
        vm.syncActiveUser("usr_beta")
        assertNull(vm.activeSessionId.value)
        assertTrue(vm.messages.value.isEmpty())
    }

    @Test
    fun adminRoleAndStableUserIdAreDeterministic() {
        assertEquals(UserRole.ADMIN, AuthRepository.resolveRole("rafael.riot.o@gmail.com"))
        assertEquals(UserRole.ADMIN, AuthRepository.resolveRole("  RAFAEL.RIOT.O@GMAIL.COM "))
        assertEquals(UserRole.USER, AuthRepository.resolveRole("otro.usuario@gmail.com"))

        assertEquals(
            AuthRepository.stableUserId("Usuario@Ejemplo.com"),
            AuthRepository.stableUserId("  usuario@ejemplo.com ")
        )
    }
}
