package app.brokoli5191.selkie.errors

import android.system.ErrnoException
import android.system.OsConstants
import java.io.FileNotFoundException
import java.io.IOException

/** Finds out why a file could not be written. */
object FileErrors {
    // The reason stands at the end of a message. Before that comes the name of the file, and a
    // video can also be called "No space left on device".
    private val STORAGE_FULL = reason("No space left on device", "Disk quota exceeded")
    private val FOLDER_PROBLEM =
        reason(
            "Permission denied",
            "Operation not permitted",
            "Read-only file system",
            "No such file or directory",
            "Not a directory",
            "Is a directory",
            "File name too long",
            "Invalid argument",
        )
    private val TOO_LARGE = reason("File too large")

    fun categoryOf(exception: Exception): ErrorCategory {
        val causes = exception.causes()
        causes
            .firstNotNullOfOrNull { it as? ErrnoException }
            ?.let {
                return byNumber(it.errno)
            }
        val messages = causes.filterIsInstance<IOException>().mapNotNull { it.message }
        return when {
            messages.any(STORAGE_FULL::containsMatchIn) -> ErrorCategory.StorageFull
            messages.any(TOO_LARGE::containsMatchIn) -> ErrorCategory.FileTooLarge
            messages.any(FOLDER_PROBLEM::containsMatchIn) -> ErrorCategory.FolderProblem
            // A card that was removed is reported in words that differ from phone to phone.
            causes.any { it is SecurityException || it is FileNotFoundException } ->
                ErrorCategory.FolderProblem
            else -> ErrorCategory.Unknown
        }
    }

    private fun byNumber(errno: Int): ErrorCategory =
        when (errno) {
            OsConstants.ENOSPC,
            OsConstants.EDQUOT -> ErrorCategory.StorageFull
            OsConstants.EFBIG -> ErrorCategory.FileTooLarge
            OsConstants.EACCES,
            OsConstants.EPERM,
            OsConstants.EROFS,
            OsConstants.ENOENT,
            OsConstants.ENOTDIR,
            OsConstants.EISDIR,
            OsConstants.ENAMETOOLONG,
            OsConstants.EINVAL -> ErrorCategory.FolderProblem
            else -> ErrorCategory.Unknown
        }

    private fun reason(vararg texts: String) =
        Regex(texts.joinToString("|", prefix = "(?:^|[ (])(?:", postfix = ")\\)?$"))
}

/**
 * What an exception says together with its causes. The first one often does not know the reason.
 */
fun Throwable.withCauses(): String =
    causes().map(Throwable::toString).distinct().joinToString("\nCaused by: ")

private fun Throwable.causes(): List<Throwable> =
    // Somebody could have made an exception its own cause.
    generateSequence(this) { it.cause }.take(MOST_CAUSES).toList()

private const val MOST_CAUSES = 20
