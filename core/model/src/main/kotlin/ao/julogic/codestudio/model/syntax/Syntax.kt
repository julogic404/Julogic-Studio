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

enum class TokenType {
    PLAIN, COMMENT, STRING, NUMBER, KEYWORD, CONSTANT, BUILTIN, FUNCTION, VARIABLE, OPERATOR,
    PUNCTUATION, TAG, ATTR_NAME, ATTR_VALUE, ENTITY, DOCTYPE, SELECTOR, PROPERTY, VALUE, UNIT,
    COLOR, AT_RULE, REGEX, KEY
}

/** Recebe tokens de uma linha; [start]/[end] são offsets dentro da linha (end exclusivo). */
fun interface TokenSink {
    fun token(start: Int, end: Int, type: TokenType)
}

/**
 * Lexer de UMA linha (sem o '\n'). O estado é um Long que resume tudo o que atravessa linhas
 * (comentário de bloco aberto, template literal, profundidade de chaves, modo HTML, ...).
 * Devolve o estado no fim da linha. Com [sink] nulo só calcula o estado (mais rápido).
 */
interface LineLexer {
    fun lex(line: String, state: Long, sink: TokenSink?): Long
}

/** Desloca os offsets de um lexer embutido (ex.: JS dentro de <script>) para a linha toda. */
internal class OffsetSink(private val sink: TokenSink, private val base: Int) : TokenSink {
    override fun token(start: Int, end: Int, type: TokenType) = sink.token(start + base, end + base, type)
}

internal object LexUtil {
    fun isDigit(c: Char): Boolean = c in '0'..'9'
    fun isAlpha(c: Char): Boolean = (c in 'a'..'z') || (c in 'A'..'Z')
    fun isIdentStart(c: Char): Boolean = isAlpha(c) || c == '_' || c == '$' || c.code > 127
    fun isIdentPart(c: Char): Boolean = isIdentStart(c) || isDigit(c)
    fun isHex(c: Char): Boolean = isDigit(c) || (c in 'a'..'f') || (c in 'A'..'F')

    fun emit(sink: TokenSink?, start: Int, end: Int, type: TokenType) {
        if (sink != null && end > start) sink.token(start, end, type)
    }

    /** Primeiro carácter não-espaço a partir de [from], ou '\u0000' se não houver. */
    fun nextNonSpace(s: String, from: Int): Char {
        var i = from
        while (i < s.length && (s[i] == ' ' || s[i] == '\t')) i++
        return if (i < s.length) s[i] else '\u0000'
    }

    /** Fim de um número que começa em [start] (hex/bin/octal, decimais, expoente, BigInt `n`). */
    fun scanNumber(s: String, start: Int, allowBigInt: Boolean): Int {
        val n = s.length
        var j = start
        if (s[j] == '0' && j + 1 < n && (s[j + 1] in "xXbBoO")) {
            j += 2
            while (j < n && (s[j].isLetterOrDigit() || s[j] == '_')) j++
            return j
        }
        while (j < n && (isDigit(s[j]) || s[j] == '_')) j++
        if (j < n && s[j] == '.') {
            j++
            while (j < n && (isDigit(s[j]) || s[j] == '_')) j++
        }
        if (j < n && (s[j] == 'e' || s[j] == 'E')) {
            var k = j + 1
            if (k < n && (s[k] == '+' || s[k] == '-')) k++
            if (k < n && isDigit(s[k])) {
                j = k
                while (j < n && isDigit(s[j])) j++
            }
        }
        if (allowBigInt && j < n && s[j] == 'n') j++
        return j
    }
}
