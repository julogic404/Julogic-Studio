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
import kotlin.test.assertTrue

class ProjectTreeTest {
    private fun f(path: String) =
        ProjectFile(name = path, type = FileType.fromExtension(ProjectPaths.extension(path)), content = "")

    @Test fun `pastas primeiro, depois ficheiros, ordem alfabetica`() {
        val rows = ProjectTree.flatten(
            files = listOf(f("zeta.js"), f("Alpha.html"), f("css/a.css"), f("js/app.js")),
            folders = emptySet(), assets = emptySet(), expanded = emptySet()
        )
        assertEquals(listOf("css", "js", "Alpha.html", "zeta.js"), rows.map { it.name })
        assertTrue(rows[0].isFolder && rows[1].isFolder)
    }

    @Test fun `so desce em pastas expandidas e indenta`() {
        val files = listOf(f("css/a.css"), f("css/sub/b.css"), f("index.html"))
        val collapsed = ProjectTree.flatten(files, emptySet(), emptySet(), emptySet())
        assertEquals(listOf("css", "index.html"), collapsed.map { it.name })

        val open = ProjectTree.flatten(files, emptySet(), emptySet(), setOf("css", "css/sub"))
        assertEquals(listOf("css", "sub", "b.css", "a.css", "index.html"), open.map { it.name })
        assertEquals(listOf(0, 1, 2, 1, 0), open.map { it.depth })
    }

    @Test fun `mostra pastas vazias e assets`() {
        val rows = ProjectTree.flatten(
            files = listOf(f("index.html")),
            folders = setOf("vazia"),
            assets = setOf("img/logo.png"),
            expanded = setOf("img")
        )
        assertEquals(listOf("img", "logo.png", "vazia", "index.html"), rows.map { it.name })
        assertTrue(rows[1].isAsset)
        assertEquals(0, rows[2].childCount)
        assertEquals(1, rows[0].childCount)
    }
}
