package com.lexia.legalassistant

import com.lexia.legalassistant.data.model.AiEngineType
import com.lexia.legalassistant.data.model.AiModel
import com.lexia.legalassistant.data.model.LlmProvider
import com.lexia.legalassistant.data.repository.ArticleSummaryService
import com.lexia.legalassistant.data.repository.DynamicStatutoryDirectory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleSummaryServiceTest {

    @Test
    fun localProviderReturnsHonestLocalSummary() = runBlocking {
        val article = DynamicStatutoryDirectory.getArticle("cpf", 15)
        assertNotNull(article)

        val localModel = AiModel(
            id = "lexia-offline-faiss",
            name = "LexIA Soberano Offline",
            shortBadge = "OFFLINE",
            specialty = "Local",
            description = "Sin red",
            speedIndicator = "Offline",
            engineType = AiEngineType.OFFLINE_FAISS,
            isOfflineCapable = true,
            provider = LlmProvider.LOCAL,
            costLabel = "GRATIS"
        )

        val summary = ArticleSummaryService.summarize(
            article = article!!,
            userQuery = "legítima defensa",
            aiModel = localModel
        )

        assertFalse(summary.isAi)
        assertEquals("Resumen automático (sin IA)", summary.modelLabel)
        assertTrue(summary.text.contains("legítima defensa", ignoreCase = true))
    }

    @Test
    fun parseAiSearchReplyExtractsValidArticlesAndNote() {
        val reply = """
            ARTICULOS: 15, 17, 9999
            NOTA: El artículo 15 regula la legítima defensa y el 17 el exceso en la misma.
        """.trimIndent()

        val (hits, note) = ArticleSummaryService.parseAiSearchReply(reply, "cpf", "legítima defensa")

        assertEquals(2, hits.size)
        assertEquals("cpf_15", hits[0].article.id)
        assertEquals("cpf_17", hits[1].article.id)
        assertTrue(hits.all { it.suggestedByAi })
        assertTrue(note?.contains("legítima defensa") == true)
    }
}
