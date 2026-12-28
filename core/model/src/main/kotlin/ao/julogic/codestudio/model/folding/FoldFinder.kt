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

package ao.julogic.codestudio.model.folding

/**
 * Uma zona que pode ser recolhida. As linhas escondidas são [firstHidden]..[lastHidden] (a linha
 * de cabeçalho e, nas zonas delimitadas por chaves/tags, a linha de fecho ficam sempre visíveis).
 *
 * Linhas contam a partir de 0. Os offsets são de carácter:
 *  - [headerStart]  início da linha de cabeçalho;
 *  - [hiddenStart]  início da 1.ª linha escondida (= fim do cabeçalho + '\n');
 *  - [hiddenEnd]    início da linha a seguir à última escondida (ou o tamanho do texto).
 */
data class FoldRegion(
    val headerLine: Int,
    val firstHidden: Int,
    val lastHidden: Int,
    val headerStart: Int,
    val hiddenStart: Int,
    val hiddenEnd: Int,
)

/** Como interpretar o ficheiro para achar zonas recolhíveis. */
enum class FoldMode {
    NONE, HTML, XML, JS, CSS, JSON, C_LIKE, HASH, PYTHON, YAML, MARKDOWN;

    companion object {
        fun forPath(path: String): FoldMode {
            val ext = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
            return when (ext) {
                "html", "htm", "xhtml" -> HTML
                "xml", "svg", "xsl", "xslt", "plist" -> XML
                "js", "mjs", "cjs", "jsx", "ts", "tsx" -> JS
                "css" -> CSS
                "scss", "less", "java", "kt", "kts", "c", "h", "cpp", "cc", "hpp", "cs", "go", "rs",
                "swift", "dart", "scala", "php" -> C_LIKE
                "json", "jsonc", "webmanifest", "geojson" -> JSON
                "sh", "bash", "zsh" -> HASH
                "py" -> PYTHON
                "yml", "yaml" -> YAML
                "md", "markdown" -> MARKDOWN
                else -> NONE
            }
        }
    }
}

/**
 * Procura zonas recolhíveis (funções, classes, condicionais, objetos/arrays, secções, tags...).
 * Código puro (sem Android), por isso é testável na JVM. Corre em segundo plano no editor.
 */
object FoldFinder {

    private class Style(val lineComments: List<String>, val blockComments: Boolean, val backtick: Boolean)

    private val STYLE_JS = Style(listOf("//"), true, true)
    private val STYLE_CSS = Style(emptyList(), true, false)
    private val STYLE_JSON = Style(emptyList(), false, false)
    private val STYLE_C = Style(listOf("//"), true, false)
    private val STYLE_HASH = Style(listOf("#"), false, false)

