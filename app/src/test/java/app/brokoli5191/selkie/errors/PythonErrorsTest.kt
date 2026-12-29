package app.brokoli5191.selkie.errors

import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.engine.NotUnpackedException
import java.io.IOException
import java.util.zip.ZipException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PythonErrorsTest {
    private val notLoaded =
        listOf(
            "CANNOT LINK EXECUTABLE \"/lib/libpython.so\": library \"libz.so\" not found",
            "Traceback (most recent call last):\n  import ssl\n" +
                "ImportError: dlopen failed: library \"libssl.so.3\" not found: needed by _ssl.so",
        )

    @Test
    fun `knows whether somebody has tried it again already`() {
        val programs =
            listOf<(String) -> ErrorCategory>(
                { YtDlpErrors.categoryOf(it) },
                { GalleryDlErrors.categoryOf(it, exitCode = 1) },
            )
        for (categoryOf in programs) for (log in notLoaded) {
            val afterLastTry = "$log\n${PythonErrors.STILL_NOT_LOADED}"

            assertEquals(ErrorCategory.PythonDoesNotStart, categoryOf(log))
            assertEquals(ErrorCategory.PythonStillDoesNotStart, categoryOf(afterLastTry))
        }
        assertNull(PythonErrors.categoryOf("ERROR: [youtube] abc: Video unavailable"))
    }

    @Test
    fun `nothing of what Android has said gets lost in the log of gallery-dl`() {
        val log = "${notLoaded.first()}\n${PythonErrors.STILL_NOT_LOADED}"

        assertEquals(log, GalleryDlErrors.messageOf(log))
    }

    private fun errorAfter(problem: IOException, wasWanted: Boolean) =
        TaskError.of(
            NotUnpackedException(RuntimeException("failed to initialize", problem), wasWanted),
            TaskError.Step.LookUp,
        )

    // The library that unpacks everything says nothing but "failed to initialize".
    @Test
    fun `a damaged app is as bad as a damaged Python`() {
        val problem = ZipException("invalid distance too far back")

        val (first, second) = listOf(false, true).map { errorAfter(problem, wasWanted = it) }

        assertEquals(ErrorCategory.PythonDoesNotStart, first.category)
        assertEquals(ErrorCategory.PythonStillDoesNotStart, second.category)
        assertTrue(first.message, "invalid distance too far back" in first.message)
    }

    @Test
    fun `a full phone is the reason, however often somebody tries it`() {
        val problem = IOException("write failed: ENOSPC (No space left on device)")

        for (wasWanted in listOf(false, true)) {
            assertEquals(ErrorCategory.StorageFull, errorAfter(problem, wasWanted).category)
        }
    }
}
