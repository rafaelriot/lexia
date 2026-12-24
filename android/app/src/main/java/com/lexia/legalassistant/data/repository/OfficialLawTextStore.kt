package com.lexia.legalassistant.data.repository

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

/**
 * Almacén perezoso de los textos íntegros oficiales de cada ley.
 *
 * Lee `assets/laws/<lawId>.json.gz` (o un archivo más reciente en `filesDir/laws/<lawId>.json.gz`)
 * la primera vez que se consulta esa ley y mantiene los artículos en caché en memoria.
 * Si el archivo aún no existe (o en pruebas unitarias sin Context), devuelve `null` de forma segura.
 */
object OfficialLawTextStore {

    internal data class LoadedLaw(
        val lawId: String,
        val lastReformDate: String?,
        val sourceUrl: String?,
        val articles: Map<String, String>
    )

    @Volatile
    private var appContext: Context? = null

    private val cache = ConcurrentHashMap<String, LoadedLaw>()
    private val emptySentinel = LoadedLaw("", null, null, emptyMap())

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    /** Devuelve el texto oficial completo del artículo [articleNumber] en [lawId], o null si no está disponible. */
    fun getFullText(lawId: String, articleNumber: Int): String? {
        val loaded = loadLaw(lawId)
        return loaded.articles[articleNumber.toString()]?.takeIf { it.isNotBlank() }
    }

    /** Devuelve el texto oficial por clave exacta (ej. "15", "115_bis"). */
    fun getFullTextByKey(lawId: String, key: String): String? {
        val loaded = loadLaw(lawId)
        return loaded.articles[key]?.takeIf { it.isNotBlank() }
    }

    fun getLastReformDate(lawId: String): String? =
        loadLaw(lawId).lastReformDate?.takeIf { it.isNotBlank() }

    fun hasOfficialTexts(lawId: String): Boolean =
        loadLaw(lawId).articles.isNotEmpty()

    private fun loadLaw(lawId: String): LoadedLaw {
        val key = lawId.lowercase()
        cache[key]?.let { return it }

        val ctx = appContext ?: return emptySentinel
        val loaded = runCatching {
            openLawStream(ctx, key)?.use { raw ->
                GZIPInputStream(raw).bufferedReader(Charsets.UTF_8).use { reader ->
                    parseLawJson(reader.readText())
                }
            }
        }.getOrNull() ?: emptySentinel

        cache[key] = loaded
        return loaded
    }

    private fun openLawStream(context: Context, normalizedLawId: String): InputStream? {
        // Prioridad 1: archivo actualizado descargado en filesDir/laws/
        val localOverride = File(File(context.filesDir, "laws"), "$normalizedLawId.json.gz")
        if (localOverride.exists() && localOverride.length() > 0L) {
            return localOverride.inputStream()
        }
        // Prioridad 2: asset empaquetado en el APK
        return runCatching { context.assets.open("laws/$normalizedLawId.json.gz") }.getOrNull()
    }

    /** Función pura para parsear el JSON de una ley (cubierta por pruebas unitarias). */
    internal fun parseLawJson(jsonString: String): LoadedLaw {
        val root = JSONObject(jsonString)
        val lawId = root.optString("lawId", "")
        val lastReformDate = root.optString("lastReformDate", "").takeIf { it.isNotBlank() }
        val sourceUrl = root.optString("sourceUrl", "").takeIf { it.isNotBlank() }
        val articlesObj = root.optJSONObject("articles")
        val map = HashMap<String, String>(articlesObj?.length() ?: 0)
        if (articlesObj != null) {
            val keys = articlesObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = articlesObj.optString(k, "")
                if (v.isNotBlank()) map[k] = v
            }
        }
        return LoadedLaw(
            lawId = lawId,
            lastReformDate = lastReformDate,
            sourceUrl = sourceUrl,
            articles = map
        )
    }

    /** Limpia caché en memoria (útil tras una actualización o en pruebas). */
    fun clearCache() {
        cache.clear()
    }
}
