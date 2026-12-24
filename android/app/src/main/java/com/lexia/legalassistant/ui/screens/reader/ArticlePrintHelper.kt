package com.lexia.legalassistant.ui.screens.reader

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.lexia.legalassistant.data.model.LawArticleDetail
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Imprime artículos (con coincidencias resaltadas) y/o la opinión de la IA
 * generando HTML limpio y usando el adaptador multipágina de WebView.
 *
 * El diálogo de impresión de Android permite tanto imprimir en Wi-Fi como
 * "Guardar como PDF" con paginación automática.
 */
object ArticlePrintHelper {

    enum class PrintContent {
        ARTICLE,
        AI_OPINION,
        BOTH
    }

    const val AI_DISCLAIMER = "Opinión orientativa generada por IA; no sustituye asesoría legal profesional."

    // Mantiene vivo el WebView hasta que termina de cargarse y se entrega al PrintManager.
    private var activeWebView: WebView? = null

    fun print(
        context: Context,
        article: LawArticleDetail,
        query: String = "",
        matchRanges: List<IntRange> = emptyList(),
        aiText: String? = null,
        aiModelLabel: String? = null,
        content: PrintContent = PrintContent.ARTICLE
    ) {
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val html = buildHtml(
            article = article,
            query = query,
            matchRanges = matchRanges,
            aiText = aiText,
            aiModelLabel = aiModelLabel,
            content = content,
            formattedDate = dateStr
        )
        val suffix = when (content) {
            PrintContent.ARTICLE -> "Artículo"
            PrintContent.AI_OPINION -> "Opinión IA"
            PrintContent.BOTH -> "Artículo y Opinión IA"
        }
        val jobName = "LexIA - ${article.lawShortName} ${article.articleNumber} ($suffix)"
        printHtmlDocument(context, html, jobName)
    }

    /** Imprime directamente una respuesta del chat de la IA (con o sin artículo citado). */
    fun printAiResponse(
        context: Context,
        lawTitle: String,
        question: String,
        aiText: String,
        aiModelLabel: String?,
        citedArticle: LawArticleDetail? = null,
        matchRanges: List<IntRange> = emptyList()
    ) {
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val html = if (citedArticle != null) {
            buildHtml(
                article = citedArticle,
                query = question,
                matchRanges = matchRanges,
                aiText = aiText,
                aiModelLabel = aiModelLabel,
                content = PrintContent.BOTH,
                formattedDate = dateStr
            )
        } else {
            buildStandaloneAiHtml(
                lawTitle = lawTitle,
                question = question,
                aiText = aiText,
                aiModelLabel = aiModelLabel,
                formattedDate = dateStr
            )
        }
        val jobName = citedArticle?.let { "LexIA - ${it.lawShortName} ${it.articleNumber} (Opinión IA)" }
            ?: "LexIA - Opinión IA"
        printHtmlDocument(context, html, jobName)
    }

