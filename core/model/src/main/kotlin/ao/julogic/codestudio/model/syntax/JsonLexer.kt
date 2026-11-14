package ao.julogic.codestudio.model.syntax

import ao.julogic.codestudio.model.syntax.LexUtil.emit
import ao.julogic.codestudio.model.syntax.LexUtil.isAlpha
import ao.julogic.codestudio.model.syntax.LexUtil.isDigit
import ao.julogic.codestudio.model.syntax.LexUtil.nextNonSpace

/** JSON (aceita comentários // por conveniência). Sem estado entre linhas. */
class JsonLexer : LineLexer {
    override fun lex(line: String, state: Long, sink: TokenSink?): Long {
        val n = line.length
        var i = 0
        while (i < n) {
            val c = line[i]
            if (c == ' ' || c == '\t' || c == '\r') { i++; continue }
            if (c == '/' && i + 1 < n && line[i + 1] == '/') { emit(sink, i, n, TokenType.COMMENT); return 0L }
            if (c == '"') {
                var j = i + 1
                while (j < n) {
                    if (line[j] == '\\') { j += 2; continue }
                    if (line[j] == '"') { j++; break }
                    j++
                }
                if (j > n) j = n
                emit(sink, i, j, if (nextNonSpace(line, j) == ':') TokenType.KEY else TokenType.STRING)
                i = j
                continue
            }
            if (isDigit(c) || (c == '-' && i + 1 < n && isDigit(line[i + 1]))) {
                val j = LexUtil.scanNumber(line, if (c == '-') i + 1 else i, false)
                emit(sink, i, j, TokenType.NUMBER)
                i = j
                continue
            }
            if (isAlpha(c)) {
                var j = i + 1
                while (j < n && isAlpha(line[j])) j++
                val w = line.substring(i, j)
                emit(sink, i, j, if (w == "true" || w == "false" || w == "null") TokenType.CONSTANT else TokenType.PLAIN)
                i = j
                continue
            }
            if (c in "{}[],:") emit(sink, i, i + 1, TokenType.PUNCTUATION)
            i++
        }
        return 0L
    }
}
