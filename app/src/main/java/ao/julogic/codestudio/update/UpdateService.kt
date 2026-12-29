/*
 * Copyright 2026 JuLogic 404
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ao.julogic.codestudio.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import ao.julogic.codestudio.BuildConfig
import ao.julogic.codestudio.model.Template
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import java.util.concurrent.Executors

/**
 * Falha ao verificar atualizações. Só existem DOIS tipos de propósito: a UI nunca
 * mostra detalhes técnicos (host, URL, código HTTP, mensagem da exceção).
 *
 *  - [CONNECTION]: sem internet (ou ligação instável/timeout).
 *  - [SERVER]: há internet, mas o servidor/URL/JSON está errado ou incompleto.
 */
enum class UpdateError { CONNECTION, SERVER }

/**
 * Serviço central de verificação de atualizações remotas.
 *
 * Usa a URL base definida em `BuildConfig.UPDATE_BASE_URL`
 * (declarada em `app/build.gradle.kts`).
 *
 * Endpoints:
 *   - `<base>/jcs.json`  → nova versão da APK
 *   - `<base>/jcs-temas.json`   → novos templates
 *
 * Ver `EmptyActivity/docs/update-schemas/` para o schema JSON.
 *
 * Suporte a `force:true` + cache local:
 *   Sempre que o endpoint `jcs.json` responde com sucesso, o JSON
 *   bruto é guardado em `filesDir/app_version_cache.json`. Assim, se
 *   uma versão obrigatória (`force:true`) for anunciada e o utilizador
 *   desligar a internet a seguir, o app continua a bloquear via cache
 *   ao arrancar, sem precisar de rede.
 */
object UpdateService {

