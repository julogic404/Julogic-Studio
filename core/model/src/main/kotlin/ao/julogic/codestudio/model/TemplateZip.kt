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
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * Extração segura de um template em ZIP.
 *
 * Resultado em [destino]: `conteudo/` (ficheiros do projeto) e, se o ZIP trouxer
 * `thumbnail.*` ou `miniatura.*` na raiz, o ficheiro `miniatura`.
 */
object TemplateZip {
    const val MAX_ENTRADAS = 2000
    const val MAX_TOTAL_BYTES = 60L * 1024 * 1024

    private val MINIATURAS = setOf("thumbnail", "miniatura", "template-icone")
    private val IMAGENS = setOf("png", "jpg", "jpeg", "webp")

    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                md.update(buffer, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Lança IOException se o ZIP for inseguro, demasiado grande ou não tiver ficheiros. */
    fun extrair(zip: File, destino: File, maxTotal: Long = MAX_TOTAL_BYTES) {
        val conteudo = File(destino, "conteudo")
        if (!conteudo.mkdirs() && !conteudo.isDirectory) throw IOException(tr("Não foi possível criar a pasta", "Could not create the folder"))
        ZipFile(zip).use { z ->
            val entradas = z.entries().toList().filter { !it.isDirectory && !ignorar(it.name) }
            if (entradas.isEmpty()) throw IOException(tr("ZIP vazio", "Empty ZIP"))
            if (entradas.size > MAX_ENTRADAS) throw IOException(tr("ZIP com ficheiros a mais", "ZIP has too many files"))

            // ZIP com tudo dentro de uma única pasta: essa pasta é retirada
            val primeira = entradas.first().name.substringBefore('/', "")
            val comum = if (primeira.isNotEmpty() && entradas.all { it.name.startsWith("$primeira/") }) {
                "$primeira/"
            } else ""

            var total = 0L
            var ficheiros = 0
            for (entrada in entradas) {
                val caminho = ProjectPaths.normalize(entrada.name.removePrefix(comum))
                if (caminho == null || entrada.name.startsWith("/")) {
                    throw IOException(tr("Caminho inválido no ZIP: ${entrada.name}", "Invalid path in ZIP: ${entrada.name}"))
                }
                val miniatura = !caminho.contains('/') &&
                    caminho.substringBeforeLast('.').lowercase() in MINIATURAS &&
                    caminho.substringAfterLast('.', "").lowercase() in IMAGENS
                val alvo = if (miniatura) File(destino, "miniatura") else File(conteudo, caminho)
                alvo.parentFile?.mkdirs()
                z.getInputStream(entrada).use { input ->
                    alvo.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n // conta o que sai de facto, não o tamanho declarado
                            if (total > maxTotal) throw IOException(tr("ZIP demasiado grande", "ZIP too large"))
                            output.write(buffer, 0, n)
                        }
                    }
                }
                if (!miniatura) ficheiros++
            }
            if (ficheiros == 0) throw IOException(tr("ZIP sem ficheiros de projeto", "ZIP has no project files"))
        }
    }

    private fun ignorar(nome: String) =
        nome.startsWith("__MACOSX/") || nome.substringAfterLast('/') == ".DS_Store"
}
