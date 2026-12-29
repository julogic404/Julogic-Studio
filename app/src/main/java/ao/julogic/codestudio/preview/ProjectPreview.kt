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
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.webkit.WebViewAssetLoader
import ao.julogic.codestudio.model.ByteRange
import ao.julogic.codestudio.model.MimeTypes
import ao.julogic.codestudio.model.ModuleProject
import ao.julogic.codestudio.model.PreviewFile
import ao.julogic.codestudio.model.PreviewHtml
import ao.julogic.codestudio.model.PreviewRouter
import ao.julogic.codestudio.model.PreviewScripts
import ao.julogic.codestudio.model.ProjectPaths
import ao.julogic.codestudio.model.ProjectStorage
import ao.julogic.codestudio.model.VirtualModules
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile

/**
 * Estado necessário para servir o projeto ao WebView. É imutável: o servidor responde a partir de
 * threads do WebView, enquanto o editor continua a mudar.
 *
 *  - [domain]      origin virtual próprio do projeto (https://<domain>/), isola localStorage/cookies
 *  - [router]      ficheiros de texto em memória (reflectem edições ainda não guardadas)
 *  - [projectDir]  pasta em disco, para imagens, fontes e outros ficheiros que não são texto
 *  - [spaFallback] navegações sem ficheiro correspondente caem no index.html (apps de página única)
 *  - [module]      != null quando o projeto usa TypeScript/Vite: os scripts são transformados ao serem pedidos
 */
class PreviewSession(
    val domain: String,
    val router: PreviewRouter,
    val projectDir: File?,
    val spaFallback: Boolean = true,
    val module: ModuleProject? = null
) {
    val baseUrl: String get() = "https://$domain/"

    fun urlFor(projectPath: String): String = baseUrl + ProjectPaths.toUrlPath(projectPath)
}

/**
 * Sessão actual, partilhada entre o preview do editor e o ecrã inteiro (mesmo processo).
 * Se o processo morrer, o ecrã inteiro detecta que não há sessão e fecha.
 */
object PreviewHost {
    @Volatile
    var session: PreviewSession? = null
}

/**
 * Serve o projeto no origin virtual do [WebViewAssetLoader].
 * [requestHeaders] são os cabeçalhos do pedido em curso (Range, Accept), que o loader não expõe.
 */
