package app.brokoli5191.selkie.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.BuildConfig
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PythonRuntimeTest {
    @get:Rule val nativeLibraries = TemporaryFolder()

    /**
     * Stands for Python: prints its arguments and the part of its environment that matters. If the
     * file that was packed with it is missing, it ends like a program that Android cannot load.
     */
    private val script =
        """
        #!/bin/sh
        if [ ! -e "${'$'}{PYTHONHOME%/usr}/empty" ]; then
          echo "CANNOT LINK EXECUTABLE \"${'$'}0\": library \"libandroid-support.so\" not found" >&2
          exit 1
        fi
        for argument; do echo "${'$'}argument"; done
        for name in LD_LIBRARY_PATH SSL_CERT_FILE PATH PYTHONHOME HOME TMPDIR; do
          eval "echo ${'$'}name=\${'$'}${'$'}name"
        done
        """
            .trimIndent()

    private fun installFakePython(context: Context, script: String = this.script) {
        context.applicationInfo.nativeLibraryDir = nativeLibraries.root.path
        // The library remembers what another test has done.
        forgetPackages(context)
        nativeLibraries.newFile("libpython.so").run {
            writeText(script)
            setExecutable(true)
        }
        for (name in listOf("python", "ffmpeg", "aria2c")) {
            ZipOutputStream(nativeLibraries.newFile("lib$name.zip.so").outputStream()).use {
                it.putNextEntry(ZipEntry("empty"))
            }
        }
    }

    @Test
    fun `unpacks yt-dlp and what starts it`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        installFakePython(context)
        val runtime = PythonRuntime(context)
        val ytDlp = InstalledYtDlp(runtime.ytDlp)

        // The second time is after an update of the app that brings a new script.
        for (old in listOf(null, "import yt_dlp")) {
            if (old != null) runtime.starter.writeText(old)
            unpackEngine(context, runtime, ytDlp)

            assertEquals(
                File("src/main/res/raw/start_yt_dlp.py").readText(),
                runtime.starter.readText(),
            )
        }

        assertEquals(BuildConfig.YT_DLP_VERSION, ytDlp.version.value)
        assertTrue(runtime.ytDlp.isFile)
    }

    @Test
    fun `starts yt-dlp the way the library does`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        installFakePython(context)
        YoutubeDL.init(context)
        val runtime = PythonRuntime(context)
        val cache = File(context.cacheDir, "yt-dlp")
        val compiled = File(context.codeCacheDir, "yt-dlp")
        val ytDlp = PythonYtDlp(SystemProcessRunner(), runtime, YtDlpGate(), cache, compiled) {}

        val expected =
            YoutubeDL.execute(
                    YoutubeDLRequest(emptyList<String>()).addOption("--cache-dir", cache.path),
                )
                .out
                .trim()
                .lines()
        val actual = ytDlp.run(emptyList()).stdout.lines()

        assertTrue(expected.any { it.startsWith("LD_LIBRARY_PATH=/") })
        assertEquals(listOf(runtime.starter.path, expected.first()), actual.take(2))
        assertEquals(expected.takeLast(6), actual.takeLast(6))
        // Selkie adds options of its own, but leaves none out.
        assertEquals(emptyList<String>(), expected - actual.toSet())
    }

    /** The app after a start, with everything that it needs to run yt-dlp. */
    private class Start(context: Context) {
        val runtime = PythonRuntime(context)
        private val installed = InstalledYtDlp(runtime.ytDlp)
        val processes = FakeProcessRunner { command, onLine ->
            SystemProcessRunner().run(command, runtime.environment, onLine = onLine)
        }
        val setup =
            EngineSetup(
                startsPython = { startsPython(runtime, processes) },
                unpackAgain = { unpackEngine(context, runtime, installed, isDamaged = true) },
                unpack = { unpackEngine(context, runtime, installed) },
            )
        val ytDlp =
            PythonYtDlp(
                processes,
                runtime,
                YtDlpGate(),
                File(context.cacheDir, "yt-dlp"),
                File(context.codeCacheDir, "yt-dlp"),
                setup::repair,
                setup::ensureReady,
            )
        val part = File(runtime.packages, "python/empty")
    }

    @Test
    fun `finds out right after unpacking that a file is missing`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        installFakePython(context)
        YoutubeDL.init(context)
        val first = Start(context)
        assertTrue(first.part.delete())

        first.setup.ensureReady()

        assertTrue(first.part.exists())
        assertEquals(1, first.processes.commands.size)
        // It takes a moment, and nothing has changed at the next start of the app.
        val second = Start(context).apply { setup.ensureReady() }
        assertEquals(emptyList<List<String>>(), second.processes.commands)
    }

    @Test
    fun `unpacks a file that goes missing later`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        installFakePython(context)
        val app = Start(context)
        assertTrue(app.ytDlp.run(listOf("--version")).succeeded)
        assertTrue(app.part.delete())

        val output = app.ytDlp.run(listOf("--version"))

        assertEquals("", output.stderr)
        assertTrue(output.succeeded)
        assertTrue(app.part.exists())
    }

    @Test
    fun `starts over if the app ends while everything is unpacked again`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        installFakePython(context)
        Start(context).setup.ensureReady()
        val ffmpeg = File(PythonRuntime(context).packages, "ffmpeg")

        // This is as far as it gets: the folder is there, and nothing is in it yet.
        forgetPackages(context)
        ffmpeg.deleteRecursively()
        assertTrue(ffmpeg.mkdirs())
        Start(context).setup.ensureReady()

        assertTrue(File(ffmpeg, "empty").exists())
    }

    @Test
    fun `a phone that cannot run Python does not unpack it at every start`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        installFakePython(context, script = "#!/bin/sh\nexit 1")
        Start(context).setup.ensureReady()
        val mark = File(PythonRuntime(context).packages, "python/mark").apply { createNewFile() }

        val second = Start(context).apply { setup.ensureReady() }

        assertEquals(emptyList<List<String>>(), second.processes.commands)
        assertTrue(mark.exists())
    }
}
