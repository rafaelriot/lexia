package com.lexia.legalassistant.data.model

enum class AiEngineType {
    GEMINI_PRO,
    GEMINI_FLASH,
    CLAUDE_LITIGATION,
    GPT4O_JURIS,
    GROQ_LPU,
    OFFLINE_FAISS
}

/**
 * Remote provider that actually receives the user's question.
 * LOCAL means no network call is performed (on-device template / FAISS engine).
 */
enum class LlmProvider(val displayName: String, val apiKeyHint: String, val consoleUrl: String) {
    GEMINI("Google Gemini", "AIza...", "https://aistudio.google.com/apikey"),
    GROQ("Groq LPU", "gsk_...", "https://console.groq.com/keys"),
    ANTHROPIC("Anthropic Claude", "sk-ant-...", "https://console.anthropic.com/settings/keys"),
    OPENAI("OpenAI GPT", "sk-...", "https://platform.openai.com/api-keys"),
    OPENROUTER("OpenRouter (modelos gratis)", "sk-or-...", "https://openrouter.ai/keys"),
    MISTRAL("Mistral AI", "...", "https://console.mistral.ai/api-keys"),
    LOCAL("Motor local", "", "")
}

data class AiModel(
    val id: String,
    val name: String,
    val shortBadge: String,
    val specialty: String,
    val description: String,
    val speedIndicator: String,
    val engineType: AiEngineType,
    val isOfflineCapable: Boolean = false,
    val iconEmoji: String = "⚖️",
    /** Provider whose API receives the question. */
    val provider: LlmProvider = LlmProvider.LOCAL,
    /** Default model id sent to the provider API (user can override it in settings). */
    val defaultRemoteModelId: String = "",
    /** Plain-language cost label shown to the user: "GRATIS", "Gratis con límite", "De pago". */
    val costLabel: String = ""
) {
    val isFree: Boolean get() = costLabel.startsWith("Gratis", ignoreCase = true) || costLabel.equals("GRATIS", ignoreCase = true)
}

/**
 * Verifiable trace of how an assistant answer was produced.
 * When [isLive] is true, the text came from the provider API and the fields
 * (httpStatus, requestId, token usage, model echoed by the server) prove it.
 */
data class AiTrace(
    val provider: LlmProvider,
    val requestedModel: String,
    val isLive: Boolean,
    val responseModel: String? = null,
    val httpStatus: Int? = null,
    val latencyMs: Long? = null,
    val requestId: String? = null,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val errorMessage: String? = null
) {
    fun toLogLine(): String = buildString {
        append(provider.name.lowercase())
        append(" · ").append(responseModel ?: requestedModel)
        httpStatus?.let { append(" · HTTP ").append(it) }
        latencyMs?.let { append(" · ").append(it).append(" ms") }
        if (inputTokens != null || outputTokens != null) {
            append(" · tokens ").append(inputTokens ?: "?").append("→").append(outputTokens ?: "?")
        }
        requestId?.let { append(" · req ").append(it) }
        errorMessage?.let { append(" · error: ").append(it) }
    }
}
