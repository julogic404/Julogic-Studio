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
import ao.julogic.codestudio.model.syntax.LexUtil.isIdentPart
import ao.julogic.codestudio.model.syntax.LexUtil.isIdentStart
import ao.julogic.codestudio.model.syntax.LexUtil.nextNonSpace

/** JavaScript (também serve TypeScript/JSX de forma aproximada). Estado: 0 normal, 1 comentário de bloco, 2 template. */
class JsLexer : LineLexer {
    companion object {
        const val NORMAL = 0L
        const val BLOCK = 1L
        const val TEMPLATE = 2L

        private val KEYWORDS = (
            "var let const function return if else for while do switch case break continue new this super " +
                "class extends import export from default try catch finally throw async await yield of in " +
                "typeof instanceof void delete static get set with debugger interface type enum implements " +
                "private public protected readonly as is keyof namespace declare abstract"
            ).split(' ').toSet()
        private val REGEX_BEFORE = "return typeof instanceof in of new delete void throw case do else yield await".split(' ').toSet()
        private val CONSTANTS = "true false null undefined NaN Infinity".split(' ').toSet()
        private val BUILTINS = (
            "console document window Array Object String Number Boolean Math Date JSON Promise Map Set WeakMap " +
                "WeakSet Symbol parseInt parseFloat isNaN isFinite setTimeout setInterval clearTimeout " +
                "clearInterval requestAnimationFrame alert fetch Error TypeError RegExp localStorage " +
                "sessionStorage navigator location history URL FormData Intl Reflect Proxy"
            ).split(' ').toSet()
        private const val OPS = "+-*/%=<>!&|^~?:"
    }

    private fun scanString(s: String, i: Int): Int {
        val q = s[i]
        var j = i + 1
        val n = s.length
        while (j < n) {
            val c = s[j]
            if (c == '\\') { j += 2; continue }
            if (c == q) return j + 1
            j++
        }
        return n
    }

    /** Fim do template (depois do '`') ou -1 se continua na linha seguinte. */
    private fun scanTemplate(s: String, start: Int): Int {
        var j = start
        val n = s.length
        while (j < n) {
            val c = s[j]
            if (c == '\\') { j += 2; continue }
            if (c == '`') return j + 1
            j++
        }
        return -1
    }

    /** Fim de um literal regex que começa em [i], ou -1 se não for um. */
    private fun scanRegex(s: String, i: Int): Int {
        val n = s.length
        var j = i + 1
        var inClass = false
        if (j >= n) return -1
        while (j < n) {
            val c = s[j]
            if (c == '\\') { j += 2; continue }
            if (c == '[') {
                inClass = true
            } else if (c == ']') {
                inClass = false
            } else if (c == '/' && !inClass) {
                j++
                while (j < n && isAlpha(s[j])) j++
                return j
            }
            j++
        }
        return -1
    }

    override fun lex(line: String, state: Long, sink: TokenSink?): Long {
        val n = line.length
        var i = 0
        val mode = (state and 3L)
        if (mode == BLOCK) {
            val j = line.indexOf("*/")
            if (j < 0) { emit(sink, 0, n, TokenType.COMMENT); return BLOCK }
            emit(sink, 0, j + 2, TokenType.COMMENT)
            i = j + 2
        } else if (mode == TEMPLATE) {
            val j = scanTemplate(line, 0)
            if (j < 0) { emit(sink, 0, n, TokenType.STRING); return TEMPLATE }
            emit(sink, 0, j, TokenType.STRING)
            i = j
        }

        var regexOk = true
        var prevDot = false
        var afterDecl = false
        while (i < n) {
            val c = line[i]
            if (c == ' ' || c == '\t' || c == '\r') { i++; continue }
            if (c == '/' && i + 1 < n && line[i + 1] == '/') { emit(sink, i, n, TokenType.COMMENT); return NORMAL }
            if (c == '/' && i + 1 < n && line[i + 1] == '*') {
                val j = line.indexOf("*/", i + 2)
                if (j < 0) { emit(sink, i, n, TokenType.COMMENT); return BLOCK }
                emit(sink, i, j + 2, TokenType.COMMENT)
                i = j + 2
                continue
            }
            if (c == '"' || c == '\'') {
                val j = scanString(line, i)
                emit(sink, i, j, TokenType.STRING)
                i = j; regexOk = false; prevDot = false; afterDecl = false
                continue
            }
            if (c == '`') {
                val j = scanTemplate(line, i + 1)
                if (j < 0) { emit(sink, i, n, TokenType.STRING); return TEMPLATE }
                emit(sink, i, j, TokenType.STRING)
                i = j; regexOk = false; prevDot = false; afterDecl = false
                continue
            }
            if (c == '/' && regexOk) {
                val j = scanRegex(line, i)
                if (j > 0) {
                    emit(sink, i, j, TokenType.REGEX)
                    i = j; regexOk = false; prevDot = false
                    continue
                }
            }
            if (isDigit(c) || (c == '.' && i + 1 < n && isDigit(line[i + 1]))) {
                val j = LexUtil.scanNumber(line, i, true)
                emit(sink, i, j, TokenType.NUMBER)
                i = j; regexOk = false; prevDot = false; afterDecl = false
                continue
            }
            if (isIdentStart(c) || (c == '#' && i + 1 < n && isIdentStart(line[i + 1]))) {
                var j = i + 1
                while (j < n && isIdentPart(line[j])) j++
                val word = line.substring(i, j)
                val calls = nextNonSpace(line, j) == '('
                val type: TokenType
                if (prevDot) {
                    type = if (calls) TokenType.FUNCTION else TokenType.PLAIN
                    regexOk = false; afterDecl = false
                } else if (afterDecl) {
                    type = TokenType.FUNCTION
                    regexOk = false; afterDecl = false
                } else if (word in KEYWORDS) {
                    type = TokenType.KEYWORD
                    regexOk = word in REGEX_BEFORE
                    afterDecl = word == "function" || word == "class"
                } else if (word in CONSTANTS) {
                    type = TokenType.CONSTANT
                    regexOk = false; afterDecl = false
                } else if (word in BUILTINS) {
                    type = TokenType.BUILTIN
                    regexOk = false; afterDecl = false
                } else if (calls) {
                    type = TokenType.FUNCTION
                    regexOk = false; afterDecl = false
                } else {
                    type = TokenType.PLAIN
                    regexOk = false; afterDecl = false
                }
                emit(sink, i, j, type)
                i = j; prevDot = false
                continue
            }
            if (c in "(){}[];,.") {
                emit(sink, i, i + 1, TokenType.PUNCTUATION)
                i++
                regexOk = c in "(,;{["
                prevDot = c == '.'
                afterDecl = false
                continue
            }
            if (c in OPS) {
                var j = i + 1
                while (j < n && line[j] in OPS && !(line[j] == '/' && j + 1 < n && (line[j + 1] == '/' || line[j + 1] == '*'))) j++
                emit(sink, i, j, TokenType.OPERATOR)
                i = j; regexOk = true; prevDot = false; afterDecl = false
                continue
            }
            i++; regexOk = false; prevDot = false
        }
        return NORMAL
    }
}
