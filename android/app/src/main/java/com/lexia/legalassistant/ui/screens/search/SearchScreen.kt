package com.lexia.legalassistant.ui.screens.search

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lexia.legalassistant.data.model.SearchHit
import com.lexia.legalassistant.data.model.SearchMode
import com.lexia.legalassistant.data.repository.AiModelRepository
import com.lexia.legalassistant.data.repository.AuthRepository
import com.lexia.legalassistant.data.repository.ConsultationHistoryRepository
import com.lexia.legalassistant.data.repository.LegalArticlesRepository
import com.lexia.legalassistant.data.repository.TelemetryRepository
import com.lexia.legalassistant.navigation.LegalNavigationSession
import com.lexia.legalassistant.ui.components.AiProviderSettingsCard
import com.lexia.legalassistant.ui.components.HighlightedText
import com.lexia.legalassistant.ui.screens.chat.AudioVoiceHelper
import com.lexia.legalassistant.ui.theme.LexiaAi100
import com.lexia.legalassistant.ui.theme.LexiaAi800
import com.lexia.legalassistant.ui.theme.LexiaError
import com.lexia.legalassistant.ui.theme.LexiaErrorContainer
import com.lexia.legalassistant.ui.theme.LexiaOnErrorContainer
import com.lexia.legalassistant.ui.theme.LexiaOnPrimary
import com.lexia.legalassistant.ui.theme.LexiaOnSecondaryContainer
import com.lexia.legalassistant.ui.theme.LexiaOnSurface
import com.lexia.legalassistant.ui.theme.LexiaOnSurfaceVariant
import com.lexia.legalassistant.ui.theme.LexiaOutline
import com.lexia.legalassistant.ui.theme.LexiaOutlineVariant
import com.lexia.legalassistant.ui.theme.LexiaPrimary
import com.lexia.legalassistant.ui.theme.LexiaPrimaryContainer
import com.lexia.legalassistant.ui.theme.LexiaSecondary
import com.lexia.legalassistant.ui.theme.LexiaSecondaryContainer
import com.lexia.legalassistant.ui.theme.LexiaSuccess100
import com.lexia.legalassistant.ui.theme.LexiaSuccess800
import com.lexia.legalassistant.ui.theme.LexiaSurface
import com.lexia.legalassistant.ui.theme.LexiaSurfaceContainerLow
import com.lexia.legalassistant.ui.theme.LexiaSurfaceContainerLowest

