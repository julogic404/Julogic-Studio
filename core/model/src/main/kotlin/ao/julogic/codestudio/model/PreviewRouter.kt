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

import java.security.MessageDigest

/** Cópia imutável de um ficheiro de texto do projeto, segura para ser lida noutra thread. */
class PreviewFile(val path: String, val content: String)

/**
 * Decide o que responder a um pedido do preview (caminho relativo à raiz do projeto).
 * Texto vem da memória (reflecte edições ainda não guardadas); o resto é tentado em disco.
 */
class PreviewRouter(val files: List<PreviewFile>) {

    sealed class Route {
        class Text(val file: PreviewFile) : Route()
        class Disk(val path: String) : Route()
        object NotFound : Route()
    }

    private val exact = HashMap<String, PreviewFile>()
    private val lower = HashMap<String, PreviewFile?>() // null = ambíguo (só difere em maiúsculas)
    private val dirs = HashSet<String>()

    init {
        for (f in files) {
            exact[f.path] = f
            val key = f.path.lowercase()
            lower[key] = if (lower.containsKey(key)) null else f
            for (a in ProjectPaths.ancestors(f.path)) dirs.add(a.lowercase())
        }
    }

    /** Página inicial: index.html na raiz; senão o HTML mais raso. */
    fun entryPath(): String? =
        files.filter { ProjectPaths.extension(it.path).lowercase().let { e -> e == "html" || e == "htm" } }
            .minWithOrNull(
                compareBy<PreviewFile>(
                    { ProjectPaths.depth(it.path) },
                    { !ProjectPaths.baseName(it.path).equals("index.html", ignoreCase = true) },
                    { it.path.lowercase() }
                )
            )?.path

    private fun find(path: String): PreviewFile? = exact[path] ?: lower[path.lowercase()]

    fun route(requestPath: String): Route {
        val trimmed = requestPath.trimStart('/')
        val isDir = trimmed.isEmpty() || trimmed.endsWith("/")

        val target: String
        if (trimmed.isEmpty()) {
            target = entryPath() ?: return Route.NotFound
        } else {
            val normalized = ProjectPaths.normalize(trimmed) ?: return Route.NotFound
            target = if (isDir) ProjectPaths.join(normalized, "index.html") else normalized
        }

        find(target)?.let { return Route.Text(it) }
        if (isDir) return Route.NotFound
        if (target.lowercase() in dirs) {
            find(ProjectPaths.join(target, "index.html"))?.let { return Route.Text(it) }
            return Route.NotFound
        }
        // URLs limpos: "/sobre" serve "sobre.html" (como GitHub Pages e Netlify)
        if (!ProjectPaths.baseName(target).contains('.')) {
            find("$target.html")?.let { return Route.Text(it) }
        }
        // Pasta public/ (convenção do Vite): "/logo.png" serve "public/logo.png"
        if (!target.startsWith(PUBLIC_DIR, ignoreCase = true)) {
            find(PUBLIC_DIR + target)?.let { return Route.Text(it) }
        }
        return Route.Disk(target)
    }

    companion object {
        /** Pasta de ficheiros estáticos servidos na raiz (como no Vite). */
        const val PUBLIC_DIR = "public/"

        /**
         * Um pedido sem ficheiro correspondente deve cair no index.html (apps de página única com
         * history API) quando é uma navegação (Accept inclui text/html) e o último segmento não
         * tem extensão. Assim `fetch('/api/x')` e `<img src="/a.png">` continuam a dar 404.
         */
        fun isSpaCandidate(requestPath: String, accept: String?): Boolean {
            if (accept == null || !accept.contains("text/html", ignoreCase = true)) return false
            val last = requestPath.trimEnd('/').substringAfterLast('/')
            return !last.contains('.')
        }
    }
}

/**
 * Cada projeto tem o seu próprio origin (sub-domínio virtual), por isso localStorage,
 * IndexedDB e cookies de um projeto nunca são visíveis noutro.
 */
object PreviewOrigin {
    const val BASE_DOMAIN = "appassets.androidplatform.net"

    fun domainFor(projectKey: String?): String {
        val key = projectKey.orEmpty().trim().lowercase()
        if (key.isEmpty()) return "draft.$BASE_DOMAIN"
        val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder()
        for (b in digest) hex.append("%02x".format(b))
        return "p" + hex.substring(0, 16) + "." + BASE_DOMAIN
    }
}
