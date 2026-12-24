package com.lexia.legalassistant

import com.lexia.legalassistant.data.repository.ArticleSearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleSearchEngineTest {

    @Test
    fun directArticleNumberMatchesFirstInCpf() {
        val queries = listOf("15", "art 15", "artículo 15°", "articulo quince")
        for (q in queries) {
            val hits = ArticleSearchEngine.search("cpf", q, limit = 5)
            assertTrue("Esperaba resultados para '$q'", hits.isNotEmpty())
            assertEquals("Primer resultado para '$q'", "cpf_15", hits.first().article.id)
        }
    }

    @Test
    fun accentInsensitiveSearchHighlightsOriginalText() {
        val hits = ArticleSearchEngine.search("cpf", "legitima defensa", limit = 10)
        val art15 = hits.firstOrNull { it.article.id == "cpf_15" }
        assertTrue("Debe encontrar CPF Art. 15", art15 != null)
        assertTrue("Debe devolver rangos de coincidencia", art15!!.matchRanges.isNotEmpty())

        val matched = art15.matchRanges.map { art15.article.readableText.substring(it) }
        assertTrue(
            "El rango debe señalar 'legítima defensa' en el texto original, obtuvo: $matched",
            matched.any { it.contains("legítima", ignoreCase = true) && it.contains("defensa", ignoreCase = true) }
        )
    }

    @Test
    fun emptyOrStopwordOnlyQueryReturnsEmpty() {
        assertTrue(ArticleSearchEngine.search("cpeum", "").isEmpty())
        assertTrue(ArticleSearchEngine.search("cpeum", "   ").isEmpty())
        assertTrue(ArticleSearchEngine.search("cpeum", "el de la que").isEmpty())
    }

    @Test
    fun normalizePreservesLengthForAccurateHighlighting() {
        val sample = "Artículo 16° — Nadie puede ser molestado en su persona, familia o domicilio."
        val norm = ArticleSearchEngine.normalize(sample)
        assertEquals(sample.length, norm.length)
        assertTrue(norm.startsWith("articulo 16"))
    }

    @Test
    fun spanishWordsToNumberParsesCommonDictatedNumbers() {
        assertEquals(15, ArticleSearchEngine.spanishWordsToNumber(listOf("quince")))
        assertEquals(123, ArticleSearchEngine.spanishWordsToNumber(listOf("ciento", "veintitres")))
        assertEquals(35, ArticleSearchEngine.spanishWordsToNumber(listOf("treinta", "y", "cinco")))
        assertEquals(1010, ArticleSearchEngine.spanishWordsToNumber(listOf("mil", "diez")))
    }

    @Test
    fun searchPerformanceOnLargestBookIsFast() {
        // Calentar caché del índice
        ArticleSearchEngine.search("ccet", "propiedad", limit = 10)

        val startNs = System.nanoTime()
        val hits = ArticleSearchEngine.search("ccet", "matrimonio", limit = 20)
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000

        assertTrue("Debe devolver resultados en CCET", hits.isNotEmpty())
        assertTrue("Búsqueda en CCET (3,227 arts) tardó ${elapsedMs}ms (> 300ms)", elapsedMs < 300)
    }
}
