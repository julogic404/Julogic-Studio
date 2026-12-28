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

/**
 * Cabeçalho HTTP `Range` (só `bytes=`). Necessário para `<video>`/`<audio>` poderem saltar para
 * qualquer ponto do ficheiro.
 *
 * Pedidos com várias faixas ou sintaxe inválida são ignorados (None), o que é permitido pelo
 * protocolo: o servidor responde com o ficheiro inteiro.
 */
sealed class ByteRange {
    /** Sem Range válido: servir o ficheiro inteiro (200). */
    object None : ByteRange()

    /** Faixa fora do ficheiro: responder 416. */
    object Unsatisfiable : ByteRange()

    /** Faixa válida [start, end], ambos inclusivos e dentro do ficheiro. */
    class Satisfiable(val start: Long, val end: Long) : ByteRange() {
        val length: Long get() = end - start + 1
    }

    companion object {
        fun parse(header: String?, totalLength: Long): ByteRange {
            if (header == null || totalLength <= 0) return None
            val h = header.trim()
            if (!h.startsWith("bytes=", ignoreCase = true)) return None
            val spec = h.substring(6).trim()
            if (spec.contains(',')) return None
            val dash = spec.indexOf('-')
            if (dash < 0) return None
            val first = spec.substring(0, dash).trim()
            val last = spec.substring(dash + 1).trim()

            if (first.isEmpty()) {
                // "bytes=-N": últimos N bytes
                if (last.isEmpty()) return None
                val n = last.toLongOrNull() ?: return None
                if (n <= 0) return Unsatisfiable
                return Satisfiable(maxOf(0L, totalLength - n), totalLength - 1)
            }

            val start = first.toLongOrNull() ?: return None
            if (start < 0) return None
            if (start >= totalLength) return Unsatisfiable
            if (last.isEmpty()) return Satisfiable(start, totalLength - 1)
            val requestedEnd = last.toLongOrNull() ?: return None
            if (requestedEnd < start) return None
            return Satisfiable(start, minOf(requestedEnd, totalLength - 1))
        }
    }
}
