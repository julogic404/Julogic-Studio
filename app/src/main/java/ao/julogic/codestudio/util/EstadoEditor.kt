/*
 * Copyright 2026 JuLogic 404
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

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
