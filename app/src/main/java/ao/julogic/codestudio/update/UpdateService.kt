package ao.julogic.codestudio.update

import android.content.Context
import android.os.Handler
import android.os.Looper
import ao.julogic.codestudio.BuildConfig
import ao.julogic.codestudio.model.Template
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Serviço central de verificação de atualizações remotas.
 *
 * Usa a URL base definida em `BuildConfig.UPDATE_BASE_URL`
 * (declarada em `app/build.gradle.kts`).
 *
 * Endpoints:
 *   - `<base>/app-versao.json`  → nova versão da APK
 *   - `<base>/templates.json`   → novos templates
 *
 * Ver `EmptyActivity/docs/update-schemas/` para o schema JSON.
 *
 * Suporte a `force:true` + cache local:
 *   Sempre que o endpoint `app-versao.json` responde com sucesso, o JSON
 *   bruto é guardado em `filesDir/app_version_cache.json`. Assim, se
 *   uma versão obrigatória (`force:true`) for anunciada e o utilizador
 *   desligar a internet a seguir, o app continua a bloquear via cache
 *   ao arrancar, sem precisar de rede.
 */
object UpdateService {

    private const val PREFS = "codestudio_updates"
    private const val KEY_TEMPLATES_VERSION = "templates_version"
    private const val APP_CACHE_FILE = "app_version_cache.json"
    private const val TIMEOUT_MS = 8000

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private fun base(): String {
        var b = BuildConfig.UPDATE_BASE_URL
        if (!b.endsWith("/")) b += "/"
        return b
    }

    // ---------------------------------------------------------------
    // APP UPDATE
    // ---------------------------------------------------------------

    /** result: (hasUpdate, info?, error?) */
    fun checkAppUpdate(
        context: Context,
        callback: (hasUpdate: Boolean, info: AppUpdateInfo?, error: String?) -> Unit
    ) {
        val appCtx = context.applicationContext
        executor.execute {
            try {
                val raw = fetch(base() + "app-versao.json")
                // Cache imediato do JSON bruto (para bloqueio offline).
                runCatching { File(appCtx.filesDir, APP_CACHE_FILE).writeText(raw) }
                val info = parseAppUpdate(JSONObject(raw))
                val hasUpdate = info.versionCode > BuildConfig.VERSION_CODE
                mainHandler.post { callback(hasUpdate, info, null) }
            } catch (e: Exception) {
                mainHandler.post { callback(false, null, e.message ?: "erro desconhecido") }
            }
        }
    }

    /**
     * Lê o último `app-versao.json` que foi descarregado com sucesso.
     * Não faz rede. Retorna null se ainda não há cache ou se estiver corrompido.
     */
    fun loadCachedAppUpdate(context: Context): AppUpdateInfo? {
        val f = File(context.applicationContext.filesDir, APP_CACHE_FILE)
        if (!f.exists()) return null
        return try {
            parseAppUpdate(JSONObject(f.readText()))
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Retorna a info do update apenas se ele for **obrigatório** e mais
     * recente que a versão instalada. É a base do bloqueio offline.
     */
    fun getBlockingUpdate(context: Context): AppUpdateInfo? {
        val info = loadCachedAppUpdate(context) ?: return null
        val outdated = info.versionCode > BuildConfig.VERSION_CODE
        return if (outdated && info.force) info else null
    }

    private fun parseAppUpdate(json: JSONObject): AppUpdateInfo {
        // Aceita `force` (novo) ou `mandatory` (legado).
        val force = when {
            json.has("force") -> json.optBoolean("force", false)
            json.has("mandatory") -> json.optBoolean("mandatory", false)
            else -> false
        }
        return AppUpdateInfo(
            versionCode = json.optInt("versionCode", 0),
            versionName = json.optString("versionName", "?"),
            releaseDate = json.optString("releaseDate").ifBlank { null },
            size = json.optString("size").ifBlank { null },
            downloadUrl = json.optString("downloadUrl").ifBlank { null },
            changelog = json.optJSONArray("changelog")?.let { arr ->
                (0 until arr.length()).map { arr.optString(it, "") }.filter { it.isNotBlank() }
            } ?: emptyList(),
            force = force
        )
    }

    /** Apaga o cache local de `app-versao.json`. Útil para testes/reset. */
    fun clearAppCache(context: Context) {
        File(context.applicationContext.filesDir, APP_CACHE_FILE).delete()
    }

    // ---------------------------------------------------------------
    // TEMPLATES UPDATE
    // ---------------------------------------------------------------

    fun checkTemplatesUpdate(
        context: Context,
        callback: (hasUpdate: Boolean, info: TemplatesUpdateInfo?, error: String?) -> Unit
    ) {
        executor.execute {
            try {
                val raw = fetch(base() + "templates.json")
                val json = JSONObject(raw)
                val version = json.optInt("version", 0)
                val list = mutableListOf<Template>()
                json.optJSONArray("templates")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val t = arr.optJSONObject(i) ?: continue
                        list += Template.fromJson(t, remote = true)
                    }
                }
                val info = TemplatesUpdateInfo(
                    version = version,
                    updatedAt = json.optString("updatedAt").ifBlank { null },
                    templates = list
                )
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val current = prefs.getInt(KEY_TEMPLATES_VERSION, 0)
                val hasUpdate = info.version > current
                if (hasUpdate) {
                    RemoteTemplatesStore.save(context, raw)
                    prefs.edit().putInt(KEY_TEMPLATES_VERSION, info.version).apply()
                }
                mainHandler.post { callback(hasUpdate, info, null) }
            } catch (e: Exception) {
                mainHandler.post { callback(false, null, e.message ?: "erro desconhecido") }
            }
        }
    }

    // ---------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------

    private fun fetch(urlStr: String): String {
        val url = URL(urlStr)
        val con = url.openConnection() as HttpURLConnection
        con.connectTimeout = TIMEOUT_MS
        con.readTimeout = TIMEOUT_MS
        con.requestMethod = "GET"
        con.setRequestProperty("Accept", "application/json")
        try {
            if (con.responseCode !in 200..299) {
                throw RuntimeException("HTTP ${con.responseCode}")
            }
            return con.inputStream.bufferedReader().use { it.readText() }
        } finally {
            con.disconnect()
        }
    }
}

/**
 * Persiste o JSON de templates remotos em `filesDir/remote_templates.json`
 * e disponibiliza a lista mesclável com os templates built-in.
 */
object RemoteTemplatesStore {

    private const val FILE = "remote_templates.json"

    fun save(context: Context, rawJson: String) {
        File(context.filesDir, FILE).writeText(rawJson)
    }

    fun load(context: Context): List<Template> {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return emptyList()
        return try {
            val json = JSONObject(f.readText())
            val arr: JSONArray = json.optJSONArray("templates") ?: return emptyList()
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { Template.fromJson(it, remote = true) }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clear(context: Context) {
        File(context.filesDir, FILE).delete()
        context.getSharedPreferences("codestudio_updates", Context.MODE_PRIVATE)
            .edit().remove("templates_version").apply()
    }
}
