package com.lexia.legalassistant.data.repository

import com.lexia.legalassistant.data.ai.LlmGateway
import com.lexia.legalassistant.data.model.AiModel
import com.lexia.legalassistant.data.model.LawArticleDetail
import com.lexia.legalassistant.data.model.LlmProvider
import com.lexia.legalassistant.data.model.SearchHit
import java.util.concurrent.ConcurrentHashMap

data class ArticleSummary(
    val text: String,
    val isAi: Boolean,
    val modelLabel: String,
    val fallbackReason: String? = null
)

data class AiSearchResult(
    val hits: List<SearchHit>,
    val aiNote: String? = null,
    val isAiUsed: Boolean = false,
    val modelLabel: String = "",
    val errorMessage: String? = null
)

/**
 * Servicio de IA ligero para dos tareas puntuales:
 * 1. "Explícamelo": resumen en lenguaje sencillo de un artículo concreto (con respaldo local).
 * 2. "Búsqueda con IA": cuando el usuario activa la búsqueda con IA, pide al modelo identificar
 *    qué artículos del libro activo responden a su situación y los combina con la búsqueda local.
 */
object ArticleSummaryService {

    private val summaryCache = ConcurrentHashMap<String, ArticleSummary>()

    /**
     * Genera (o recupera de caché) una explicación sencilla del [article] orientada a [userQuery].
     * Si el modelo es LOCAL, no hay API Key o falla la red, devuelve un resumen local honesto.
     */
    suspend fun summarize(
        article: LawArticleDetail,
        userQuery: String,
        aiModel: AiModel,
        forceRefresh: Boolean = false
    ): ArticleSummary {
        val cacheKey = "${article.id}|${ArticleSearchEngine.normalize(userQuery).trim()}|${aiModel.id}"
        if (!forceRefresh) {
            summaryCache[cacheKey]?.let { return it }
        }

        if (aiModel.provider == LlmProvider.LOCAL) {
            return buildLocalSummary(article, userQuery, fallbackReason = null)
        }

        val apiKey = AiModelRepository.getApiKey(aiModel.provider)
        if (apiKey.isNullOrBlank()) {
            return buildLocalSummary(
                article = article,
                userQuery = userQuery,
                fallbackReason = "Sin API Key configurada para ${aiModel.provider.displayName}"
            )
        }

        val remoteModel = AiModelRepository.getRemoteModelId(aiModel)
        val systemPrompt = buildString {
            append("Eres un asistente jurídico mexicano que explica leyes en lenguaje claro y cotidiano ")
            append("para personas sin formación legal. Responde en español, con máximo 5 viñetas cortas ")
            append("(usando '• '), sin jerga técnica innecesaria y sin inventar contenido fuera del artículo.")
        }
        val userPrompt = buildString {
            appendLine("Libro: ${article.lawShortName}")
            appendLine("Precepto: ${article.articleNumber} — ${article.topicTitle}")
            appendLine("Materia: ${article.category}")
            appendLine()
            appendLine("Texto del artículo:")
            appendLine(article.readableText)
            if (userQuery.isNotBlank()) {
                appendLine()
                appendLine("El usuario estaba buscando: «$userQuery». Relaciona tu explicación con lo que busca.")
            }
            appendLine()
            append("Devuelve únicamente las viñetas de explicación sencilla (máximo 5).")
        }

        val result = LlmGateway.complete(
            provider = aiModel.provider,
            apiKey = apiKey,
            model = remoteModel,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt
        )

        val summary = if (result.isSuccess && !result.text.isNullOrBlank()) {
            ArticleSummary(
                text = result.text.trim(),
                isAi = true,
                modelLabel = "${aiModel.iconEmoji} ${aiModel.name}"
            )
        } else {
            buildLocalSummary(
                article = article,
                userQuery = userQuery,
                fallbackReason = result.trace.errorMessage ?: "No se pudo conectar con ${aiModel.provider.displayName}"
            )
        }

        if (summary.isAi) {
            summaryCache[cacheKey] = summary
        }
        return summary
    }