class ProjectPathHandler(
    private val sessionProvider: () -> PreviewSession?,
    private val requestHeaders: Map<String, String> = emptyMap()
) : WebViewAssetLoader.PathHandler {

    private fun header(name: String): String? =
        requestHeaders.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    // Chamado numa thread do WebView, não na principal.
    override fun handle(path: String): WebResourceResponse? {
        val session = sessionProvider() ?: return notFound(path)
        return try {
            VirtualModules.parse(path)?.let { return serveVirtualModule(session, it) }
            when (val route = session.router.route(path)) {
                is PreviewRouter.Route.Text -> serveText(session, route.file, emptyList())
                is PreviewRouter.Route.Disk ->
                    // public/ (Vite): "/assets/a.png" também procura "public/assets/a.png" em disco
                    serveDisk(session, route.path)
                        ?: serveDisk(session, PreviewRouter.PUBLIC_DIR + route.path)
                        ?: fallbackOrNotFound(session, path)
                PreviewRouter.Route.NotFound -> fallbackOrNotFound(session, path)
            }
        } catch (e: Exception) {
            serverError(e)
        }
    }

    /** Apps de página única: rotas sem ficheiro (navegações) servem o index.html. */
    private fun fallbackOrNotFound(session: PreviewSession, path: String): WebResourceResponse {
        if (session.spaFallback && PreviewRouter.isSpaCandidate(path, header("Accept"))) {
            val entryPath = session.router.entryPath()
            val entry = session.router.files.firstOrNull { it.path == entryPath }
            if (entry != null) {
                val note = tr("Sem ficheiro para «/", "No file for «/") + path.trimStart('/') + "»: a servir «/" + entry.path +
                    tr("» (rotas de página única). Pode desligar isto no menu da pré-visualização.", "» (single-page app routes). You can turn this off in the preview menu.")
                return serveText(session, entry, listOf(note))
            }
        }
        return notFound(path)
    }

    /** CSS/JSON/ficheiros importados a partir de JavaScript (ver VirtualModules). */
    private fun serveVirtualModule(session: PreviewSession, ref: VirtualModules.Ref): WebResourceResponse {
        val content = if (ref.kind == "url") {
            null
        } else {
            val file = (session.router.route(ref.path) as? PreviewRouter.Route.Text)?.file
                ?: return notFound(ref.path)
            file.content
        }
        val js = VirtualModules.build(ref, content)
        return response(200, "OK", "text/javascript", ByteArrayInputStream(js.toByteArray(Charsets.UTF_8)))
    }

    private fun serveText(session: PreviewSession, file: PreviewFile, infoNotes: List<String>): WebResourceResponse {
        val mime = MimeTypes.forPath(file.path)
        val module = session.module
        val body = if (mime == "text/html") {
            // A inclusão automática de CSS/JS não referenciados é do modo clássico: num projeto Vite
            // ficheiros soltos na raiz (vite.config.js, postcss.config.js...) não são scripts da página.
            val legacyAutoInclude = if (module != null) emptyList() else session.router.files
            PreviewHtml.prepare(file.content, file.path, legacyAutoInclude, PreviewScripts.CONSOLE, infoNotes).html
        } else if (module != null && ModuleProject.needsTransform(file.path, file.content.length)) {
            transformed(module, file)
        } else {
            file.content
        }
        return response(200, "OK", mime, ByteArrayInputStream(body.toByteArray(Charsets.UTF_8)))
    }

    /**
     * Script TypeScript/JSX (ou JS de um projeto Vite) já em JavaScript. Em caso de erro devolve um
     * módulo que lança o erro, para a mensagem (ficheiro:linha:coluna) aparecer na consola do Studio.
     */
    private fun transformed(module: ModuleProject, file: PreviewFile): String {
        val result = TsEngine.transform(module, file.path, file.content)
        if (result.ok) return result.code ?: ""
        val message = result.error ?: tr("erro desconhecido", "unknown error")
        return "throw new SyntaxError(" + JSONObject.quote(message) + ");\n"
    }

    private fun serveDisk(session: PreviewSession, path: String): WebResourceResponse? {
        val dir = session.projectDir ?: return null
        val file = ProjectStorage.resolveExisting(dir, path) ?: return null
        val mime = MimeTypes.forPath(path)
        val total = file.length()

        return when (val range = ByteRange.parse(header("Range"), total)) {
            is ByteRange.Satisfiable -> response(
                206, "Partial Content", mime,
                RangeInputStream(file, range.start, range.length),
                mapOf(
                    "Content-Range" to "bytes ${range.start}-${range.end}/$total",
                    "Content-Length" to range.length.toString()
                )
            )
            ByteRange.Unsatisfiable -> response(
                416, "Range Not Satisfiable", mime,
                ByteArrayInputStream(ByteArray(0)),
                mapOf("Content-Range" to "bytes */$total")
            )
            // Accept-Ranges permite ao <video>/<audio> saltar para qualquer ponto
            ByteRange.None -> response(
                200, "OK", mime, FileInputStream(file),
                mapOf("Content-Length" to total.toString())
            )
        }
    }

    private fun response(
        code: Int,
        reason: String,
        mime: String,
        body: InputStream,
        extraHeaders: Map<String, String> = emptyMap()
    ): WebResourceResponse {
        val encoding = if (MimeTypes.isTextual(mime)) "utf-8" else null
        // no-store: cada recarga vê sempre o conteúdo actual
        val headers = HashMap<String, String>()
        headers["Cache-Control"] = "no-store"
        headers["Accept-Ranges"] = "bytes"
        headers.putAll(extraHeaders)
        return WebResourceResponse(mime, encoding, code, reason, headers, body)
    }

    private fun notFound(path: String): WebResourceResponse {
        val shown = "/" + path.trimStart('/')
        val html = "<!doctype html><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width\">" +
            "<body style=\"font-family:sans-serif;padding:20px;color:#444\"><h3>404 — não encontrado</h3>" +
            "<code>" + escapeHtml(shown) + "</code></body>"
        return response(404, "Not Found", "text/html", ByteArrayInputStream(html.toByteArray(Charsets.UTF_8)))
    }

    private fun serverError(e: Exception): WebResourceResponse {
        val html = "<!doctype html><meta charset=\"utf-8\"><body style=\"font-family:sans-serif;padding:20px\">" +
            "<h3>Erro na pré-visualização</h3><code>" + escapeHtml(e.message ?: e.javaClass.simpleName) + "</code></body>"
        return response(500, "Internal Server Error", "text/html", ByteArrayInputStream(html.toByteArray(Charsets.UTF_8)))
    }

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}

/** Lê [length] bytes de [file] a partir de [start], sem carregar o ficheiro para memória. */
private class RangeInputStream(file: File, start: Long, length: Long) : InputStream() {
    private val raf = RandomAccessFile(file, "r")
    private var remaining = length

    init {
        raf.seek(start)
    }

    override fun read(): Int {
        if (remaining <= 0) return -1
        val b = raf.read()
        if (b >= 0) remaining--
        return b
    }

    override fun read(buffer: ByteArray, offset: Int, len: Int): Int {
        if (remaining <= 0) return -1
        val n = raf.read(buffer, offset, minOf(len.toLong(), remaining).toInt())
        if (n > 0) remaining -= n
        return n
    }

    override fun available(): Int = minOf(remaining, Int.MAX_VALUE.toLong()).toInt()

    override fun close() {
        raf.close()
    }
}

/**
 * WebViewClient do preview: serve o projeto através do [WebViewAssetLoader] e abre links
 * externos no navegador do sistema (as páginas do projeto navegam entre si no WebView).
 */
open class PreviewWebViewClient(
    private val context: Context,
    private val sessionProvider: () -> PreviewSession?
) : WebViewClient() {

    init {
        TsEngine.attach(context)
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val session = sessionProvider() ?: return null
        // Um loader por pedido (objecto leve): o handler precisa dos cabeçalhos deste pedido.
        // Devolve null para outros domínios (CDNs, APIs): esses pedidos seguem pela rede.
        val loader = WebViewAssetLoader.Builder()
            .setDomain(session.domain)
            .addPathHandler("/", ProjectPathHandler(sessionProvider, request.requestHeaders ?: emptyMap()))
            .build()
        return loader.shouldInterceptRequest(request.url)
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val uri = request.url
        val session = sessionProvider()
        if (session != null && uri.host.equals(session.domain, ignoreCase = true)) return false
        openExternally(uri)
        return true
    }

    private fun openExternally(uri: Uri) {
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https" && scheme != "mailto" && scheme != "tel" && scheme != "sms") return
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, tr("Nenhuma app para abrir este link", "No app can open this link"), Toast.LENGTH_SHORT).show()
        }
    }
}
