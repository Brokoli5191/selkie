package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.engine.ProcessOutput
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GalleryDlInstallerTest {
    @get:Rule val pyPi = FakePyPi()
    @get:Rule val folder = TemporaryFolder()

    private val http = OkHttpClient()
    private lateinit var root: File
    private lateinit var installed: InstalledGalleryDl
    private lateinit var installer: GalleryDlInstaller

    /** What the device does with the unpacked files. */
    private var starts: suspend (File) -> Boolean = { true }
    private val compiled = mutableListOf<File>()

    private val python =
        object : GalleryDlInstaller.Python {
            override suspend fun version() = PackageVersion.parse("3.12.11")!!

            override suspend fun compile(packages: File) {
                compiled += packages
            }

            override suspend fun tryOut(packages: File) =
                ProcessOutput(if (starts(packages)) 0 else 1, stderr = "Segmentation fault")
        }

    @Before
    fun setUp() {
        root = File(folder.root, "gallery-dl")
        installed = InstalledGalleryDl(root)
        val downloads = File(folder.root, "downloads")
        installer = GalleryDlInstaller(http, PyPi(http, pyPi.address), installed, python, downloads)
        pyPi.publish("gallery-dl", "1.32.23", listOf("requests>=2.11.0"))
        pyPi.publish("requests", "2.34.2")
        pyPi.publish("pysocks", "1.7.1")
    }

    private fun install(): Boolean = runBlocking { installer.install() }

    private fun files(): List<String> = runBlocking {
        installed.use { packages ->
            packages
                .walk()
                .filter(File::isFile)
                .map { it.toRelativeString(packages) }
                .sorted()
                .toList()
        }
    }

    private fun assertNothingLeft() {
        assertFalse(File(folder.root, "downloads").exists())
        assertTrue(File(root, "versions").list().orEmpty().size <= 1)
    }

    @Test
    fun `unpacks all packages into one folder`() {
        assertTrue(install())

        assertEquals("1.32.23", installed.version.value)
        assertEquals(
            listOf(
                "gallery_dl/__init__.py",
                "packages.json",
                "pysocks/__init__.py",
                "requests/__init__.py",
            ),
            files(),
        )
        assertEquals(1, compiled.size)
        assertNothingLeft()
    }

    @Test
    fun `does nothing if everything is up to date`() {
        install()
        pyPi.requests.clear()

        assertFalse(install())

        assertTrue(pyPi.requests.none { it.startsWith("/files/") })
    }

    @Test
    fun `a new version of a helper is an update as well`() {
        install()
        pyPi.publish("requests", "2.35.0")

        assertTrue(install())

        assertTrue(installed.packages.any { it.name == "requests" && it.version == "2.35.0" })
        assertNothingLeft()
    }

    @Test
    fun `a file with the wrong checksum is never unpacked`() {
        pyPi.publish("requests", "2.35.0", sha256 = "0".repeat(64))

        val error = assertThrows(IOException::class.java) { install() }

        assertTrue(error.message, "checksum" in error.message.orEmpty())
        assertNull(installed.version.value)
        assertNothingLeft()
    }

    @Test
    fun `the old version stays if the new one does not start`() {
        install()
        pyPi.publish("gallery-dl", "2.0", listOf("requests"))
        starts = { false }

        val error = assertThrows(IOException::class.java) { install() }

        assertEquals(
            "gallery-dl 2.0 does not start on this device (exit code 1)\nSegmentation fault",
            error.message,
        )
        assertEquals("1.32.23", installed.version.value)
        assertEquals(
            "# 1.32.23",
            runBlocking { installed.use { File(it, "gallery_dl/__init__.py").readText() } },
        )
        assertNothingLeft()
    }

    @Test
    fun `a file cannot leave its folder`() {
        pyPi.publish("requests", "2.35.0", content = FakePyPi.wheel("../../evil.py" to "x"))

        assertThrows(IOException::class.java) { install() }

        assertTrue(folder.root.walk().none { it.name == "evil.py" })
        assertNull(installed.version.value)
        assertNothingLeft()
    }

    @Test
    fun `leaves out what is meant for a computer but keeps the licenses`() {
        pyPi.publish(
            "requests",
            "2.35.0",
            content =
                FakePyPi.wheel(
                    "requests/__init__.py" to "",
                    "requests-2.35.0.dist-info/licenses/LICENSE" to "Apache",
                    "requests-2.35.0.data/data/share/man/man1/requests.1" to "",
                ),
        )
        install()

        assertTrue("requests-2.35.0.dist-info/licenses/LICENSE" in files())
        assertTrue(files().none { ".data" in it })
    }

    @Test
    fun `an interrupted download leaves nothing behind`() {
        pyPi.intercept = { path ->
            if ("requests-" in path) MockResponse().setResponseCode(503) else null
        }

        assertThrows(IOException::class.java) { install() }
        assertNull(installed.version.value)
        assertNothingLeft()

        pyPi.intercept = { null }
        assertTrue(install())
    }

    @Test
    fun `whoever calls while it is running waits for the result`() = runBlocking {
        val begun = CompletableDeferred<Unit>()
        val end = CompletableDeferred<Unit>()
        starts = {
            begun.complete(Unit)
            end.await()
            true
        }
        val calls = List(2) { async { installer.install() } }
        begun.await()
        end.complete(Unit)

        assertEquals(listOf(true, false), calls.awaitAll())
        assertEquals("1.32.23", installed.version.value)
    }
}
