package ao.julogic.codestudio.model

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LazyLoadingTest {
    private lateinit var root: File

    @BeforeTest
    fun setUp() {
        root = createTempDirectory("lazy").toFile()
        TextCache.clear()
    }

    @AfterTest
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun write(path: String, text: String) = File(root, path).apply {
        parentFile.mkdirs()
        writeText(text)
    }

    private fun save(dir: File, files: List<ProjectFile>, snap: ProjectSnapshot) =
        ProjectStorage.save(dir, files, snap.folders, snap.assets, snap.knownOnDisk)

    @Test
    fun scanDoesNotReadAndSaveLeavesUnreadFilesAlone() {
        write("index.html", "a")
        write("js/app.js", "b")
        val snap = ProjectStorage.scan(root, lazy = true)!!
        assertTrue(snap.files.none { it.isLoaded })
        assertEquals(0, save(root, snap.files, snap).filesWritten)
        assertTrue(snap.files.none { it.isLoaded })
        assertEquals("b", File(root, "js/app.js").readText())
    }

    @Test
    fun swappedNamesKeepTheRightContent() {
        write("a.js", "A")
        write("b.js", "B")
        val snap = ProjectStorage.scan(root, lazy = true)!!
        val (a, b) = snap.files
        save(root, listOf(a.copy(name = "b.js"), b.copy(name = "a.js")), snap)
        assertEquals("B", File(root, "a.js").readText())
        assertEquals("A", File(root, "b.js").readText())
    }

    @Test
    fun saveToAnotherFolderCopiesEverything() {
        write("index.html", "a")
        File(root, "bin.txt").writeBytes(byteArrayOf(-1, 0, 5))
        val snap = ProjectStorage.scan(root, lazy = true)!!
        val other = File(root, "copia")
        ProjectStorage.save(other, snap.files, emptySet(), emptySet(), emptySet())
        assertEquals("a", File(other, "index.html").readText())
        assertEquals(listOf<Byte>(-1, 0, 5), File(other, "bin.txt").readBytes().toList())
    }

    @Test
    fun binaryFileWithTextNameIsNeverOverwritten() {
        File(root, "bin.txt").writeBytes(byteArrayOf(-1, 0, 5))
        val snap = ProjectStorage.scan(root, lazy = true)!!
        assertEquals("", snap.files.single().content)
        assertTrue(snap.files.single().loadFailed)
        save(root, snap.files, snap)
        assertEquals(3L, File(root, "bin.txt").length())
    }

    @Test
    fun editingACopyDoesNotChangeTheOriginal() {
        write("a.js", "A")
        val original = ProjectStorage.scan(root, lazy = true)!!.files.single()
        val copy = original.copy()
        copy.content = "novo"
        assertEquals("A", original.content)
        assertFalse(copy.source != null)
    }

    @Test
    fun packSurvivesAndChangedFilesAreReadAgain() {
        val file = write("a.js", "A")
        assertEquals("A", TextCache.read(file))
        val pack = File(root, ".cache/p.pack")
        TextCache.savePack(pack, listOf(file))
        TextCache.clear()
        TextCache.loadPack(pack)
        assertEquals("A", TextCache.read(file))
        file.writeText("mais longo")
        assertEquals("mais longo", TextCache.read(file))
    }
}
