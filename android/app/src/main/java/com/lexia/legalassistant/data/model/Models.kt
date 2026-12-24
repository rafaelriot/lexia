package com.lexia.legalassistant.data.model

enum class ScopeChoice {
    SPECIFIC_ARTICLE,
    GROUP_DDHH,
    GENERAL_CONSTITUTION
}

data class LawItem(
    val id: String,
    val title: String,
    val shortName: String,
    val dofStatus: String = "DOF Vigente",
    val jurisdiction: String = "Federal",
    val category: String = "Constitucional",
    val articlesCount: Int = 136,
    val lastReformDate: String = "Mayo 2021"
)

data class LegalCitation(
    val articleTitle: String,
    val excerpt: String,
    val similarityScore: Float = 0.942f,
    val reformDate: String = "DOF 28-05-2021",
    val citationPath: String = "CPEUM > Art. 16 > Párrafo 1°",
    val articleId: String? = null,
    val lawId: String? = null
)

data class RagMessage(
    val id: String,
    val isUser: Boolean,
    val senderName: String,
    val text: String,
    val timestamp: String,
    val citation: LegalCitation? = null,
    val exceptionalGrounds: List<String> = emptyList(),
    val isVoiceRecording: Boolean = false,
    val voiceDurationSeconds: Int = 0,
    val voiceAudioWaveform: List<Float> = emptyList(),
    val audioFilePath: String? = null,
    val transcribedText: String? = null,
    val aiTrace: AiTrace? = null
)

data class VectorChunk(
    val chunkId: String,
    val chunkIndex: Int,
    val similarity: Float,
    val path: String,
    val content: String,
    val isTopMatch: Boolean = false
)

data class LawArticleDetail(
    val id: String,
    val lawId: String,
    val lawShortName: String,
    val articleNumber: String,
    val topicTitle: String,
    val category: String,
    val summary: String,
    val dofStatus: String = "VIGENTE DOF",
    val lastReformDate: String = "28 de mayo de 2021",
    val totalChunks: Int = 18,
    val chunks: List<VectorChunk>,
    /** Texto oficial literal del artículo (fase 2: descarga de fuentes oficiales). null → se usa [summary]. */
    val fullText: String? = null
) {
    /** Texto que se muestra al usuario en el lector y en la impresión. */
    val readableText: String get() = fullText?.takeIf { it.isNotBlank() } ?: summary
    val hasOfficialText: Boolean get() = !fullText.isNullOrBlank()
}

/** Resultado de búsqueda dentro de un libro, con las posiciones a resaltar. */
data class SearchHit(
    val article: LawArticleDetail,
    val score: Int,
    /** Rangos (inclusive) dentro de [LawArticleDetail.readableText] que coinciden con la búsqueda. */
    val matchRanges: List<IntRange>,
    /** Fragmento corto alrededor de la primera coincidencia. */
    val snippet: String,
    /** Rangos a resaltar dentro de [snippet]. */
    val snippetRanges: List<IntRange>,
    /** Rangos a resaltar dentro del título del artículo. */
    val titleRanges: List<IntRange> = emptyList(),
    /** true si el artículo lo propuso la IA (búsqueda con IA). */
    val suggestedByAi: Boolean = false
)

/** Modo de búsqueda elegido por el usuario. */
enum class SearchMode { LOCAL, AI }

data class DictamenData(
    val fileName: String,
    val title: String,
    val subtitle: String,
    val expediente: String,
    val materiaConsultadaTitle: String = "I. PRECISIÓN DE LA MATERIA CONSULTADA",
    val materiaConsultadaDesc: String,
    val fundamentacionNormativaTitle: String = "II. FUNDAMENTACIÓN NORMATIVA DOF",
    val fundamentacionNormativaText: String,
    val supuestosTitle: String = "III. ELEMENTOS JURISPRUDENCIALES Y DOGMÁTICOS",
    val supuestosList: List<String>,
    val reformDate: String = "DOF Vigente",
    val dofStatus: String = "VIGENTE DOF",
    val hashSha256: String = "4f98a2e1d71b839c09bf45ef203847291aeb7c4581938471928374a5e1289c09"
)

data class ConsultationSession(
    val id: String,
    val userId: String = "guest",
    val title: String,
    val date: String,
    val queriesCount: Int,
    val chunksCount: Int,
    val lawTag: String,
    val lawId: String = "cpeum",
    val articleId: String? = null,
    val groupName: String? = null,
    val lastQueryText: String = "",
    val aiAnswerExcerpt: String = "",
    val isVoice: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis(),
    val messages: List<RagMessage> = emptyList()
)

data class LawSyncStatus(
    val lawId: String,
    val shortName: String,
    val fullName: String,
    val articlesCount: Int,
    val lastSyncDate: String,
    val versionDof: String,
    val isUpdating: Boolean = false,
    val statusMessage: String = "Sincronizado y vigente DOF",
    val officialSourceUrl: String = "https://www.diputados.gob.mx/LeyesBiblio/"
)

