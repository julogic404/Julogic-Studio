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
