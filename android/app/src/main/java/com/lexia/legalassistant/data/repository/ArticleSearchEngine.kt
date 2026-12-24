package com.lexia.legalassistant.data.repository

import com.lexia.legalassistant.data.model.LawArticleDetail
import com.lexia.legalassistant.data.model.SearchHit
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

/**
 * Buscador local (sin IA, sin red) de artículos dentro de un libro.
 *
 * - Ignora acentos, mayúsculas y signos ("legitima defensa" encuentra "legítima defensa").
 * - Reconoce números de artículo escritos o dictados ("15", "art. 15", "artículo quince").
 * - Devuelve las posiciones exactas dentro del texto original para poder resaltarlas.
 *
 * La normalización conserva 1 carácter por cada carácter original, así que los índices
 * del texto normalizado son los mismos que los del texto original.
 */
object ArticleSearchEngine {

    private data class IndexedArticle(
        val article: LawArticleDetail,
        val number: Int?,
        val normTitle: String,
        val normText: String,
        val normCategory: String
    )

    private val indexCache = ConcurrentHashMap<String, List<IndexedArticle>>()

    private val stopWords = setOf(
        "el", "la", "los", "las", "lo", "un", "una", "unos", "unas", "de", "del", "al", "a", "y", "e", "o", "u",
        "en", "que", "por", "para", "con", "sin", "sobre", "se", "su", "sus", "como", "es", "son", "me", "mi",
        "le", "les", "mas", "pero", "si", "no", "ya", "muy", "este", "esta", "esto", "ese", "esa", "eso",
        "cual", "cuales", "donde", "cuando", "quien", "quiero", "saber", "busco", "buscar", "dice", "habla",
        "articulo", "articulos", "art", "arts", "ley", "codigo", "fraccion", "parrafo", "tiene", "hay", "puede"
    )

    // ------------------------------------------------------------------ API pública

    /** Busca [query] en el libro [lawId]. Devuelve los resultados ordenados por relevancia. */
    fun search(lawId: String, query: String, limit: Int = 30): List<SearchHit> {
        val normQuery = normalize(query).trim()
        if (normQuery.isBlank()) return emptyList()

        val index = indexFor(lawId)
        val numbers = extractArticleNumbers(normQuery)
        val tokens = contentTokens(normQuery)
        val phrase = tokens.joinToString(" ")

        val scored = HashMap<String, Pair<IndexedArticle, Int>>()

        // 1) Número de artículo → primero
        numbers.forEachIndexed { i, num ->
            index.firstOrNull { it.number == num }?.let { scored[it.article.id] = it to (1000 - i * 10) }
        }

        // 2) Palabras y frase
        if (tokens.isNotEmpty()) {
            val curatedBest = runCatching { LegalArticlesRepository.findBestMatchingArticle(query, lawId) }.getOrNull()
            for (ia in index) {
                var score = 0
                var matchedTokens = 0
                if (phrase.length >= 4 && tokens.size > 1) {
                    if (containsWordPrefix(ia.normTitle, phrase)) score += 120
                    if (containsWordPrefix(ia.normText, phrase)) score += 100
                }
                for (t in tokens) {
                    val stem = stemOf(t)
                    val inTitle = containsWordPrefix(ia.normTitle, stem)
                    val inText = containsWordPrefix(ia.normText, stem)
                    val inCategory = containsWordPrefix(ia.normCategory, stem)
                    if (inTitle) score += 20
                    if (inText) score += 10
                    if (inCategory) score += 5
                    if (inTitle || inText || inCategory) matchedTokens++
                }
                if (matchedTokens == 0) continue
                if (matchedTokens == tokens.size) score += 50
                if (curatedBest != null && curatedBest.id == ia.article.id) score += 60
                val previous = scored[ia.article.id]?.second ?: 0
                scored[ia.article.id] = ia to (previous + score)
            }
        }

        return scored.values
            .sortedWith(compareByDescending<Pair<IndexedArticle, Int>> { it.second }.thenBy { it.first.number ?: Int.MAX_VALUE })
            .take(limit)
            .map { (ia, score) -> buildHit(ia.article, query, score) }
    }

    /** Construye un [SearchHit] para un artículo concreto (útil para resultados de la IA). */
    fun buildHit(article: LawArticleDetail, query: String, score: Int, suggestedByAi: Boolean = false): SearchHit {
        val text = article.readableText
        val ranges = findMatchRanges(text, query)
        val (snippet, snippetRanges) = snippetFor(text, ranges)
        return SearchHit(
            article = article,
            score = score,
            matchRanges = ranges,
            snippet = snippet,
            snippetRanges = snippetRanges,
            titleRanges = findMatchRanges(article.topicTitle, query),
            suggestedByAi = suggestedByAi
        )
    }

