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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProjectOpsTest {
    private val files = mutableListOf<ProjectFile>()
    private val folders = linkedSetOf<String>()
    private val assets = linkedSetOf<String>()

    private fun file(path: String, content: String = "") =
        files.add(ProjectFile(name = path, type = FileType.fromExtension(ProjectPaths.extension(path)), content = content))

    @Test fun `criar ficheiro em pasta nova infere o tipo`() {
        val r = ProjectOps.createFile(files, folders, assets, "css/main.css")
        assertTrue(r.ok)
        assertEquals("css/main.css", files.single().name)
        assertEquals(FileType.CSS, files.single().type)
        assertEquals(FileType.TEXT, FileType.fromExtension("php"))
    }

    @Test fun `criar rejeita duplicados sem distinguir maiusculas`() {
        file("Index.html")
        assertFalse(ProjectOps.createFile(files, folders, assets, "index.html").ok)
        assertEquals(1, files.size)
    }

    @Test fun `criar rejeita pasta dentro de ficheiro e nomes maliciosos`() {
        file("a.txt")
        assertFalse(ProjectOps.createFile(files, folders, assets, "a.txt/b.js").ok)
        assertFalse(ProjectOps.createFile(files, folders, assets, "../x.js").ok)
        assertFalse(ProjectOps.createFolder(files, folders, assets, "a.txt").ok)
    }

    @Test fun `renomear ficheiro mantem o id e actualiza o tipo`() {
        file("a.txt", "x")
        val id = files[0].id
        val r = ProjectOps.rename(files, folders, assets, "a.txt", "src/a.js")
        assertTrue(r.ok)
        assertEquals(id, files[0].id)
        assertEquals("src/a.js", files[0].name)
        assertEquals(FileType.JS, files[0].type)
        assertEquals("x", files[0].content)
    }

    @Test fun `renomear para nome existente falha`() {
        file("a.js"); file("b.js")
        assertFalse(ProjectOps.rename(files, folders, assets, "a.js", "b.js").ok)
        assertEquals(listOf("a.js", "b.js"), files.map { it.name })
    }

    @Test fun `mudar so a capitalizacao e permitido`() {
        file("a.js")
        assertTrue(ProjectOps.rename(files, folders, assets, "a.js", "A.js").ok)
        assertEquals("A.js", files[0].name)
    }

    @Test fun `renomear pasta move descendentes e pastas explicitas`() {
        file("css/a.css"); file("css/sub/b.css"); file("index.html")
        folders.add("css"); folders.add("css/sub"); folders.add("css/vazia")
        val ids = files.map { it.id }
        val r = ProjectOps.rename(files, folders, assets, "css", "estilos")
        assertTrue(r.ok)
        assertEquals(listOf("estilos/a.css", "estilos/sub/b.css", "index.html"), files.map { it.name })
        assertEquals(ids, files.map { it.id })
        assertEquals(setOf("estilos", "estilos/sub", "estilos/vazia"), folders)
    }

    @Test fun `pasta nao pode ir para dentro de si propria`() {
        file("a/x.js")
        assertFalse(ProjectOps.rename(files, folders, assets, "a", "a/b").ok)
        assertEquals("a/x.js", files[0].name)
    }

    @Test fun `pasta com assets nao se move`() {
        file("img/info.txt"); assets.add("img/logo.png")
        val r = ProjectOps.rename(files, folders, assets, "img", "imagens")
        assertFalse(r.ok)
        assertEquals("img/info.txt", files[0].name)
        assertTrue("img/logo.png" in assets)
    }

    @Test fun `eliminar pasta remove tudo o que esta dentro`() {
        file("a/x.js"); file("a/b/y.js"); file("a2/z.js"); file("a.js")
        folders.add("a"); folders.add("a/b"); folders.add("a2")
        assets.add("a/p.png"); assets.add("a2/q.png")
        ProjectOps.delete(files, folders, assets, "a")
        assertEquals(listOf("a2/z.js", "a.js"), files.map { it.name })
        assertEquals(setOf("a2"), folders)
        assertEquals(setOf("a2/q.png"), assets)
    }
}
