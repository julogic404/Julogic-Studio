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

/**
 * Regras de caminhos relativos dentro de um projeto.
 * Tudo o que vem do utilizador, de prefs ou de templates passa por aqui antes de tocar no disco.
 */
object ProjectPaths {
    const val MAX_PATH_LENGTH = 240
    const val MAX_SEGMENT_LENGTH = 120
    const val MAX_DEPTH = 12

    /** Pastas que a app nunca mostra nem altera. */
    val RESERVED_NAMES = setOf(".git", "node_modules")

    private val ILLEGAL_CHARS = setOf(':', '*', '?', '"', '<', '>', '|')

    fun isValidSegment(segment: String): Boolean {
        if (segment.isEmpty() || segment.length > MAX_SEGMENT_LENGTH) return false
        if (segment == "." || segment == "..") return false
        if (segment.endsWith(" ") || segment.endsWith(".")) return false
        if (segment.lowercase() in RESERVED_NAMES) return false
        for (c in segment) {
            if (c < ' ' || c == '/' || c == '\\' || c in ILLEGAL_CHARS) return false
        }
        return true
    }

    /**
     * Converte [raw] num caminho relativo canónico (separador '/', sem "./", sem barra inicial)
     * ou devolve null se for inválido/inseguro (inclui qualquer "..").
     */
    fun normalize(raw: String): String? {
        val segments = ArrayList<String>()
        for (seg in raw.trim().replace('\\', '/').split('/')) {
            if (seg.isEmpty() || seg == ".") continue
            if (seg == "..") return null
            if (!isValidSegment(seg)) return null
            segments.add(seg)
        }
        if (segments.isEmpty() || segments.size > MAX_DEPTH) return null
        val result = segments.joinToString("/")
        return if (result.length <= MAX_PATH_LENGTH) result else null
    }

    fun parent(path: String): String =
        if (path.contains('/')) path.substringBeforeLast('/') else ""

    fun baseName(path: String): String = path.substringAfterLast('/')

    fun extension(path: String): String = baseName(path).substringAfterLast('.', "")

    fun join(parent: String, name: String): String =
        if (parent.isEmpty()) name else "$parent/$name"

    /** Número de segmentos ("a/b.js" -> 2). */
    fun depth(path: String): Int = if (path.isEmpty()) 0 else path.count { it == '/' } + 1

    /** Todos os ancestrais, do mais próximo da raiz para o mais fundo ("a/b/c.js" -> ["a", "a/b"]). */
    fun ancestors(path: String): List<String> {
        val out = ArrayList<String>()
        var cur = parent(path)
        while (cur.isNotEmpty()) {
            out.add(0, cur)
            cur = parent(cur)
        }
        return out
    }

    /**
     * Resolve uma referência de HTML/CSS ([ref], ex.: "../css/a.css?v=2") relativa à pasta
     * [baseDir] do documento. Devolve null para URLs externas, data:, âncoras ou se sair da raiz.
     */
    fun resolveReference(baseDir: String, ref: String): String? {
        val clean = ref.substringBefore('#').substringBefore('?').trim().replace('\\', '/')
        if (clean.isEmpty()) return null
        if (clean.contains("://") || clean.startsWith("//") || clean.startsWith("data:") ||
            clean.startsWith("javascript:") || clean.startsWith("mailto:")
        ) return null
        val stack = ArrayList<String>()
        if (!clean.startsWith("/")) {
            for (seg in baseDir.split('/')) if (seg.isNotEmpty()) stack.add(seg)
        }
        for (seg in clean.split('/')) {
            if (seg.isEmpty() || seg == ".") continue
            if (seg == "..") {
                if (stack.isEmpty()) return null
                stack.removeAt(stack.size - 1)
            } else {
                stack.add(seg)
            }
        }
        return if (stack.isEmpty()) null else stack.joinToString("/")
    }

    /** Codifica um caminho do projeto para usar num URL ("Meu Ficheiro.js" -> "Meu%20Ficheiro.js"). */
    fun toUrlPath(path: String): String = path.split('/').joinToString("/") { encodeSegment(it) }

    private fun encodeSegment(segment: String): String {
        val hex = "0123456789ABCDEF"
        val sb = StringBuilder()
        for (b in segment.toByteArray(Charsets.UTF_8)) {
            val v = b.toInt() and 0xFF
            val ch = v.toChar()
            if ((ch in 'a'..'z') || (ch in 'A'..'Z') || (ch in '0'..'9') ||
                ch == '-' || ch == '_' || ch == '.' || ch == '~'
            ) {
                sb.append(ch)
            } else {
                sb.append('%').append(hex[v shr 4]).append(hex[v and 15])
            }
        }
        return sb.toString()
    }

    /** HTML de entrada: index.html mais perto da raiz; senão o HTML mais raso. */
    fun pickEntryHtml(files: List<ProjectFile>): ProjectFile? =
        files.filter { it.type == FileType.HTML }
            .minWithOrNull(
                compareBy<ProjectFile>(
                    { depth(it.name) },
                    { !it.baseName.equals("index.html", ignoreCase = true) },
                    { it.name.lowercase() }
                )
            )
}
