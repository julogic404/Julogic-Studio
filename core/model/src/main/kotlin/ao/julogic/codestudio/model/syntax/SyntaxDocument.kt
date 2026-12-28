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

package ao.julogic.codestudio.model.syntax

/** Linguagem "efectiva" numa posição (dentro de um .html pode ser CSS, JS ou PHP). */
enum class Lang { HTML, CSS, JS, PHP, JSON, PLAIN }

/** Onde está o cursor: em código, dentro de um comentário ou dentro de uma string. */
enum class Region { CODE, COMMENT, STRING }

data class SyntaxContext(val lang: Lang, val region: Region)

/** Lexer escolhido para um ficheiro e a linguagem base dele. */
class SyntaxProfile(val lexer: LineLexer, val lang: Lang)

object SyntaxLanguages {
    /** null = sem realce (texto simples). */
    fun forPath(path: String): SyntaxProfile? {
        val name = path.substringAfterLast('/')
        val ext = if (name.contains('.')) name.substringAfterLast('.').lowercase() else ""
        return when (ext) {
            "html", "htm", "svg", "xml" -> SyntaxProfile(HtmlLexer(false), Lang.HTML)
            "php", "phtml" -> SyntaxProfile(HtmlLexer(true), Lang.HTML)
            "css" -> SyntaxProfile(CssLexer(), Lang.CSS)
            "js", "mjs", "jsx", "ts", "tsx" -> SyntaxProfile(JsLexer(), Lang.JS)
            "json", "webmanifest", "map" -> SyntaxProfile(JsonLexer(), Lang.JSON)
            else -> null
        }
    }
}

/**
 * Documento com estado de lexer por linha, actualizado de forma incremental.
 *
 * Uso: chamar [noteEdit] por CADA alteração de texto; antes de ler tokens ou contexto chamar
 * [update] com o texto actual. Só as linhas afectadas (e as seguintes, até o estado voltar a
 * coincidir com o antigo) são relidas.
 */
class SyntaxDocument(private val lexer: LineLexer, private val baseLang: Lang) {
    private var starts: IntArray = intArrayOf(0)
    private var states: LongArray = longArrayOf(0L)
    private var valid = false
    private var dirtyFrom = -1
    private var dirtyTo = -1

    val lineCount: Int get() = starts.size

    fun lineStart(line: Int): Int = starts[line]

    fun lineEnd(line: Int, textLength: Int): Int =
        if (line + 1 < starts.size) starts[line + 1] - 1 else textLength

    fun invalidateAll() {
        valid = false
        dirtyFrom = -1
        dirtyTo = -1
    }

    /** Regista uma alteração: em [start], [before] caracteres foram substituídos por [count]. */
    fun noteEdit(start: Int, before: Int, count: Int) {
        if (!valid) return
        val end = start + count
        if (dirtyFrom < 0) {
            dirtyFrom = start
            dirtyTo = end
            return
        }
        val delta = count - before
        dirtyTo = if (start + before <= dirtyTo) dirtyTo + delta else end
        dirtyFrom = minOf(dirtyFrom, start)
        dirtyTo = maxOf(dirtyTo, end)
    }

    private fun computeStarts(text: String): IntArray {
        var count = 1
        for (ch in text) if (ch == '\n') count++
        val out = IntArray(count)
        var k = 1
        for (i in text.indices) {
            if (text[i] == '\n') {
                out[k] = i + 1
                k++
            }
        }
        return out
    }

    private fun lineText(text: String, startsArr: IntArray, k: Int): String {
        val s = startsArr[k]
        val e = if (k + 1 < startsArr.size) startsArr[k + 1] - 1 else text.length
        return text.substring(s, e)
    }

