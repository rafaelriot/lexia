package com.lexia.legalassistant.ui.screens.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lexia.legalassistant.data.model.AiModel
import com.lexia.legalassistant.data.model.LawArticleDetail
import com.lexia.legalassistant.data.repository.ArticleSearchEngine
import com.lexia.legalassistant.data.repository.ArticleSummary
import com.lexia.legalassistant.data.repository.ArticleSummaryService
import com.lexia.legalassistant.data.repository.DynamicStatutoryDirectory
import com.lexia.legalassistant.data.repository.LegalArticlesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ArticleParagraph(
    val index: Int,
    val text: String,
    val ranges: List<IntRange>,
    /** Índice global de la primera coincidencia de este párrafo (para el navegador 1/N). */
    val firstGlobalMatchIndex: Int
)

data class ReaderUiState(
    val article: LawArticleDetail? = null,
    val query: String = "",
    val paragraphs: List<ArticleParagraph> = emptyList(),
    val fullTextMatchRanges: List<IntRange> = emptyList(),
    val totalMatches: Int = 0,
    val activeMatchIndex: Int = 0,
    val previousArticleId: String? = null,
    val nextArticleId: String? = null,
    val summary: ArticleSummary? = null,
    val isLoadingSummary: Boolean = false,
    val isSummaryExpanded: Boolean = false
) {
    /** Párrafo al que corresponde la coincidencia activa (para hacer scroll automático). */
    val activeParagraphIndex: Int
        get() {
            if (totalMatches == 0) return -1
            return paragraphs.firstOrNull { p ->
                p.ranges.isNotEmpty() &&
                    activeMatchIndex >= p.firstGlobalMatchIndex &&
                    activeMatchIndex < p.firstGlobalMatchIndex + p.ranges.size
            }?.index ?: -1
        }
}

class ReaderViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    fun loadArticle(articleId: String, query: String) {
        val article = LegalArticlesRepository.getArticleById(articleId)
        val fullRanges = ArticleSearchEngine.findMatchRanges(article.readableText, query)
        val rawParagraphs = splitIntoParagraphs(article.readableText)

        var globalCount = 0
        val paragraphs = rawParagraphs.mapIndexed { idx, pText ->
            val pRanges = ArticleSearchEngine.findMatchRanges(pText, query)
            val startIdx = globalCount
            globalCount += pRanges.size
            ArticleParagraph(
                index = idx,
                text = pText,
                ranges = pRanges,
                firstGlobalMatchIndex = startIdx
            )
        }

        val currentNum = LegalArticlesRepository.articleNumberOf(article)
        val prevId = currentNum?.let { n ->
            if (n > 1 && DynamicStatutoryDirectory.getArticle(article.lawId, n - 1) != null) "${article.lawId}_${n - 1}" else null
        }
        val nextId = currentNum?.let { n ->
            if (DynamicStatutoryDirectory.getArticle(article.lawId, n + 1) != null) "${article.lawId}_${n + 1}" else null
        }

        _uiState.value = ReaderUiState(
            article = article,
            query = query,
            paragraphs = paragraphs,
            fullTextMatchRanges = fullRanges,
            totalMatches = globalCount,
            activeMatchIndex = 0,
            previousArticleId = prevId,
            nextArticleId = nextId,
            summary = null,
            isLoadingSummary = false,
            isSummaryExpanded = false
        )
    }

    fun nextMatch() {
        val s = _uiState.value
        if (s.totalMatches <= 1) return
        _uiState.value = s.copy(activeMatchIndex = (s.activeMatchIndex + 1) % s.totalMatches)
    }

    fun previousMatch() {
        val s = _uiState.value
        if (s.totalMatches <= 1) return
        val nextIdx = if (s.activeMatchIndex - 1 < 0) s.totalMatches - 1 else s.activeMatchIndex - 1
        _uiState.value = s.copy(activeMatchIndex = nextIdx)
    }

    fun toggleSummary(aiModel: AiModel) {
        val s = _uiState.value
        if (s.summary != null) {
            _uiState.value = s.copy(isSummaryExpanded = !s.isSummaryExpanded)
            return
        }
        requestSummary(aiModel = aiModel, forceRefresh = false)
    }

    fun requestSummary(
        aiModel: AiModel,
        forceRefresh: Boolean = false,
        onReady: ((ArticleSummary) -> Unit)? = null
    ) {
        val s = _uiState.value
        val article = s.article ?: return
        if (!forceRefresh && s.summary != null) {
            _uiState.value = s.copy(isSummaryExpanded = true)
            onReady?.invoke(s.summary)
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingSummary = true, isSummaryExpanded = true)
            val generated = ArticleSummaryService.summarize(
                article = article,
                userQuery = s.query,
                aiModel = aiModel,
                forceRefresh = forceRefresh
            )
            _uiState.value = _uiState.value.copy(
                summary = generated,
                isLoadingSummary = false,
                isSummaryExpanded = true
            )
            onReady?.invoke(generated)
        }
    }

    private fun splitIntoParagraphs(text: String): List<String> {
        val byNewline = text.split(Regex("""\r?\n+"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (byNewline.size > 1) return byNewline
        return listOf(text.trim())
    }
}
