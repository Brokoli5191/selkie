package app.brokoli5191.selkie.errors

import java.io.IOException

/** Finds out why a file could not be written. */
object FileErrors {
    private val STORAGE_FULL = listOf("ENOSPC", "No space left", "EDQUOT")
    private val FOLDER_PROBLEM =
        listOf("EACCES", "EPERM", "EROFS", "ENOENT", "ENOTDIR", "ENAMETOOLONG", "EINVAL") +
            listOf("Permission denied", "Operation not permitted", "Read-only file system") +
            listOf("No such file or directory", "File name too long")

    fun categoryOf(exception: Exception): ErrorCategory {
        val messages = generateSequence<Throwable>(exception) { it.cause }.mapNotNull { it.message }
        return when {
            messages.any { message -> STORAGE_FULL.any(message::contains) } ->
                ErrorCategory.StorageFull

            exception is SecurityException || exception is NoSuchFileException ->
                ErrorCategory.FolderProblem

            exception is IOException && messages.any { m -> FOLDER_PROBLEM.any(m::contains) } ->
                ErrorCategory.FolderProblem

            else -> ErrorCategory.Unknown
        }
    }
}