    private fun printHtmlDocument(context: Context, html: String, jobName: String) {
        val runOnMain = {
            try {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                if (printManager == null) {
                    Toast.makeText(context, "Servicio de impresión no disponible en este dispositivo", Toast.LENGTH_SHORT).show()
                } else {
                    val webView = WebView(context)
                    activeWebView = webView
                    webView.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false

                        override fun onPageFinished(view: WebView?, url: String?) {
                            try {
                                val adapter = webView.createPrintDocumentAdapter(jobName)
                                val attributes = PrintAttributes.Builder()
                                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                                    .build()
                                printManager.print(jobName, adapter, attributes)
                            } catch (e: Exception) {
                                Toast.makeText(context, "Error al iniciar impresión: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                            } finally {
                                activeWebView = null
                            }
                        }
                    }
                    webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Error al preparar el documento: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            runOnMain()
        } else {
            Handler(Looper.getMainLooper()).post(runOnMain)
        }
    }

    /** Función pura para construir el HTML imprimible (cubierta por pruebas unitarias). */
    internal fun buildHtml(
        article: LawArticleDetail,
        query: String,
        matchRanges: List<IntRange>,
        aiText: String?,
        aiModelLabel: String?,
        content: PrintContent,
        formattedDate: String = ""
    ): String {
        val includeArticle = content == PrintContent.ARTICLE || content == PrintContent.BOTH
        val includeAi = (content == PrintContent.AI_OPINION || content == PrintContent.BOTH) && !aiText.isNullOrBlank()

        val sb = StringBuilder()
        sb.append(htmlHeader("LexIA · ${escapeHtml(article.lawShortName)} · ${escapeHtml(article.articleNumber)}"))
        sb.append("""
            <div class="header">
              <div class="brand">LexIA · Consulta Jurídica</div>
              <h1>${escapeHtml(article.lawShortName)} — ${escapeHtml(article.articleNumber)}</h1>
              <div class="meta">${escapeHtml(article.topicTitle)} · Materia: ${escapeHtml(article.category)}${if (formattedDate.isNotBlank()) " · Consulta: ${escapeHtml(formattedDate)}" else ""}</div>
            </div>
        """.trimIndent())

        if (query.isNotBlank()) {
            sb.append("""
                <div class="query-box">
                  <strong>Búsqueda:</strong> «${escapeHtml(query)}»
                </div>
            """.trimIndent())
        }

        if (includeArticle) {
            val highlightedBody = highlightToHtml(article.readableText, matchRanges)
            val sourceTag = if (article.hasOfficialText) {
                "Texto oficial (${escapeHtml(article.dofStatus)} · Reforma: ${escapeHtml(article.lastReformDate)})"
            } else {
                "Texto mostrado: síntesis del artículo (${escapeHtml(article.dofStatus)} · Reforma: ${escapeHtml(article.lastReformDate)})"
            }
            sb.append("""
                <section class="card">
                  <h2>${escapeHtml(article.articleNumber)} — ${escapeHtml(article.topicTitle)}</h2>
                  <div class="article-body">$highlightedBody</div>
                  <div class="source-note">$sourceTag</div>
                </section>
            """.trimIndent())
        }

        if (includeAi && aiText != null) {
            val modelInfo = aiModelLabel?.takeIf { it.isNotBlank() }?.let { " · ${escapeHtml(it)}" } ?: ""
            sb.append("""
                <section class="card ai-card">
                  <h2>Opinión de la IA$modelInfo</h2>
                  <div class="ai-body">${formatPlainTextAsHtml(aiText)}</div>
                  <div class="disclaimer">${escapeHtml(AI_DISCLAIMER)}</div>
                </section>
            """.trimIndent())
        }

        sb.append("</body></html>")
        return sb.toString()
    }

    internal fun buildStandaloneAiHtml(
        lawTitle: String,
        question: String,
        aiText: String,
        aiModelLabel: String?,
        formattedDate: String = ""
    ): String {
        val modelInfo = aiModelLabel?.takeIf { it.isNotBlank() }?.let { " · ${escapeHtml(it)}" } ?: ""
        val sb = StringBuilder()
        sb.append(htmlHeader("LexIA · Opinión de la IA"))
        sb.append("""
            <div class="header">
              <div class="brand">LexIA · Opinión de la IA</div>
              <h1>${escapeHtml(lawTitle)}</h1>
              <div class="meta">${if (formattedDate.isNotBlank()) "Consulta: ${escapeHtml(formattedDate)}" else ""}</div>
            </div>
        """.trimIndent())
        if (question.isNotBlank()) {
            sb.append("""<div class="query-box"><strong>Pregunta:</strong> «${escapeHtml(question)}»</div>""")
        }
        sb.append("""
            <section class="card ai-card">
              <h2>Respuesta$modelInfo</h2>
              <div class="ai-body">${formatPlainTextAsHtml(aiText)}</div>
              <div class="disclaimer">${escapeHtml(AI_DISCLAIMER)}</div>
            </section>
            </body></html>
        """.trimIndent())
        return sb.toString()
    }

    /**
     * Escapa todo el texto HTML y envuelve los [ranges] (índices inclusivos sobre [text])
     * con `<mark>...</mark>`, respetando saltos de línea.
     */
    internal fun highlightToHtml(text: String, ranges: List<IntRange>): String {
        if (text.isEmpty()) return ""
        val safeRanges = ranges
            .mapNotNull { r ->
                val s = r.first.coerceIn(0, text.lastIndex)
                val e = r.last.coerceIn(0, text.lastIndex)
                if (s <= e) s..e else null
            }
            .sortedBy { it.first }

        if (safeRanges.isEmpty()) {
            return formatPlainTextAsHtml(text)
        }

        // Fusionar rangos solapados para no anidar <mark>
        val merged = mutableListOf(safeRanges.first())
        for (r in safeRanges.drop(1)) {
            val last = merged.last()
            if (r.first <= last.last + 1) {
                merged[merged.size - 1] = last.first..maxOf(last.last, r.last)
            } else {
                merged += r
            }
        }

        val sb = StringBuilder(text.length + merged.size * 15)
        var cursor = 0
        for (r in merged) {
            if (r.first > cursor) {
                sb.append(formatPlainTextAsHtml(text.substring(cursor, r.first)))
            }
            sb.append("<mark>")
            sb.append(formatPlainTextAsHtml(text.substring(r.first, r.last + 1)))
            sb.append("</mark>")
            cursor = r.last + 1
        }
        if (cursor < text.length) {
            sb.append(formatPlainTextAsHtml(text.substring(cursor)))
        }
        return sb.toString()
    }

    internal fun escapeHtml(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun formatPlainTextAsHtml(raw: String): String =
        escapeHtml(raw).replace("\r\n", "\n").replace("\n", "<br/>")

    private fun htmlHeader(title: String): String = """
        <!DOCTYPE html>
        <html lang="es">
        <head>
        <meta charset="UTF-8" />
        <title>$title</title>
        <style>
          @page { size: A4; margin: 18mm 16mm; }
          body { font-family: -apple-system, 'Roboto', 'Segoe UI', sans-serif; color: #0B1C30; font-size: 11.5pt; line-height: 1.55; margin: 0; padding: 0; }
          .header { border-bottom: 2px solid #00236F; padding-bottom: 10px; margin-bottom: 14px; }
          .brand { font-size: 9pt; text-transform: uppercase; letter-spacing: 0.8px; color: #4F5E83; font-weight: 700; }
          h1 { font-size: 16pt; color: #00236F; margin: 4px 0 4px 0; }
          h2 { font-size: 12.5pt; color: #00236F; margin: 0 0 8px 0; }
          .meta { font-size: 9.5pt; color: #444651; }
          .query-box { background: #EFF4FF; border-left: 4px solid #00236F; padding: 8px 12px; margin-bottom: 14px; font-size: 10.5pt; }
          .card { border: 1px solid #C5C5D3; border-radius: 6px; padding: 14px; margin-bottom: 14px; page-break-inside: avoid; }
          .ai-card { background: #F8F9FF; border-color: #90A8FF; }
          .article-body { font-size: 11.5pt; color: #0B1C30; text-align: justify; }
          .ai-body { font-size: 11pt; color: #0B1C30; }
          mark { background: #FDE68A; color: #0B1C30; font-weight: 700; padding: 1px 3px; border-radius: 2px; border-bottom: 1.5px solid #92400E; }
          .source-note { margin-top: 10px; font-size: 9pt; color: #4F5E83; border-top: 1px solid #E5EEFF; padding-top: 6px; }
          .disclaimer { margin-top: 10px; font-size: 9pt; color: #6E3900; background: #FFECE0; padding: 6px 10px; border-radius: 4px; font-style: italic; }
        </style>
        </head>
        <body>
    """.trimIndent()
}
