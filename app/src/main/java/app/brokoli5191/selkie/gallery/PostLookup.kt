package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.download.Connections
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.asLog
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.GalleryDlErrors
import app.brokoli5191.selkie.errors.ofLookup
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Asks a website which pictures, videos and songs belong to a post. */
class PostLookup(
    private val galleryDl: GalleryDl,
    private val arguments: GalleryDlArguments,
    private val connections: Connections,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** False if somebody has to install gallery-dl before it can be asked. */
    val isPossible: Boolean
        get() = galleryDl.version.value != null

    /**
     * @param onLine gets what gallery-dl says in the meantime, and at last what went wrong
     * @return what was found. Canceling the coroutine stops the lookup.
     */
    suspend fun lookUp(url: String, onLine: (String) -> Unit = {}): Result =
        withContext(dispatcher) {
            val address = PhotoSites.addressOfPost(url)
            val reader = PostReader(address)
            try {
                val output = connections.use { connection ->
                    galleryDl.run(arguments.lookUp(address, connection), LIMIT, reader::add) {
                        onLine(it)
                        true
                    }
                }
                val post = reader.result()
                // What it had until then is there, but nobody knows whether that is all.
                val isCut = output.exitCode == GalleryDlErrors.STALLED
                // It reports most problems within its answer and calls that a success.
                val errors = reader.errors.lines().filter(String::isNotEmpty)
                errors.forEach(onLine)
                val log = (output.stderr.lines() + errors).joinToString("\n")
                when {
                    post != null -> Result.Found(if (isCut) post.copy(isCut = true) else post)
                    output.succeeded && !GalleryDlErrors.areIn(log) -> Result.Nothing
                    else ->
                        failed(
                            GalleryDlErrors.categoryOf(log, output.exitCode).ofLookup,
                            GalleryDlErrors.messageOf(log),
                            log,
                            GalleryDlErrors.asksForBreak(log, output.exitCode),
                        )
                }
            } catch (e: GalleryDlMissingException) {
                failed(ErrorCategory.ComponentMissing, e.message.orEmpty())
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                Result.Failed(TaskError.of(e, TaskError.Step.LookUp, Tool.GalleryDl))
            }
        }

    private fun failed(
        category: ErrorCategory,
        message: String,
        log: String = "",
        asksForBreak: Boolean = false,
    ) =
        Result.Failed(
            TaskError.of(
                category,
                message,
                TaskError.Step.LookUp,
                Tool.GalleryDl,
                asksForBreak = asksForBreak,
            ),
            log.asLog(),
        )

    sealed interface Result {
        data class Found(val post: Post) : Result

        /** The page is there, but it has neither pictures nor anything else to download. */
        data object Nothing : Result

        /** @param log everything that gallery-dl has said, without passwords and the like */
        data class Failed(val error: TaskError, val log: String = "") : Result
    }

    private companion object {
        // Without a limit it would try again for hours if a website does not want to answer.
        val LIMIT = 2.minutes
    }
}
