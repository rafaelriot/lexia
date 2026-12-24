package com.lexia.legalassistant.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lexia.legalassistant.data.model.AiModel
import com.lexia.legalassistant.data.model.SearchHit
import com.lexia.legalassistant.data.model.SearchMode
import com.lexia.legalassistant.data.repository.ArticleSearchEngine
import com.lexia.legalassistant.data.repository.ArticleSummaryService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SearchUiState(
    val lawId: String = "cpeum",
    val query: String = "",
    val mode: SearchMode = SearchMode.LOCAL,
    val hits: List<SearchHit> = emptyList(),
    val isSearching: Boolean = false,
    val aiNote: String? = null,
    val aiModelLabel: String? = null,
    val infoMessage: String? = null
)

class SearchViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    fun setLaw(lawId: String) {
        val current = _uiState.value
        if (current.lawId == lawId) return
        _uiState.value = current.copy(
            lawId = lawId,
            hits = emptyList(),
            aiNote = null,
            infoMessage = null
        )
        if (current.query.isNotBlank() && current.mode == SearchMode.LOCAL) {
            runLocalSearch(lawId, current.query, debounceMs = 0L)
        }
    }

    fun onQueryChange(newQuery: String) {
        val current = _uiState.value
        _uiState.value = current.copy(
            query = newQuery,
            aiNote = if (newQuery.isBlank()) null else current.aiNote,
            infoMessage = null
        )
        if (newQuery.isBlank()) {
            searchJob?.cancel()
            _uiState.value = _uiState.value.copy(hits = emptyList(), isSearching = false, aiNote = null)
            return
        }
        // En modo LOCAL se busca en vivo mientras escribe; en modo IA también mostramos coincidencias locales rápidas
        // y el usuario puede pulsar "Buscar con IA" o terminar de dictar para invocar la IA.
        runLocalSearch(current.lawId, newQuery, debounceMs = 220L)
    }

    fun setMode(mode: SearchMode, aiModel: AiModel) {
        val current = _uiState.value
        if (current.mode == mode) return
        _uiState.value = current.copy(mode = mode, infoMessage = null, aiNote = null)
        if (current.query.isNotBlank()) {
            if (mode == SearchMode.AI) {
                runAiSearch(aiModel)
            } else {
                runLocalSearch(current.lawId, current.query, debounceMs = 0L)
            }
        }
    }

    fun runAiSearch(aiModel: AiModel) {
        val current = _uiState.value
        val q = current.query.trim()
        if (q.isBlank()) return

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSearching = true, infoMessage = null, aiNote = null)
            val result = withContext(Dispatchers.Default) {
                ArticleSummaryService.searchWithAi(
                    lawId = current.lawId,
                    query = q,
                    aiModel = aiModel
                )
            }
            _uiState.value = _uiState.value.copy(
                hits = result.hits,
                isSearching = false,
                aiNote = result.aiNote,
                aiModelLabel = if (result.isAiUsed) result.modelLabel else null,
                infoMessage = result.errorMessage
            )
        }
    }

    /**
     * Si la consulta es exclusivamente una referencia directa a un número de artículo
     * (por ejemplo "16", "art 16", "artículo quince"), devuelve el artículo exacto para abrirlo al instante.
     */
    fun resolveDirectArticleJump(query: String): SearchHit? {
        val norm = ArticleSearchEngine.normalize(query).trim()
        if (norm.isBlank()) return null
        val numbers = ArticleSearchEngine.extractArticleNumbers(norm)
        if (numbers.size != 1) return null

        val cleaned = norm
            .replace(Regex("""\b(articulo|articulos|art|arts|el|la|del|de|numero|num)\b"""), "")
            .replace(Regex("""\b\d+\b"""), "")
            .trim()
        val onlyNumberWords = cleaned.isEmpty() ||
            cleaned.split(' ').filter { it.isNotBlank() }.all { w ->
                ArticleSearchEngine.spanishWordsToNumber(listOf(w)) != null || w == "y"
            }
        if (!onlyNumberWords) return null

        val lawId = _uiState.value.lawId
        val hits = ArticleSearchEngine.search(lawId, query, limit = 1)
        return hits.firstOrNull()
    }

    fun clearQuery() {
        searchJob?.cancel()
        _uiState.value = _uiState.value.copy(
            query = "",
            hits = emptyList(),
            isSearching = false,
            aiNote = null,
            infoMessage = null
        )
    }

    private fun runLocalSearch(lawId: String, query: String, debounceMs: Long) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            _uiState.value = _uiState.value.copy(isSearching = true)
            val results = withContext(Dispatchers.Default) {
                ArticleSearchEngine.search(lawId, query, limit = 30)
            }
            _uiState.value = _uiState.value.copy(
                hits = results,
                isSearching = false
            )
        }
    }
}
