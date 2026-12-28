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
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProjectStorageTest {

    private fun <T> withTempDir(block: (File) -> T): T {
        val dir = Files.createTempDirectory("jls-test").toFile()
        try {
            return block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun File.write(rel: String, text: String) {
        val f = File(this, rel)
        f.parentFile?.mkdirs()
        f.writeText(text)
    }

    private fun File.writeBytes(rel: String, bytes: ByteArray) {
        val f = File(this, rel)
        f.parentFile?.mkdirs()
        f.writeBytes(bytes)
    }

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x00, 0x01, 0x02, 0x03)
    private val latin1 = "<p>caf\u00E9</p>".toByteArray(Charsets.ISO_8859_1) // não é UTF-8 válido

    private fun populate(root: File) {
        root.write("index.html", "<h1>oi</h1>")
        root.write("css/main.css", "body{}")
        root.write("api/notes.php", "<?php echo 1;")
        root.writeBytes("img/logo.png", png)
        root.writeBytes("legacy.html", latin1)
        root.write(".git/config", "[core]")
        root.write("node_modules/x/index.js", "x")
    }

    @Test fun `scan separa texto editavel de assets e ignora reservados`() = withTempDir { root ->
        populate(root)
        val snap = ProjectStorage.scan(root)!!
        assertEquals(setOf("index.html", "css/main.css", "api/notes.php"), snap.files.map { it.name }.toSet())
        assertEquals(setOf("img/logo.png", "legacy.html"), snap.assets)
        assertTrue("css" in snap.folders && "img" in snap.folders && "api" in snap.folders)
        assertFalse(snap.folders.any { it.startsWith(".git") || it.startsWith("node_modules") })
        assertEquals(FileType.TEXT, snap.files.first { it.name == "api/notes.php" }.type)
    }

    @Test fun `REGRESSAO - guardar nunca apaga ficheiros que a app nao conhecia`() = withTempDir { root ->
        populate(root)
        val snap = ProjectStorage.scan(root)!!
        // Simula o editar+guardar (e o onPause) várias vezes
        repeat(3) {
            ProjectStorage.save(root, snap.files, snap.folders, snap.assets, snap.knownOnDisk)
        }
        assertContentEquals(png, File(root, "img/logo.png").readBytes())
        assertContentEquals(latin1, File(root, "legacy.html").readBytes())
        assertTrue(File(root, ".git/config").isFile)
        assertTrue(File(root, "node_modules/x/index.js").isFile)
        assertEquals("<?php echo 1;", File(root, "api/notes.php").readText())
    }

    @Test fun `REGRESSAO - sem estado previo nada e apagado`() = withTempDir { root ->
        populate(root)
        ProjectStorage.save(
            root,
            listOf(ProjectFile(name = "index.html", type = FileType.HTML, content = "novo")),
            emptySet(), emptySet(), previouslyKnown = emptySet()
        )
        assertEquals("novo", File(root, "index.html").readText())
        assertTrue(File(root, "css/main.css").isFile)
        assertTrue(File(root, "img/logo.png").isFile)
    }

    @Test fun `eliminar ficheiro no modelo apaga so esse ficheiro`() = withTempDir { root ->
        populate(root)
        val snap = ProjectStorage.scan(root)!!
        val files = snap.files.filter { it.name != "css/main.css" }
        val result = ProjectStorage.save(root, files, snap.folders, snap.assets, snap.knownOnDisk)
        assertFalse(File(root, "css/main.css").exists())
        assertTrue(File(root, "css").isDirectory) // pasta explícita mantém-se
        assertTrue(File(root, "index.html").isFile)
        assertTrue(File(root, "img/logo.png").isFile)
        assertFalse("css/main.css" in result.knownOnDisk)
    }

    @Test fun `eliminar pasta remove-a se ficar vazia e preserva conteudo desconhecido`() = withTempDir { root ->
        populate(root)
        root.write("css/.segredo", "x") // nome válido mas extensão desconhecida -> asset
        var snap = ProjectStorage.scan(root)!!
        // elimina pasta "api" (só texto) e "css" (contém um asset)
        val files = snap.files.toMutableList(); val folders = snap.folders.toMutableSet(); val assets = snap.assets.toMutableSet()
        ProjectOps.delete(files, folders, assets, "api")
        ProjectOps.delete(files, folders, assets, "css")
        ProjectStorage.save(root, files, folders, assets, snap.knownOnDisk)
        assertFalse(File(root, "api").exists())
        assertFalse(File(root, "css").exists()) // o asset também foi removido de propósito pelo utilizador
        assertTrue(File(root, "img/logo.png").isFile)
        snap = ProjectStorage.scan(root)!!
        assertFalse(snap.files.any { it.name.startsWith("api/") })
    }

    @Test fun `pasta com conteudo oculto desconhecido nao e apagada`() = withTempDir { root ->
        root.write("a/x.js", "1")
        root.write("a/.git/HEAD", "ref")
        val snap = ProjectStorage.scan(root)!!
        val files = snap.files.toMutableList(); val folders = snap.folders.toMutableSet(); val assets = snap.assets.toMutableSet()
        ProjectOps.delete(files, folders, assets, "a")
        ProjectStorage.save(root, files, folders, assets, snap.knownOnDisk)
        assertFalse(File(root, "a/x.js").exists())
        assertTrue(File(root, "a/.git/HEAD").isFile)
    }

    @Test fun `renomear pasta move ficheiros em disco`() = withTempDir { root ->
        root.write("css/a.css", "a")
        root.write("css/sub/b.css", "b")
        val snap = ProjectStorage.scan(root)!!
        val files = snap.files.toMutableList(); val folders = snap.folders.toMutableSet(); val assets = snap.assets.toMutableSet()
        assertTrue(ProjectOps.rename(files, folders, assets, "css", "estilos").ok)
        ProjectStorage.save(root, files, folders, assets, snap.knownOnDisk)
        assertEquals("a", File(root, "estilos/a.css").readText())
        assertEquals("b", File(root, "estilos/sub/b.css").readText())
        assertFalse(File(root, "css").exists())
    }

    @Test fun `renomear so capitalizacao nao apaga o ficheiro`() = withTempDir { root ->
        root.write("a.js", "1")
        val snap = ProjectStorage.scan(root)!!
        val files = snap.files.toMutableList(); val folders = snap.folders.toMutableSet(); val assets = snap.assets.toMutableSet()
        ProjectOps.rename(files, folders, assets, "a.js", "A.js")
        ProjectStorage.save(root, files, folders, assets, snap.knownOnDisk)
        val names = root.list()!!.toSet()
        assertTrue("A.js" in names || "a.js" in names)
        val survivor = File(root, if ("A.js" in names) "A.js" else "a.js")
        assertEquals("1", survivor.readText())
    }

    @Test fun `caminhos maliciosos sao rejeitados antes de escrever`() = withTempDir { root ->
        val good = ProjectFile(name = "ok.html", type = FileType.HTML, content = "1")
        val bad = ProjectFile(name = "../fora.html", type = FileType.HTML, content = "2")
        assertFailsWith<IOException> {
            ProjectStorage.save(root, listOf(good, bad), emptySet(), emptySet(), emptySet())
        }
        assertFalse(File(root, "ok.html").exists()) // validou tudo antes de escrever
        assertFalse(File(root.parentFile, "fora.html").exists())
    }

    @Test fun `entradas suspeitas no estado previo nunca saem da pasta do projeto`() = withTempDir { root ->
        val outside = File(root.parentFile, "jls-alvo-${System.nanoTime()}.txt")
        outside.writeText("intacto")
        try {
            ProjectStorage.save(
                root, emptyList(), emptySet(), emptySet(),
                previouslyKnown = setOf("../${outside.name}")
            )
            assertEquals("intacto", outside.readText())
        } finally {
            outside.delete()
        }
    }

    @Test fun `nao reescreve ficheiros sem alteracoes e nao deixa temporarios`() = withTempDir { root ->
        root.write("index.html", "x")
        val snap = ProjectStorage.scan(root)!!
        val result = ProjectStorage.save(root, snap.files, snap.folders, snap.assets, snap.knownOnDisk)
        assertEquals(0, result.filesWritten)
        snap.files[0].content = "y"
        assertEquals(1, ProjectStorage.save(root, snap.files, snap.folders, snap.assets, snap.knownOnDisk).filesWritten)
        assertFalse(root.list()!!.any { it.endsWith(".jls-tmp") })
    }

    @Test fun `symlinks nao sao seguidos`() = withTempDir { root ->
        val outside = Files.createTempDirectory("jls-out").toFile()
        try {
            File(outside, "segredo.txt").writeText("s")
            try {
                Files.createSymbolicLink(File(root, "link").toPath(), outside.toPath())
            } catch (e: Exception) {
                return@withTempDir // sistema sem symlinks: teste não aplicável
            }
            root.write("index.html", "x")
            val snap = ProjectStorage.scan(root)!!
            assertEquals(listOf("index.html"), snap.files.map { it.name })
            assertFalse(snap.assets.any { it.startsWith("link") })
        } finally {
            outside.deleteRecursively()
        }
    }

    @Test fun `resolveExisting devolve so ficheiros dentro do projeto`() = withTempDir { root ->
        populate(root)
        assertEquals("logo.png", ProjectStorage.resolveExisting(root, "img/logo.png")?.name)
        assertEquals("index.html", ProjectStorage.resolveExisting(root, "/index.html")?.name)
        assertEquals(null, ProjectStorage.resolveExisting(root, "img"))            // pasta
        assertEquals(null, ProjectStorage.resolveExisting(root, "nao/existe.png")) // inexistente
        assertEquals(null, ProjectStorage.resolveExisting(root, "../fora.txt"))    // escapa
        assertEquals(null, ProjectStorage.resolveExisting(root, ".git/config"))    // reservado
    }

    @Test fun `resolveExisting nao segue symlinks para fora do projeto`() = withTempDir { root ->
        val outside = Files.createTempDirectory("jls-out").toFile()
        try {
            File(outside, "segredo.txt").writeText("s")
            try {
                Files.createSymbolicLink(File(root, "link").toPath(), outside.toPath())
            } catch (e: Exception) {
                return@withTempDir
            }
            assertEquals(null, ProjectStorage.resolveExisting(root, "link/segredo.txt"))
        } finally {
            outside.deleteRecursively()
        }
    }
}
