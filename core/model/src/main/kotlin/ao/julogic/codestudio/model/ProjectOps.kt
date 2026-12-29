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

package ao.julogic.codestudio.model

/** Resultado de uma operação: [path] quando correu bem, [error] (texto para o utilizador) quando não. */
class OpResult private constructor(val path: String?, val error: String?) {
    val ok: Boolean get() = error == null

    companion object {
        fun ok(path: String) = OpResult(path, null)
        fun fail(message: String) = OpResult(null, message)
    }
}

/**
 * Operações em memória sobre o modelo do projeto:
 *  - [files]   ficheiros de texto editáveis (o nome é o caminho relativo)
 *  - [folders] pastas explícitas (as implícitas deduzem-se dos caminhos)
 *  - [assets]  ficheiros que existem em disco mas a app não edita (imagens, binários, não-UTF-8)
 *
 * As comparações ignoram maiúsculas/minúsculas porque o armazenamento partilhado do Android
 * (FUSE/sdcardfs) não distingue "A.js" de "a.js".
 */
object ProjectOps {
    private const val INVALID_NAME =
        "Nome inválido. Evite \\ : * ? \" < > | e '..', e não termine com ponto ou espaço."

    fun isFile(files: List<ProjectFile>, path: String): Boolean =
        files.any { it.name.equals(path, ignoreCase = true) }

    fun isAsset(assets: Set<String>, path: String): Boolean =
        assets.any { it.equals(path, ignoreCase = true) }

    fun isFolder(files: List<ProjectFile>, folders: Set<String>, assets: Set<String>, path: String): Boolean {
        val key = path.lowercase()
        if (folders.any { it.lowercase() == key }) return true
        val prefix = "$key/"
        return files.any { it.name.lowercase().startsWith(prefix) } ||
            assets.any { it.lowercase().startsWith(prefix) }
    }

    fun exists(files: List<ProjectFile>, folders: Set<String>, assets: Set<String>, path: String): Boolean =
        isFile(files, path) || isAsset(assets, path) || isFolder(files, folders, assets, path)

    /** Erro se [path] não puder ser criado (já existe, ou um ancestral é ficheiro). */
    private fun validateNewPath(
        files: List<ProjectFile>, folders: Set<String>, assets: Set<String>, path: String
    ): String? {
        if (exists(files, folders, assets, path)) return tr("Já existe «$path».", "«$path» already exists.")
        for (ancestor in ProjectPaths.ancestors(path)) {
            if (isFile(files, ancestor) || isAsset(assets, ancestor)) {
                return tr("«$ancestor» é um ficheiro e não pode conter outros itens.", "«$ancestor» is a file and cannot contain other items.")
            }
        }
        return null
    }

    fun createFile(
        files: MutableList<ProjectFile>, folders: Set<String>, assets: Set<String>,
        rawPath: String, content: String = ""
    ): OpResult {
        val path = ProjectPaths.normalize(rawPath) ?: return OpResult.fail(INVALID_NAME)
        validateNewPath(files, folders, assets, path)?.let { return OpResult.fail(it) }
        val type = FileType.fromExtension(ProjectPaths.extension(path))
        files.add(
            ProjectFile(
                name = path,
                type = type,
                content = content.ifEmpty { if (type == FileType.HTML) ModeloHtml.novo() else "" }
            )
        )
        return OpResult.ok(path)
    }

    fun createFolder(
        files: List<ProjectFile>, folders: MutableSet<String>, assets: Set<String>, rawPath: String
    ): OpResult {
        val path = ProjectPaths.normalize(rawPath) ?: return OpResult.fail(INVALID_NAME)
        validateNewPath(files, folders, assets, path)?.let { return OpResult.fail(it) }
        folders.add(path)
        return OpResult.ok(path)
    }

    /**
     * Renomeia ou move (o novo caminho pode estar noutra pasta).
     * Ficheiros mantêm o [ProjectFile.id]. Assets não se renomeiam aqui, e pastas que
     * contenham assets também não (exigiria mover ficheiros em disco).
     */
    fun rename(
        files: MutableList<ProjectFile>, folders: MutableSet<String>, assets: MutableSet<String>,
        oldPath: String, rawNewPath: String
    ): OpResult {
        val newPath = ProjectPaths.normalize(rawNewPath) ?: return OpResult.fail(INVALID_NAME)
        if (newPath == oldPath) return OpResult.ok(newPath)
        val caseOnly = newPath.equals(oldPath, ignoreCase = true)

        val fileIdx = files.indexOfFirst { it.name == oldPath }
        if (fileIdx >= 0) {
            if (!caseOnly) validateNewPath(files, folders, assets, newPath)?.let { return OpResult.fail(it) }
            val old = files[fileIdx]
            files[fileIdx] = old.copy(
                name = newPath,
                type = FileType.fromExtension(ProjectPaths.extension(newPath))
            )
            return OpResult.ok(newPath)
        }

        if (assets.contains(oldPath)) {
            return OpResult.fail(tr("Ficheiros não editáveis (imagens, etc.) não podem ser renomeados aqui.", "Non-editable files (images, etc.) cannot be renamed here."))
        }

        if (!isFolder(files, folders, assets, oldPath)) return OpResult.fail(tr("Item não encontrado.", "Item not found."))

        val prefix = "$oldPath/"
        if (newPath.startsWith(prefix)) {
            return OpResult.fail(tr("Não é possível mover uma pasta para dentro de si própria.", "A folder cannot be moved into itself."))
        }
        if (assets.any { it.startsWith(prefix) }) {
            return OpResult.fail(
                tr("A pasta contém ficheiros não editáveis (imagens, etc.) e não pode ser movida aqui.", "The folder contains non-editable files (images, etc.) and cannot be moved here.")
            )
        }
        if (!caseOnly) validateNewPath(files, folders, assets, newPath)?.let { return OpResult.fail(it) }

        val extraDepth = files.filter { it.name.startsWith(prefix) }
            .maxOfOrNull { ProjectPaths.depth(it.name) - ProjectPaths.depth(oldPath) } ?: 0
        if (ProjectPaths.depth(newPath) + extraDepth > ProjectPaths.MAX_DEPTH) {
            return OpResult.fail(tr("Profundidade máxima de pastas excedida.", "Maximum folder depth exceeded."))
        }

        for (i in files.indices) {
            val f = files[i]
            if (f.name.startsWith(prefix)) {
                files[i] = f.copy(name = newPath + "/" + f.name.removePrefix(prefix))
            }
        }
        val remapped = folders.map {
            when {
                it == oldPath -> newPath
                it.startsWith(prefix) -> newPath + "/" + it.removePrefix(prefix)
                else -> it
            }
        }
        folders.clear()
        folders.addAll(remapped)
        folders.add(newPath)
        return OpResult.ok(newPath)
    }

    /** Remove o item e tudo o que está dentro dele. Devolve quantas entradas saíram do modelo. */
    fun delete(
        files: MutableList<ProjectFile>, folders: MutableSet<String>, assets: MutableSet<String>,
        path: String
    ): Int {
        val prefix = "$path/"
        val before = files.size + folders.size + assets.size
        files.removeAll { it.name == path || it.name.startsWith(prefix) }
        folders.removeAll { it == path || it.startsWith(prefix) }
        assets.removeAll { it == path || it.startsWith(prefix) }
        return before - (files.size + folders.size + assets.size)
    }
}
