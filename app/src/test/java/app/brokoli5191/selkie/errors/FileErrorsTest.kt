package app.brokoli5191.selkie.errors

import android.system.ErrnoException
import android.system.OsConstants
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FileErrorsTest {
    @get:Rule val folder = TemporaryFolder()

    /** Android puts the error of the system into the text and into the cause. */
    private fun openFailed(errno: Int, name: String, explanation: String, file: String): Exception {
        val message = "$file: open failed: $name ($explanation)"
        return FileNotFoundException(message).apply {
            initCause(ErrnoException("open", errno))
        }
    }

    private fun assertCategory(expected: ErrorCategory, exception: Exception) =
        assertEquals("$exception", expected, FileErrors.categoryOf(exception))

    @Test
    fun `a write that finds no room means a full phone`() {
        val full = File("/dev/full")

        val exception = assertThrows(IOException::class.java) { full.writeText("too much") }

        assertCategory(ErrorCategory.StorageFull, exception)
    }

    @Test
    fun `the reason can be hidden in the cause`() {
        val cause = IOException("write failed: ENOSPC (No space left on device)")

        assertCategory(ErrorCategory.StorageFull, IOException("Could not save the file", cause))
        assertCategory(ErrorCategory.StorageFull, IllegalStateException("Something", cause))
    }

    @Test
    fun `a folder that may not be used is a problem of the folder`() {
        val file = "/storage/emulated/0/Android/Clip.mp4"

        assertCategory(
            ErrorCategory.FolderProblem,
            openFailed(OsConstants.EACCES, "EACCES", "Permission denied", file),
        )
        assertCategory(
            ErrorCategory.FolderProblem,
            openFailed(OsConstants.EROFS, "EROFS", "Read-only file system", file),
        )
        assertCategory(ErrorCategory.FolderProblem, SecurityException("Permission Denial: ..."))
    }

    @Test
    fun `a folder that does not exist is a problem of the folder`() {
        val file = File(folder.root, "gone/Clip.mp4")

        val exception = assertThrows(IOException::class.java) { file.writeText("x") }

        assertCategory(ErrorCategory.FolderProblem, exception)
    }

    /** The file system of many SD cards has no room for more than 4 GB in one file. */
    @Test
    fun `a file that is too large for the card is a problem of the folder`() {
        val cause = ErrnoException("write", OsConstants.EFBIG)

        assertCategory(
            ErrorCategory.FolderProblem,
            IOException("write failed: EFBIG (File too large)", cause),
        )
        assertCategory(ErrorCategory.FolderProblem, IOException("File too large"))
    }

    @Test
    fun `a name that is too long is a problem of the folder`() {
        val file = File(folder.root, "x".repeat(300))

        val exception = assertThrows(IOException::class.java) { file.writeText("x") }

        assertCategory(ErrorCategory.FolderProblem, exception)
    }

    @Test
    fun `everything else stays unknown`() {
        assertCategory(ErrorCategory.Unknown, IOException())
        assertCategory(ErrorCategory.Unknown, IOException("write failed: EIO (I/O error)"))
        assertCategory(ErrorCategory.Unknown, IllegalStateException("Permission denied"))
    }

    @Test
    fun `the name of a video is not the reason`() {
        val file = "/storage/emulated/0/Download/How to fix No space left on device.mp4"

        assertCategory(
            ErrorCategory.FolderProblem,
            openFailed(OsConstants.EACCES, "EACCES", "Permission denied", file),
        )
    }
}
