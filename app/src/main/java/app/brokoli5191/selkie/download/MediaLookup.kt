package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.YtDlp
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.YtDlpErrors
import app.brokoli5191.selkie.util.PlaylistResult
import app.brokoli5191.selkie.util.VideoInfo
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.minutes
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Asks a website what there is behind a link, for the preview and the choice of formats. */
class MediaLookup(
    private val ytDlp: YtDlp,
    private val arguments: YtDlpArguments,
    private val connections: Connections,
    private val folder: File,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * @param wholePlaylist what to look at if the link leads to a video in a playlist
     * @return what was found, or a [Result.Failed]. Canceling the coroutine stops the lookup.
     */
    suspend fun lookUp(
        url: String,
        preferences: DownloadPreferences,
        wholePlaylist: Boolean = false,
    ): Result =
        try {
            val output = connections.use { connection ->
                ytDlp.run(arguments.lookUp(url, preferences, connection, wholePlaylist))
            }
            if (output.succeeded) read(url, output.stdout)
            else failed(YtDlpErrors.categoryOf(output.stderr), output.errorMessage())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // yt-dlp could not be started, or its answer makes no sense.
            failed(ErrorCategory.Unknown, e.toString())
        }

    private fun read(url: String, answer: String): Result {
        if (json.decodeFromString<Kind>(answer).type == "playlist") {
            return Result.Playlist(json.decodeFromString<PlaylistResult>(answer))
        }
        remember(url, answer)
        return Result.Media(json.decodeFromString<VideoInfo>(answer))
    }

    /**
     * The complete answer to a recent lookup, for `--load-info-json`. The links in it are valid for
     * a limited time only.
     */
    fun find(url: String): File? =
        fileFor(url).takeIf { now() - it.lastModified() < MAX_AGE.inWholeMilliseconds }

    private fun remember(url: String, answer: String) {
        folder.mkdirs()
        folder
            .listFiles()
            .orEmpty()
            .filter { now() - it.lastModified() >= MAX_AGE.inWholeMilliseconds }
            .forEach(File::delete)
        fileFor(url).writeText(answer)
    }

    private fun fileFor(url: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(url.encodeToByteArray())
        return File(folder, hash.joinToString("") { "%02x".format(it) } + ".json")
    }

    private fun failed(category: ErrorCategory, message: String) =
        Result.Failed(TaskError.of(category, message, TaskError.Step.LookUp))

    @Serializable private class Kind(@SerialName("_type") val type: String? = null)

    sealed interface Result {
        data class Media(val info: VideoInfo) : Result

        data class Playlist(val playlist: PlaylistResult) : Result

        data class Failed(val error: TaskError) : Result
    }

    private companion object {
        val MAX_AGE = 30.minutes
    }
}
