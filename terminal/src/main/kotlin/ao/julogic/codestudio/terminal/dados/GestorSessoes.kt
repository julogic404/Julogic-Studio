package ao.julogic.codestudio.terminal.dados

import android.content.Context
import ao.julogic.codestudio.terminal.servico.ServicoTerminal
import java.io.File

/**
 * Registo das sessões de terminal abertas. Enquanto houver pelo menos uma, o
 * [ServicoTerminal] mantém uma notificação (“N sessões · Sair · Adquirir wakelock”) e o
 * processo vivo em segundo plano.
 */
object GestorSessoes {

    private val sessoes = LinkedHashMap<String, SessaoViva>()

    val total: Int get() = synchronized(this) { sessoes.size }

    @Synchronized
    fun obter(chave: String): SessaoViva? = sessoes[chave]

    /**
     * Cria a sessão (e o seu shell com PTY). Deve ser chamado na thread principal.
     * @param projetos pasta onde vivem os projetos (comando `projetos`), se existir.
     */
    @Synchronized
    fun criar(ctx: Context, chave: String, home: File, comBanner: Boolean, projetos: File?): SessaoViva {
        val app = ctx.applicationContext
        home.mkdirs()
        val env = AmbienteTerminal.preparar(app, home, comBanner, projetos)
        val viva = SessaoViva(chave, home, env, app) { terminada -> remover(app, terminada.chave) }
        sessoes[chave] = viva
        ServicoTerminal.sinalizar(app)
        return viva
    }

    /** Chamado quando o processo termina por si (ex.: `exit`). */
    @Synchronized
    private fun remover(app: Context, chave: String) {
        if (sessoes.remove(chave) != null) atualizarServico(app)
    }

    @Synchronized
    fun encerrar(ctx: Context, chave: String) {
        sessoes.remove(chave)?.encerrar()
        atualizarServico(ctx.applicationContext)
    }

    @Synchronized
    fun encerrarTodas(ctx: Context) {
        val todas = sessoes.values.toList()
        sessoes.clear()
        todas.forEach { it.encerrar() }
        atualizarServico(ctx.applicationContext)
    }

    private fun atualizarServico(app: Context) {
        if (sessoes.isEmpty()) ServicoTerminal.parar(app) else ServicoTerminal.sinalizar(app)
    }
}
