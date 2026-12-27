package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.download.Connections
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.GalleryDlErrors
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
     * @param onLine gets what gallery-dl says in the meantime
     * @return what was found. Canceling the coroutine stops the lookup.
     */
    suspend fun lookUp(url: String, onLine: (String) -> Unit = {}): Result =
        withContext(dispatcher) {
            val reader = PostReader(url)
            try {
                val output = connections.use { connection ->
                    galleryDl.run(arguments.lookUp(url, connection), LIMIT, reader::add) {
                        onLine(it)
                        true
                    }
                }
                val post = reader.result()
                // It reports most problems within its answer and calls that a success.
                val log = output.stderr + "\n" + reader.errors
                when {
                    post != null -> Result.Found(post)
                    output.succeeded && !GalleryDlErrors.areIn(log) -> Result.Nothing
                    else ->
                        failed(
                            GalleryDlErrors.categoryOf(log, output.exitCode),
                            GalleryDlErrors.messageOf(log),
                        )
                }
            } catch (e: GalleryDlMissingException) {
                failed(ErrorCategory.ComponentMissing, e.message.orEmpty())
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                Result.Failed(TaskError.of(e, TaskError.Step.LookUp, Tool.GalleryDl))
            }
        }

    private fun failed(category: ErrorCategory, message: String) =
        Result.Failed(TaskError.of(category, message, TaskError.Step.LookUp, Tool.GalleryDl))

    sealed interface Result {
        data class Found(val post: Post) : Result

        /** The page is there, but it has neither pictures nor anything else to download. */
        data object Nothing : Result

        data class Failed(val error: TaskError) : Result
    }

    private companion object {
        // Without a limit it would try again for hours if a website does not want to answer.
        val LIMIT = 2.minutes
    }
}
