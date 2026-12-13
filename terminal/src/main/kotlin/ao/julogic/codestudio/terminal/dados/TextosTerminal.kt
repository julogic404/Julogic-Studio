package ao.julogic.codestudio.terminal.dados

/** Textos fixos do terminal: banner "julogic404", boas-vindas e ajuda. */
object TextosTerminal {

    const val NOME = "julogic404"

    /**
     * Letras do banner em "pixels" (# = aceso). Cada glifo tem 8 linhas de pixels; duas linhas de
     * pixels formam uma linha de texto com meios-blocos (▀ ▄ █), por isso o banner tem 4 linhas
     * e só 37 colunas: cabe numa só linha mesmo num telemóvel em vertical.
     * Maiúsculas/dígitos ocupam as linhas 0-5; minúsculas 2-5; "g" desce às linhas 6-7.
     */
    private val GLIFOS: Map<Char, List<String>> = mapOf(
        'J' to listOf("..#", "..#", "..#", "..#", "#.#", "###", "...", "..."),
        'u' to listOf("...", "...", "#.#", "#.#", "#.#", "###", "...", "..."),
        'L' to listOf("#..", "#..", "#..", "#..", "#..", "###", "...", "..."),
        'o' to listOf("...", "...", "###", "#.#", "#.#", "###", "...", "..."),
        'g' to listOf("...", "...", "###", "#.#", "#.#", "###", "..#", "##."),
        'i' to listOf("#", ".", "#", "#", "#", "#", ".", "."),
        'c' to listOf("...", "...", "###", "#..", "#..", "###", "...", "..."),
        '4' to listOf("#.#", "#.#", "###", "..#", "..#", "..#", "...", "..."),
        '0' to listOf("###", "#.#", "#.#", "#.#", "#.#", "###", "...", "..."),
    )

    private const val NOME_BANNER = "JuLogic404"
    private const val ALTURA_PIXELS = 8

    private const val VERDE = "\u001B[1;32m"
    private const val FIM = "\u001B[0m"

    /** Colunas que o banner ocupa (largura dos glifos + 1 coluna entre letras). */
    val COLUNAS_BANNER: Int = NOME_BANNER.sumOf { GLIFOS.getValue(it)[0].length } + NOME_BANNER.length - 1

    /** Terminais com menos colunas que isto usam [bannerCurto] (o banner quebraria linha). */
    val LARGURA_MINIMA_BANNER: Int = COLUNAS_BANNER + 1

    /** "JuLogic404" em letras grandes, 4 linhas, numa só cor (verde). */
    val banner: String
        get() {
            // Matriz de pixels: uma lista de colunas, cada coluna com ALTURA_PIXELS valores
            val colunas = ArrayList<BooleanArray>()
            NOME_BANNER.forEachIndexed { n, letra ->
                val glifo = GLIFOS.getValue(letra)
                for (x in glifo[0].indices) {
                    colunas += BooleanArray(ALTURA_PIXELS) { y -> glifo[y][x] == '#' }
                }
                if (n < NOME_BANNER.length - 1) colunas += BooleanArray(ALTURA_PIXELS)
            }
            val linhas = (0 until ALTURA_PIXELS / 2).map { k ->
                buildString {
                    for (c in colunas) {
                        val cima = c[2 * k]
                        val baixo = c[2 * k + 1]
                        append(
                            when {
                                cima && baixo -> '█'
                                cima -> '▀'
                                baixo -> '▄'
                                else -> ' '
                            }
                        )
                    }
                }.trimEnd()
            }
            return linhas.joinToString("\n") { VERDE + it + FIM }
        }

    /** Versão de uma linha de texto, para terminais estreitos demais para o [banner]. */
    val bannerCurto: String get() = VERDE + NOME_BANNER + FIM

    val BOAS_VINDAS = """
Bem-vindo ao Terminal $NOME!

Repositório:
 https://github.com/julogic404

Começar:
 - Ir para a pasta dos projetos:  projetos
 - Lista de comandos:  help
""".trimStart('\n')

    /** Banner (grande ou, se `curto`, só o nome) seguido das boas-vindas, com códigos ANSI. */
    fun bannerAnsi(curto: Boolean): String =
        (if (curto) bannerCurto else banner) + "\n\n" + BOAS_VINDAS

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
