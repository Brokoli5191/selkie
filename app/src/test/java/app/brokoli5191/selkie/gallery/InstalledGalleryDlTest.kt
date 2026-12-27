package app.brokoli5191.selkie.gallery

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class InstalledGalleryDlTest {
    @get:Rule val folder = TemporaryFolder()

    private val root
        get() = File(folder.root, "gallery-dl")

    private fun InstalledGalleryDl.install(
        version: String,
        fill: suspend (File) -> Unit = {},
    ): File = runBlocking {
        val packages = listOf(InstalledPackage("gallery-dl", version, "abc"))
        replace(packages) { folder ->
            File(folder, "code.py").writeText(version)
            fill(folder)
        }
        use { it }
    }

    private fun installations(): List<String> = File(root, "versions").list().orEmpty().sorted()

    @Test
    fun `there is none in the beginning`() {
        val installed = InstalledGalleryDl(root)

        assertNull(installed.version.value)
        assertEquals(emptyList<InstalledPackage>(), installed.packages)
        assertThrows(GalleryDlMissingException::class.java) { runBlocking { installed.use {} } }
    }

    @Test
    fun `the next start finds what was installed`() {
        val target = InstalledGalleryDl(root).install("1.32.23")

        val installed = InstalledGalleryDl(root)

        assertEquals("1.32.23", installed.version.value)
        assertEquals(target, runBlocking { installed.use { it } })
        assertEquals(listOf("gallery-dl"), installed.packages.map { it.name })
    }

    @Test
    fun `an update takes the place of the old version`() {
        val installed = InstalledGalleryDl(root)
        installed.install("1.0")
        installed.install("1.1")

        assertEquals("1.1", installed.version.value)
        assertEquals(1, installations().size)
        assertEquals("1.1", runBlocking { installed.use { File(it, "code.py").readText() } })
    }

    @Test
    fun `a running process keeps its files until it has ended`() = runBlocking {
        val installed = InstalledGalleryDl(root)
        installed.install("1.0")
        val end = CompletableDeferred<Unit>()
        val process = async {
            installed.use { packages ->
                end.await()
                File(packages, "code.py").readText()
            }
        }
        yield()

        installed.install("1.1")
        assertEquals(2, installations().size)
        end.complete(Unit)

        assertEquals("1.0", process.await())
        assertEquals(1, installations().size)
        assertEquals("1.1", installed.version.value)
    }

    @Test
    fun `an update that fails changes nothing`() {
        val installed = InstalledGalleryDl(root)
        installed.install("1.0")

        assertThrows(IOException::class.java) {
            installed.install("1.1") { throw IOException("No space left on device") }
        }

        assertEquals("1.0", installed.version.value)
        assertEquals("1.0", InstalledGalleryDl(root).version.value)
        assertEquals(1, installations().size)
    }

    @Test
    fun `an installation that was not completed counts for nothing`() {
        InstalledGalleryDl(root).install("1.0")
        File(root, "versions/1.1-1").mkdirs()
        File(root, "versions/1.1-1/code.py").writeText("half")

        val afterwards = InstalledGalleryDl(root)
        assertEquals("1.0", afterwards.version.value)

        afterwards.deleteLeftovers()
        assertEquals(1, installations().size)
    }

    @Test
    fun `a process that ends does not take the files of an update with it`() {
        val installed = InstalledGalleryDl(root)
        installed.install("1.0")

        installed.install("1.1") { folder ->
            installed.use {}
            assertTrue(File(folder, "code.py").exists())
        }

        assertEquals("1.1", installed.version.value)
    }

    @Test
    fun `the same version can be installed again`() {
        val installed = InstalledGalleryDl(root)
        val first = installed.install("1.0")
        val second = installed.install("1.0")

        assertFalse(first == second)
        assertTrue(second.isDirectory)
        assertFalse(first.exists())
    }

    @Test
    fun `nothing is left after the removal`() {
        val installed = InstalledGalleryDl(root)
        installed.install("1.0")
        installed.home.mkdirs()
        File(installed.home, "cache").writeText("session")

        installed.remove()

        assertNull(installed.version.value)
        assertEquals(emptyList<File>(), root.walk().filter { it.isFile }.toList())
        assertNull(InstalledGalleryDl(root).version.value)
    }

    @Test
    fun `a damaged list counts as not installed`() {
        val target = InstalledGalleryDl(root).install("1.0")
        File(target, "packages.json").writeText("[{")

        assertNull(InstalledGalleryDl(root).version.value)
    }
}