    /**
     * Búsqueda semántica asistida por IA dentro de [lawId].
     * Pide a la IA los números de artículo más relevantes para [query] dentro del libro elegido,
     * valida que existan en [DynamicStatutoryDirectory] y los combina con los resultados locales.
     */
    suspend fun searchWithAi(
        lawId: String,
        query: String,
        aiModel: AiModel,
        limit: Int = 20
    ): AiSearchResult {
        val localHits = ArticleSearchEngine.search(lawId, query, limit = limit)
        if (query.isBlank()) {
            return AiSearchResult(hits = emptyList())
        }

        if (aiModel.provider == LlmProvider.LOCAL) {
            return AiSearchResult(
                hits = localHits,
                isAiUsed = false,
                modelLabel = aiModel.name,
                errorMessage = "Selecciona un modelo con IA (Gemini, Groq, OpenRouter, Claude o GPT) para usar la búsqueda con IA."
            )
        }

        val apiKey = AiModelRepository.getApiKey(aiModel.provider)
        if (apiKey.isNullOrBlank()) {
            return AiSearchResult(
                hits = localHits,
                isAiUsed = false,
                modelLabel = aiModel.name,
                errorMessage = "Configura una API Key de ${aiModel.provider.displayName} en tu perfil para buscar con IA. Mostrando resultados locales."
            )
        }

        val law = LegalArticlesRepository.getLawById(lawId)
        val remoteModel = AiModelRepository.getRemoteModelId(aiModel)
        val candidatesPreview = localHits.take(6).joinToString("\n") { hit ->
            "- ${hit.article.articleNumber}: ${hit.article.topicTitle}"
        }

        val systemPrompt = buildString {
            append("Eres un buscador jurídico mexicano experto en ${law.title} (${law.shortName}). ")
            append("Dada la consulta del usuario, identifica entre 1 y 5 números de artículos de ${law.shortName} ")
            append("que mejor respondan a su situación. ")
            append("Formato obligatorio:\n")
            append("ARTICULOS: num1, num2, num3\n")
            append("NOTA: Una sola frase breve y clara explicando por qué aplican esos artículos.")
        }
        val userPrompt = buildString {
            appendLine("Libro seleccionado: ${law.title} (${law.shortName}, artículos 1 a ${law.articlesCount}).")
            appendLine("Consulta del usuario: «$query»")
            if (candidatesPreview.isNotBlank()) {
                appendLine("Candidatos encontrados localmente:")
                appendLine(candidatesPreview)
            }
            append("Indica los números de artículos exactos de ${law.shortName} usando el formato ARTICULOS / NOTA.")
        }

        val result = LlmGateway.complete(
            provider = aiModel.provider,
            apiKey = apiKey,
            model = remoteModel,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt
        )

        if (!result.isSuccess || result.text.isNullOrBlank()) {
            return AiSearchResult(
                hits = localHits,
                isAiUsed = false,
                modelLabel = aiModel.name,
                errorMessage = "La IA no respondió (${result.trace.errorMessage ?: "error de red"}). Mostrando resultados locales."
            )
        }

        val parsed = parseAiSearchReply(result.text, lawId, query)
        val merged = LinkedHashMap<String, SearchHit>()
        parsed.first.forEach { merged[it.article.id] = it }
        localHits.forEach { hit ->
            if (!merged.containsKey(hit.article.id)) {
                merged[hit.article.id] = hit
            }
        }

        return AiSearchResult(
            hits = merged.values.take(limit).toList(),
            aiNote = parsed.second,
            isAiUsed = true,
            modelLabel = "${aiModel.iconEmoji} ${aiModel.name}"
        )
    }

    /** Extrae los artículos propuestos y la nota breve desde la respuesta de la IA. */
    internal fun parseAiSearchReply(
        reply: String,
        lawId: String,
        query: String
    ): Pair<List<SearchHit>, String?> {
        val articlesLine = Regex("""(?im)^ART[ÍI]CULOS\s*:\s*(.+)$""").find(reply)?.groupValues?.get(1)
        val sourceForNumbers = articlesLine ?: reply
        val numbers = Regex("""\b(\d{1,4})\b""")
            .findAll(sourceForNumbers)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .distinct()
            .take(5)
            .toList()

        val aiHits = numbers.mapIndexedNotNull { idx, num ->
            val art = DynamicStatutoryDirectory.getArticle(lawId, num) ?: return@mapIndexedNotNull null
            ArticleSearchEngine.buildHit(
                article = art,
                query = query,
                score = 2000 - idx * 20,
                suggestedByAi = true
            )
        }

        val note = Regex("""(?im)^NOTA\s*:\s*(.+)$""").find(reply)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotBlank() }

        return aiHits to note
    }

    internal fun buildLocalSummary(
        article: LawArticleDetail,
        userQuery: String,
        fallbackReason: String?
    ): ArticleSummary {
        val bullets = buildString {
            appendLine("• Tema principal: ${article.topicTitle}.")
            appendLine("• Materia: ${article.category} (${article.lawShortName}).")
            appendLine("• Qué establece: ${article.summary}")
            if (userQuery.isNotBlank()) {
                append("• Relación con tu búsqueda («$userQuery»): revisa las palabras resaltadas arriba para ubicar la parte exacta.")
            } else {
                append("• Estado normativo: ${article.dofStatus} (última reforma: ${article.lastReformDate}).")
            }
        }.trim()

        return ArticleSummary(
            text = bullets,
            isAi = false,
            modelLabel = "Resumen automático (sin IA)",
            fallbackReason = fallbackReason
        )
    }

    fun clearCache() {
        summaryCache.clear()
    }
}