    /**
     * Posiciones (rangos inclusivos) de [text] que coinciden con [query].
     * Primero intenta la frase completa; si no aparece, resalta cada palabra significativa.
     */
    fun findMatchRanges(text: String, query: String): List<IntRange> {
        if (text.isEmpty()) return emptyList()
        val normText = normalize(text)
        val tokens = contentTokens(normalize(query))
        if (tokens.isEmpty()) return emptyList()

        val ranges = mutableListOf<IntRange>()
        val phrase = tokens.joinToString(" ")
        if (tokens.size > 1) {
            ranges += wordPrefixOccurrences(normText, phrase).map { start -> start..extendToWordEnd(normText, start + phrase.length - 1) }
        }
        if (ranges.isEmpty()) {
            for (t in tokens) {
                val stem = stemOf(t)
                ranges += wordPrefixOccurrences(normText, stem).map { start -> start..extendToWordEnd(normText, start + stem.length - 1) }
            }
        }
        return mergeRanges(ranges)
    }

    /** Minúsculas, sin acentos y con signos convertidos en espacios. Misma longitud que [s]. */
    fun normalize(s: String): String {
        val out = CharArray(s.length)
        for (i in s.indices) out[i] = foldChar(s[i])
        return String(out)
    }

    /** Números de artículo presentes en la consulta normalizada (dígitos o palabras dictadas). */
    fun extractArticleNumbers(normQuery: String): List<Int> {
        val result = mutableListOf<Int>()
        val words = normQuery.split(' ').filter { it.isNotBlank() }

        // Dígitos: "15", "art 15", "15 bis"
        Regex("""\b(\d{1,4})\b""").findAll(normQuery).forEach { m ->
            m.groupValues[1].toIntOrNull()?.let { if (it > 0 && it !in result) result += it }
        }

        // Palabras tras "articulo"/"art": "articulo ciento veintitres"
        for (i in words.indices) {
            if (words[i] == "articulo" || words[i] == "art" || words[i] == "articulos") {
                val n = spanishWordsToNumber(words.drop(i + 1).take(5))
                if (n != null && n > 0 && n !in result) result += n
            }
        }
        // Consulta formada solo por un número dictado: "quince"
        if (result.isEmpty()) {
            spanishWordsToNumber(words)?.let { if (it > 0 && words.all { w -> w in numberWords || w == "y" }) result += it }
        }
        return result
    }

    // ------------------------------------------------------------------ Internos

    private fun indexFor(lawId: String): List<IndexedArticle> {
        val key = lawId.lowercase()
        return indexCache.getOrPut(key) {
            LegalArticlesRepository.getArticlesForLaw(key).map { art ->
                IndexedArticle(
                    article = art,
                    number = LegalArticlesRepository.articleNumberOf(art),
                    normTitle = normalize(art.topicTitle),
                    normText = normalize(art.readableText),
                    normCategory = normalize(art.category)
                )
            }
        }
    }

    private fun contentTokens(normQuery: String): List<String> =
        normQuery.split(' ')
            .filter { it.length >= 3 && it !in stopWords && it.any { c -> c.isLetter() } && it !in numberWords }
            .distinct()

    /** Raíz simple para tolerar plurales y variaciones ("defensas" → "defens"). */
    private fun stemOf(token: String): String = when {
        token.length >= 7 -> token.dropLast(2)
        token.length >= 5 && token.endsWith("s") -> token.dropLast(1)
        else -> token
    }

    private fun containsWordPrefix(normText: String, needle: String): Boolean =
        wordPrefixOccurrences(normText, needle, firstOnly = true).isNotEmpty()

    private fun wordPrefixOccurrences(normText: String, needle: String, firstOnly: Boolean = false): List<Int> {
        if (needle.isBlank()) return emptyList()
        val result = mutableListOf<Int>()
        var from = 0
        while (true) {
            val idx = normText.indexOf(needle, from)
            if (idx < 0) break
            if (idx == 0 || normText[idx - 1] == ' ') {
                result += idx
                if (firstOnly) break
            }
            from = idx + 1
        }
        return result
    }

    private fun extendToWordEnd(normText: String, end: Int): Int {
        var e = end
        while (e + 1 < normText.length && normText[e + 1] != ' ') e++
        return e
    }

