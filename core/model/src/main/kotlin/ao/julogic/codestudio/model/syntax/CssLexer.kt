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
import ao.julogic.codestudio.model.syntax.LexUtil.isHex

/**
 * CSS com blocos aninhados (@media, @supports, @keyframes, ...).
 *
 * Estado (bits): 1 comentário aberto | 2 a meio do valor duma declaração | 4 próximo '{' abre
 * lista de regras | 8 dentro do prelúdio dum @-rule | 3 bits de profundidade (<<4) | 7 bits que
 * dizem, por nível, se o bloco é uma lista de regras (<<7) ou um bloco de declarações.
 */
class CssLexer : LineLexer {
    companion object {
        const val FLAG_COMMENT = 1L
        private const val FLAG_VALUE = 2L
        private const val FLAG_PENDING = 4L
        private const val FLAG_PRELUDE = 8L
        private const val DEPTH_SHIFT = 4
        private const val MASK_SHIFT = 7

        private val LIST_AT_RULES = (
            "media supports layer container document keyframes -webkit-keyframes -moz-keyframes scope starting-style"
            ).split(' ').toSet()
    }

    private fun isIdentChar(c: Char): Boolean = isAlpha(c) || isDigit(c) || c == '-' || c == '_' || c.code > 127

    private fun pack(comment: Boolean, inValue: Boolean, pending: Boolean, prelude: Boolean, depth: Int, mask: Int): Long {
        var s = 0L
        if (comment) s = s or FLAG_COMMENT
        if (inValue) s = s or FLAG_VALUE
        if (pending) s = s or FLAG_PENDING
        if (prelude) s = s or FLAG_PRELUDE
        s = s or (depth.toLong() shl DEPTH_SHIFT)
        s = s or (mask.toLong() shl MASK_SHIFT)
        return s
    }

