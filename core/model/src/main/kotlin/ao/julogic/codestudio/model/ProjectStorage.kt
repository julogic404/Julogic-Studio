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

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Estado de um projeto lido do disco.
 *
 * [knownOnDisk] lista tudo o que a app viu (ficheiros e assets pelo caminho, pastas com '/' no fim).
 * Na gravação só isto pode ser apagado: o que a app nunca viu nunca é tocado.
 */
data class ProjectSnapshot(
    val files: List<ProjectFile>,
    val folders: Set<String>,
    val assets: Set<String>,
    val knownOnDisk: Set<String>,
    /** true se o projeto excedeu os limites (entradas/profundidade) e foi lido só em parte. */
    val truncated: Boolean
)

class SaveResult(val knownOnDisk: Set<String>, val filesWritten: Int)

/**
 * Leitura/gravação de projetos em pastas reais (apenas java.io, funciona em minSdk 21).
 *
 * Garantias:
 *  1. Nunca apaga ficheiros desconhecidos (imagens, .git, ficheiros enormes, não-UTF-8, ...).
 *  2. Só apaga o que a app conhecia e que o utilizador removeu no modelo.
 *  3. Ficheiros não-UTF-8 nunca são carregados como texto (evita corromper ao regravar).
 *  4. Escrita atómica (ficheiro temporário + rename) e só quando o conteúdo mudou.
 *  5. Todos os caminhos são validados e confinados à pasta do projeto (sem "..", sem symlinks).
 */
object ProjectStorage {
    const val MAX_TEXT_BYTES = 2L * 1024 * 1024
    const val MAX_ENTRIES = 5000

    /** [lazy] = true não lê o conteúdo: cada ficheiro é lido quando for preciso. */
    fun scan(root: File, lazy: Boolean = false): ProjectSnapshot? {
        if (!root.isDirectory) return null

        val files = ArrayList<ProjectFile>()
        val folders = LinkedHashSet<String>()
        val assets = LinkedHashSet<String>()
        var count = 0
        var truncated = false

        fun walk(dir: File, prefix: String, depth: Int) {
            val children = dir.listFiles() ?: return
            children.sortBy { it.name.lowercase() }
            for (child in children) {
                if (count >= MAX_ENTRIES) {
                    truncated = true
                    return
                }
                val name = child.name
                // Inclui .git e node_modules (reservados): ficam intactos em disco.
                if (!ProjectPaths.isValidSegment(name)) continue
                if (isSymlink(child)) continue
                val path = prefix + name
                if (child.isDirectory) {
                    if (depth + 1 >= ProjectPaths.MAX_DEPTH) {
                        truncated = true
                        continue
                    }
                    count++
                    folders.add(path)
                    walk(child, "$path/", depth + 1)
                } else if (child.isFile) {
                    count++
                    val type = FileType.fromExtension(ProjectPaths.extension(path))
                    val file = when {
                        !FileKinds.isTextName(child.name) || child.length() > MAX_TEXT_BYTES -> null
                        lazy -> ProjectFile.lazy(path, type, child)
                        else -> readText(child)?.let { ProjectFile(name = path, type = type, content = it) }
                    }
                    if (file != null) files.add(file) else assets.add(path)
                }
            }
        }

        walk(root, "", 0)
        return ProjectSnapshot(
            files = files,
            folders = folders,
            assets = assets,
            knownOnDisk = entriesOf(files, folders, assets),
            truncated = truncated
        )
    }

    /**
     * Grava o modelo em [root].
     * Valida tudo antes de escrever; se algo falhar lança IOException sem ter apagado nada.
     */
    fun save(
        root: File,
        files: List<ProjectFile>,
        folders: Set<String>,
        assets: Set<String>,
        previouslyKnown: Set<String>
    ): SaveResult {
        if (!root.exists() && !root.mkdirs()) {
            throw IOException(tr("Não foi possível criar a pasta do projeto", "Could not create the project folder"))
        }
        val rootCanonical = root.canonicalFile

        // 1) Validar tudo primeiro
        val seen = HashSet<String>()
        for (f in files) {
            val normalized = ProjectPaths.normalize(f.name)
            if (normalized == null || normalized != f.name) {
                throw IOException(tr("Caminho inválido: ${f.name}", "Invalid path: ${f.name}"))
            }
            if (!seen.add(normalized.lowercase())) {
                throw IOException(tr("Ficheiro duplicado: ${f.name}", "Duplicate file: ${f.name}"))
            }
        }
        for (d in folders) {
            if (ProjectPaths.normalize(d) != d) throw IOException(tr("Pasta inválida: $d", "Invalid folder: $d"))
        }

        // 2) Ler o que for preciso ANTES de escrever (um rename pode sobrepor a origem de outro)
        val targets = files.map { resolveSafe(rootCanonical, it.name) }
        val untouched = BooleanArray(files.size)    // nunca lidos e já no sítio: nada a fazer
        val rawCopies = HashMap<Int, ByteArray>()   // não são texto: movem-se byte a byte
        for ((i, f) in files.withIndex()) {
            val source = f.source ?: continue
            if (f.isLoaded) continue
            if (source.canonicalPath == targets[i].canonicalPath) {
                untouched[i] = true
                continue
            }
            f.content
            if (f.loadFailed) {
                if (!source.isFile) throw IOException(tr("Ficheiro em falta no disco: ${f.name}", "File missing on disk: ${f.name}"))
                rawCopies[i] = source.readBytes()
            }
        }

        // 3) Escrever ficheiros
        // Caminhos (em minúsculas) que nunca podem ser apagados nesta gravação. Comparar sem
        // distinguir maiúsculas é conservador: em armazenamento case-insensitive, apagar "A.js"
        // depois de escrever "a.js" apagaria o ficheiro novo.
        val protectedPaths = HashSet<String>()
        var written = 0
        for ((i, f) in files.withIndex()) {
            val target = targets[i]
            if (!untouched[i]) {
                target.parentFile?.mkdirs()
                val raw = rawCopies[i]
                if (writeIfChanged(target, raw ?: f.content.toByteArray(Charsets.UTF_8))) written++
                if (raw == null) f.bindTo(target)
            }
            protectedPaths.add(target.canonicalPath.lowercase())
        }
        for (a in assets) {
            safeTarget(rootCanonical, a)?.let { protectedPaths.add(it.canonicalPath.lowercase()) }
        }

        // 4) Pastas explícitas
        for (d in folders) {
            resolveSafe(rootCanonical, d).mkdirs()
        }

        // 5) Remoções: apenas o que a app conhecia e já não está no modelo
        val current = entriesOf(files, folders, assets)
        val removedLeaves = previouslyKnown.filter { !it.endsWith("/") && it !in current }
        val removedFolders = previouslyKnown
            .filter { it.endsWith("/") && it !in current }
            .sortedByDescending { it.length }

        for (path in removedLeaves) {
            val target = safeTarget(rootCanonical, path) ?: continue
            if (target.canonicalPath.lowercase() in protectedPaths) continue
            if (target.isFile) target.delete()
        }
        for (path in removedFolders) {
            val target = safeTarget(rootCanonical, path.trimEnd('/')) ?: continue
            // delete() só remove pastas vazias: conteúdo desconhecido nunca é apagado
            if (target.isDirectory) target.delete()
        }

        return SaveResult(current, written)
    }

