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

package ao.julogic.codestudio.lang.highlighter

import android.text.Editable
import android.text.Spannable
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.UpdateAppearance
import ao.julogic.codestudio.model.syntax.EditorTheme
import ao.julogic.codestudio.model.syntax.EditorThemes
import ao.julogic.codestudio.model.syntax.SyntaxContext
import ao.julogic.codestudio.model.syntax.SyntaxDocument
import ao.julogic.codestudio.model.syntax.SyntaxLanguages
import ao.julogic.codestudio.model.syntax.TokenSink
import ao.julogic.codestudio.model.syntax.TokenType

/** Span de cor reutilizável (a cor muda sem criar objectos novos a cada realce). */
class SyntaxSpan(@JvmField var color: Int) : CharacterStyle(), UpdateAppearance {
    override fun updateDrawState(tp: TextPaint) {
        tp.color = color
    }
}

/**
 * Realce de sintaxe incremental.
 *
 *  - O estado dos lexers por linha vive num [SyntaxDocument] e só é recalculado onde o texto mudou.
 *  - Só a zona visível (mais uma margem) leva spans, por isso não há limite de tamanho do ficheiro
 *    e o texto não fica carregado de milhares de spans.
 *  - Os spans são reaproveitados de uma pool.
 *
 * Fluxo: [setLanguageFor] ao abrir um ficheiro; [noteEdit] por CADA alteração de texto;
 * [highlight] (debounced) com o intervalo visível; [contextAt] para o autocompletar.
 */
class EditorHighlighter {
    companion object {
        private const val MARGIN_LINES = 40
        private const val MAX_WINDOW_CHARS = 120_000
    }

    private var document: SyntaxDocument? = null
    private var theme: EditorTheme = EditorThemes.DEFAULT
    private val pool = ArrayList<SyntaxSpan>()
    private var used = 0
    private var attachedTo: Editable? = null

    // Linhas que já têm cor. Enquanto a zona visível couber aqui, não há nada a refazer.
    private var coveredFirst = 0
    private var coveredLast = -1

    /** false para ficheiros sem lexer (texto simples). */
    val hasLexer: Boolean get() = document != null

    fun setLanguageFor(path: String) {
        coveredLast = -1
        val profile = SyntaxLanguages.forPath(path)
        document = if (profile == null) null else SyntaxDocument(profile.lexer, profile.lang)
    }

    fun setTheme(newTheme: EditorTheme) {
        theme = newTheme
        coveredLast = -1
    }

    fun noteEdit(start: Int, before: Int, count: Int) {
        coveredLast = -1
        document?.noteEdit(start, before, count)
    }

    /** Linguagem e região (código/comentário/string) no cursor; null se o ficheiro não tem lexer. */
    fun contextAt(text: CharSequence, offset: Int): SyntaxContext? =
        document?.contextAt(text.toString(), offset)

    fun clear(editable: Editable) {
        if (attachedTo === editable) {
            for (k in 0 until used) editable.removeSpan(pool[k])
        }
        used = 0
        coveredLast = -1
    }

    /** Aplica realce às linhas em volta de [fromOffset]..[toOffset] (a zona visível). */
    fun highlight(editable: Editable, fromOffset: Int, toOffset: Int) {
        if (attachedTo !== editable) {
            // Texto novo (setText cria outro Editable): os spans antigos já não existem lá.
            attachedTo = editable
            used = 0
            coveredLast = -1
        }
        val doc = document
        if (doc == null) {
            clear(editable)
            return
        }

        if (coveredLast >= 0 &&
            doc.lineOfOffset(fromOffset) >= coveredFirst && doc.lineOfOffset(toOffset) <= coveredLast
        ) return

        val text = editable.toString()
        doc.update(text)

        val visibleFirst = doc.lineOfOffset(fromOffset.coerceIn(0, text.length))
        val visibleLast = doc.lineOfOffset(toOffset.coerceIn(0, text.length))
        var first = maxOf(0, visibleFirst - MARGIN_LINES)
        var last = minOf(doc.lineCount - 1, visibleLast + MARGIN_LINES)
        while (last > first && doc.lineEnd(last, text.length) - doc.lineStart(first) > MAX_WINDOW_CHARS) {
            if (last > visibleLast) last-- else if (first < visibleFirst) first++ else break
        }

        var count = 0
        val currentTheme = theme
        doc.forEachToken(text, first, last, TokenSink { start, end, type ->
            if (type != TokenType.PLAIN && end > start) {
                val color = currentTheme.colorFor(type)
                val span = if (count < pool.size) pool[count] else SyntaxSpan(color).also { pool.add(it) }
                span.color = color
                editable.setSpan(span, start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                count++
            }
        })
        for (k in count until used) editable.removeSpan(pool[k])
        used = count
        coveredFirst = first
        coveredLast = last
    }
}