    private const val PREFS = "codestudio_updates"
    private const val KEY_TEMPLATES_VERSION = "templates_version_jcs"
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
        callback: (hasUpdate: Boolean, info: AppUpdateInfo?, error: UpdateError?) -> Unit
    ) {
        val appCtx = context.applicationContext
        executor.execute {
            try {
                val raw = fetch(base() + "jcs.json")
                // Cache imediato do JSON bruto (para bloqueio offline).
                runCatching { File(appCtx.filesDir, APP_CACHE_FILE).writeText(raw) }
                val info = parseAppUpdate(JSONObject(raw))
                val hasUpdate = maisRecente(info)
                mainHandler.post { callback(hasUpdate, info, null) }
            } catch (e: Exception) {
                val error = classify(appCtx, e)
                mainHandler.post { callback(false, null, error) }
            }
        }
    }

    /**
     * Lê o último `jcs.json` que foi descarregado com sucesso.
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
        val outdated = maisRecente(info)
        return if (outdated && info.force) info else null
    }

    /** Com versionCode compara códigos; sem ele, compara os nomes (2.3.1 > 1.1.1). */
    private fun maisRecente(info: AppUpdateInfo): Boolean =
        if (info.versionCode > 0) info.versionCode > BuildConfig.VERSION_CODE
        else compararVersoes(info.versionName, BuildConfig.VERSION_NAME) > 0

    private fun compararVersoes(a: String, b: String): Int {
        fun partes(v: String) = v.trim().removePrefix("v").substringBefore('-')
            .split('.').map { it.toIntOrNull() ?: 0 }
        val x = partes(a)
        val y = partes(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    /** Aceita versionName/versionCode/downloadUrl e também version/apk_url/min_supported. */
    private fun parseAppUpdate(json: JSONObject): AppUpdateInfo {
        val versionName = json.optString("versionName").ifBlank { json.optString("version") }
        if (versionName.isBlank()) throw InvalidResponseException("jcs.json sem version")
        val minima = json.optString("min_supported")
        val force = json.optBoolean("force", json.optBoolean("mandatory", false)) ||
            (minima.isNotBlank() && compararVersoes(BuildConfig.VERSION_NAME, minima) < 0)
        val lista = json.optJSONArray("changelog")
        val changelog = if (lista != null) {
            (0 until lista.length()).map { lista.optString(it, "") }
        } else {
            json.optString("changelog").split('\n')
        }.filter { it.isNotBlank() }
        return AppUpdateInfo(
            versionCode = json.optInt("versionCode", 0),
            versionName = versionName,
            releaseDate = json.optString("releaseDate").ifBlank { null },
            size = json.optString("size").ifBlank { null },
            downloadUrl = json.optString("downloadUrl").ifBlank { json.optString("apk_url") }.ifBlank { null },
            changelog = changelog,
            force = force
        )
    }

    /** Apaga o cache local de `jcs.json`. Útil para testes/reset. */
    fun clearAppCache(context: Context) {
        File(context.applicationContext.filesDir, APP_CACHE_FILE).delete()
    }

    // ---------------------------------------------------------------
    // TEMPLATES UPDATE
    // ---------------------------------------------------------------

    fun checkTemplatesUpdate(
        context: Context,
        callback: (hasUpdate: Boolean, info: TemplatesUpdateInfo?, error: UpdateError?) -> Unit
    ) {
        val appCtx = context.applicationContext
        executor.execute {
            try {
                val raw = fetch(base() + "jcs-temas.json")
                val json = JSONObject(raw)
                if (!json.has("version")) throw InvalidResponseException("jcs-temas.json sem version")
                val version = json.optInt("version", 0)
                // O array "templates" tem de existir e cada entrada tem de estar completa.
                val arr = json.optJSONArray("templates")
                    ?: throw InvalidResponseException("jcs-temas.json sem array templates")
                val list = mutableListOf<Template>()
                for (i in 0 until arr.length()) {
                    val t = arr.optJSONObject(i)
                        ?: throw InvalidResponseException("template #$i inválido")
                    val temZip = t.optString("zip").isNotBlank() && t.optString("sha256").substringAfter("sha256:").trim().length == 64 &&
                        t.optString("id").isNotBlank()
                    if (t.optString("name").isBlank() || (!temZip && (t.optJSONArray("files")?.length() ?: 0) == 0)) {
                        throw InvalidResponseException("template #$i incompleto")
                    }
                    list += Template.fromJson(t, remote = true)
                }
                val info = TemplatesUpdateInfo(
                    version = version,
                    updatedAt = json.optString("updatedAt").ifBlank { null },
                    templates = list
                )
                val prefs = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val current = prefs.getInt(KEY_TEMPLATES_VERSION, 0)
                val hasUpdate = info.version > current
                if (hasUpdate) {
                    RemoteTemplatesStore.save(appCtx, raw)
                    prefs.edit().putInt(KEY_TEMPLATES_VERSION, info.version).apply()
                }
                mainHandler.post { callback(hasUpdate, info, null) }
            } catch (e: Exception) {
                val error = classify(appCtx, e)
                mainHandler.post { callback(false, null, error) }
            }
        }
    }

    // ---------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------

    /** Resposta HTTP fora de 2xx (URL inexistente, 404, 5xx, ...). */
    private class HttpStatusException(val code: Int) : IOException("HTTP $code")

    /** JSON recebido mas inválido ou com campos obrigatórios em falta. */
    private class InvalidResponseException(message: String) : Exception(message)

    /**
     * Converte qualquer falha num dos dois tipos mostrados ao utilizador.
     * Com internet, falhar a resolver/abrir o host ou o JSON estar errado = problema do servidor.
     */
    private fun classify(context: Context, e: Exception): UpdateError = when {
        e is HttpStatusException || e is InvalidResponseException || e is JSONException -> UpdateError.SERVER
        e is MalformedURLException -> UpdateError.SERVER
        e is IOException -> when {
            !isOnline(context) -> UpdateError.CONNECTION
            e is UnknownHostException || e is ConnectException || e is SSLException -> UpdateError.SERVER
            else -> UpdateError.CONNECTION // timeout/ligação cortada com internet = rede instável
        }
        else -> UpdateError.SERVER
    }

    /** true se existe uma rede com acesso real à internet. */
    fun isOnline(context: Context): Boolean = try {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            caps != null &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } else {
            @Suppress("DEPRECATION")
            cm.activeNetworkInfo?.isConnected == true
        }
    } catch (_: Exception) {
        false
    }

    private fun fetch(urlStr: String): String {
        val url = URL(urlStr)
        val con = url.openConnection() as HttpURLConnection
        con.connectTimeout = TIMEOUT_MS
        con.readTimeout = TIMEOUT_MS
        con.requestMethod = "GET"
        con.setRequestProperty("Accept", "application/json")
        try {
            if (con.responseCode !in 200..299) {
                throw HttpStatusException(con.responseCode)
            }
            return con.inputStream.bufferedReader().use { it.readText() }
        } finally {
            con.disconnect()
        }
    }
}

/**
 * Persiste o JSON de templates remotos em `filesDir/remote_jcs-temas.json`
 * e disponibiliza a lista mesclável com os templates built-in.
 */
object RemoteTemplatesStore {

    private const val FILE = "remote_jcs-temas.json"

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
        TemplateStore.limparCache(context)
        context.getSharedPreferences("codestudio_updates", Context.MODE_PRIVATE)
            .edit().remove("templates_version_jcs").apply()
    }
}