@Composable
fun SearchScreen(
    onChangeBook: () -> Unit,
    onOpenArticle: (articleId: String, query: String) -> Unit,
    onAskInChat: (lawId: String, prefillQuery: String) -> Unit,
    searchViewModel: SearchViewModel = viewModel()
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    val navState by LegalNavigationSession.currentState.collectAsState()
    val uiState by searchViewModel.uiState.collectAsState()
    val currentAiModel by AiModelRepository.currentModel.collectAsState()

    var isRecording by remember { mutableStateOf(false) }
    var liveVoiceText by remember { mutableStateOf("") }
    var showAiPicker by remember { mutableStateOf(false) }

    val audioHelper = remember { AudioVoiceHelper(context) }
    DisposableEffect(Unit) {
        onDispose { audioHelper.release() }
    }

    LaunchedEffect(Unit) {
        AiModelRepository.init(context)
        AuthRepository.init(context)
    }

    LaunchedEffect(navState.lawId) {
        searchViewModel.setLaw(navState.lawId.ifBlank { "cpeum" })
    }

    val currentLaw = remember(uiState.lawId) {
        LegalArticlesRepository.getLawById(uiState.lawId)
    }

    fun openHit(hit: SearchHit, isVoice: Boolean = false) {
        keyboardController?.hide()
        val userId = AuthRepository.currentUser.value?.id ?: "guest"
        ConsultationHistoryRepository.recordConsultation(
            context = context,
            query = uiState.query.ifBlank { hit.article.articleNumber },
            aiAnswer = hit.article.topicTitle,
            lawId = hit.article.lawId,
            articleId = hit.article.id,
            groupName = null,
            isVoice = isVoice,
            userId = userId
        )
        TelemetryRepository.trackConsultation(
            userId = userId,
            eventType = if (uiState.mode == SearchMode.AI) "search_ai" else "search_local",
            lawId = hit.article.lawId,
            articleId = hit.article.id,
            queryText = uiState.query.ifBlank { hit.article.articleNumber },
            searchMode = uiState.mode.name,
            aiModel = if (uiState.mode == SearchMode.AI) currentAiModel.name else "Local",
            isVoice = isVoice
        )
        LegalNavigationSession.selectArticle(hit.article.lawId, hit.article.id)
        onOpenArticle(hit.article.id, uiState.query.trim())
    }

    fun submitSearch(queryOverride: String? = null, fromVoice: Boolean = false) {
        val q = (queryOverride ?: uiState.query).trim()
        if (q.isBlank()) return
        keyboardController?.hide()

        val directHit = searchViewModel.resolveDirectArticleJump(q)
        if (directHit != null) {
            openHit(directHit, isVoice = fromVoice)
            return
        }
        if (uiState.mode == SearchMode.AI) {
            searchViewModel.runAiSearch(currentAiModel)
        }
    }

    fun startDictation() {
        isRecording = true
        liveVoiceText = ""
        val started = audioHelper.startRecording(
            onPartialResult = { partial ->
                liveVoiceText = partial
                if (partial.isNotBlank()) {
                    searchViewModel.onQueryChange(partial)
                }
            },
            onFinalResult = { finalText, _ ->
                if (finalText.isNotBlank()) {
                    liveVoiceText = finalText
                    searchViewModel.onQueryChange(finalText)
                }
            }
        )
        if (!started) {
            isRecording = false
            Toast.makeText(context, "No se pudo iniciar el micrófono", Toast.LENGTH_SHORT).show()
        }
    }

    fun stopDictation() {
        isRecording = false
        audioHelper.stopRecording { _, recognized ->
            val finalQuery = recognized.ifBlank { liveVoiceText }.ifBlank { audioHelper.lastTranscribedText }.trim()
            liveVoiceText = ""
            if (finalQuery.isNotBlank()) {
                searchViewModel.onQueryChange(finalQuery)
                submitSearch(queryOverride = finalQuery, fromVoice = true)
            } else {
                Toast.makeText(context, "No se escuchó ninguna frase. Intenta de nuevo.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) startDictation()
            else Toast.makeText(context, "Se necesita permiso de micrófono para dictar", Toast.LENGTH_SHORT).show()
        }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LexiaSurface)
    ) {
        // 1. Encabezado del libro activo con botón rápido "Cambiar"
        Surface(
            color = LexiaSurfaceContainerLowest,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(LexiaPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = null,
                            tint = LexiaOnPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentLaw.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = LexiaPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${currentLaw.articlesCount} artículos · ${currentLaw.jurisdiction}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LexiaSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = onChangeBook,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = LexiaPrimary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cambiar", style = MaterialTheme.typography.labelMedium, color = LexiaPrimary)
                    }
                }

                // 2. Campo grande para escribir o dictar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.query,
                        onValueChange = { searchViewModel.onQueryChange(it) },
                        placeholder = {
                            Text(
                                text = "Escribe o dicta qué buscas (ej. art 16, cateo)...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LexiaOutline,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = LexiaPrimary)
                        },
                        trailingIcon = {
                            if (uiState.query.isNotBlank()) {
                                IconButton(onClick = { searchViewModel.clearQuery() }) {
                                    Icon(Icons.Default.Close, contentDescription = "Limpiar", tint = LexiaSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = LexiaSurfaceContainerLow,
                            unfocusedContainerColor = LexiaSurfaceContainerLow,
                            focusedBorderColor = LexiaPrimary,
                            unfocusedBorderColor = LexiaOutlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                    )

                    IconButton(
                        onClick = {
                            if (isRecording) {
                                stopDictation()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) startDictation()
                                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (isRecording) LexiaError else LexiaPrimary)
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (isRecording) "Detener dictado" else "Dictar búsqueda",
                            tint = LexiaOnPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Banner de dictado en curso
                if (isRecording) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = LexiaErrorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (liveVoiceText.isNotBlank()) "🎙️ «$liveVoiceText»" else "🎙️ Escuchando... di el artículo o tema y toca detener",
                                style = MaterialTheme.typography.bodySmall,
                                color = LexiaOnErrorContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { stopDictation() }) {
                                Text("Buscar", color = LexiaError, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 3. Selector simple: Sin IA (rápido) vs Con IA
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.mode == SearchMode.LOCAL,
                        onClick = { searchViewModel.setMode(SearchMode.LOCAL, currentAiModel) },
                        label = { Text("Sin IA (rápido)", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LexiaPrimary,
                            selectedLabelColor = LexiaOnPrimary,
                            selectedLeadingIconColor = LexiaOnPrimary,
                            containerColor = LexiaSurfaceContainerLow,
                            labelColor = LexiaOnSurface
                        )
                    )

                    FilterChip(
                        selected = uiState.mode == SearchMode.AI,
                        onClick = { searchViewModel.setMode(SearchMode.AI, currentAiModel) },
                        label = { Text("Con IA", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LexiaPrimary,
                            selectedLabelColor = LexiaOnPrimary,
                            selectedLeadingIconColor = LexiaOnPrimary,
                            containerColor = LexiaSurfaceContainerLow,
                            labelColor = LexiaOnSurface
                        )
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    if (uiState.mode == SearchMode.AI) {
                        TextButton(
                            onClick = { showAiPicker = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = LexiaPrimary)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = currentAiModel.shortBadge,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = LexiaPrimary
                            )
                        }
                    }
                }

                if (uiState.mode == SearchMode.AI && uiState.query.isNotBlank()) {
                    Button(
                        onClick = { searchViewModel.runAiSearch(currentAiModel) },
                        enabled = !uiState.isSearching,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LexiaPrimary,
                            contentColor = LexiaOnPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        if (uiState.isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = LexiaOnPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Buscando con ${currentAiModel.name}...")
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buscar con ${currentAiModel.iconEmoji} ${currentAiModel.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        if (uiState.isSearching && uiState.mode == SearchMode.LOCAL) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = LexiaPrimary,
                trackColor = LexiaSurfaceContainerLow
            )
        }

        // 4. Contenido principal: estado vacío o resultados en vivo
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Aviso informativo (ej. si falta API Key)
            uiState.infoMessage?.let { msg ->
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = LexiaAi100,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = LexiaAi800,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { showAiPicker = true }) {
                                Text("Configurar IA", color = LexiaPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Nota breve de la IA cuando se buscó con IA
            uiState.aiNote?.let { note ->
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LexiaSurfaceContainerLow,
                        border = BorderStroke(1.dp, LexiaOutlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Sugerencia de ${uiState.aiModelLabel ?: "la IA"}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = LexiaPrimary
                            )
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall,
                                color = LexiaOnSurface,
                                lineHeight = 19.sp
                            )
                        }
                    }
                }
            }

            if (uiState.query.isBlank()) {
                item {
                    EmptySearchGuide(
                        lawId = uiState.lawId,
                        lawShortName = currentLaw.shortName,
                        onPickExample = { example ->
                            searchViewModel.onQueryChange(example)
                            val direct = searchViewModel.resolveDirectArticleJump(example)
                            if (direct != null) openHit(direct)
                        }
                    )
                }
            } else if (uiState.hits.isEmpty() && !uiState.isSearching) {
                item {
                    NoResultsCard(
                        query = uiState.query,
                        lawShortName = currentLaw.shortName,
                        isAiMode = uiState.mode == SearchMode.AI,
                        onTryWithAi = {
                            searchViewModel.setMode(SearchMode.AI, currentAiModel)
                        },
                        onAskInChat = { onAskInChat(uiState.lawId, uiState.query) }
                    )
                }
            } else {
                item {
                    Text(
                        text = if (uiState.hits.size == 1) "1 artículo coincide" else "${uiState.hits.size} artículos coinciden",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = LexiaSecondary
                    )
                }

                items(uiState.hits, key = { it.article.id }) { hit ->
                    SearchHitCard(
                        hit = hit,
                        onClick = { openHit(hit) }
                    )
                }
            }
        }
    }

    if (showAiPicker) {
        SearchAiModelDialog(
            onDismiss = { showAiPicker = false }
        )
    }
}

@Composable
private fun SearchHitCard(
    hit: SearchHit,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = LexiaSurfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, if (hit.suggestedByAi) LexiaPrimary else LexiaOutlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = hit.article.articleNumber,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = LexiaPrimary
                    )
                    if (hit.suggestedByAi) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = LexiaAi100
                        ) {
                            Text(
                                text = "Sugerido por IA",
                                style = MaterialTheme.typography.labelSmall,
                                color = LexiaAi800,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                HighlightedText(
                    text = hit.article.topicTitle,
                    ranges = hit.titleRanges,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LexiaOnSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                HighlightedText(
                    text = hit.snippet,
                    ranges = hit.snippetRanges,
                    style = MaterialTheme.typography.bodySmall,
                    color = LexiaOnSurfaceVariant,
                    lineHeight = 19.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Abrir artículo",
                tint = LexiaPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun EmptySearchGuide(
    lawId: String,
    lawShortName: String,
    onPickExample: (String) -> Unit
) {
    val examples = remember(lawId) {
        when (lawId.lowercase()) {
            "cpf" -> listOf("Art. 15", "legítima defensa", "tentativa", "robo", "homicidio")
            "cnpp" -> listOf("Art. 146", "flagrancia", "prisión preventiva", "audiencia inicial")
            "amparo" -> listOf("Art. 1", "suspensión del acto", "amparo indirecto", "quejoso")
            "cpet" -> listOf("Art. 115", "feminicidio", "estupro", "abigeato")
            "lft" -> listOf("Art. 47", "despido", "salario", "aguinaldo", "jornada")
            "ccf", "ccet" -> listOf("Art. 1", "matrimonio", "divorcio", "alimentos", "propiedad")
            else -> listOf("Art. 1", "Art. 16", "derechos humanos", "nacionalidad", "amparo", "trabajo")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Escribe una frase, una palabra o un número de artículo de $lawShortName, o toca el micrófono para dictarlo.",
            style = MaterialTheme.typography.bodyMedium,
            color = LexiaOnSurfaceVariant,
            lineHeight = 22.sp
        )
        Text(
            text = "Ejemplos rápidos:",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = LexiaPrimary
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(examples) { example ->
                FilterChip(
                    selected = false,
                    onClick = { onPickExample(example) },
                    label = { Text(example) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = LexiaSurfaceContainerLowest,
                        labelColor = LexiaPrimary
                    )
                )
            }
        }
    }
}

@Composable
private fun NoResultsCard(
    query: String,
    lawShortName: String,
    isAiMode: Boolean,
    onTryWithAi: () -> Unit,
    onAskInChat: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = LexiaSurfaceContainerLowest),
        border = BorderStroke(1.dp, LexiaOutlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "No se encontraron coincidencias exactas para «$query» en $lawShortName.",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = LexiaOnSurface
            )
            Text(
                text = "Puedes intentar buscar con palabras más cortas, activar la búsqueda con IA o preguntarle directamente a la IA.",
                style = MaterialTheme.typography.bodySmall,
                color = LexiaOnSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isAiMode) {
                    Button(
                        onClick = onTryWithAi,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LexiaPrimary,
                            contentColor = LexiaOnPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Buscar con IA")
                    }
                }
                OutlinedButton(
                    onClick = onAskInChat,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Preguntar en el chat", color = LexiaPrimary)
                }
            }
        }
    }
}

@Composable
fun SearchAiModelDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val currentAiModel by AiModelRepository.currentModel.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Elegir Inteligencia Artificial",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = LexiaPrimary
                )
                Text(
                    text = "Modelos de pago, gratuitos con límite y modo sin IA",
                    style = MaterialTheme.typography.bodySmall,
                    color = LexiaSecondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiModelRepository.availableModels.forEach { model ->
                    val isSelected = model.id == currentAiModel.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) LexiaPrimaryContainer.copy(alpha = 0.18f) else LexiaSurfaceContainerLow,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) LexiaPrimary else LexiaOutlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                AiModelRepository.selectModel(model.id)
                                Toast.makeText(context, "IA activa: ${model.name}", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(model.iconEmoji, fontSize = 18.sp)
                                    Text(
                                        text = model.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) LexiaPrimary else LexiaOnSurface
                                    )
                                }
                                if (isSelected) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = LexiaPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                            Text(
                                text = model.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = LexiaOnSurfaceVariant,
                                lineHeight = 16.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (model.isFree || model.isOfflineCapable) LexiaSuccess100 else LexiaSecondaryContainer
                                ) {
                                    Text(
                                        text = model.costLabel.ifBlank { model.speedIndicator },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (model.isFree || model.isOfflineCapable) LexiaSuccess800 else LexiaOnSecondaryContainer,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = model.shortBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LexiaOutline,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                AiProviderSettingsCard(currentModel = currentAiModel)
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = LexiaSecondary)
            }
        }
    )
}
