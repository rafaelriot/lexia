package com.lexia.legalassistant.navigation

import android.net.Uri

sealed class Screen(val route: String, val title: String) {
    data object Catalog : Screen("catalog", "Libros")
    data object Search : Screen("search", "Buscar")
    data object Reader : Screen("reader/{articleId}?q={q}", "Artículo") {
        const val ARG_ARTICLE_ID = "articleId"
        const val ARG_QUERY = "q"
        fun build(articleId: String, query: String = ""): String =
            "reader/${Uri.encode(articleId)}?q=${Uri.encode(query)}"
    }
    data object Chat : Screen("chat", "Preguntar IA")
    data object History : Screen("history", "Historial")
    data object Profile : Screen("profile", "Perfil")
    data object ArticleDetail : Screen("article_detail", "Artículo")
    data object PdfViewer : Screen("pdf_viewer", "Dictamen")
    data object ProcessMail : Screen("process_mail", "Redacción Procesal")
    data object Auth : Screen("auth", "Iniciar Sesión")
}
