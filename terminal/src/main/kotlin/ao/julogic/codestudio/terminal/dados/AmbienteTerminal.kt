package ao.julogic.codestudio.terminal.dados

import android.content.Context
import ao.julogic.codestudio.terminal.R
import java.io.File

/** Prepara o ficheiro de arranque do shell (`ENV`), os banners e as variáveis de ambiente. */
object AmbienteTerminal {

    /** Variáveis do Android que o shell precisa de herdar do processo da app. */
    private val HERDADAS = listOf(
        "ANDROID_ROOT", "ANDROID_DATA", "ANDROID_STORAGE", "ANDROID_ASSETS",
        "ANDROID_I18N_ROOT", "ANDROID_TZDATA_ROOT", "ANDROID_ART_ROOT", "ANDROID_RUNTIME_ROOT",
        "EXTERNAL_STORAGE",
    )

    /**
     * Escreve `etc/julogic.rc`, os banners e `etc/ajuda.txt` e devolve o ambiente do shell.
     * @param comBanner true para mostrar o banner “julogic404” ao arrancar.
     * @param projetos pasta dos projetos (comando `projetos`); null se indisponível.
     */
    fun preparar(ctx: Context, home: File, comBanner: Boolean, projetos: File?): Map<String, String> {
        val etc = File(ctx.filesDir, "etc").apply { mkdirs() }
        val bin = File(ctx.filesDir, "bin").apply { mkdirs() }

        val rc = ctx.resources.openRawResource(R.raw.julogic_rc).bufferedReader().use { it.readText() }
        File(etc, "julogic.rc").writeText(rc)
        File(etc, "ajuda.txt").writeText(TextosTerminal.AJUDA)

        val grande = File(etc, "banner.txt")
        val curto = File(etc, "banner_curto.txt")
        if (comBanner) {
            grande.writeText(TextosTerminal.bannerAnsi(curto = false))
            curto.writeText(TextosTerminal.bannerAnsi(curto = true))
        } else {
            grande.delete()
            curto.delete()
        }

        val sistema = System.getenv()
        val env = LinkedHashMap<String, String>()
        HERDADAS.forEach { k -> sistema[k]?.let { env[k] = it } }

        // `files/bin` primeiro: scripts do utilizador ali ficam disponíveis em qualquer sítio.
        env["PATH"] = bin.absolutePath + ":" + (sistema["PATH"] ?: "/system/bin:/system/xbin")
        env["HOME"] = home.absolutePath
        env["TERM"] = "xterm-256color"
        env["COLORTERM"] = "truecolor"
        env["LANG"] = "en_US.UTF-8"
        env["TMPDIR"] = ctx.cacheDir.absolutePath
        env["JULOGIC_ROOT"] = ctx.filesDir.absolutePath
        env["ENV"] = File(etc, "julogic.rc").absolutePath       // lido pelo shell interativo (mksh)
        env["JL_AJUDA"] = File(etc, "ajuda.txt").absolutePath
        if (projetos != null) env["JL_PROJETOS"] = projetos.absolutePath
        if (comBanner) {
            env["JL_BANNER"] = grande.absolutePath
            env["JL_BANNER_CURTO"] = curto.absolutePath
            env["JL_BANNER_COLUNAS"] = TextosTerminal.LARGURA_MINIMA_BANNER.toString()
        }
        return env
    }
}
