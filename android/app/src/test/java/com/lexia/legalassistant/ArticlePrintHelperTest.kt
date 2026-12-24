package com.lexia.legalassistant

import com.lexia.legalassistant.data.model.LawArticleDetail
import com.lexia.legalassistant.ui.screens.reader.ArticlePrintHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticlePrintHelperTest {

    private fun sampleArticle(fullText: String? = null) = LawArticleDetail(
        id = "cpf_15",
        lawId = "cpf",
        lawShortName = "CPF",
        articleNumber = "Artículo 15",
        topicTitle = "Causas de Exclusión del Delito",
        category = "Exclusión del Delito",
        summary = "El delito se excluye cuando concurra legítima defensa de la persona.",
        chunks = emptyList(),
        fullText = fullText
    )

    @Test
    fun highlightToHtmlWrapsExactRangeAndEscapesHtml() {
        val text = "Regla <1> & legítima defensa > todo"
        val start = text.indexOf("legítima")
        val end = text.indexOf("defensa") + "defensa".length - 1
        val html = ArticlePrintHelper.highlightToHtml(text, listOf(start..end))

        assertEquals("Regla &lt;1&gt; &amp; <mark>legítima defensa</mark> &gt; todo", html)
    }

    @Test
    fun buildHtmlArticleOnlyExcludesAiSectionAndIncludesSynthesisNote() {
        val art = sampleArticle(fullText = null)
        val html = ArticlePrintHelper.buildHtml(
            article = art,
            query = "legítima defensa",
            matchRanges = listOf(37..52),
            aiText = "Texto IA que no debe aparecer",
            aiModelLabel = "Gemini",
            content = ArticlePrintHelper.PrintContent.ARTICLE
        )

        assertTrue(html.contains("<mark>legítima defensa</mark>"))
        assertTrue(html.contains("Texto mostrado: síntesis del artículo"))
        assertFalse(html.contains("Opinión de la IA"))
        assertFalse(html.contains("Texto IA que no debe aparecer"))
    }

    @Test
    fun buildHtmlAiOpinionIncludesDisclaimerAndExcludesArticleBody() {
        val art = sampleArticle()
        val html = ArticlePrintHelper.buildHtml(
            article = art,
            query = "legítima defensa",
            matchRanges = emptyList(),
            aiText = "• Te protege si te defiendes de una agresión actual.",
            aiModelLabel = "Claude Sonnet",
            content = ArticlePrintHelper.PrintContent.AI_OPINION
        )

        assertTrue(html.contains("Opinión de la IA"))
        assertTrue(html.contains("Claude Sonnet"))
        assertTrue(html.contains(ArticlePrintHelper.AI_DISCLAIMER))
        assertFalse(html.contains("<div class=\"article-body\">"))
    }

    @Test
    fun buildHtmlBothIncludesArticleMarkAndAiOpinion() {
        val art = sampleArticle(fullText = "Texto oficial completo sobre legítima defensa en México.")
        val start = art.readableText.indexOf("legítima")
        val end = art.readableText.indexOf("defensa") + "defensa".length - 1
        val html = ArticlePrintHelper.buildHtml(
            article = art,
            query = "legítima defensa",
            matchRanges = listOf(start..end),
            aiText = "• Explicación sencilla.",
            aiModelLabel = "Llama 3.3",
            content = ArticlePrintHelper.PrintContent.BOTH
        )

        assertTrue(html.contains("<mark>legítima defensa</mark>"))
        assertTrue(html.contains("Texto oficial ("))
        assertTrue(html.contains("Opinión de la IA"))
        assertTrue(html.contains(ArticlePrintHelper.AI_DISCLAIMER))
    }
}
