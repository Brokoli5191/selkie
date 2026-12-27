package app.brokoli5191.selkie.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
        ZipOutputStream(nativeLibraries.newFile("libpython.zip.so").outputStream()).use {
            it.putNextEntry(ZipEntry("empty"))
        }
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
        assertEquals(expected.first(), actual.first())
        assertEquals(expected.takeLast(6), actual.takeLast(6))
        // Selkie adds options of its own, but leaves none out.
        assertEquals(emptyList<String>(), expected - actual.toSet())
    }
}
