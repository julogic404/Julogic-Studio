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

/**
 * Código PHP (sem o HTML à volta: isso é do [HtmlLexer]).
 * Estado: 0 código, 1 comentário de bloco, 2 string '...', 3 string "...".
 *
 * Quando encontra `?>` ao nível do código, pára e deixa o índice em [closeIndex] (-1 se não houve).
 * Por isso não deve ser partilhado entre threads.
 */
class PhpLexer : LineLexer {
    companion object {
        const val CODE = 0L
        const val BLOCK = 1L
        const val SQ = 2L
        const val DQ = 3L

        val KEYWORDS: Set<String> = (
            "abstract and array as break callable case catch class clone const continue declare default do echo " +
                "else elseif empty enddeclare endfor endforeach endif endswitch endwhile eval exit die extends " +
                "final finally fn for foreach function global goto if implements include include_once " +
                "instanceof insteadof interface isset list match namespace new or print private protected " +
                "public readonly require require_once return static switch throw trait try unset use var while " +
                "xor yield self parent"
            ).split(' ').toSet()
        private val CONSTANTS = setOf("true", "false", "null")
        val BUILTINS: Set<String> = (
            "strlen count array_map array_filter array_keys array_values array_merge array_push array_pop " +
                "array_slice array_search in_array implode explode trim ltrim rtrim str_replace substr strpos " +
                "strtolower strtoupper ucfirst sprintf printf number_format json_encode json_decode var_dump " +
                "print_r file_get_contents file_put_contents fopen fclose header session_start " +
                "htmlspecialchars date time strtotime preg_match preg_replace intval floatval is_array " +
                "is_string is_numeric is_null mysqli_connect password_hash password_verify"
            ).split(' ').toSet()
    }

    /** Índice (na linha dada ao último lex) de um `?>` ao nível do código, ou -1. */
    var closeIndex: Int = -1
        private set

    private fun scanQuoted(s: String, start: Int, q: Char): Int {
        var j = start
        val n = s.length
        while (j < n) {
            if (s[j] == '\\') { j += 2; continue }
            if (s[j] == q) return j + 1
            j++
        }
        return -1
    }

    override fun lex(line: String, state: Long, sink: TokenSink?): Long {
        closeIndex = -1
        val n = line.length
        var i = 0
        val mode = state and 3L
        if (mode == BLOCK) {
            val j = line.indexOf("*/")
            if (j < 0) { emit(sink, 0, n, TokenType.COMMENT); return BLOCK }
            emit(sink, 0, j + 2, TokenType.COMMENT)
            i = j + 2
        } else if (mode == SQ || mode == DQ) {
            val j = scanQuoted(line, 0, if (mode == SQ) '\'' else '"')
            if (j < 0) { emit(sink, 0, n, TokenType.STRING); return mode }
            emit(sink, 0, j, TokenType.STRING)
            i = j
        }

        var afterDecl = false
        var prevArrow = false
        while (i < n) {
            val c = line[i]
            if (c == ' ' || c == '\t' || c == '\r') { i++; continue }
            if (c == '?' && i + 1 < n && line[i + 1] == '>') { closeIndex = i; return CODE }
            if ((c == '#' && !(i + 1 < n && line[i + 1] == '[')) || (c == '/' && i + 1 < n && line[i + 1] == '/')) {
                val j = line.indexOf("?>", i)
                val end = if (j < 0) n else j
                emit(sink, i, end, TokenType.COMMENT)
                i = end
                continue
            }
            if (c == '/' && i + 1 < n && line[i + 1] == '*') {
                val j = line.indexOf("*/", i + 2)
                if (j < 0) { emit(sink, i, n, TokenType.COMMENT); return BLOCK }
                emit(sink, i, j + 2, TokenType.COMMENT)
                i = j + 2
                continue
            }
            if (c == '\'' || c == '"') {
                val j = scanQuoted(line, i + 1, c)
                if (j < 0) { emit(sink, i, n, TokenType.STRING); return if (c == '\'') SQ else DQ }
                emit(sink, i, j, TokenType.STRING)
                i = j; afterDecl = false; prevArrow = false
                continue
            }
            if (c == '$' && i + 1 < n && isIdentStart(line[i + 1])) {
                var j = i + 1
                while (j < n && isIdentPart(line[j])) j++
                emit(sink, i, j, TokenType.VARIABLE)
                i = j; prevArrow = false
                continue
            }
            if (isDigit(c) || (c == '.' && i + 1 < n && isDigit(line[i + 1]))) {
                val j = LexUtil.scanNumber(line, i, false)
                emit(sink, i, j, TokenType.NUMBER)
                i = j; afterDecl = false; prevArrow = false
                continue
            }
            if (isAlpha(c) || c == '_' || c.code > 127) {
                var j = i + 1
                while (j < n && (isAlpha(line[j]) || isDigit(line[j]) || line[j] == '_' || line[j].code > 127)) j++
                val w = line.substring(i, j)
                val lw = w.lowercase()
                val calls = nextNonSpace(line, j) == '('
                val type: TokenType = if (prevArrow) {
                    if (calls) TokenType.FUNCTION else TokenType.PLAIN
                } else if (afterDecl) {
                    TokenType.FUNCTION
                } else if (lw in KEYWORDS) {
                    TokenType.KEYWORD
                } else if (lw in CONSTANTS) {
                    TokenType.CONSTANT
                } else if (calls && lw in BUILTINS) {
                    TokenType.BUILTIN
                } else if (calls) {
                    TokenType.FUNCTION
                } else if (w.length > 1 && w.uppercase() == w && isAlpha(w[0])) {
                    TokenType.CONSTANT
                } else {
                    TokenType.PLAIN
                }
                afterDecl = !prevArrow && (lw == "function" || lw == "class" || lw == "interface" || lw == "trait")
                emit(sink, i, j, type)
                i = j; prevArrow = false
                continue
            }
            if (c == '-' && i + 1 < n && line[i + 1] == '>') {
                emit(sink, i, i + 2, TokenType.OPERATOR)
                i += 2; prevArrow = true
                continue
            }
            if (c in "(){}[];,") {
                emit(sink, i, i + 1, TokenType.PUNCTUATION)
                i++; prevArrow = false; afterDecl = false
                continue
            }
            if (c in "+-*/%=<>!&|^~?:.@\\") {
                emit(sink, i, i + 1, TokenType.OPERATOR)
                i++; prevArrow = false; afterDecl = false
                continue
            }
            i++
        }
        return CODE
    }
}
