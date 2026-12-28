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

import ao.julogic.codestudio.model.syntax.LexUtil.emit
import ao.julogic.codestudio.model.syntax.LexUtil.isAlpha
import ao.julogic.codestudio.model.syntax.LexUtil.isDigit

/**
 * HTML/XML com CSS (<style>), JavaScript (<script>) e, se [php] for true, ilhas PHP (`<?php ... ?>`).
 *
 * Estado: bits 0-3 modo | 4-5 tipo da tag (1 script, 2 style) | 6 tag de fecho | 7-10 modo de
 * retorno depois duma ilha PHP | 11 "a seguir a =" | 16+ estado do lexer embutido.
 */
class HtmlLexer(private val php: Boolean) : LineLexer {
    companion object {
        const val TEXT = 0
        const val COMMENT = 1
        const val TAG = 2
        const val ATTR_DQ = 3
        const val ATTR_SQ = 4
        const val RAW_SCRIPT = 5
        const val RAW_STYLE = 6
        const val PHP = 7
        const val DECL = 8
    }

    private val js = JsLexer()
    private val css = CssLexer()
    private val phpLexer = PhpLexer()

    private fun entityEnd(s: String, i: Int): Int {
        val n = s.length
        var j = i + 1
        if (j < n && s[j] == '#') j++
        val bodyStart = j
        while (j < n && (isAlpha(s[j]) || isDigit(s[j]) || s[j] == '_')) j++
        return if (j > bodyStart && j < n && s[j] == ';') j + 1 else -1
    }

