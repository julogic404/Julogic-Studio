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

package ao.julogic.codestudio.view

import android.graphics.Canvas
import android.graphics.Paint
import android.text.style.LineHeightSpan
import android.text.style.ReplacementSpan
import android.text.style.UpdateLayout
import android.widget.TextView

/**
 * Esconde o texto de uma linha recolhida: largura 0 e não desenha nada.
 * (Um por linha, sem incluir o '\n', para o layout continuar a tratar cada linha como parágrafo.)
 */
internal class FoldHiddenTextSpan : ReplacementSpan() {
    override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int = 0

    override fun draw(
        canvas: Canvas, text: CharSequence?, start: Int, end: Int,
        x: Float, top: Int, y: Int, bottom: Int, paint: Paint
    ) {
        // propositadamente vazio
    }
}

/**
 * Dá altura 0 às linhas recolhidas. Cobre as linhas escondidas inteiras (de início de linha ao início
 * da linha a seguir), por isso respeita os limites de parágrafo.
 *
 * O `lineSpacingExtra` do editor soma-se a CADA linha depois de este span corrigir as métricas;
 * para a altura final ser mesmo 0 compensa-se com um `descent` negativo do mesmo valor.
 * [UpdateLayout] faz o layout recalcular quando o span é adicionado/removido.
 */
internal class FoldHeightSpan(private val editor: TextView) : LineHeightSpan, UpdateLayout {
    override fun chooseHeight(
        text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt
    ) {
        // Na última linha do texto o Android pode não somar o espaçamento extra
        val extra = if (end >= text.length) 0 else (editor.lineSpacingExtra + 0.5f).toInt()
        fm.ascent = 0
        fm.top = 0
        fm.descent = -extra
        fm.bottom = -extra
    }
}
