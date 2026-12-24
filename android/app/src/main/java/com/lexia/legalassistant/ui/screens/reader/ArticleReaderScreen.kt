package com.lexia.legalassistant.ui.screens.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lexia.legalassistant.data.repository.AiModelRepository
import com.lexia.legalassistant.data.repository.AuthRepository
import com.lexia.legalassistant.data.repository.TelemetryRepository
import com.lexia.legalassistant.navigation.LegalNavigationSession
import com.lexia.legalassistant.ui.components.HighlightedText
import com.lexia.legalassistant.ui.screens.search.SearchAiModelDialog
import com.lexia.legalassistant.ui.theme.LexiaAi100
import com.lexia.legalassistant.ui.theme.LexiaAi800
import com.lexia.legalassistant.ui.theme.LexiaOnPrimary
import com.lexia.legalassistant.ui.theme.LexiaOnSurface
import com.lexia.legalassistant.ui.theme.LexiaOnSurfaceVariant
import com.lexia.legalassistant.ui.theme.LexiaOutline
import com.lexia.legalassistant.ui.theme.LexiaOutlineVariant
import com.lexia.legalassistant.ui.theme.LexiaPrimary
import com.lexia.legalassistant.ui.theme.LexiaPrimaryContainer
import com.lexia.legalassistant.ui.theme.LexiaSecondary
import com.lexia.legalassistant.ui.theme.LexiaSuccess100
import com.lexia.legalassistant.ui.theme.LexiaSuccess800
import com.lexia.legalassistant.ui.theme.LexiaSurface
import com.lexia.legalassistant.ui.theme.LexiaSurfaceContainerLow
import com.lexia.legalassistant.ui.theme.LexiaSurfaceContainerLowest

