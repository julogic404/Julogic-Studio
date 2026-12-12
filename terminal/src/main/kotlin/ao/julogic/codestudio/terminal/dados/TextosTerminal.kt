package ao.julogic.codestudio.terminal.dados

/** Textos fixos do terminal: banner "julogic404", boas-vindas e ajuda. */
object TextosTerminal {

    const val NOME = "julogic404"

    /** Altura (linhas) de cada letra do banner. */
    private const val ALTURA = 6

    /** Letras do banner em estilo figlet (cada glifo tem [ALTURA] linhas da mesma largura). */
    private val GLIFOS: Map<Char, List<String>> = mapOf(
        'j' to listOf(
            "   _ ",
            "  (_)",
            "  | |",
            "  | |",
            " _/ |",
            "|__/ ",
        ),
        'u' to listOf(
            "       ",
            " _   _ ",
            "| | | |",
            "| |_| |",
            " \\__,_|",
            "       ",
        ),
        'l' to listOf(
            " _ ",
            "| |",
            "| |",
            "| |",
            "|_|",
            "   ",
        ),
        'o' to listOf(
            "       ",
            "  ___  ",
            " / _ \\ ",
            "| (_) |",
            " \\___/ ",
            "       ",
        ),
        'g' to listOf(
            "       ",
            "  __ _ ",
            " / _` |",
            "| (_| |",
            " \\__, |",
            " |___/ ",
        ),
        'i' to listOf(
            " _ ",
            "(_)",
            "| |",
            "| |",
            "|_|",
            "   ",
        ),
        'c' to listOf(
            "      ",
            "  ___ ",
            " / __|",
            "| (__ ",
            " \\___|",
            "      ",
        ),
        '4' to listOf(
            " _  _   ",
            "| || |  ",
            "| || |_ ",
            "|__   _|",
            "   |_|  ",
            "        ",
        ),
        '0' to listOf(
            "  ___  ",
            " / _ \\ ",
            "| | | |",
            "| |_| |",
            " \\___/ ",
            "       ",
        ),
    )

    private const val VERDE = "\u001B[1;32m"
    private const val CIANO = "\u001B[1;36m"
    private const val FIM = "\u001B[0m"

    /** Junta as letras de [texto] lado a lado, devolvendo [ALTURA] linhas. */
    private fun compor(texto: String): List<String> {
        val glifos = texto.map { GLIFOS.getValue(it) }
        return (0 until ALTURA).map { linha -> glifos.joinToString("") { it[linha] } }
    }

    /** Largura mínima (colunas) para usar o banner numa só linha (~61 colunas). */
    const val LARGURA_BANNER_LARGO = 62

    /** "julogic404" numa só linha (ecrãs largos: tablet, paisagem). */
    val bannerLargo: String
        get() {
            val a = compor("julogic")
            val b = compor("404")
            return a.indices.joinToString("\n") { i ->
                VERDE + a[i] + FIM + CIANO + b[i] + FIM
            }.trimEnd()
        }

    /** "julogic" por cima de "404" (telemóveis em vertical, ~38 colunas). */
    val bannerEstreito: String
        get() {
            val a = compor("julogic").joinToString("\n") { VERDE + it + FIM }
            val b = compor("404").joinToString("\n") { CIANO + it + FIM }
            return "$a\n$b"
        }

    val BOAS_VINDAS = """
Bem-vindo ao Terminal $NOME!

Repositório:
 https://github.com/julogic404

Começar:
 - Ir para a pasta dos projetos:  projetos
 - Lista de comandos:  help
""".trimStart('\n')

    /** Banner (largo ou estreito) seguido das boas-vindas, com códigos ANSI; impresso pelo shell. */
    fun bannerAnsi(largo: Boolean): String =
        (if (largo) bannerLargo else bannerEstreito) + "\n\n" + BOAS_VINDAS

    val AJUDA = """
Comandos do $NOME:
 help         esta ajuda
 projetos     vai para a pasta dos projetos
 executar     abre a pré-visualização do projeto (só no editor)
 clear        limpa o ecrã        exit   termina a sessão

Teclas (barra inferior):
 CTRL + C  interrompe        CTRL + D  termina a linha / sessão
 CTRL + L  limpa             CTRL + Z  suspende
 ESC, ↑ ↓ ← →, HOME, END, PGUP, PGDN e ⇥ funcionam como num terminal normal.
 Pince com dois dedos para mudar o tamanho do texto; toque longo para selecionar.

Este é um terminal real (pseudo-terminal) com o sh do Android: ls, cd, cat, cp,
mv, mkdir, grep, sed… funcionam. Não há Node.js nem Python por defeito, por isso
o JavaScript do projeto executa-se na Consola do editor.
""".trimStart('\n')
}
