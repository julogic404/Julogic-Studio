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
