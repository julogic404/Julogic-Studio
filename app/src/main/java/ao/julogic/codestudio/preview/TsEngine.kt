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

package ao.julogic.codestudio.preview

import ao.julogic.codestudio.util.tr
import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import ao.julogic.codestudio.model.ModuleProject
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Transforma TypeScript/JSX em JavaScript para o preview (ver assets/ts/runner.js).
 *
 * O compilador do TypeScript corre num WebView escondido, criado quando é preciso e destruído
 * depois de [IDLE_MS] sem uso (liberta a memória). [transform] bloqueia a thread que chama; é
 * feito para ser chamado pelas threads do servidor do preview, NUNCA pela thread principal.
 * Os resultados ficam em cache, por isso cada ficheiro só é transformado quando muda.
 */
object TsEngine {

    class Result(val ok: Boolean, val code: String?, val error: String?)

    private const val IDLE_MS = 90_000L
    private const val START_TIMEOUT_S = 40L
    private const val CALL_TIMEOUT_S = 40L

    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()

    @Volatile private var appContext: Context? = null
    @Volatile private var webView: WebView? = null
    @Volatile private var ready = false
    private var loadedKey: String? = null

    private val cache = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 400
    }

    private val idleRunnable = Runnable { destroy() }

    /** Guarda o contexto da aplicação (chamado quando o preview é criado). */
    fun attach(context: Context) {
        appContext = context.applicationContext
    }

    fun transform(module: ModuleProject, path: String, source: String): Result {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return Result(false, null, tr("transformação chamada na thread principal", "transform called on the main thread"))
        }
        val cacheKey = module.key + '\u0000' + path + '\u0000' + source.length + ':' + source.hashCode()
        synchronized(cache) { cache[cacheKey] }?.let { return Result(true, it, null) }

        synchronized(lock) { // um pedido de cada vez: a ordem importa (o projeto é enviado uma vez por chave)
            val ctx = appContext ?: return Result(false, null, tr("motor TypeScript sem contexto", "TypeScript engine has no context"))
            if (!ensureStarted(ctx)) return Result(false, null, tr("não foi possível iniciar o compilador TypeScript", "could not start the TypeScript compiler"))

            val request = JSONObject().put("key", module.key).put("path", path).put("code", source)
            val sendProject = loadedKey != module.key
            if (sendProject) request.put("project", module.toJson())

            val raw = evaluate("window.__jlTransform(" + JSONObject.quote(request.toString()) + ")")
                ?: return Result(false, null, tr("o compilador TypeScript não respondeu", "the TypeScript compiler did not respond"))
            return try {
                val response = JSONObject(raw)
                if (sendProject) loadedKey = module.key
                scheduleIdleStop()
                if (response.optBoolean("ok")) {
                    val code = response.optString("code")
                    synchronized(cache) { cache[cacheKey] = code }
                    Result(true, code, null)
                } else {
                    Result(false, null, response.optString("error", tr("erro desconhecido", "unknown error")))
                }
            } catch (e: Exception) {
                Result(false, null, tr("resposta inválida do compilador: ", "invalid compiler response: ") + (e.message ?: ""))
            }
        }
    }

    // ------------------------------------------------------------------ WebView escondido

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureStarted(ctx: Context): Boolean {
        if (ready && webView != null) return true
        val started = CountDownLatch(1)
        var failed = false
        main.post {
            try {
                webView?.destroy()
                val wv = WebView(ctx)
                wv.settings.javaScriptEnabled = true
                wv.settings.allowFileAccess = true
                wv.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        view.evaluateJavascript("window.__jlReady === true") { v ->
                            ready = v == "true"
                            failed = !ready
                            started.countDown()
                        }
                    }
                }
                webView = wv
                ready = false
                loadedKey = null // o runner novo não sabe nada do projeto
                wv.loadUrl("file:///android_asset/ts/runner.html")
            } catch (e: Exception) {
                failed = true
                started.countDown()
            }
        }
        val finished = started.await(START_TIMEOUT_S, TimeUnit.SECONDS)
        return finished && !failed && ready
    }

    /** Corre [script] no WebView escondido e devolve a string que ele devolveu (null em falha/timeout). */
    private fun evaluate(script: String): String? {
        val done = CountDownLatch(1)
        var out: String? = null
        main.post {
            val wv = webView
            if (wv == null) {
                done.countDown()
            } else {
                wv.evaluateJavascript(script) { value ->
                    // value é a string JSON-codificada que o JS devolveu (ou "null")
                    out = try {
                        val parsed = JSONTokener(value).nextValue()
                        if (parsed is String) parsed else null
                    } catch (_: Exception) {
                        null
                    }
                    done.countDown()
                }
            }
        }
        return if (done.await(CALL_TIMEOUT_S, TimeUnit.SECONDS)) out else null
    }

    private fun scheduleIdleStop() {
        main.removeCallbacks(idleRunnable)
        main.postDelayed(idleRunnable, IDLE_MS)
    }

    private fun destroy() {
        webView?.destroy()
        webView = null
        ready = false
        loadedKey = null
    }
}
