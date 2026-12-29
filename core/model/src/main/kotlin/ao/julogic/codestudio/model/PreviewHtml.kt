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

package ao.julogic.codestudio.model

import org.json.JSONObject

/** Script injectado em cada página HTML servida pelo preview. */
object PreviewScripts {
    /**
     * Encaminha console.*, erros de script, promessas rejeitadas e falhas de carregamento de
     * recursos para a bridge Android `AndroidConsole` (se existir; sem ela não faz nada).
     *
     * Está numa só linha, de propósito: ao injectá-lo no <head> não desloca as linhas do HTML do
     * utilizador, por isso os números de linha dos erros coincidem com os do editor.
     * (Testado em Node: ver PreviewScriptsTest para as garantias estruturais.)
     */
    const val CONSOLE: String =
        """(function () { if (window.__jlsConsole) return; window.__jlsConsole = true; function send(t, m) { try { if (window.AndroidConsole) AndroidConsole.onConsoleMessage(t, m); } catch (e) {} } function short(s) { return String(s).split(location.origin).join(''); } function fmt(a) { try { if (a === null) return 'null'; if (a === undefined) return 'undefined'; if (a instanceof Error) return short(a.stack || String(a)); if (typeof a === 'object') return JSON.stringify(a, null, 2); return String(a); } catch (e) { return String(a); } } ['log', 'warn', 'error', 'info', 'debug', 'table', 'dir', 'clear'].forEach(function (t) { var orig = console[t]; console[t] = function () { try { if (orig) orig.apply(console, arguments); } catch (e) {} try { if (t === 'clear') { if (window.AndroidConsole) AndroidConsole.onConsoleClear(); } else { var kind = (t === 'debug' || t === 'table' || t === 'dir') ? 'log' : t; send(kind, Array.prototype.slice.call(arguments).map(fmt).join(' ')); } } catch (e) {} }; }); function where(src, line, col) { if (!src) return ''; return ' (' + short(src) + (line ? ':' + line : '') + (col ? ':' + col : '') + ')'; } window.addEventListener('error', function (e) { var t = e.target; if (t && t !== window && (t.src || t.href)) { send('error', 'Falha ao carregar ' + String(t.tagName || 'recurso').toLowerCase() + ': ' + short(t.src || t.href)); return; } send('error', (e.message || 'Erro') + where(e.filename, e.lineno, e.colno) + (e.error && e.error.stack ? '\n' + short(e.error.stack) : '')); }, true); window.addEventListener('unhandledrejection', function (e) { var r = e.reason; send('error', 'Promessa rejeitada: ' + (r && r.message ? r.message : fmt(r))); }); })();"""
}

class PreparedHtml(val html: String, val notes: List<String>)

object PreviewHtml {
    private val linkTag = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val scriptTag = Regex("<script\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val relAttr = Regex("\\brel\\s*=\\s*[\"']?([^\"'\\s>]+)", RegexOption.IGNORE_CASE)
    private val hrefAttr = Regex("\\bhref\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val srcAttr = Regex("\\bsrc\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val headOpen = Regex("<head(?=[\\s>])[^>]*>", RegexOption.IGNORE_CASE)
    private val htmlOpen = Regex("<html(?=[\\s>])[^>]*>", RegexOption.IGNORE_CASE)
    private val doctype = Regex("<!doctype[^>]*>", RegexOption.IGNORE_CASE)

    /** Caminhos (em minúsculas) de CSS/JS locais que o HTML referencia, resolvidos a partir de [baseDir]. */
    fun referencedPaths(html: String, baseDir: String): Set<String> {
        val out = HashSet<String>()
        for (m in linkTag.findAll(html)) {
            val tag = m.value
            val rel = relAttr.find(tag)?.groupValues?.get(1)?.lowercase() ?: continue
            if (!rel.contains("stylesheet")) continue
            val href = hrefAttr.find(tag)?.groupValues?.get(1) ?: continue
            ProjectPaths.resolveReference(baseDir, href)?.let { out.add(it.lowercase()) }
        }
        for (m in scriptTag.findAll(html)) {
            val src = srcAttr.find(m.value)?.groupValues?.get(1) ?: continue
            ProjectPaths.resolveReference(baseDir, src)?.let { out.add(it.lowercase()) }
        }
        return out
    }

    /**
     * Prepara uma página para o preview:
     *  1. Compatibilidade: CSS/JS da MESMA pasta que o HTML não referencia são incluídos
     *     automaticamente (comportamento antigo da app) e é emitido um aviso na consola.
     *  2. Injecta o script da consola logo a seguir a <head>, tudo na mesma linha.
     *
     * Nada aqui introduz quebras de linha, por isso as linhas do HTML ficam intactas.
     */
    fun prepare(
        html: String,
        htmlPath: String,
        files: List<PreviewFile>,
        consoleScript: String,
        extraInfo: List<String> = emptyList()
    ): PreparedHtml {
        val baseDir = ProjectPaths.parent(htmlPath)
        val referenced = referencedPaths(html, baseDir)
        val notes = ArrayList<String>()
        val cssTags = StringBuilder()
        val jsTags = StringBuilder()

        for (f in files) {
            if (ProjectPaths.parent(f.path) != baseDir) continue
            val ext = ProjectPaths.extension(f.path).lowercase()
            if (ext != "css" && ext != "js") continue
            if (f.path.lowercase() in referenced) continue
            val base = ProjectPaths.baseName(f.path)
            val url = ProjectPaths.toUrlPath(base)
            val tag: String
            if (ext == "css") {
                cssTags.append("<link rel=\"stylesheet\" href=\"").append(url).append("\">")
                tag = "<link rel=\"stylesheet\" href=\"" + base + "\">"
            } else {
                jsTags.append("<script src=\"").append(url).append("\"></script>")
                tag = "<script src=\"" + base + "\"></script>"
            }
            notes.add(
                "«" + base + tr("» não é referenciado em «", "» is not referenced in «") + ProjectPaths.baseName(htmlPath) +
                    tr("»: foi incluído automaticamente na pré-visualização. Adicione ", "»: it was added to the preview automatically. Add ") + tag + " ao HTML."
            )
        }

        var out = html
        if (cssTags.isNotEmpty()) out = insertBefore(out, listOf("</head>", "</body>"), cssTags.toString())
        if (jsTags.isNotEmpty()) out = insertBefore(out, listOf("</body>", "</html>"), jsTags.toString())

        // JSONObject.quote escapa "</" como "<\/", por isso um "</script>" dentro de um aviso é seguro.
        val warnings = notes.joinToString("") { ";console.warn(" + JSONObject.quote(it) + ")" }
        val infos = extraInfo.joinToString("") { ";console.info(" + JSONObject.quote(it) + ")" }
        out = insertAfterHead(out, "<script>" + consoleScript + warnings + infos + "</script>")
        return PreparedHtml(out, notes)
    }

    private fun insertBefore(html: String, closers: List<String>, text: String): String {
        for (closer in closers) {
            val idx = html.lastIndexOf(closer, ignoreCase = true)
            if (idx >= 0) return html.substring(0, idx) + text + html.substring(idx)
        }
        return html + text
    }

    private fun insertAfterHead(html: String, text: String): String {
        for (regex in listOf(headOpen, htmlOpen, doctype)) {
            val m = regex.find(html)
            if (m != null) {
                val at = m.range.last + 1
                return html.substring(0, at) + text + html.substring(at)
            }
        }
        return text + html
    }
}
