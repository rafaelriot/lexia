package com.lexia.legalassistant.data.ai

import com.lexia.legalassistant.data.model.AiTrace
import com.lexia.legalassistant.data.model.LlmProvider
import org.json.JSONArray
import org.json.JSONObject

/**
 * Generic client for providers exposing the OpenAI-compatible `/chat/completions` API.
 * Used for OpenRouter (free models such as Llama 3.3 70B and DeepSeek) and Mistral AI.
 */
class OpenAiCompatibleClient(
    override val provider: LlmProvider,
    private val endpoint: String,
    private val extraHeaders: Map<String, String> = emptyMap()
) : LlmClient {

    override fun complete(apiKey: String, model: String, systemPrompt: String, userPrompt: String): LlmResult {
        val payload = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", systemPrompt))
                .put(JSONObject().put("role", "user").put("content", userPrompt))
            )
            put("max_tokens", 2048)
            put("temperature", 0.3)
        }

        val resp = LlmHttp.postJson(
            url = endpoint,
            headers = mapOf("Authorization" to "Bearer $apiKey") + extraHeaders,
            payload = payload
        )
        val json = resp.json()
        val requestId = resp.header("x-request-id") ?: json?.optString("id")?.takeIf { it.isNotBlank() }

        val base = AiTrace(
            provider = provider,
            requestedModel = model,
            isLive = resp.status in 200..299,
            httpStatus = resp.status,
            latencyMs = resp.latencyMs,
            requestId = requestId
        )

        if (resp.status !in 200..299) {
            return LlmResult(null, base.copy(errorMessage = resp.errorMessage()))
        }

        val choice = json?.optJSONArray("choices")?.optJSONObject(0)
        val text = choice?.optJSONObject("message")?.optString("content")?.trim().orEmpty()
        val usage = json?.optJSONObject("usage")
        val trace = base.copy(
            responseModel = json?.optString("model")?.takeIf { it.isNotBlank() },
            inputTokens = usage?.optInt("prompt_tokens"),
            outputTokens = usage?.optInt("completion_tokens")
        )

        return if (text.isBlank() || text == "null") {
            LlmResult(null, trace.copy(errorMessage = "${provider.displayName} no devolvió texto (${choice?.optString("finish_reason")})"))
        } else {
            LlmResult(text, trace)
        }
    }

    companion object {
        val OpenRouter = OpenAiCompatibleClient(
            provider = LlmProvider.OPENROUTER,
            endpoint = "https://openrouter.ai/api/v1/chat/completions",
            extraHeaders = mapOf(
                "HTTP-Referer" to "https://lexia.app",
                "X-Title" to "LexIA Legal Assistant"
            )
        )

        val Mistral = OpenAiCompatibleClient(
            provider = LlmProvider.MISTRAL,
            endpoint = "https://api.mistral.ai/v1/chat/completions"
        )
    }
}
