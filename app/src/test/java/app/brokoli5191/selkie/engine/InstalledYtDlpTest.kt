package app.brokoli5191.selkie.engine

import java.io.File
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class InstalledYtDlpTest {
    @get:Rule val folder = TemporaryFolder()

    private lateinit var file: File

    @Before
    fun setUp() {
        file = File(folder.root, "engine/yt-dlp")
    }

    /** What the app sees after it was closed and started again. */
    private fun open() = InstalledYtDlp(file)

    private fun candidate(content: String) = folder.newFile().apply { writeText(content) }

    private fun install(content: String, version: String) =
        open().apply { replace(candidate(content), version) }

    @Test
    fun `remembers the version across starts of the app`() {
        install("new", "2026.12.12")

        assertEquals("2026.12.12", open().version.value)
        assertEquals("new", file.readText())
    }

    @Test
    fun `a candidate that has disappeared leaves everything as it was`() {
        val installed = install("old", "2026.11.01")

        // Android may empty the cache while the update waits for a download to end.
        assertThrows(IOException::class.java) {
            installed.replace(File(folder.root, "gone"), "2026.12.12")
        }

        assertEquals("old", file.readText())
        assertEquals("2026.11.01", installed.version.value)
        assertEquals("2026.11.01", open().version.value)
    }

    @Test
    fun `the version belongs to the file in use even if it cannot be noted`() {
        val installed = install("old", "2026.11.01")
        // Stands for a full disk or any other reason why the second file cannot be written.
        File(file.path + ".version").run {
            delete()
            mkdir()
        }

        runCatching { installed.replace(candidate("new"), "2026.12.12") }

        val expected = if (file.readText() == "new") "2026.12.12" else "2026.11.01"
        assertEquals(expected, installed.version.value)
    }

    @Test
    fun `the first start installs the bundled file`() {
        val installed = open()
        assertEquals("", installed.version.value)

        installed.replaceIfOlder("2026.12.12") { "bundled".byteInputStream() }

        assertEquals("bundled", file.readText())
        assertEquals("2026.12.12", installed.version.value)
    }

    @Test
    fun `a file of unknown version is replaced by the bundled one`() {
        // The library copies its file without noting a version, and may have been interrupted.
        file.parentFile?.mkdirs()
        file.writeText("half a fi")

        open().replaceIfOlder("2026.12.12") { "bundled".byteInputStream() }

        assertEquals("bundled", file.readText())
    }

    @Test
    fun `an update of the app brings a newer file along`() {
        install("old", "2026.11.01").replaceIfOlder("2026.12.12") { "bundled".byteInputStream() }

        assertEquals("bundled", file.readText())
        assertEquals("2026.12.12", open().version.value)
        assertEquals(2, file.parentFile?.list()?.size)
    }

    @Test
    fun `an update of the app does not undo a nightly build`() {
        val installed = install("nightly", "2026.12.12.232717")

        installed.replaceIfOlder("2026.12.12") { error("Need not be opened") }

        assertEquals("nightly", file.readText())
        assertEquals("2026.12.12.232717", installed.version.value)
    }

    @Test
    fun `a bundled file that cannot be read leaves the old one in use`() {
        val installed = install("old", "2026.11.01")
        val broken =
            object : InputStream() {
                private var left = 3

                override fun read(): Int = if (left-- > 0) 'x'.code else throw IOException("Broken")
            }

        assertThrows(IOException::class.java) { installed.replaceIfOlder("2026.12.12") { broken } }

        assertEquals("old", file.readText())
        assertEquals("2026.11.01", installed.version.value)
    }

    @Test
    fun `starts over after it was interrupted while copying the bundled file`() {
        install("old", "2026.11.01")
        File(file.path + ".new").writeText("longer than the whole bundled file")

        open().replaceIfOlder("2026.12.12") { "bundled".byteInputStream() }

        assertEquals("bundled", file.readText())
    }

    @Test
    fun `versions are compared as numbers`() {
        assertTrue(compareYtDlpVersions("2026.12.12", "2026.9.30") > 0)
        assertTrue(compareYtDlpVersions("2025.12.31", "2026.01.01") < 0)
        assertEquals(0, compareYtDlpVersions("2026.01.05", "2026.1.5"))
    }

    @Test
    fun `a nightly build is newer than the stable release of the same day`() {
        assertTrue(compareYtDlpVersions("2026.12.12.232717", "2026.12.12") > 0)
        assertTrue(compareYtDlpVersions("2026.12.12.232717", "2026.12.13") < 0)
    }

    @Test
    fun `an unknown version is older than any other`() {
        assertTrue(compareYtDlpVersions("", "2026.12.12") < 0)
        assertTrue(compareYtDlpVersions("garbage", "2026.12.12") < 0)
    }
}
