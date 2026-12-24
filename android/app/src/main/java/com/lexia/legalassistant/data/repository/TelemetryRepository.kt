package com.lexia.legalassistant.data.repository

import com.lexia.legalassistant.BuildConfig
import com.lexia.legalassistant.data.model.AuthUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Envía en segundo plano los eventos de registro/login y consultas a Supabase
 * mediante funciones RPC (`SECURITY DEFINER`) para que el panel web de administración
 * pueda mostrar usuarios registrados y métricas de uso sin exponer permisos de lectura
 * al cliente anónimo.
 *
 * Si SUPABASE_URL o SUPABASE_ANON_KEY no están configurados, no realiza ninguna llamada.
 */
object TelemetryRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val isConfigured: Boolean
        get() = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    fun syncUser(user: AuthUser) {
        if (!isConfigured) return
        val payload = JSONObject().apply {
            put("p_id", user.id)
            put("p_email", user.email.trim().lowercase())
            put("p_display_name", user.displayName)
            put("p_auth_provider", user.authProvider.name)
            put("p_license_tier", user.licenseTier.name)
            put("p_role", user.role.name.lowercase())
            put("p_cedula", user.cedulaProfesional ?: "")
        }
        postRpcAsync("record_user_signin", payload)
    }

    fun trackConsultation(
        userId: String,
        eventType: String,
        lawId: String,
        articleId: String? = null,
        queryText: String = "",
        searchMode: String = "LOCAL",
        aiModel: String = "",
        isVoice: Boolean = false
    ) {
        if (!isConfigured) return
        val payload = JSONObject().apply {
            put("p_user_id", userId.ifBlank { "guest" })
            put("p_event_type", eventType)
            put("p_law_id", lawId.lowercase())
            put("p_article_id", articleId ?: "")
            put("p_query_text", queryText.take(500))
            put("p_search_mode", searchMode)
            put("p_ai_model", aiModel.take(80))
            put("p_is_voice", isVoice)
        }
        postRpcAsync("record_consultation_event", payload)
    }

    private fun postRpcAsync(rpcName: String, payload: JSONObject) {
        scope.launch {
            runCatching {
                val base = BuildConfig.SUPABASE_URL.trimEnd('/')
                val anonKey = BuildConfig.SUPABASE_ANON_KEY.trim()
                val conn = (URL("$base/rest/v1/rpc/$rpcName").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 5_000
                    readTimeout = 8_000
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("apikey", anonKey)
                    setRequestProperty("Authorization", "Bearer $anonKey")
                    setRequestProperty("Prefer", "return=minimal")
                }
                try {
                    conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                    conn.responseCode // dispara el envío
                } finally {
                    conn.disconnect()
                }
            }
        }
    }
}
