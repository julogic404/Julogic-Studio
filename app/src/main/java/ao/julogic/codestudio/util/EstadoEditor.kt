package ao.julogic.codestudio.util

import android.content.Context
import ao.julogic.codestudio.model.ProjectFolders
import java.io.File

/** O projeto que o editor tem memorizado, para as listas não o deixarem a apontar para nada. */
object EstadoEditor {
    const val PREFS = "codestudio_project"
    const val KEY_PROJECT_NAME = "project_name"
    const val KEY_PROJECT_DIR = "project_dir"

    /** Chaves do projeto aberto (as preferências do editor ficam). */
    val CHAVES_PROJETO = listOf(
        "files_json", KEY_PROJECT_NAME, KEY_PROJECT_DIR, "folders_json", "assets_json", "disk_known_json",
        "template_id", "template_snapshot"
    )

    fun esquecer(ctx: Context) {
        val editor = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        CHAVES_PROJETO.forEach { editor.remove(it) }
        editor.apply()
    }

    /** [pasta] foi renomeada ou apagada fora do editor: os ficheiros já estão em disco, basta esquecer. */
    fun pastaMudou(ctx: Context, pasta: File) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val aberta = prefs.getString(KEY_PROJECT_DIR, null)?.let { File(it) }
            ?: prefs.getString(KEY_PROJECT_NAME, null)?.let { ProjectManager.projectDir(it) }
            ?: return
        if (ProjectFolders.dentroDe(aberta, pasta)) esquecer(ctx)
    }
}