    private fun lineIn(startsArr: IntArray, offset: Int): Int {
        var lo = 0
        var hi = startsArr.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (startsArr[mid] <= offset) lo = mid else hi = mid - 1
        }
        return lo
    }

    fun lineOfOffset(offset: Int): Int = lineIn(starts, offset)

    fun update(text: String) {
        if (!valid) {
            starts = computeStarts(text)
            val full = LongArray(starts.size)
            for (k in 0 until starts.size - 1) {
                full[k + 1] = lexer.lex(lineText(text, starts, k), full[k], null)
            }
            states = full
            valid = true
            dirtyFrom = -1
            dirtyTo = -1
            return
        }
        if (dirtyFrom < 0) return

        val old = states
        val oldCount = old.size
        val newStarts = computeStarts(text)
        val count = newStarts.size
        val df = minOf(dirtyFrom, text.length)
        val dt = minOf(maxOf(dirtyTo, df), text.length)
        var dirtyLine = lineIn(newStarts, df)
        val dirtyEnd = lineIn(newStarts, dt)
        val delta = count - oldCount
        if (dirtyLine >= oldCount) dirtyLine = 0

        val result = LongArray(count)
        System.arraycopy(old, 0, result, 0, dirtyLine + 1)
        var i = dirtyLine
        while (true) {
            val st = lexer.lex(lineText(text, newStarts, i), result[i], null)
            val next = i + 1
            if (next >= count) break
            if (next > dirtyEnd) {
                val oi = next - delta
                if (oi in 0 until oldCount && old[oi] == st) {
                    for (j in next until count) result[j] = old[j - delta]
                    break
                }
            }
            result[next] = st
            i = next
        }
        starts = newStarts
        states = result
        dirtyFrom = -1
        dirtyTo = -1
    }

    /** Tokens das linhas [firstLine]..[lastLine] (inclusive), com offsets absolutos no texto. */
    fun forEachToken(text: String, firstLine: Int, lastLine: Int, sink: TokenSink) {
        val from = maxOf(0, firstLine)
        val to = minOf(lastLine, starts.size - 1)
        for (k in from..to) {
            val base = starts[k]
            lexer.lex(lineText(text, starts, k), states[k], OffsetSink(sink, base))
        }
    }

    /** Linguagem e região (código/comentário/string) na posição [offset]. */
    fun contextAt(text: String, offset: Int): SyntaxContext {
        update(text)
        val safe = offset.coerceIn(0, text.length)
        val k = lineOfOffset(safe)
        val col = safe - starts[k]
        val prefix = lineText(text, starts, k).substring(0, col)

        var lastStart = -1
        var lastEnd = -1
        var lastType = TokenType.PLAIN
        val endState = lexer.lex(prefix, states[k], TokenSink { a, b, t ->
            lastStart = a
            lastEnd = b
            lastType = t
        })

        var lang = baseLang
        var region = Region.CODE
        val emb = endState shr 16
        if (lexer is HtmlLexer) {
            val mode = (endState and 15L).toInt()
            if (mode == HtmlLexer.RAW_SCRIPT) {
                lang = Lang.JS
                region = when (emb and 3L) {
                    JsLexer.BLOCK -> Region.COMMENT
                    JsLexer.TEMPLATE -> Region.STRING
                    else -> Region.CODE
                }
            } else if (mode == HtmlLexer.RAW_STYLE) {
                lang = Lang.CSS
                if ((emb and CssLexer.FLAG_COMMENT) != 0L) region = Region.COMMENT
            } else if (mode == HtmlLexer.PHP) {
                lang = Lang.PHP
                region = when (emb and 3L) {
                    PhpLexer.BLOCK -> Region.COMMENT
                    PhpLexer.SQ, PhpLexer.DQ -> Region.STRING
                    else -> Region.CODE
                }
            } else if (mode == HtmlLexer.COMMENT) {
                region = Region.COMMENT
            }
        } else if (lexer is JsLexer) {
            region = when (endState and 3L) {
                JsLexer.BLOCK -> Region.COMMENT
                JsLexer.TEMPLATE -> Region.STRING
                else -> Region.CODE
            }
        } else if (lexer is CssLexer) {
            if ((endState and CssLexer.FLAG_COMMENT) != 0L) region = Region.COMMENT
        }

        // Um token que termina no cursor e ainda não foi fechado (// comentário, "string)
        if (region == Region.CODE && lastEnd == col && lastStart >= 0) {
            val txt = prefix.substring(lastStart, lastEnd)
            if (lastType == TokenType.COMMENT) {
                val closed = (txt.startsWith("/*") && txt.endsWith("*/") && txt.length >= 4) ||
                    (txt.startsWith("<!--") && txt.endsWith("-->"))
                if (!closed) region = Region.COMMENT
            } else if (lastType == TokenType.STRING || lastType == TokenType.KEY) {
                val closed = txt.length >= 2 && txt.last() == txt.first()
                if (!closed) region = Region.STRING
            }
        }
        return SyntaxContext(lang, region)
    }
}