    override fun lex(line: String, state: Long, sink: TokenSink?): Long {
        val n = line.length
        var i = 0
        var mode = (state and 15L).toInt()
        var kind = ((state shr 4) and 3L).toInt()
        var closing = ((state shr 6) and 1L).toInt()
        var ret = ((state shr 7) and 15L).toInt()
        var afterEq = ((state shr 11) and 1L).toInt()
        var emb = state shr 16

        while (i < n) {
            if (php && (mode == TEXT || mode == TAG || mode == ATTR_DQ || mode == ATTR_SQ) && line.startsWith("<?", i)) {
                ret = mode
                val len = if (line.startsWith("<?php", i)) 5 else if (line.startsWith("<?=", i)) 3 else 2
                emit(sink, i, i + len, TokenType.TAG)
                i += len
                mode = PHP
                emb = 0L
                continue
            }

            if (mode == TEXT) {
                val c = line[i]
                if (c == '<') {
                    if (line.startsWith("<!--", i)) {
                        val j = line.indexOf("-->", i + 4)
                        if (j < 0) {
                            emit(sink, i, n, TokenType.COMMENT)
                            mode = COMMENT
                            i = n
                        } else {
                            emit(sink, i, j + 3, TokenType.COMMENT)
                            i = j + 3
                        }
                        continue
                    }
                    if (line.startsWith("<!", i) || line.startsWith("<?", i)) {
                        val j = line.indexOf('>', i)
                        if (j < 0) {
                            emit(sink, i, n, TokenType.DOCTYPE)
                            mode = DECL
                            i = n
                        } else {
                            emit(sink, i, j + 1, TokenType.DOCTYPE)
                            i = j + 1
                        }
                        continue
                    }
                    if (i + 1 < n && (isAlpha(line[i + 1]) || (line[i + 1] == '/' && i + 2 < n && isAlpha(line[i + 2])))) {
                        closing = if (line[i + 1] == '/') 1 else 0
                        val p = if (closing == 1) i + 2 else i + 1
                        emit(sink, i, p, TokenType.PUNCTUATION)
                        var j = p
                        while (j < n && (isAlpha(line[j]) || isDigit(line[j]) || line[j] in "-:._")) j++
                        val name = line.substring(p, j).lowercase()
                        kind = if (name == "script") 1 else if (name == "style") 2 else 0
                        emit(sink, p, j, TokenType.TAG)
                        i = j
                        mode = TAG
                        afterEq = 0
                        continue
                    }
                    i++
                    continue
                }
                if (c == '&') {
                    val end = entityEnd(line, i)
                    if (end > 0) {
                        emit(sink, i, end, TokenType.ENTITY)
                        i = end
                        continue
                    }
                }
                i++
                continue
            }

            if (mode == TAG) {
                val c = line[i]
                if (c == ' ' || c == '\t' || c == '\r') { i++; continue }
                if (c == '/' && i + 1 < n && line[i + 1] == '>') {
                    emit(sink, i, i + 2, TokenType.PUNCTUATION)
                    i += 2
                    mode = TEXT; kind = 0; closing = 0; afterEq = 0
                    continue
                }
                if (c == '/') { emit(sink, i, i + 1, TokenType.PUNCTUATION); i++; continue }
                if (c == '>') {
                    emit(sink, i, i + 1, TokenType.PUNCTUATION)
                    i++
                    if (kind != 0 && closing == 0) {
                        mode = if (kind == 1) RAW_SCRIPT else RAW_STYLE
                        emb = 0L
                    } else {
                        mode = TEXT
                    }
                    kind = 0; closing = 0; afterEq = 0
                    continue
                }
                if (c == '=') { emit(sink, i, i + 1, TokenType.PUNCTUATION); i++; afterEq = 1; continue }
                if (c == '"' || c == '\'') {
                    mode = if (c == '"') ATTR_DQ else ATTR_SQ
                    var j = i + 1
                    while (j < n && line[j] != c && !(php && line.startsWith("<?", j))) j++
                    if (j < n && line[j] == c) {
                        emit(sink, i, j + 1, TokenType.ATTR_VALUE)
                        i = j + 1
                        mode = TAG
                        afterEq = 0
                    } else {
                        emit(sink, i, j, TokenType.ATTR_VALUE)
                        i = j
                    }
                    continue
                }
                var j = i
                while (j < n && line[j] !in " \t\r=>\"'" && !line.startsWith("/>", j) && !(php && line.startsWith("<?", j))) j++
                if (j == i) j = i + 1
                emit(sink, i, j, if (afterEq == 1) TokenType.ATTR_VALUE else TokenType.ATTR_NAME)
                afterEq = 0
                i = j
                continue
            }

            if (mode == ATTR_DQ || mode == ATTR_SQ) {
                val q = if (mode == ATTR_DQ) '"' else '\''
                var j = i
                while (j < n && line[j] != q && !(php && line.startsWith("<?", j))) j++
                if (j < n && line[j] == q) {
                    emit(sink, i, j + 1, TokenType.ATTR_VALUE)
                    i = j + 1
                    mode = TAG
                    afterEq = 0
                } else {
                    emit(sink, i, j, TokenType.ATTR_VALUE)
                    i = j
                }
                continue
            }

            if (mode == COMMENT) {
                val j = line.indexOf("-->", i)
                if (j < 0) {
                    emit(sink, i, n, TokenType.COMMENT)
                    i = n
                } else {
                    emit(sink, i, j + 3, TokenType.COMMENT)
                    i = j + 3
                    mode = TEXT
                }
                continue
            }

            if (mode == DECL) {
                val j = line.indexOf('>', i)
                if (j < 0) {
                    emit(sink, i, n, TokenType.DOCTYPE)
                    i = n
                } else {
                    emit(sink, i, j + 1, TokenType.DOCTYPE)
                    i = j + 1
                    mode = TEXT
                }
                continue
            }

            if (mode == RAW_SCRIPT || mode == RAW_STYLE) {
                val closer = if (mode == RAW_SCRIPT) "</script" else "</style"
                val j = line.indexOf(closer, i, ignoreCase = true)
                val end = if (j < 0) n else j
                if (end > i) {
                    val lexer: LineLexer = if (mode == RAW_SCRIPT) js else css
                    emb = lexer.lex(line.substring(i, end), emb, if (sink != null) OffsetSink(sink, i) else null)
                }
                if (j < 0) {
                    i = n
                } else {
                    // </script> termina o script mesmo com comentário/template JS aberto
                    mode = TEXT
                    emb = 0L
                    i = j
                }
                continue
            }

            if (mode == PHP) {
                emb = phpLexer.lex(line.substring(i), emb, if (sink != null) OffsetSink(sink, i) else null)
                val close = phpLexer.closeIndex
                if (close < 0) {
                    i = n
                } else {
                    emit(sink, i + close, i + close + 2, TokenType.TAG)
                    i += close + 2
                    mode = ret
                    emb = 0L
                }
                continue
            }

            i++
        }

        return mode.toLong() or (kind.toLong() shl 4) or (closing.toLong() shl 6) or
            (ret.toLong() shl 7) or (afterEq.toLong() shl 11) or (emb shl 16)
    }
}
