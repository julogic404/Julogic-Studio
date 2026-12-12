package ao.julogic.codestudio.terminal.ui

/**
 * Implementado pelo fragmento que hospeda um [FragmentTerminal] (ecrã inteiro ou separador
 * do editor) para reagir a eventos do shell.
 */
interface AnfitriaoTerminal {
    /** O shell terminou (`exit`, Ctrl+D ou “Sair” na notificação). */
    fun terminalTerminou()

    /** Comando da app enviado pelo shell (ex.: `executar`). */
    fun terminalComando(comando: String)
}
