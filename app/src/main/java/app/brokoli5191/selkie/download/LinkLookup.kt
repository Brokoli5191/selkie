package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.PhotoSites
import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.media.MediaType

/**
 * Finds out what is behind a link. yt-dlp is asked first, and gallery-dl for what yt-dlp cannot
 * see. Nobody has to know that there are two of them.
 *
 * @param isBlocked whether Android keeps both of them from a link
 */
class LinkLookup(
    private val media: MediaLookup,
    private val posts: PostLookup,
    private val isBlocked: suspend (url: String) -> Boolean = { false },
) {
    sealed interface Result {
        /**
         * @param problem why only the music of a post is there, although it has pictures as well
         */
        data class Media(val info: VideoInfo, val problem: TaskError? = null) : Result

        data class Playlist(val playlist: PlaylistResult) : Result

        data class Pictures(val post: Post) : Result

        data class Failed(val error: TaskError) : Result
    }

    suspend fun lookUp(url: String, preferences: DownloadPreferences): Result {
        if (isBlocked(url)) return Result.Failed(TaskError.ofLocalNetwork())
        if (!PhotoSites.isPhotoLink(url)) {
            return when (val answer = lookUpVideo(url, preferences)) {
                is Result.Media -> withPictures(url, answer.info)
                is Result.Failed ->
                    if (posts.mayKnowMore(url, answer.error)) {
                        lookUpPictures(url).orElse { answer }
                    } else answer

                else -> answer
            }
        }
        // If there are no pictures after all, yt-dlp may know what it is.
        return lookUpPictures(url).orElse { lookUpVideo(url, preferences) }
    }

    /** @param other is asked if this is an error that leaves something open */
    private suspend fun Result.orElse(other: suspend () -> Result): Result {
        if (this !is Result.Failed || error.isCertain) return this
        val second = other()
        return if (second is Result.Failed) Result.Failed(moreTelling(second.error, error))
        else second
    }

    private suspend fun lookUpVideo(url: String, preferences: DownloadPreferences): Result =
        when (val answer = media.lookUp(url, preferences)) {
            is MediaLookup.Result.Media -> Result.Media(answer.info)
            is MediaLookup.Result.Failed -> Result.Failed(answer.error)
            is MediaLookup.Result.Playlist ->
                if (answer.playlist.isEmpty) noVideo() else Result.Playlist(answer.playlist)

            MediaLookup.Result.Nothing -> noVideo()
        }

    private fun noVideo() = nothing("yt-dlp has found no video.", Tool.YtDlp)

    private suspend fun lookUpPictures(url: String): Result =
        when (val answer = posts.lookUp(url)) {
            is PostLookup.Result.Found -> Result.Pictures(answer.post)
            is PostLookup.Result.Failed -> Result.Failed(answer.error)
            PostLookup.Result.Nothing -> nothing("gallery-dl has found nothing.", Tool.GalleryDl)
        }

    private fun nothing(message: String, tool: Tool) =
        Result.Failed(
            TaskError.of(ErrorCategory.NoVideoInPost, message, TaskError.Step.LookUp, tool),
        )

    /** Of some posts, yt-dlp sees only the music. */
    private suspend fun withPictures(url: String, info: VideoInfo): Result {
        if (!info.isSoundOnly || !PhotoSites.hasPicturesWithMusic(url)) return Result.Media(info)
        return when (val answer = posts.lookUp(url)) {
            is PostLookup.Result.Found ->
                if (answer.post.count(MediaType.Image) > 0) Result.Pictures(answer.post)
                else Result.Media(info)

            is PostLookup.Result.Failed -> Result.Media(info, problem = answer.error)
            PostLookup.Result.Nothing -> Result.Media(info)
        }
    }

    /** The playlist of videos that the video behind the link belongs to. */
    suspend fun lookUpPlaylist(url: String, preferences: DownloadPreferences): Result {
        if (isBlocked(url)) return Result.Failed(TaskError.ofLocalNetwork())
        return when (val answer = media.lookUp(url, preferences, wholePlaylist = true)) {
            is MediaLookup.Result.Media -> Result.Media(answer.info)
            is MediaLookup.Result.Playlist -> Result.Playlist(answer.playlist)
            MediaLookup.Result.Nothing -> noVideo()
            is MediaLookup.Result.Failed -> Result.Failed(answer.error)
        }
    }

    /**
     * Looks for pictures next to the videos that yt-dlp has found, because it does not mention
     * those. Null if there are none, if nobody can tell, or if that would need gallery-dl first.
     */
    suspend fun lookUpPicturesBeside(url: String): Post? {
        if (!posts.isPossible || !PhotoSites.mixesPicturesAndVideos(url)) return null
        val answer = posts.lookUp(url) as? PostLookup.Result.Found ?: return null
        return answer.post.takeIf { it.count(MediaType.Image) > 0 }
    }
}

/** All that is there is an empty list, or one whose entries are all gone. */
private val PlaylistResult.isEmpty: Boolean
    get() = entries.orEmpty().filterNotNull().isEmpty()

/** Whether gallery-dl could find something where yt-dlp has failed because of [error]. */
internal fun PostLookup.mayKnowMore(url: String, error: TaskError): Boolean =
    when (error.category) {
        ErrorCategory.NoVideoInPost,
        ErrorCategory.UnsupportedSite -> PhotoSites.hasPhotoPosts(url) || isPossible

        // Some of the messages for a post without a video are not that clear. Nobody shall have to
        // install something because of them.
        ErrorCategory.FormatUnavailable,
        ErrorCategory.Unknown -> PhotoSites.hasPhotoPosts(url) && isPossible

        else -> false
    }

/** The other program would not get any further either. */
internal val TaskError.isCertain: Boolean
    get() = weight == CERTAIN

/** The error to show if both programs have failed, one of them because of [error]. */
internal fun moreTelling(error: TaskError, other: TaskError): TaskError =
    if (other.weight > error.weight) other else error

/** How much an error says about a link that one program may know and the other may not. */
private val TaskError.weight: Int
    get() =
        when (category) {
            ErrorCategory.UnsupportedSite -> 0
            ErrorCategory.NoVideoInPost -> 1
            ErrorCategory.FormatUnavailable,
            ErrorCategory.Unknown -> 2

            else -> CERTAIN
        }

private const val CERTAIN = 3
