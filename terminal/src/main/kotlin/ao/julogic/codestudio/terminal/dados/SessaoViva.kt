package ao.julogic.codestudio.terminal.dados

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import java.io.File

/**
 * Sessão de terminal **real** (pseudo-terminal) que sobrevive ao fecho do ecrã.
 * O ecrã ([ao.julogic.codestudio.terminal.ui.FragmentTerminal]) liga-se e desliga-se
 * a ela; o histórico (scrollback) e o processo ficam aqui.
 */
class SessaoViva(
    val chave: String,
    val home: File,
    ambiente: Map<String, String>,
    private val ctx: Context,
    private val aoTerminar: (SessaoViva) -> Unit,
) : TerminalSessionClient {

    val sessao: TerminalSession

    /** View atualmente ligada (null com o ecrã fechado). */
    var vista: TerminalView? = null

    /** Comandos da app enviados pelo shell via título (ex.: `executar`). */
    var aoComando: ((String) -> Unit)? = null

    /** Chamado quando o processo do shell termina. */
    var aoFim: (() -> Unit)? = null

    @Volatile var pidShell: Int = -1
        private set

    init {
        val env = ambiente.map { "${it.key}=${it.value}" }.toTypedArray()
        // argv[0] = "sh": shell interativo ligado a um PTY.
        sessao = TerminalSession("/system/bin/sh", home.absolutePath, arrayOf("sh"), env, TRANSCRICAO, this)
    }

    /** Termina o processo (Ctrl+D, “Sair” da notificação, etc.). */
    fun encerrar() {
        vista = null
        aoComando = null
        aoFim = null
        sessao.finishIfRunning()
    }

    // ----------------------------------------------------------------- TerminalSessionClient

    override fun onTextChanged(changedSession: TerminalSession) { vista?.onScreenUpdated() }

    override fun onTitleChanged(changedSession: TerminalSession) {
        val titulo = changedSession.title ?: return
        if (titulo.startsWith("julogic:")) aoComando?.invoke(titulo.removePrefix("julogic:"))
    }

    override fun onSessionFinished(finishedSession: TerminalSession) {
        aoFim?.invoke()
        aoTerminar(this)
    }

    override fun onCopyTextToClipboard(session: TerminalSession, text: String?) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("terminal", text ?: ""))
    }

    override fun onPasteTextFromClipboard(session: TerminalSession?) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val texto = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
        if (!texto.isNullOrEmpty()) (session ?: sessao).emulator?.paste(texto)
    }

    override fun onBell(session: TerminalSession) {}
    override fun onColorsChanged(session: TerminalSession) { vista?.onScreenUpdated() }
    override fun onTerminalCursorStateChange(state: Boolean) {}
    override fun getTerminalCursorStyle(): Int? = null

    override fun logError(tag: String?, message: String?) { Log.e(tag ?: TAG, message ?: "") }
    override fun logWarn(tag: String?, message: String?) { Log.w(tag ?: TAG, message ?: "") }
    override fun logInfo(tag: String?, message: String?) { Log.i(tag ?: TAG, message ?: "") }
    override fun logDebug(tag: String?, message: String?) { Log.d(tag ?: TAG, message ?: "") }
    override fun logVerbose(tag: String?, message: String?) { Log.v(tag ?: TAG, message ?: "") }
    override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) {
        Log.e(tag ?: TAG, message ?: "", e)
    }
    override fun logStackTrace(tag: String?, e: Exception?) { Log.e(tag ?: TAG, "erro", e) }

    private companion object {
        const val TAG = "SessaoViva"
        const val TRANSCRICAO = 3000 // linhas de histórico (scrollback)
    }
}