@Composable
fun ArticleReaderScreen(
    articleId: String,
    initialQuery: String = "",
    onNavigateBack: () -> Unit,
    onAskAiAboutArticle: (lawId: String, articleId: String) -> Unit,
    readerViewModel: ReaderViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by readerViewModel.uiState.collectAsState()
    val currentAiModel by AiModelRepository.currentModel.collectAsState()
    val listState = rememberLazyListState()

    var showPrintSheet by remember { mutableStateOf(false) }
    var showAiPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        AiModelRepository.init(context)
    }

    LaunchedEffect(articleId, initialQuery) {
        readerViewModel.loadArticle(articleId, initialQuery)
    }

    // Desplaza automáticamente hacia el párrafo que contiene la coincidencia activa
    LaunchedEffect(uiState.activeParagraphIndex, uiState.article?.id) {
        val targetParagraph = uiState.activeParagraphIndex
        if (targetParagraph >= 0) {
            // +1 por la cabecera del artículo en el LazyColumn
            listState.animateScrollToItem(index = targetParagraph + 1)
        }
    }

    val article = uiState.article

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LexiaSurface)
    ) {
        // 1. Barra superior: Volver · Título corto · Anterior / Siguiente artículo
        Surface(
            color = LexiaSurfaceContainerLowest,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver",
                        tint = LexiaPrimary
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = article?.let { "${it.lawShortName} · ${it.articleNumber}" } ?: "Artículo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = LexiaPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (article != null) {
                        Text(
                            text = article.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = LexiaSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    enabled = uiState.previousArticleId != null,
                    onClick = {
                        uiState.previousArticleId?.let { prev ->
                            readerViewModel.loadArticle(prev, uiState.query)
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronLeft,
                        contentDescription = "Artículo anterior",
                        tint = if (uiState.previousArticleId != null) LexiaPrimary else LexiaOutlineVariant
                    )
                }

                IconButton(
                    enabled = uiState.nextArticleId != null,
                    onClick = {
                        uiState.nextArticleId?.let { next ->
                            readerViewModel.loadArticle(next, uiState.query)
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Artículo siguiente",
                        tint = if (uiState.nextArticleId != null) LexiaPrimary else LexiaOutlineVariant
                    )
                }
            }
        }

        // 2. Navegador de coincidencias (solo si hubo coincidencia en el texto)
        if (uiState.totalMatches > 0) {
            Surface(
                color = LexiaAi100,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Coincidencia ${uiState.activeMatchIndex + 1} de ${uiState.totalMatches} · «${uiState.query}»",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = LexiaAi800,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.totalMatches > 1) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { readerViewModel.previousMatch() },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Anterior coincidencia", tint = LexiaAi800)
                            }
                            IconButton(
                                onClick = { readerViewModel.nextMatch() },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Siguiente coincidencia", tint = LexiaAi800)
                            }
                        }
                    }
                }
            }
        }

        // 3. Cuerpo del artículo completo + tarjeta opcional "Explicación sencilla"
        if (article != null) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Cabecera del artículo
                item(key = "header") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (article.hasOfficialText) LexiaSuccess100 else LexiaSurfaceContainerLow
                            ) {
                                Text(
                                    text = if (article.hasOfficialText) "Texto oficial" else "Síntesis del artículo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (article.hasOfficialText) LexiaSuccess800 else LexiaSecondary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = "${article.dofStatus} · ${article.lastReformDate}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LexiaOutline
                            )
                        }

                        Text(
                            text = article.topicTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = LexiaOnSurface
                        )
                    }
                }

                // Párrafos del artículo (seleccionables y con resaltado)
                items(uiState.paragraphs, key = { "p_${it.index}" }) { paragraph ->
                    val localActiveIdx = if (
                        uiState.totalMatches > 0 &&
                        uiState.activeMatchIndex >= paragraph.firstGlobalMatchIndex &&
                        uiState.activeMatchIndex < paragraph.firstGlobalMatchIndex + paragraph.ranges.size
                    ) {
                        uiState.activeMatchIndex - paragraph.firstGlobalMatchIndex
                    } else {
                        -1
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = LexiaSurfaceContainerLowest,
                        border = BorderStroke(1.dp, LexiaOutlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectionContainer {
                            HighlightedText(
                                text = paragraph.text,
                                ranges = paragraph.ranges,
                                activeRangeIndex = localActiveIdx,
                                style = MaterialTheme.typography.bodyLarge,
                                color = LexiaOnSurface,
                                lineHeight = 27.sp,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                // Tarjeta desplegable: Explicación sencilla ("Explícamelo")
                if (uiState.isSummaryExpanded || uiState.isLoadingSummary) {
                    item(key = "summary_card") {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = LexiaSurfaceContainerLow),
                            border = BorderStroke(1.dp, LexiaPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lightbulb,
                                            contentDescription = null,
                                            tint = LexiaPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Explicación sencilla",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = LexiaPrimary
                                        )
                                    }

                                    IconButton(
                                        onClick = { readerViewModel.toggleSummary(currentAiModel) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.isSummaryExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = "Ocultar explicación",
                                            tint = LexiaSecondary
                                        )
                                    }
                                }

                                if (uiState.isLoadingSummary) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = LexiaPrimary
                                        )
                                        Text(
                                            text = "Preparando explicación con ${currentAiModel.name}...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LexiaSecondary
                                        )
                                    }
                                } else {
                                    uiState.summary?.let { sum ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (sum.isAi) LexiaSuccess100 else LexiaAi100
                                        ) {
                                            Text(
                                                text = sum.modelLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (sum.isAi) LexiaSuccess800 else LexiaAi800,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }

                                        sum.fallbackReason?.let { reason ->
                                            Text(
                                                text = reason,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = LexiaSecondary
                                            )
                                        }

                                        SelectionContainer {
                                            Text(
                                                text = sum.text,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = LexiaOnSurface,
                                                lineHeight = 22.sp
                                            )
                                        }

                                        if (sum.isAi) {
                                            Text(
                                                text = ArticlePrintHelper.AI_DISCLAIMER,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = LexiaOutline
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(onClick = { showAiPicker = true }) {
                                                Text("Cambiar IA", color = LexiaSecondary)
                                            }
                                            TextButton(onClick = {
                                                readerViewModel.requestSummary(currentAiModel, forceRefresh = true)
                                            }) {
                                                Text("Volver a explicar", color = LexiaPrimary, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Barra inferior fija con 3 acciones grandes y claras (48 dp)
        Surface(
            color = LexiaSurfaceContainerLowest,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = {
                        readerViewModel.toggleSummary(currentAiModel)
                        article?.let { art ->
                            TelemetryRepository.trackConsultation(
                                userId = AuthRepository.currentUser.value?.id ?: "guest",
                                eventType = "explain_article",
                                lawId = art.lawId,
                                articleId = art.id,
                                queryText = uiState.query.ifBlank { art.articleNumber },
                                searchMode = if (currentAiModel.isOfflineCapable) "LOCAL" else "AI",
                                aiModel = currentAiModel.name,
                                isVoice = false
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp), tint = LexiaPrimary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Explícamelo", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = LexiaPrimary, maxLines = 1)
                }

                Button(
                    onClick = { showPrintSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LexiaPrimary,
                        contentColor = LexiaOnPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Imprimir", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                }

                OutlinedButton(
                    onClick = {
                        article?.let { art ->
                            LegalNavigationSession.selectArticle(art.lawId, art.id)
                            onAskAiAboutArticle(art.lawId, art.id)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp), tint = LexiaPrimary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preguntar IA", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = LexiaPrimary, maxLines = 1)
                }
            }
        }
    }

    if (showPrintSheet && article != null) {
        PrintOptionsSheet(
            hasAiOpinion = uiState.summary != null,
            hasHighlights = uiState.fullTextMatchRanges.isNotEmpty(),
            onDismiss = { showPrintSheet = false },
            onSelect = { content ->
                showPrintSheet = false
                TelemetryRepository.trackConsultation(
                    userId = AuthRepository.currentUser.value?.id ?: "guest",
                    eventType = "print",
                    lawId = article.lawId,
                    articleId = article.id,
                    queryText = uiState.query.ifBlank { article.articleNumber },
                    searchMode = content.name,
                    aiModel = uiState.summary?.modelLabel ?: "",
                    isVoice = false
                )
                when (content) {
                    ArticlePrintHelper.PrintContent.ARTICLE -> {
                        ArticlePrintHelper.print(
                            context = context,
                            article = article,
                            query = uiState.query,
                            matchRanges = uiState.fullTextMatchRanges,
                            content = ArticlePrintHelper.PrintContent.ARTICLE
                        )
                    }
                    ArticlePrintHelper.PrintContent.AI_OPINION,
                    ArticlePrintHelper.PrintContent.BOTH -> {
                        val existing = uiState.summary
                        if (existing != null) {
                            ArticlePrintHelper.print(
                                context = context,
                                article = article,
                                query = uiState.query,
                                matchRanges = uiState.fullTextMatchRanges,
                                aiText = existing.text,
                                aiModelLabel = existing.modelLabel,
                                content = content
                            )
                        } else {
                            readerViewModel.requestSummary(
                                aiModel = currentAiModel,
                                forceRefresh = false
                            ) { generated ->
                                ArticlePrintHelper.print(
                                    context = context,
                                    article = article,
                                    query = uiState.query,
                                    matchRanges = uiState.fullTextMatchRanges,
                                    aiText = generated.text,
                                    aiModelLabel = generated.modelLabel,
                                    content = content
                                )
                            }
                        }
                    }
                }
            }
        )
    }

    if (showAiPicker) {
        SearchAiModelDialog(onDismiss = { showAiPicker = false })
    }
}
