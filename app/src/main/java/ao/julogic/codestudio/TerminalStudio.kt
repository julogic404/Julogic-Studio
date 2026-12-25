package ao.julogic.codestudio

import ao.julogic.terminal.ComandoApp
import ao.julogic.terminal.ConfigTerminal
import ao.julogic.terminal.TerminalJulogic

/** O que o terminal tem de específico no JuLogic Studio. */
fun configurarTerminal() {
    TerminalJulogic.config = ConfigTerminal(
        comandos = listOf(ComandoApp("executar", "abre a pré-visualização do projeto (só no editor)")),
    )
}
