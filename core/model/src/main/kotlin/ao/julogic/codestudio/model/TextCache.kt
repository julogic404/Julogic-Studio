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

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/**
 * Cache do texto já lido, validada pelo tamanho e data do ficheiro.
 *
 * Em memória (LRU) para reabrir um projeto na mesma sessão, e num "pacote" por projeto
 * para o arranque seguinte: ler um ficheiro seguido é mais rápido do que abrir centenas.
 */
object TextCache {
    private const val MAX_CHARS = 8_000_000L
    private const val MAGIC = 0x4A4C5331 // "JLS1"

    private class Entry(val length: Long, val modified: Long, val text: String)

    private val entries = LinkedHashMap<String, Entry>(64, 0.75f, true)
    private var chars = 0L

    /** Texto de [file] (da cache, se o ficheiro não mudou), ou null se não for legível como texto. */
    fun read(file: File): String? {
        val length = file.length()
        val modified = file.lastModified()
        cached(file, length, modified)?.let { return it }
        val text = ProjectStorage.readText(file) ?: return null
        put(file.path, Entry(length, modified, text))
        return text
    }

    @Synchronized
    fun remove(file: File) {
        entries.remove(file.path)?.let { chars -= it.text.length }
    }

    @Synchronized
    fun clear() {
        entries.clear()
        chars = 0L
    }

    @Synchronized
    private fun cached(file: File, length: Long, modified: Long): String? {
        val e = entries[file.path] ?: return null
        return if (e.length == length && e.modified == modified) e.text else null
    }

    @Synchronized
    private fun put(path: String, entry: Entry) {
        entries.remove(path)?.let { chars -= it.text.length }
        entries[path] = entry
        chars += entry.text.length
        val eldest = entries.values.iterator()
        while (chars > MAX_CHARS && entries.size > 1) {
            chars -= eldest.next().text.length
            eldest.remove()
        }
    }

    /** Carrega um pacote gravado por [savePack]. Um pacote em falta ou estragado é ignorado. */
    fun loadPack(pack: File) {
        if (!pack.isFile) return
        try {
            DataInputStream(BufferedInputStream(pack.inputStream())).use { input ->
                if (input.readInt() != MAGIC) return
                repeat(input.readInt()) {
                    val path = input.readUTF()
                    val length = input.readLong()
                    val modified = input.readLong()
                    val size = input.readInt()
                    if (size < 0 || size > ProjectStorage.MAX_TEXT_BYTES) return
                    val bytes = ByteArray(size)
                    input.readFully(bytes)
                    put(path, Entry(length, modified, String(bytes, Charsets.UTF_8)))
                }
            }
        } catch (_: IOException) {
            // cache: na dúvida, lê-se do projeto
        }
    }

    /** Grava em [pack] o que está em cache para [files]. */
    fun savePack(pack: File, files: List<File>) {
        val found = synchronized(this) { files.mapNotNull { f -> entries[f.path]?.let { f.path to it } } }
        try {
            pack.parentFile?.mkdirs()
            val tmp = File(pack.path + ".tmp")
            DataOutputStream(BufferedOutputStream(tmp.outputStream())).use { out ->
                out.writeInt(MAGIC)
                out.writeInt(found.size)
                for ((path, e) in found) {
                    val bytes = e.text.toByteArray(Charsets.UTF_8)
                    out.writeUTF(path)
                    out.writeLong(e.length)
                    out.writeLong(e.modified)
                    out.writeInt(bytes.size)
                    out.write(bytes)
                }
            }
            if (!tmp.renameTo(pack)) tmp.delete()
        } catch (_: IOException) {
            // sem espaço ou sem permissão: segue-se sem cache
        }
    }
}
