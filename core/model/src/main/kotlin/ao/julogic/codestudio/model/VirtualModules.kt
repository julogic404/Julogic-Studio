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

/**
 * Módulos "virtuais" para imports que o browser não aceita como módulo: CSS, JSON e ficheiros
 * (imagens, fontes...) importados a partir de JavaScript, como no Vite.
 *
 * O transformador reescreve `import './a.css'` para `import '/@m/css/a.css'`; este objeto
 * descodifica esse caminho e gera o JavaScript correspondente.
 */
object VirtualModules {
    const val PREFIX = "@m/"
    private val KINDS = setOf("css", "json", "raw", "url")

    class Ref(val kind: String, val path: String)

    /** "@m/css/src/a.css" -> Ref("css", "src/a.css"); null se não for um módulo virtual. */
    fun parse(requestPath: String): Ref? {
        val p = requestPath.trimStart('/')
        if (!p.startsWith(PREFIX)) return null
        val rest = p.substring(PREFIX.length)
        val kind = rest.substringBefore('/')
        val path = rest.substringAfter('/', "")
        if (kind !in KINDS || path.isEmpty()) return null
        return Ref(kind, path)
    }

    /** JavaScript do módulo. [content] é o texto do ficheiro (ignorado em "url"). */
    fun build(ref: Ref, content: String?): String = when (ref.kind) {
        "css" -> css(ref.path, content ?: "")
        "json" -> "export default JSON.parse(" + JSONObject.quote(content ?: "null") + ");\n"
        "raw" -> "export default " + JSONObject.quote(content ?: "") + ";\n"
        else -> "export default " + JSONObject.quote("/" + ProjectPaths.toUrlPath(ref.path)) + ";\n"
    }

    private val cssUrl = Regex("url\\(\\s*(['\"]?)([^'\")]+)\\1\\s*\\)")

    private fun css(path: String, content: String): String {
        val fixed = absolutizeUrls(content, ProjectPaths.parent(path))
        return "const css = " + JSONObject.quote(fixed) + ";\n" +
            "const id = " + JSONObject.quote(path) + ";\n" +
            "let el = Array.from(document.querySelectorAll('style[data-jl-css]'))" +
            ".find(function (e) { return e.getAttribute('data-jl-css') === id; });\n" +
            "if (!el) { el = document.createElement('style'); el.setAttribute('data-jl-css', id); document.head.appendChild(el); }\n" +
            "el.textContent = css;\n" +
            "export default css;\n"
    }

    /** O CSS vai para um <style> na página: url() relativos passam a absolutos (a partir da pasta do CSS). */
    internal fun absolutizeUrls(css: String, baseDir: String): String =
        cssUrl.replace(css) { m ->
            val ref = m.groupValues[2].trim()
            val skip = ref.isEmpty() || ref.startsWith("#") || ref.startsWith("/") ||
                Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(ref)
            if (skip) {
                m.value
            } else {
                val resolved = ProjectPaths.resolveReference(baseDir, ref)
                if (resolved == null) m.value else "url(\"/" + ProjectPaths.toUrlPath(resolved) + "\")"
            }
        }
}
