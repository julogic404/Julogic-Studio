package ao.julogic.codestudio.terminal.ui

import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import ao.julogic.codestudio.terminal.R
import ao.julogic.codestudio.terminal.dados.GestorSessoes
import ao.julogic.codestudio.terminal.dados.SessaoViva
import ao.julogic.codestudio.terminal.databinding.FragmentTerminalBinding
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalViewClient
import java.io.File

/**
 * Terminal com **pseudo-terminal real** (emulador xterm do Termux): banner “julogic404”,
 * prompt `~ $`, cores, Ctrl+C real e barra de teclas extra (ESC, /, —, HOME, ↑, END, PGUP /
 * ⇥, CTRL, ALT, ←, ↓, →, PGDN).
 *
 * Preenche o espaço que o anfitrião lhe dá (ecrã inteiro ou separador do editor). A sessão
 * (processo + histórico) sobrevive ao fecho do ecrã: ver [GestorSessoes].
 * O anfitrião (o fragmento pai) pode implementar [AnfitriaoTerminal] para ser avisado.
 */
class FragmentTerminal : Fragment() {

    private var _binding: FragmentTerminalBinding? = null
    private val binding get() = _binding ?: error("Vista do terminal indisponível.")

    private var viva: SessaoViva? = null

    private var ctrlAtivo = false
    private var altAtivo = false
    private val teclasModificadoras = mutableMapOf<String, TextView>()
    private var tamanhoTextoSp = 14f

    // ------------------------------------------------------------------ ciclo de vida

    override fun onCreateView(inf: LayoutInflater, mae: ViewGroup?, s: Bundle?): View {
        _binding = FragmentTerminalBinding.inflate(inf, mae, false)
        return binding.root
    }

    override fun onViewCreated(v: View, s: Bundle?) {
        val ctx = requireContext()
        val args = requireArguments()
        val chave = args.getString(ARG_CHAVE) ?: "global"
        val home = File(args.getString(ARG_HOME) ?: ctx.filesDir.absolutePath)
        val comBanner = args.getBoolean(ARG_BANNER, false)
        val projetos = args.getString(ARG_PROJETOS)?.let { File(it) }

        construirTeclas()

        // Sessão já existente: o histórico e o processo continuam desde onde estavam.
        val sessao = GestorSessoes.obter(chave)
            ?: GestorSessoes.criar(ctx, chave, home, comBanner, projetos)
        ligar(sessao)
    }

