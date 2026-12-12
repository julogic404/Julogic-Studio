package ao.julogic.codestudio.terminal.ui

import android.os.Build

/**
 * A biblioteca do terminal (Termux) exige Android 7.0 (API 24). A app suporta API 21+, por isso
 * o terminal só pode ser oferecido (cartão, separador, abrir sessões) quando [disponivel].
 */
object TerminalSuporte {
    const val API_MINIMA = 24
    val disponivel: Boolean get() = Build.VERSION.SDK_INT >= API_MINIMA
}