    private val VOID_TAGS = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr"
    )

    fun find(text: String, mode: FoldMode): List<FoldRegion> {
        if (mode == FoldMode.NONE || text.isEmpty()) return emptyList()
        val starts = lineStarts(text)
        val all = ArrayList<FoldRegion>()
        when (mode) {
            FoldMode.HTML -> htmlRegions(text, starts, false, all)
            FoldMode.XML -> htmlRegions(text, starts, true, all)
            FoldMode.JS -> braceRegions(text, starts, STYLE_JS, 0, text.length, all)
            FoldMode.CSS -> braceRegions(text, starts, STYLE_CSS, 0, text.length, all)
            FoldMode.JSON -> braceRegions(text, starts, STYLE_JSON, 0, text.length, all)
            FoldMode.C_LIKE -> braceRegions(text, starts, STYLE_C, 0, text.length, all)
            FoldMode.HASH -> braceRegions(text, starts, STYLE_HASH, 0, text.length, all)
            FoldMode.PYTHON -> indentRegions(text, starts, requireColon = true, all)
            FoldMode.YAML -> indentRegions(text, starts, requireColon = false, all)
            FoldMode.MARKDOWN -> markdownRegions(text, starts, all)
            FoldMode.NONE -> Unit
        }
        // Um por linha de cabeçalho: fica a zona maior (ex.: `x = [{ ... }]`)
        val best = HashMap<Int, FoldRegion>()
        for (r in all) {
            val b = best[r.headerLine]
            if (b == null || r.lastHidden > b.lastHidden) best[r.headerLine] = r
        }
        return best.values.sortedBy { it.headerLine }
    }

    // ------------------------------------------------------------------ utilitários

    private fun lineStarts(text: String): IntArray {
        var n = 1
        for (c in text) if (c == '\n') n++
        val st = IntArray(n)
        var k = 1
        for (i in text.indices) if (text[i] == '\n') st[k++] = i + 1
        return st
    }

    private fun lineOf(starts: IntArray, offset: Int): Int {
        var lo = 0
        var hi = starts.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (starts[mid] <= offset) lo = mid else hi = mid - 1
        }
        return lo
    }

    private fun region(text: String, starts: IntArray, header: Int, first: Int, last: Int): FoldRegion {
        val hiddenEnd = if (last + 1 < starts.size) starts[last + 1] else text.length
        return FoldRegion(header, first, last, starts[header], starts[first], hiddenEnd)
    }

    private fun lineText(text: String, starts: IntArray, k: Int): String {
        val s = starts[k]
        val e = if (k + 1 < starts.size) starts[k + 1] - 1 else text.length
        return text.substring(s, e)
    }

    // ------------------------------------------------------------------ chavetas e parêntesis rectos

    /** `{}` e `[]` em text[from, to), ignorando strings e comentários. */
    private fun braceRegions(text: String, starts: IntArray, style: Style, from: Int, to: Int, out: MutableList<FoldRegion>) {
        val openChars = ArrayList<Char>()
        val openLines = ArrayList<Int>()
        var i = from
        var inBlock = false
        var inTemplate = false
        var quote = '\u0000'
        while (i < to) {
            val c = text[i]
            if (c == '\n') { quote = '\u0000'; i++; continue }
            if (inBlock) {
                if (c == '*' && i + 1 < to && text[i + 1] == '/') { inBlock = false; i += 2 } else i++
                continue
            }
            if (inTemplate) {
                if (c == '\\') { i += 2; continue }
                if (c == '`') inTemplate = false
                i++
                continue
            }
            if (quote != '\u0000') {
                if (c == '\\') { i += 2; continue }
                if (c == quote) quote = '\u0000'
                i++
                continue
            }
            // Fora de strings e comentários
            if (style.blockComments && c == '/' && i + 1 < to && text[i + 1] == '*') { inBlock = true; i += 2; continue }
            var skipped = false
            for (lc in style.lineComments) {
                if (text.startsWith(lc, i)) {
                    val nl = text.indexOf('\n', i)
                    i = if (nl < 0 || nl > to) to else nl
                    skipped = true
                    break
                }
            }
            if (skipped) continue
            if (c == '"' || c == '\'') { quote = c; i++; continue }
            if (c == '`' && style.backtick) { inTemplate = true; i++; continue }
            if (c == '{' || c == '[') {
                openChars.add(c)
                openLines.add(lineOf(starts, i))
            } else if (c == '}' || c == ']') {
                val want = if (c == '}') '{' else '['
                var k = openChars.size - 1
                while (k >= 0 && openChars[k] != want) k--
                if (k >= 0) {
                    val headerLine = openLines[k]
                    while (openChars.size > k) {
                        openChars.removeAt(openChars.size - 1)
                        openLines.removeAt(openLines.size - 1)
                    }
                    val closeLine = lineOf(starts, i)
                    if (closeLine - headerLine >= 2) {
                        out.add(region(text, starts, headerLine, headerLine + 1, closeLine - 1))
                    }
                }
            }
            i++
        }
    }

    // ------------------------------------------------------------------ HTML / XML

    private fun isNameChar(c: Char) = c.isLetterOrDigit() || c == '-' || c == '_' || c == ':' || c == '.'

    private fun htmlRegions(text: String, starts: IntArray, xml: Boolean, out: MutableList<FoldRegion>) {
        val stackNames = ArrayList<String>()
        val stackLines = ArrayList<Int>()
        val n = text.length
        var i = 0
        while (i < n) {
            if (text[i] != '<') { i++; continue }
            if (text.startsWith("<!--", i)) {
                val e = text.indexOf("-->", i + 4)
                i = if (e < 0) n else e + 3
                continue
            }
            if (text.startsWith("<![CDATA[", i)) {
                val e = text.indexOf("]]>", i + 9)
                i = if (e < 0) n else e + 3
                continue
            }
            if (i + 1 < n && (text[i + 1] == '!' || text[i + 1] == '?')) {
                val e = text.indexOf('>', i + 2)
                i = if (e < 0) n else e + 1
                continue
            }
            val closing = i + 1 < n && text[i + 1] == '/'
            val j = i + (if (closing) 2 else 1)
            var k = j
            while (k < n && isNameChar(text[k])) k++
            if (k == j) { i++; continue }
            val rawName = text.substring(j, k)
            val name = if (xml) rawName else rawName.lowercase()

            // Fim da tag, respeitando aspas (um '>' dentro de um atributo não conta)
            var q = '\u0000'
            var p = k
            while (p < n) {
                val ch = text[p]
                if (q != '\u0000') {
                    if (ch == q) q = '\u0000'
                } else if (ch == '"' || ch == '\'') {
                    q = ch
                } else if (ch == '>') break
                p++
            }
            if (p >= n) break
            val tagEnd = p
            val selfClose = text[p - 1] == '/'
            val endLine = lineOf(starts, tagEnd)

            if (closing) {
                var idx = stackNames.size - 1
                while (idx >= 0 && stackNames[idx] != name) idx--
                if (idx >= 0) {
                    val headerLine = stackLines[idx]
                    while (stackNames.size > idx) {
                        stackNames.removeAt(stackNames.size - 1)
                        stackLines.removeAt(stackLines.size - 1)
                    }
                    val closeLine = lineOf(starts, i)
                    if (closeLine - headerLine >= 2) {
                        out.add(region(text, starts, headerLine, headerLine + 1, closeLine - 1))
                    }
                }
                i = tagEnd + 1
                continue
            }

            if (!selfClose && (xml || name !in VOID_TAGS)) {
                if (!xml && (name == "script" || name == "style")) {
                    // O conteúdo é código: chavetas dentro; a tag fecha no </script> / </style>
                    val m = Regex("</" + name + "\\b", RegexOption.IGNORE_CASE).find(text, tagEnd + 1)
                    val closeAt = m?.range?.first ?: n
                    braceRegions(text, starts, if (name == "script") STYLE_JS else STYLE_CSS, tagEnd + 1, closeAt, out)
                    if (m != null) {
                        val closeLine = lineOf(starts, closeAt)
                        if (closeLine - endLine >= 2) out.add(region(text, starts, endLine, endLine + 1, closeLine - 1))
                        val ce = text.indexOf('>', closeAt)
                        i = if (ce < 0) n else ce + 1
                    } else {
                        i = n
                    }
                    continue
                }
                stackNames.add(name)
                stackLines.add(endLine)
            }
            i = tagEnd + 1
        }
    }

    // ------------------------------------------------------------------ indentação (Python, YAML)

    private fun indentOf(line: String): Int {
        var n = 0
        for (ch in line) {
            if (ch == ' ') n++ else if (ch == '\t') n += 4 else break
        }
        return n
    }

    /** Última linha do bloco que começa depois de [header] (linhas mais indentadas), ou -1. */
    private fun blockEnd(lines: List<String>, header: Int, headerIndent: Int): Int {
        var last = -1
        var j = header + 1
        while (j < lines.size) {
            val l = lines[j]
            if (l.isBlank()) { j++; continue }
            if (indentOf(l) > headerIndent) { last = j; j++ } else break
        }
        return last
    }

    private fun stripHashComment(line: String): String {
        var q = '\u0000'
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (q != '\u0000') {
                if (ch == '\\') { i += 2; continue }
                if (ch == q) q = '\u0000'
            } else if (ch == '"' || ch == '\'') {
                q = ch
            } else if (ch == '#') {
                return line.substring(0, i)
            }
            i++
        }
        return line
    }

    private fun indentRegions(text: String, starts: IntArray, requireColon: Boolean, out: MutableList<FoldRegion>) {
        val lines = ArrayList<String>(starts.size)
        for (k in starts.indices) lines.add(lineText(text, starts, k))
        for (i in lines.indices) {
            val l = lines[i]
            val t = l.trim()
            if (t.isEmpty() || t.startsWith("#")) continue
            if (requireColon && !stripHashComment(l).trimEnd().endsWith(":")) continue
            val last = blockEnd(lines, i, indentOf(l))
            if (last >= i + 1) out.add(region(text, starts, i, i + 1, last))
        }
    }

    // ------------------------------------------------------------------ Markdown

    private fun markdownRegions(text: String, starts: IntArray, out: MutableList<FoldRegion>) {
        val lines = ArrayList<String>(starts.size)
        for (k in starts.indices) lines.add(lineText(text, starts, k))
        val headLines = ArrayList<Int>()
        val headLevels = ArrayList<Int>()
        var fence: String? = null
        var fenceLine = 0
        for (i in lines.indices) {
            val l = lines[i]
            val t = l.trimStart()
            if (fence == null) {
                if (t.startsWith("```") || t.startsWith("~~~")) {
                    fence = t.substring(0, 3)
                    fenceLine = i
                    continue
                }
                val level = t.takeWhile { it == '#' }.length
                if (level in 1..6 && l.length - t.length <= 3 && level < t.length && t[level].isWhitespace()) {
                    headLines.add(i)
                    headLevels.add(level)
                }
            } else if (t.startsWith(fence)) {
                if (i - fenceLine >= 2) out.add(region(text, starts, fenceLine, fenceLine + 1, i - 1))
                fence = null
            }
        }
        for (idx in headLines.indices) {
            val ln = headLines[idx]
            val lv = headLevels[idx]
            var end = lines.size - 1
            for (m in idx + 1 until headLines.size) {
                if (headLevels[m] <= lv) { end = headLines[m] - 1; break }
            }
            while (end > ln && lines[end].isBlank()) end--
            if (end >= ln + 1) out.add(region(text, starts, ln, ln + 1, end))
        }
    }
}
