package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.FileErrors
import app.brokoli5191.selkie.errors.withCauses
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.Staging
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Writes a finished task into the history, with the number of files that it could not get. */
typealias Remember = suspend (Task, MediaInfo, files: List<String>, missing: Int) -> Unit

/**
 * Brings the finished files of a task to their folders and notes them in the history.
 *
 * @param audioOnly the files have no picture, whatever their names say
 * @param log gets to know if the history cannot be written
 * @param missing how many files could not be downloaded
 * @param picturesLast they stand next to a video, and "Open" takes the first file
 * @param remember writes the history
 * @return null if there are no files
 */
internal suspend fun MediaLibrary.deliver(
    staging: Staging,
    audioOnly: Boolean,
    preferences: DownloadPreferences,
    log: TaskLogs.Log,
    missing: Int = 0,
    picturesLast: Boolean = false,
    remember: suspend (files: List<String>) -> Unit,
): TaskRunner.Result? =
    // If the task is canceled now, it is too late: a file that is already in the folder of the user
    // has to be in the history as well.
    withContext(NonCancellable) {
        val saved =
            try {
                publish(staging, audioOnly, preferences.hiddenFolder)
            } catch (e: IOException) {
                return@withContext cannotSave(e)
            } catch (e: SecurityException) {
                // The folder was chosen with the file picker, and Selkie may not use it any more.
                return@withContext cannotSave(e)
            }
        if (saved.isEmpty()) return@withContext null
        val files =
            if (picturesLast) saved.sortedBy { MediaType.ofFile(it) == MediaType.Image } else saved
        staging.delete()
        if (!preferences.incognito) {
            // The file is there. That counts more than a history that cannot be written.
            runCatching { remember(files) }
                .recoverCatching {
                    delay(PAUSE)
                    remember(files)
                }
                .onFailure { log.add("[selkie] Saved, but not in the history: ${it.withCauses()}") }
        }
        TaskRunner.Result.Completed(files, missing)
    }

internal fun cannotSave(e: Exception): TaskRunner.Result =
    TaskRunner.Result.Failed(
        TaskError.of(FileErrors.categoryOf(e), e.message.orEmpty(), TaskError.Step.Download),
    )

/** Programs often do not say why they failed. A full phone is the most frequent reason. */
internal fun ErrorCategory.orFullStorage(staging: Staging): ErrorCategory {
    val isFull = staging.root.exists() && staging.root.usableSpace < ALMOST_FULL_BYTES
    return if (this == ErrorCategory.Unknown && isFull) ErrorCategory.StorageFull else this
}

private const val ALMOST_FULL_BYTES = 10_000_000L

/** Whatever keeps the history from being written may be over by then. */
private val PAUSE = 1.seconds
