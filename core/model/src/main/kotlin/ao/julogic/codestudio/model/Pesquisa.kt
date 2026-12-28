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

/** Pesquisa e substituição de texto literal (sem expressões regulares). */
object Pesquisa {

    data class Opcoes(val maiusculas: Boolean = false, val palavraInteira: Boolean = false)

    /** Uma ocorrência: [inicio, fim) no texto, linha (desde 1) e um excerto da linha. */
    data class Ocorrencia(
        val inicio: Int,
        val fim: Int,
        val linha: Int,
        val excerto: String,
        val marcaInicio: Int,
        val marcaFim: Int
    )

    private const val ANTES = 30
    private const val DEPOIS = 60

    private fun faz(c: Char) = c.isLetterOrDigit() || c == '_'

    private fun posicoes(texto: String, procurado: String, o: Opcoes, limite: Int): List<Int> {
        if (procurado.isEmpty()) return emptyList()
        val achadas = ArrayList<Int>()
        var de = 0
        while (achadas.size < limite) {
            val i = texto.indexOf(procurado, de, ignoreCase = !o.maiusculas)
            if (i < 0) break
            val fim = i + procurado.length
            val inteira = !o.palavraInteira ||
                ((i == 0 || !faz(texto[i - 1])) && (fim == texto.length || !faz(texto[fim])))
            if (inteira) {
                achadas.add(i)
                de = fim // sem ocorrências sobrepostas
            } else {
                de = i + 1
            }
        }
        return achadas
    }

    fun procurar(texto: String, procurado: String, o: Opcoes = Opcoes(), limite: Int = 500): List<Ocorrencia> {
        var linha = 1
        var vistoAte = 0
        return posicoes(texto, procurado, o, limite).map { i ->
            while (vistoAte < i) {
                if (texto[vistoAte] == '\n') linha++
                vistoAte++
            }
            val inicioLinha = texto.lastIndexOf('\n', i - 1).let { if (i == 0) 0 else it + 1 }
            val fimLinha = texto.indexOf('\n', i).let { if (it < 0) texto.length else it }
            // Linhas enormes (ficheiros minificados): só o que rodeia a ocorrência
            var a = maxOf(inicioLinha, i - ANTES)
            while (a < i && texto[a].isWhitespace()) a++
            val b = minOf(fimLinha, i + procurado.length + DEPOIS).coerceAtLeast(a)
            val excerto = texto.substring(a, b).replace('\n', ' ').trimEnd()
            val marca = (i - a).coerceIn(0, excerto.length)
            Ocorrencia(i, i + procurado.length, linha, excerto, marca, (marca + procurado.length).coerceAtMost(excerto.length))
        }
    }

    /** O texto com todas as ocorrências trocadas, e quantas foram. */
    fun substituirTudo(texto: String, procurado: String, novo: String, o: Opcoes = Opcoes()): Pair<String, Int> {
        val onde = posicoes(texto, procurado, o, Int.MAX_VALUE)
        if (onde.isEmpty()) return texto to 0
        val saida = StringBuilder(texto.length)
        var de = 0
        for (i in onde) {
            saida.append(texto, de, i).append(novo)
            de = i + procurado.length
        }
        saida.append(texto, de, texto.length)
        return saida.toString() to onde.size
    }
}
