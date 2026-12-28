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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class TemplateZipTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun zip(vararg entradas: Pair<String, String>): File {
        val f = tmp.newFile()
        ZipOutputStream(f.outputStream()).use { z ->
            for ((nome, texto) in entradas) {
                z.putNextEntry(ZipEntry(nome))
                z.write(texto.toByteArray())
                z.closeEntry()
            }
        }
        return f
    }

    private fun falha(bloco: () -> Unit): Boolean = try {
        bloco(); false
    } catch (e: IOException) {
        true
    }

    @Test fun separaMiniaturaEConteudo() {
        val d = tmp.newFolder()
        TemplateZip.extrair(zip("t/index.html" to "a", "t/css/x.css" to "b", "t/thumbnail.png" to "img"), d)
        assertEquals("a", File(d, "conteudo/index.html").readText())
        assertEquals("b", File(d, "conteudo/css/x.css").readText())
        assertEquals("img", File(d, "miniatura").readText())
        assertFalse(File(d, "conteudo/thumbnail.png").exists())
    }

    @Test fun recusaSairDaPasta() {
        val d = tmp.newFolder("d")
        assertTrue(falha { TemplateZip.extrair(zip("index.html" to "a", "../fora.txt" to "x"), d) })
        assertFalse(File(tmp.root, "fora.txt").exists())
    }

    @Test fun recusaDemasiadoGrandeEVazio() {
        assertTrue(falha { TemplateZip.extrair(zip("index.html" to "1234567890"), tmp.newFolder(), maxTotal = 5) })
        assertTrue(falha { TemplateZip.extrair(zip("thumbnail.png" to "x"), tmp.newFolder()) })
    }

    @Test fun copiaSemSobrescrever() {
        val origem = tmp.newFolder("p")
        File(origem, "a.txt").writeText("novo")
        val destino = tmp.newFolder("dest")
        File(destino, "p").mkdirs()
        val copia = ProjectFolders.copiar(origem, destino)
        assertEquals("p-copia", copia.name)
        assertEquals("novo", File(copia, "a.txt").readText())
        assertTrue(falha { ProjectFolders.copiar(origem, File(origem, "sub").apply { mkdirs() }) })
    }

    @Test fun protegeAsPastasDeTopo() {
        val raiz = tmp.newFolder("sd")
        val projetos = File(raiz, "JulogicStudio").apply { mkdirs() }
        assertTrue(ProjectFolders.protegida(raiz, raiz, projetos))
        assertTrue(ProjectFolders.protegida(File(raiz, "Download"), raiz, projetos))
        assertTrue(ProjectFolders.protegida(projetos, raiz, projetos))
        assertFalse(ProjectFolders.protegida(File(projetos, "x"), raiz, projetos))
    }
}
