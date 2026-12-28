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
import kotlin.test.assertNull

class ProjectPathsTest {

    @Test fun `normalize aceita caminhos simples e limpa separadores`() {
        assertEquals("index.html", ProjectPaths.normalize("index.html"))
        assertEquals("css/main.css", ProjectPaths.normalize("  ./css//main.css "))
        assertEquals("css/main.css", ProjectPaths.normalize("/css/main.css"))
        assertEquals("css/main.css", ProjectPaths.normalize("css\\main.css"))
        assertEquals(".gitignore", ProjectPaths.normalize(".gitignore"))
    }

    @Test fun `normalize rejeita tentativas de escapar e nomes invalidos`() {
        assertNull(ProjectPaths.normalize("../fora.txt"))
        assertNull(ProjectPaths.normalize("a/../../b"))
        assertNull(ProjectPaths.normalize("a/b/.."))
        assertNull(ProjectPaths.normalize(""))
        assertNull(ProjectPaths.normalize("   "))
        assertNull(ProjectPaths.normalize("a:b.txt"))
        assertNull(ProjectPaths.normalize("a*.txt"))
        assertNull(ProjectPaths.normalize("fim."))
        assertNull(ProjectPaths.normalize(".git/config"))
        assertNull(ProjectPaths.normalize("node_modules/x.js"))
        assertNull(ProjectPaths.normalize("a\u0000b"))
    }

    @Test fun `normalize limita profundidade`() {
        val ok = (1..ProjectPaths.MAX_DEPTH).joinToString("/") { "d$it" }
        val tooDeep = ok + "/x"
        assertEquals(ok, ProjectPaths.normalize(ok))
        assertNull(ProjectPaths.normalize(tooDeep))
    }

    @Test fun `ancestors e parent`() {
        assertEquals(listOf("a", "a/b"), ProjectPaths.ancestors("a/b/c.js"))
        assertEquals(emptyList(), ProjectPaths.ancestors("c.js"))
        assertEquals("a/b", ProjectPaths.parent("a/b/c.js"))
        assertEquals("", ProjectPaths.parent("c.js"))
    }

    @Test fun `resolveReference relativo a pasta do documento`() {
        assertEquals("css/a.css", ProjectPaths.resolveReference("", "css/a.css"))
        assertEquals("css/a.css", ProjectPaths.resolveReference("", "./css/a.css?v=2#x"))
        assertEquals("css/a.css", ProjectPaths.resolveReference("pages", "../css/a.css"))
        assertEquals("pages/js/app.js", ProjectPaths.resolveReference("pages", "js/app.js"))
        assertEquals("css/a.css", ProjectPaths.resolveReference("pages", "/css/a.css"))
    }

    @Test fun `resolveReference ignora externos e rejeita sair da raiz`() {
        assertNull(ProjectPaths.resolveReference("", "https://cdn.x.com/a.js"))
        assertNull(ProjectPaths.resolveReference("", "//cdn.x.com/a.js"))
        assertNull(ProjectPaths.resolveReference("", "data:text/css,a{}"))
        assertNull(ProjectPaths.resolveReference("", "../a.css"))
        assertNull(ProjectPaths.resolveReference("", "#topo"))
    }

    @Test fun `pickEntryHtml prefere index na raiz`() {
        val files = listOf(
            ProjectFile(name = "pages/about.html", type = FileType.HTML, content = ""),
            ProjectFile(name = "pages/index.html", type = FileType.HTML, content = ""),
            ProjectFile(name = "home.html", type = FileType.HTML, content = ""),
            ProjectFile(name = "index.html", type = FileType.HTML, content = "")
        )
        assertEquals("index.html", ProjectPaths.pickEntryHtml(files)?.name)
        assertEquals("home.html", ProjectPaths.pickEntryHtml(files.filter { it.name != "index.html" })?.name)
        assertNull(ProjectPaths.pickEntryHtml(emptyList()))
    }

    @Test fun `toUrlPath codifica por segmento`() {
        assertEquals("css/main-1.css", ProjectPaths.toUrlPath("css/main-1.css"))
        assertEquals("Meu%20Ficheiro.js", ProjectPaths.toUrlPath("Meu Ficheiro.js"))
        assertEquals("a/%C3%A7.js", ProjectPaths.toUrlPath("a/\u00E7.js"))
        assertEquals("a%23b/c%3Fd.txt", ProjectPaths.toUrlPath("a#b/c?d.txt"))
    }
}