    /** Liga o ecrã à sessão: o histórico e o processo continuam desde onde estavam. */
    private fun ligar(sessao: SessaoViva) {
        viva = sessao
        val vista = binding.vistaTerminal
        vista.setTerminalViewClient(clienteVista)
        // O gesto que começa no terminal rola o histórico do terminal: nunca arrasta o painel.
        vista.setOnTouchListener { v, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) v.parent?.requestDisallowInterceptTouchEvent(true)
            false
        }
        vista.setTextSize(pxDeSp(tamanhoTextoSp))
        vista.setTypeface(Typeface.MONOSPACE)
        sessao.vista = vista
        sessao.aoComando = { cmd -> executarComandoApp(cmd) }
        sessao.aoFim = { if (isAdded) anfitriao()?.terminalTerminou() }
        vista.attachSession(sessao.sessao)
        vista.postDelayed({ focarTerminal() }, 250)
    }

    override fun onDestroyView() {
        // Só desliga o ecrã: a sessão continua viva em segundo plano.
        viva?.let { s ->
            s.vista = null
            s.aoComando = null
            s.aoFim = null
        }
        viva = null
        super.onDestroyView()
        _binding = null
    }

    // ------------------------------------------------------------------ helpers

    private fun anfitriao(): AnfitriaoTerminal? = parentFragment as? AnfitriaoTerminal

    private fun pxDeSp(sp: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics).toInt()

    private fun cor(res: Int) = ContextCompat.getColor(requireContext(), res)

    private fun focarTerminal() {
        val b = _binding ?: return
        b.vistaTerminal.requestFocus()
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(b.vistaTerminal, InputMethodManager.SHOW_IMPLICIT)
    }

    /** Comandos enviados pelo shell via título do terminal (ex.: `executar`) → anfitrião. */
    private fun executarComandoApp(cmd: String) {
        anfitriao()?.terminalComando(cmd)
    }

    // ------------------------------------------------------------------ cliente da view

    private val clienteVista = object : TerminalViewClient {
        override fun onScale(scale: Float): Float {
            if (scale < 0.9f || scale > 1.1f) {
                tamanhoTextoSp = (tamanhoTextoSp + if (scale > 1f) 1f else -1f).coerceIn(8f, 30f)
                _binding?.vistaTerminal?.setTextSize(pxDeSp(tamanhoTextoSp))
                return 1.0f
            }
            return scale
        }

        override fun onSingleTapUp(e: MotionEvent?) { focarTerminal() }
        override fun shouldBackButtonBeMappedToEscape(): Boolean = false
        override fun shouldEnforceCharBasedInput(): Boolean = true
        override fun shouldUseCtrlSpaceWorkaround(): Boolean = false
        override fun isTerminalViewSelected(): Boolean = true
        override fun copyModeChanged(copyMode: Boolean) {}
        override fun onKeyDown(keyCode: Int, e: KeyEvent?, session: TerminalSession?): Boolean = false
        override fun onKeyUp(keyCode: Int, e: KeyEvent?): Boolean = false
        override fun onLongPress(event: MotionEvent?): Boolean = false

        // CTRL / ALT da barra de teclas: valem para a próxima tecla e desligam-se.
        override fun readControlKey(): Boolean = consumir(CTRL)
        override fun readAltKey(): Boolean = consumir(ALT)
        override fun readShiftKey(): Boolean = false
        override fun readFnKey(): Boolean = false
        override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession?): Boolean = false
        override fun onEmulatorSet() {}

        override fun logError(tag: String?, message: String?) { Log.e(tag ?: TAG, message ?: "") }
        override fun logWarn(tag: String?, message: String?) { Log.w(tag ?: TAG, message ?: "") }
        override fun logInfo(tag: String?, message: String?) { Log.i(tag ?: TAG, message ?: "") }
        override fun logDebug(tag: String?, message: String?) { Log.d(tag ?: TAG, message ?: "") }
        override fun logVerbose(tag: String?, message: String?) { Log.v(tag ?: TAG, message ?: "") }
        override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) {
            Log.e(tag ?: TAG, message ?: "", e)
        }
        override fun logStackTrace(tag: String?, e: Exception?) { Log.e(tag ?: TAG, "erro", e) }
    }

    private fun consumir(nome: String): Boolean {
        val ativo = if (nome == CTRL) ctrlAtivo else altAtivo
        if (ativo) definirModificador(nome, false)
        return ativo
    }

    // ------------------------------------------------------------------ teclas extra

    private class Tecla(val rotulo: String, val modificador: Boolean = false, val acao: () -> Unit)

    private fun enviarTecla(codigo: Int) {
        val v = _binding?.vistaTerminal ?: return
        val t = SystemClock.uptimeMillis()
        v.dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, codigo, 0))
        v.dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, codigo, 0))
    }

    private fun escrever(texto: String) { viva?.sessao?.write(texto) }

    private fun construirTeclas() {
        val linha1 = listOf(
            Tecla("ESC") { escrever("\u001b") },
            Tecla("/") { escrever("/") },
            Tecla("—") { escrever("-") },
            Tecla("HOME") { enviarTecla(KeyEvent.KEYCODE_MOVE_HOME) },
            Tecla("↑") { enviarTecla(KeyEvent.KEYCODE_DPAD_UP) },
            Tecla("END") { enviarTecla(KeyEvent.KEYCODE_MOVE_END) },
            Tecla("PGUP") { enviarTecla(KeyEvent.KEYCODE_PAGE_UP) },
        )
        val linha2 = listOf(
            Tecla("⇥") { enviarTecla(KeyEvent.KEYCODE_TAB) },
            Tecla(CTRL, modificador = true) { definirModificador(CTRL, !ctrlAtivo) },
            Tecla(ALT, modificador = true) { definirModificador(ALT, !altAtivo) },
            Tecla("←") { enviarTecla(KeyEvent.KEYCODE_DPAD_LEFT) },
            Tecla("↓") { enviarTecla(KeyEvent.KEYCODE_DPAD_DOWN) },
            Tecla("→") { enviarTecla(KeyEvent.KEYCODE_DPAD_RIGHT) },
            Tecla("PGDN") { enviarTecla(KeyEvent.KEYCODE_PAGE_DOWN) },
        )
        preencherLinha(binding.teclasLinha1, linha1)
        preencherLinha(binding.teclasLinha2, linha2)
    }

    private fun preencherLinha(linha: LinearLayout, teclas: List<Tecla>) {
        val ctx = requireContext()
        val fundoRipple = TypedValue().also {
            ctx.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, it, true)
        }.resourceId
        teclas.forEach { t ->
            val v = TextView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                text = t.rotulo
                gravity = Gravity.CENTER
                textSize = 15f
                setTextColor(cor(R.color.terminal_tecla))
                isClickable = true
                isFocusable = false // não rouba o foco (e o teclado) do terminal
                if (fundoRipple != 0) setBackgroundResource(fundoRipple)
                setOnClickListener { t.acao() }
            }
            if (t.modificador) teclasModificadoras[t.rotulo] = v
            linha.addView(v)
        }
    }

    private fun definirModificador(nome: String, ativo: Boolean) {
        if (nome == CTRL) ctrlAtivo = ativo else altAtivo = ativo
        teclasModificadoras[nome]?.setTextColor(cor(if (ativo) R.color.terminal_destaque else R.color.terminal_tecla))
    }

    companion object {
        private const val TAG = "FragmentTerminal"
        private const val ARG_CHAVE = "chave"
        private const val ARG_HOME = "home"
        private const val ARG_BANNER = "banner"
        private const val ARG_PROJETOS = "projetos"
        private const val CTRL = "CTRL"
        private const val ALT = "ALT"

        /**
         * @param chave    identifica a sessão (a mesma chave reabre o mesmo shell).
         * @param home     pasta inicial do shell.
         * @param comBanner mostra o banner julogic404 ao criar a sessão.
         * @param projetos pasta dos projetos (comando `projetos`), se acessível.
         */
        fun criar(chave: String, home: File, comBanner: Boolean, projetos: File?) = FragmentTerminal().apply {
            arguments = Bundle().apply {
                putString(ARG_CHAVE, chave)
                putString(ARG_HOME, home.absolutePath)
                putBoolean(ARG_BANNER, comBanner)
                projetos?.let { putString(ARG_PROJETOS, it.absolutePath) }
            }
        }
    }
}