    private fun mergeRanges(ranges: List<IntRange>): List<IntRange> {
        if (ranges.isEmpty()) return emptyList()
        val sorted = ranges.sortedBy { it.first }
        val merged = mutableListOf(sorted.first())
        for (r in sorted.drop(1)) {
            val last = merged.last()
            if (r.first <= last.last + 1) merged[merged.size - 1] = last.first..maxOf(last.last, r.last)
            else merged += r
        }
        return merged
    }

    private fun snippetFor(text: String, ranges: List<IntRange>): Pair<String, List<IntRange>> {
        val maxLen = 180
        if (text.length <= maxLen) return text to ranges
        val first = ranges.firstOrNull()?.first ?: 0
        var start = (first - 60).coerceAtLeast(0)
        // Empezar en inicio de palabra
        if (start > 0) {
            val space = text.indexOf(' ', start)
            if (space in start until first) start = space + 1
        }
        val end = (start + maxLen).coerceAtMost(text.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < text.length) "…" else ""
        val snippet = prefix + text.substring(start, end) + suffix
        val shift = prefix.length - start
        val inSnippet = ranges
            .filter { it.last >= start && it.first < end }
            .map { (maxOf(it.first, start) + shift)..(minOf(it.last, end - 1) + shift) }
        return snippet to inSnippet
    }

    private fun foldChar(c: Char): Char {
        if (c.code < 128) {
            return when {
                c in 'A'..'Z' -> c + 32
                c in 'a'..'z' || c in '0'..'9' -> c
                else -> ' '
            }
        }
        return when (c) {
            'á', 'à', 'ä', 'â', 'Á', 'À', 'Ä', 'Â' -> 'a'
            'é', 'è', 'ë', 'ê', 'É', 'È', 'Ë', 'Ê' -> 'e'
            'í', 'ì', 'ï', 'î', 'Í', 'Ì', 'Ï', 'Î' -> 'i'
            'ó', 'ò', 'ö', 'ô', 'Ó', 'Ò', 'Ö', 'Ô' -> 'o'
            'ú', 'ù', 'ü', 'û', 'Ú', 'Ù', 'Ü', 'Û' -> 'u'
            'ñ', 'Ñ' -> 'n'
            else -> if (c.isLetterOrDigit()) {
                Normalizer.normalize(c.toString(), Normalizer.Form.NFD).firstOrNull()?.lowercaseChar() ?: ' '
            } else ' '
        }
    }

    // ------------------------------------------------------------------ Números dictados

    private val units = mapOf(
        "uno" to 1, "un" to 1, "primero" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6,
        "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10, "once" to 11, "doce" to 12, "trece" to 13,
        "catorce" to 14, "quince" to 15, "dieciseis" to 16, "diecisiete" to 17, "dieciocho" to 18,
        "diecinueve" to 19, "veinte" to 20, "veintiuno" to 21, "veintiun" to 21, "veintidos" to 22,
        "veintitres" to 23, "veinticuatro" to 24, "veinticinco" to 25, "veintiseis" to 26, "veintisiete" to 27,
        "veintiocho" to 28, "veintinueve" to 29
    )
    private val tens = mapOf(
        "treinta" to 30, "cuarenta" to 40, "cincuenta" to 50, "sesenta" to 60,
        "setenta" to 70, "ochenta" to 80, "noventa" to 90
    )
    private val hundreds = mapOf(
        "cien" to 100, "ciento" to 100, "doscientos" to 200, "trescientos" to 300, "cuatrocientos" to 400,
        "quinientos" to 500, "seiscientos" to 600, "setecientos" to 700, "ochocientos" to 800, "novecientos" to 900
    )
    private val numberWords: Set<String> = units.keys + tens.keys + hundreds.keys + setOf("mil")

    /** "ciento veintitres" → 123, "mil diez" → 1010. Devuelve null si no empieza con un número. */
    internal fun spanishWordsToNumber(words: List<String>): Int? {
        var total = 0
        var consumed = 0
        for (w in words) {
            when {
                w == "y" && consumed > 0 -> Unit
                w == "mil" -> total = if (total == 0) 1000 else total * 1000
                hundreds.containsKey(w) -> total += hundreds.getValue(w)
                tens.containsKey(w) -> total += tens.getValue(w)
                units.containsKey(w) -> total += units.getValue(w)
                else -> break
            }
            consumed++
        }
        return if (consumed > 0 && total > 0) total else null
    }
}
