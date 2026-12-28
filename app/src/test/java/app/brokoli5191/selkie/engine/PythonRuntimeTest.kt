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

    /** Stands for Python: prints its arguments and the part of its environment that matters. */
    private val script =
        """
        #!/bin/sh
        for argument; do echo "${'$'}argument"; done
        for name in LD_LIBRARY_PATH SSL_CERT_FILE PATH PYTHONHOME HOME TMPDIR; do
          eval "echo ${'$'}name=\${'$'}${'$'}name"
        done
        """
            .trimIndent()

    private fun installFakePython(context: Context) {
        context.applicationInfo.nativeLibraryDir = nativeLibraries.root.path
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
        val ytDlp = PythonYtDlp(SystemProcessRunner(), runtime, YtDlpGate(), cache) {}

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
}
