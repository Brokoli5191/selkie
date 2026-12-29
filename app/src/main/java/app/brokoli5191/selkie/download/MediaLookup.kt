package app.brokoli5191.selkie.download

import android.content.Context
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.YtDlp
import app.brokoli5191.selkie.errors.YtDlpErrors
import app.brokoli5191.selkie.errors.ofLookup
import app.brokoli5191.selkie.links.isYouTubeClip
import app.brokoli5191.selkie.storage.writeAtomically
import java.io.File
import java.security.MessageDigest
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Asks a website what there is behind a link, for the preview and the choice of formats. */
class MediaLookup(
    private val ytDlp: YtDlp,
    private val arguments: YtDlpArguments,
    private val connections: Connections,
    private val retries: LookupRetries,
    private val folder: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /**
     * @param wholePlaylist what to look at if the link leads to a video in a playlist
     * @return what was found, or a [Result.Failed]. Canceling the coroutine stops the lookup.
     */
    suspend fun lookUp(
        url: String,
        preferences: DownloadPreferences,
        wholePlaylist: Boolean = false,
    ): Result =
        // The answer can have several megabytes, too much for the thread that draws the screen.
        withContext(dispatcher) {
            folder.mkdirs()
            try {
                var isSignedIn = false
                val output =
                    retries.askUntilAnswered(outputOf = { it }) {
                        connections.use { connection ->
                            isSignedIn = connection.cookies != null
                            ytDlp.run(arguments.lookUp(url, preferences, connection, wholePlaylist))
                        }
                    }
                if (output.succeeded) read(url, preferences, isSignedIn, output.stdout)
                else failed(output)
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                // yt-dlp could not be started, or its answer makes no sense.
                Result.Failed(TaskError.of(e, TaskError.Step.LookUp))
            }
        }

    private fun read(
        url: String,
        preferences: DownloadPreferences,
        isSignedIn: Boolean,
        answer: String,
    ): Result {
        // For example the story of somebody on Instagram, if it is a picture.
        if (answer.trim() == "null") return Result.Nothing
        if (YtDlpJson.decodeFromString<Kind>(answer).type in PLAYLISTS) {
            return Result.Playlist(
                YtDlpJson.decodeFromString<PlaylistResult>(answer).inOneList(),
            )
        }
        val info = YtDlpJson.decodeFromString<VideoInfo>(answer)
        val lasting = if (info.isLive == true) withoutTime(answer) else answer
        // If it cannot be stored, the download asks again. The same link can be looked up twice at
        // a time, from the app and from a sheet above another app.
        runCatching {
            synchronized(this) {
                remember(fileFor(url, preferences, isSignedIn), isSignedIn, lasting)
            }
        }
        // yt-dlp gives a clip from YouTube the chapters of the whole video.
        return Result.Media(if (url.isYouTubeClip) info.copy(chapters = null) else info)
    }

    /** yt-dlp adds the time to the title of a live stream, and once more when it reads this. */
    private fun withoutTime(answer: String): String {
        val video = YtDlpJson.parseToJsonElement(answer).jsonObject
        val title = video["fulltitle"] ?: return answer
        return JsonObject(video + ("title" to title)).toString()
    }

    /**
     * The complete answer to a recent lookup, for `--load-info-json`. The links in it are valid for
     * a limited time only.
     *
     * @param preferences for the download. YouTube is asked for translated subtitles only if
     *   somebody wants them.
     * @param isSignedIn whether cookies are used now. If they were used for the lookup, they are in
     *   the answer as well, and yt-dlp would send them again.
     */
    fun find(url: String, preferences: DownloadPreferences, isSignedIn: Boolean): File? {
        deleteOld()
        return fileFor(url, preferences, isSignedIn).takeIf(File::exists)
    }

    /** Nobody needs them any more, and they say who has looked at what. */
    fun deleteOld() = folder.listFiles().orEmpty().filter(::isOld).forEach(File::delete)

    /** Also if it comes from the future, because then the clock was wrong. */
    private fun isOld(answer: File): Boolean =
        now() - answer.lastModified() !in 0 until MAX_AGE.inWholeMilliseconds

    private fun remember(file: File, isSignedIn: Boolean, answer: String) {
        // Somebody has signed out in the meantime, see CookieStore.
        if (isSignedIn && !folder.exists()) return
        deleteOld()
        file.writeAtomically(answer)
    }

    private fun fileFor(
        url: String,
        preferences: DownloadPreferences,
        isSignedIn: Boolean,
    ): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(url.encodeToByteArray())
        val name = hash.joinToString("") { "%02x".format(it) }
        val translated = if (preferences.subtitles?.translated == true) "-translated" else ""
        return File(folder, "$name$translated${if (isSignedIn) "-signed-in" else ""}.json")
    }

    private fun failed(output: ProcessOutput) =
        Result.Failed(
            error =
                TaskError.of(
                    category = YtDlpErrors.categoryOf(output.stderr).ofLookup,
                    message = output.errorMessage(),
                    step = TaskError.Step.LookUp,
                    mayBeOutdated = YtDlpErrors.mayBeOutdated(output.stderr),
                    asksForBreak = YtDlpErrors.asksForBreak(output.stderr),
                ),
            log = output.stderr.asLog(),
        )

    @Serializable private class Kind(@SerialName("_type") val type: String? = null)

    sealed interface Result {
        data class Media(val info: VideoInfo) : Result

        data class Playlist(val playlist: PlaylistResult) : Result

        /** yt-dlp knows the website, but there is no video. It does not call that an error. */
        data object Nothing : Result

        /** @param log everything that yt-dlp has said, without passwords and the like */
        data class Failed(val error: TaskError, val log: String = "") : Result
    }

    companion object {
        private val MAX_AGE = 30.minutes

        /** The second one is a single video in several files. */
        private val PLAYLISTS = setOf("playlist", "multi_video")

        /** Where the answers are. Cookies can be in there. */
        fun folderIn(context: Context) = File(context.cacheDir, "lookups")
    }
}
