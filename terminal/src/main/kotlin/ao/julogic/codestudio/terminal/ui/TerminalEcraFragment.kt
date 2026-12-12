package ao.julogic.codestudio.terminal.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import ao.julogic.codestudio.terminal.R
import ao.julogic.codestudio.terminal.databinding.FragmentTerminalEcraBinding
import java.io.File

/**
 * Terminal em ecrã inteiro (tela inicial): barra superior com "voltar" e o [FragmentTerminal].
 * Voltar não termina a sessão: ela continua em segundo plano até `exit` ou “Sair” na notificação.
 */
class TerminalEcraFragment : Fragment(), AnfitriaoTerminal {

    private var _binding: FragmentTerminalEcraBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inf: LayoutInflater, mae: ViewGroup?, s: Bundle?): View {
        _binding = FragmentTerminalEcraBinding.inflate(inf, mae, false)
        return binding.root
    }

    override fun onViewCreated(v: View, s: Bundle?) {
        binding.btnVoltarTerminal.setOnClickListener { voltar() }
        if (s == null) {
            val a = requireArguments()
            childFragmentManager.beginTransaction()
                .replace(
                    R.id.terminal_conteudo,
                    FragmentTerminal.criar(
                        chave = a.getString(ARG_CHAVE) ?: "global",
                        home = File(a.getString(ARG_HOME) ?: requireContext().filesDir.absolutePath),
                        comBanner = a.getBoolean(ARG_BANNER, true),
                        projetos = a.getString(ARG_PROJETOS)?.let { File(it) },
                    ),
                )
                .commit()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun voltar() {
        if (isAdded) parentFragmentManager.popBackStack()
    }

    override fun terminalTerminou() = voltar()

    override fun terminalComando(comando: String) {
        // Sem projeto aberto, os comandos da app (ex.: `executar`) não têm efeito.
    }

    companion object {
        private const val ARG_CHAVE = "chave"
        private const val ARG_HOME = "home"
        private const val ARG_BANNER = "banner"
        private const val ARG_PROJETOS = "projetos"

        fun criar(chave: String, home: File, comBanner: Boolean, projetos: File?) =
            TerminalEcraFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_CHAVE, chave)
                    putString(ARG_HOME, home.absolutePath)
                    putBoolean(ARG_BANNER, comBanner)
                    projetos?.let { putString(ARG_PROJETOS, it.absolutePath) }
                }
            }
    }
}
