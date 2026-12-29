package app.brokoli5191.selkie.update

import android.system.ErrnoException
import android.system.OsConstants
import app.brokoli5191.selkie.engine.DoesNotStartException
import app.brokoli5191.selkie.engine.NotUnpackedException
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.PythonErrors
import app.brokoli5191.selkie.errors.withCauses
import app.brokoli5191.selkie.net.DamagedException
import app.brokoli5191.selkie.net.RefusedException
import java.io.EOFException
import java.io.FileNotFoundException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpdateProblemTest {
    private fun assertProblem(problem: UpdateProblem, vararg exceptions: Exception) {
        for (e in exceptions) assertEquals(e.toString(), problem, UpdateProblem.of(e))
    }

    @Test
    fun `knows a broken connection`() =
        assertProblem(
            UpdateProblem.Offline,
            UnknownHostException("api.github.com"),
            ConnectException("Connection refused"),
            SocketTimeoutException("timeout"),
            SSLHandshakeException("The certificate is not valid yet"),
            IOException("unexpected end of stream", EOFException("\\n not found")),
        )

    @Test
    fun `knows what GitHub has done wrong`() {
        assertProblem(UpdateProblem.Refused, RefusedException("GitHub", 403))
        assertProblem(
            UpdateProblem.Damaged,
            DamagedException("The checksum is wrong"),
            SerializationException("Unexpected JSON token"),
        )
    }

    @Test
    fun `knows what is wrong with the phone`() {
        assertProblem(
            UpdateProblem.DoesNotStart("yt-dlp does not start on this device (exit code 1)"),
            DoesNotStartException("yt-dlp", ProcessOutput(1)),
        )
        assertProblem(
            UpdateProblem.PhoneFull,
            IOException("write failed", ErrnoException("write", OsConstants.ENOSPC)),
            FileNotFoundException("/a/latest.apk: open failed: ENOSPC (No space left on device)"),
        )
    }

    @Test
    fun `no new version is to blame if Python does not start`() {
        val log = "ImportError: dlopen failed: library \"libssl.so.3\" not found: needed by _ssl.so"
        val afterLastTry = "$log\n${PythonErrors.STILL_NOT_LOADED}"
        val message = "yt-dlp does not start on this device (exit code 1)\n"

        assertProblem(
            UpdateProblem.DoesNotStart(message + log, ErrorCategory.PythonDoesNotStart),
            DoesNotStartException("yt-dlp", ProcessOutput(1, stderr = log)),
        )
        assertProblem(
            UpdateProblem.DoesNotStart(
                message + afterLastTry,
                ErrorCategory.PythonStillDoesNotStart,
            ),
            DoesNotStartException("yt-dlp", ProcessOutput(1, stderr = afterLastTry)),
        )
    }

    // A damaged file in the app ends too early as well, and that has nothing to do with GitHub.
    @Test
    fun `knows what is wrong if nothing can be unpacked`() {
        val damaged =
            NotUnpackedException(EOFException("Unexpected end of ZLIB input stream"), true)
        val full = NotUnpackedException(IOException("ENOSPC (No space left on device)"), true)

        assertProblem(
            UpdateProblem.DoesNotStart(
                damaged.withCauses(),
                ErrorCategory.PythonStillDoesNotStart,
            ),
            damaged,
        )
        assertProblem(UpdateProblem.PhoneFull, full)
    }

    @Test
    fun `repeats what the program says if nobody knows more`() {
        assertProblem(UpdateProblem.Unknown("Something else"), IOException("Something else"))
        assertProblem(
            UpdateProblem.Unknown("java.lang.IllegalStateException"),
            IllegalStateException(),
        )
    }
}