    override fun lex(line: String, state: Long, sink: TokenSink?): Long {
        val n = line.length
        var i = 0
        var comment = (state and FLAG_COMMENT) != 0L
        var inValue = (state and FLAG_VALUE) != 0L
        var pending = (state and FLAG_PENDING) != 0L
        var prelude = (state and FLAG_PRELUDE) != 0L
        var depth = ((state shr DEPTH_SHIFT) and 7L).toInt()
        var mask = ((state shr MASK_SHIFT) and 127L).toInt()

        if (comment) {
            val j = line.indexOf("*/")
            if (j < 0) {
                emit(sink, 0, n, TokenType.COMMENT)
                return pack(true, inValue, pending, prelude, depth, mask)
            }
            emit(sink, 0, j + 2, TokenType.COMMENT)
            i = j + 2
            comment = false
        }

        var inAttr = false
        while (i < n) {
            val c = line[i]
            if (c == ' ' || c == '\t' || c == '\r') { i++; continue }
            if (c == '/' && i + 1 < n && line[i + 1] == '*') {
                val j = line.indexOf("*/", i + 2)
                if (j < 0) {
                    emit(sink, i, n, TokenType.COMMENT)
                    return pack(true, inValue, pending, prelude, depth, mask)
                }
                emit(sink, i, j + 2, TokenType.COMMENT)
                i = j + 2
                continue
            }
            if (c == '"' || c == '\'') {
                var j = i + 1
                while (j < n) {
                    if (line[j] == '\\') { j += 2; continue }
                    if (line[j] == c) { j++; break }
                    j++
                }
                if (j > n) j = n
                emit(sink, i, j, TokenType.STRING)
                i = j
                continue
            }
            if (c == '{') {
                emit(sink, i, i + 1, TokenType.PUNCTUATION)
                i++
                depth = minOf(depth + 1, 7)
                mask = if (pending) mask or (1 shl (depth - 1)) else mask and (1 shl (depth - 1)).inv()
                pending = false; prelude = false; inValue = false
                continue
            }
            if (c == '}') {
                emit(sink, i, i + 1, TokenType.PUNCTUATION)
                i++
                if (depth > 0) {
                    mask = mask and (1 shl (depth - 1)).inv()
                    depth--
                }
                pending = false; prelude = false; inValue = false
                continue
            }
            if (c == ';') {
                emit(sink, i, i + 1, TokenType.PUNCTUATION)
                i++
                pending = false; prelude = false; inValue = false
                continue
            }
            if (c == '@') {
                var j = i + 1
                while (j < n && isIdentChar(line[j])) j++
                emit(sink, i, j, TokenType.AT_RULE)
                val name = line.substring(i + 1, j).lowercase()
                prelude = true
                if (name in LIST_AT_RULES) pending = true
                i = j
                continue
            }

            val decl = depth > 0 && ((mask shr (depth - 1)) and 1) == 0
            if (decl && !prelude && !inValue) {
                if (isIdentChar(c)) {
                    var j = i
                    while (j < n && isIdentChar(line[j])) j++
                    emit(sink, i, j, TokenType.PROPERTY)
                    i = j
                    continue
                }
                if (c == ':') {
                    emit(sink, i, i + 1, TokenType.PUNCTUATION)
                    inValue = true
                    i++
                    continue
                }
                emit(sink, i, i + 1, TokenType.PUNCTUATION)
                i++
                continue
            }

            if ((decl && inValue) || prelude) {
                if (c == '#' && !prelude) {
                    var j = i + 1
                    while (j < n && isHex(line[j])) j++
                    if (j - i in 4..9) {
                        emit(sink, i, j, TokenType.COLOR)
                        i = j
                        continue
                    }
                }
                val startsNumber = isDigit(c) ||
                    (c == '.' && i + 1 < n && isDigit(line[i + 1])) ||
                    ((c == '+' || c == '-') && i + 1 < n &&
                        (isDigit(line[i + 1]) || (line[i + 1] == '.' && i + 2 < n && isDigit(line[i + 2]))))
                if (startsNumber) {
                    var j = i + 1
                    while (j < n && (isDigit(line[j]) || line[j] == '.')) j++
                    emit(sink, i, j, TokenType.NUMBER)
                    var k = j
                    while (k < n && (isAlpha(line[k]) || line[k] == '%')) k++
                    emit(sink, j, k, TokenType.UNIT)
                    i = k
                    continue
                }
                if (c == '!') {
                    var j = i + 1
                    while (j < n && isAlpha(line[j])) j++
                    emit(sink, i, j, TokenType.KEYWORD)
                    i = j
                    continue
                }
                if (isIdentChar(c)) {
                    var j = i
                    while (j < n && isIdentChar(line[j])) j++
                    emit(sink, i, j, if (j < n && line[j] == '(') TokenType.FUNCTION else TokenType.VALUE)
                    i = j
                    continue
                }
                emit(sink, i, i + 1, TokenType.PUNCTUATION)
                i++
                continue
            }

            // Contexto de selector
            if (c == '.' || c == '#') {
                var j = i + 1
                while (j < n && isIdentChar(line[j])) j++
                if (j > i + 1) {
                    emit(sink, i, j, TokenType.SELECTOR)
                    i = j
                } else {
                    emit(sink, i, i + 1, TokenType.PUNCTUATION)
                    i++
                }
                continue
            }
            if (c == ':') {
                var j = i
                while (j < n && line[j] == ':') j++
                var k = j
                while (k < n && isIdentChar(line[k])) k++
                emit(sink, i, k, TokenType.KEYWORD)
                i = if (k > i) k else i + 1
                continue
            }
            if (c == '[') { emit(sink, i, i + 1, TokenType.PUNCTUATION); inAttr = true; i++; continue }
            if (c == ']') { emit(sink, i, i + 1, TokenType.PUNCTUATION); inAttr = false; i++; continue }
            if (c in ">+~,*=|^\$") { emit(sink, i, i + 1, TokenType.OPERATOR); i++; continue }
            if (isIdentChar(c)) {
                var j = i
                while (j < n && isIdentChar(line[j])) j++
                if (isDigit(c)) {
                    emit(sink, i, j, TokenType.NUMBER)
                    if (j < n && line[j] == '%') {
                        emit(sink, j, j + 1, TokenType.UNIT)
                        j++
                    }
                    i = j
                    continue
                }
                emit(sink, i, j, if (inAttr) TokenType.ATTR_NAME else TokenType.TAG)
                i = j
                continue
            }
            emit(sink, i, i + 1, TokenType.PUNCTUATION)
            i++
        }
        return pack(comment, inValue, pending, prelude, depth, mask)
    }
}
