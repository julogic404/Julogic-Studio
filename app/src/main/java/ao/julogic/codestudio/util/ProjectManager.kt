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

import ao.julogic.codestudio.model.ProjectFile
import ao.julogic.codestudio.model.ProjectSnapshot
import ao.julogic.codestudio.model.ProjectStorage
import java.io.File

object ProjectManager {

    private const val ROOT_DIR = "JulogicStudio"

    /** Resultado de gravar: pasta do projeto e o novo conjunto de entradas conhecidas em disco. */
    class SaveOutcome(val dir: File, val knownOnDisk: Set<String>)

    fun getProjectsRoot(): File {
        val root = File(android.os.Environment.getExternalStorageDirectory(), ROOT_DIR)
        if (!root.exists()) root.mkdirs()
        return root
    }

    fun slugify(name: String): String {
        return name.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9\\s-]"), "")
            .replace(Regex("\\s+"), "-")
            .replace(Regex("-+"), "-")
            .trimEnd('-')
            .ifEmpty { "projeto-${System.currentTimeMillis()}" }
    }

    fun projectDir(projectName: String): File = File(getProjectsRoot(), slugify(projectName))

    /**
     * Grava o projeto sem nunca apagar o que a app não conhecia.
     * [knownOnDisk] é o que a app viu da última vez (vazio = não apagar nada).
     * Lança IOException se algo for inválido (nesse caso nada foi apagado).
     */
    fun saveProject(
        dir: File,
        files: List<ProjectFile>,
        folders: Set<String>,
        assets: Set<String>,
        knownOnDisk: Set<String>
    ): SaveOutcome {
        val result = ProjectStorage.save(dir, files, folders, assets, knownOnDisk)
        return SaveOutcome(dir, result.knownOnDisk)
    }

    /** Lê o projeto (ficheiros, pastas e assets). Null se a pasta não existe ou não tem texto editável. */
    fun loadSnapshot(projectDir: File, lazy: Boolean = false): ProjectSnapshot? {
        val snapshot = ProjectStorage.scan(projectDir, lazy) ?: return null
        return if (snapshot.files.isNotEmpty()) snapshot else null
    }
}