    /**
     * Ficheiro existente dentro de [root] para um caminho relativo vindo de fora (ex.: pedido do
     * preview). Devolve null se o caminho for inválido, sair da pasta do projeto ou não for um ficheiro.
     */
    fun resolveExisting(root: File, relative: String): File? {
        val normalized = ProjectPaths.normalize(relative) ?: return null
        return try {
            val rootCanonical = root.canonicalFile
            val canonical = File(rootCanonical, normalized).canonicalFile
            if (!canonical.path.startsWith(rootCanonical.path + File.separator)) {
                null
            } else if (canonical.isFile) {
                canonical
            } else {
                null
            }
        } catch (e: IOException) {
            null
        }
    }

    /** Conjunto de entradas conhecidas: ficheiros/assets pelo caminho, pastas com '/' no fim. */
    fun entriesOf(files: List<ProjectFile>, folders: Set<String>, assets: Set<String>): Set<String> {
        val out = LinkedHashSet<String>()
        fun addFolders(path: String) {
            var cur = path
            while (cur.isNotEmpty()) {
                out.add("$cur/")
                cur = ProjectPaths.parent(cur)
            }
        }
        for (f in files) {
            out.add(f.name)
            addFolders(ProjectPaths.parent(f.name))
        }
        for (a in assets) {
            out.add(a)
            addFolders(ProjectPaths.parent(a))
        }
        for (d in folders) addFolders(d)
        return out
    }

    // ───────────── internos ─────────────

    internal fun readText(file: File): String? {
        if (file.length() > MAX_TEXT_BYTES) return null
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val text = decoder.decode(ByteBuffer.wrap(file.readBytes())).toString()
            if (text.indexOf('\u0000') >= 0) null else text
        } catch (e: CharacterCodingException) {
            null
        } catch (e: IOException) {
            null
        }
    }

    private fun isSymlink(file: File): Boolean {
        return try {
            val parent = file.parentFile
            if (parent == null) {
                false
            } else {
                file.canonicalPath != File(parent.canonicalFile, file.name).path
            }
        } catch (e: IOException) {
            true
        }
    }

    /** Resolve [relative] dentro de [rootCanonical]; lança se escapar da pasta do projeto. */
    private fun resolveSafe(rootCanonical: File, relative: String): File {
        val normalized = ProjectPaths.normalize(relative)
            ?: throw IOException(tr("Caminho inválido: $relative", "Invalid path: $relative"))
        val target = File(rootCanonical, normalized)
        val canonical = target.canonicalFile.path
        val rootPath = rootCanonical.path
        if (canonical != rootPath && !canonical.startsWith(rootPath + File.separator)) {
            throw IOException(tr("Caminho fora do projeto: $relative", "Path outside the project: $relative"))
        }
        return target
    }

    /** Como [resolveSafe], mas devolve null (em vez de lançar) para entradas suspeitas. */
    private fun safeTarget(rootCanonical: File, relative: String): File? {
        return try {
            resolveSafe(rootCanonical, relative)
        } catch (e: IOException) {
            null
        }
    }

    /** Devolve true se escreveu (false se o conteúdo em disco já era igual). */
    private fun writeIfChanged(target: File, bytes: ByteArray): Boolean {
        if (target.isFile && target.length() == bytes.size.toLong() && target.readBytes().contentEquals(bytes)) {
            return false
        }
        if (target.isDirectory) throw IOException(tr("«${target.name}» é uma pasta", "«${target.name}» is a folder"))
        val tmp = File(target.parentFile, "." + target.name + ".jls-tmp")
        tmp.writeBytes(bytes)
        TextCache.remove(target)
        if (!tmp.renameTo(target)) {
            // Alguns sistemas de ficheiros não substituem no rename
            if (target.exists() && !target.delete()) {
                tmp.delete()
                throw IOException(tr("Não foi possível substituir ${target.name}", "Could not replace ${target.name}"))
            }
            if (!tmp.renameTo(target)) {
                tmp.delete()
                throw IOException(tr("Não foi possível gravar ${target.name}", "Could not write ${target.name}"))
            }
        }
        return true
    }
}
