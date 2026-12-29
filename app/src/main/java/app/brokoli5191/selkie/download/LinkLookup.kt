package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.PhotoSites
import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType

/**
 * Finds out what is behind a link. yt-dlp is asked first, and gallery-dl for what yt-dlp cannot
 * see. Nobody has to know that there are two of them.
 *
 * @param isBlocked whether Android keeps both of them from a link
 * @param isProxyOut whether nobody gets anywhere because the proxy does not answer
 */
class LinkLookup(
    private val media: MediaLookup,
    private val posts: PostLookup,
    private val isBlocked: suspend (url: String) -> Boolean = { false },
    private val isProxyOut: suspend () -> Boolean = { false },
) {
    sealed interface Result {
        /**
         * @param problem why only the music of a post is there, although it has pictures as well
         */
        data class Media(val info: VideoInfo, val problem: Failed? = null) : Result

        data class Playlist(val playlist: PlaylistResult) : Result

        data class Pictures(val post: Post) : Result

        /** @param log everything that the programs have said about it */
        data class Failed(val error: TaskError, val log: String = "") : Result
    }

    suspend fun lookUp(url: String, preferences: DownloadPreferences): Result =
        unlessBlocked(url) { find(url, preferences) }

    /** Runs [work] and explains what neither of the programs can know. */
    private suspend fun unlessBlocked(url: String, work: suspend () -> Result): Result {
        if (isBlocked(url)) return Result.Failed(TaskError.ofLocalNetwork())
        val result = work()
        return if (result is Result.Failed) result.copy(error = result.error.orOfProxy(isProxyOut))
        else result
    }

    private suspend fun find(url: String, preferences: DownloadPreferences): Result {
        if (PhotoSites.isPhotoLink(url)) {
            val pictures = lookUpPictures(url)
            // If there are no pictures after all, yt-dlp may know what it is.
            if (pictures !is Result.Failed || pictures.error.isCertain) return pictures
            val video = lookUpVideo(url, preferences)
            if (video !is Result.Failed) return video
            return Result.Failed(
                error = moreTelling(video.error, pictures.error),
                log = joined(pictures.log, video.log),
            )
        }
        val video = lookUpVideo(url, preferences)
        if (video is Result.Media) return withPictures(url, video.info)
        if (video !is Result.Failed || !posts.mayKnowMore(url, video.error)) return video
        val pictures = lookUpPictures(url)
        if (pictures !is Result.Failed) return pictures
        return Result.Failed(
            error = moreTelling(video.error, pictures.error),
            log = joined(video.log, pictures.log),
        )
    }

    /** What both programs have said, one after the other. */
    private fun joined(vararg logs: String) = logs.filter(String::isNotEmpty).joinToString("\n")

    private suspend fun lookUpVideo(url: String, preferences: DownloadPreferences): Result =
        when (val answer = media.lookUp(url, preferences)) {
            is MediaLookup.Result.Media -> Result.Media(answer.info)
            is MediaLookup.Result.Failed -> Result.Failed(answer.error, answer.log)
            is MediaLookup.Result.Playlist ->
                if (answer.playlist.isEmpty) noVideo() else Result.Playlist(answer.playlist)

            MediaLookup.Result.Nothing -> noVideo()
        }

    private fun noVideo() = nothing("yt-dlp has found no video.", Tool.YtDlp)

    private suspend fun lookUpPictures(url: String): Result =
        when (val answer = posts.lookUp(url)) {
            is PostLookup.Result.Found -> Result.Pictures(answer.post)
            is PostLookup.Result.Failed -> Result.Failed(answer.error, answer.log)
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

            is PostLookup.Result.Failed ->
                Result.Media(info, problem = Result.Failed(answer.error, answer.log))

            PostLookup.Result.Nothing -> Result.Media(info)
        }
    }

    /** The playlist of videos that the video behind the link belongs to. */
    suspend fun lookUpPlaylist(url: String, preferences: DownloadPreferences): Result =
        unlessBlocked(url) {
            when (val answer = media.lookUp(url, preferences, wholePlaylist = true)) {
                is MediaLookup.Result.Media -> Result.Media(answer.info)
                is MediaLookup.Result.Playlist -> Result.Playlist(answer.playlist)
                MediaLookup.Result.Nothing -> noVideo()
                is MediaLookup.Result.Failed -> Result.Failed(answer.error, answer.log)
            }
        }

    /**
     * Looks for pictures next to the videos that yt-dlp has found, because it does not mention
     * those. Null if there are none, if nobody can tell, or if that would need gallery-dl first.
     */
    suspend fun lookUpPicturesBeside(url: String): Post? {
        if (!posts.mayFindPicturesBeside(url)) return null
        val answer = posts.lookUp(url) as? PostLookup.Result.Found ?: return null
        return answer.post.takeIf { it.parts.picturesBesideVideo(url).isNotEmpty() }
    }
}

/**
 * The pictures of a post that has a video as well.
 *
 * Pins can show a video from another website, and gallery-dl knows nothing of it but a still.
 */
internal fun List<PostPart>.picturesBesideVideo(url: String): List<PostPart> =
    if (size == 1 && PhotoSites.isPin(url)) emptyList() else filter { it.type == MediaType.Image }

/** All that is there is an empty list, or one whose entries are all gone. */
private val PlaylistResult.isEmpty: Boolean
    get() = entries.orEmpty().filterNotNull().isEmpty()

/** Whether gallery-dl could find something where yt-dlp has failed because of [error]. */
internal fun PostLookup.mayKnowMore(url: String, error: TaskError): Boolean =
    when (error.category) {
        ErrorCategory.NoVideoInPost,
        ErrorCategory.UnsupportedSite -> PhotoSites.hasPhotoPosts(url) || isPossible

        // Some of the messages for a post without a video are not that clear, and a website that
        // turns one program away may let the other one in. Nobody shall have to install something
        // because of them.
        ErrorCategory.FormatUnavailable,
        ErrorCategory.BrowserOnly,
        ErrorCategory.Unknown -> PhotoSites.hasPhotoPosts(url) && isPossible

        // Facebook has this for posts without a video, but only if somebody is signed in. It can
        // also mean that yt-dlp is too old for a video, and that is still the reason if gallery-dl
        // finds nothing. On TikTok, that gets the videos in its own way.
        ErrorCategory.ExtractorBroken ->
            isPossible && PhotoSites.isOnTikTok(url) ||
                mayFindPicturesBeside(url) &&
                    ("No video found" in error.message || error.isAboutAnotherPage(url))

        // The message is all that yt-dlp has said, and it has found the video.
        ErrorCategory.AlreadyInArchive -> false

        else ->
            mayFindPicturesBeside(url) && error.isAboutAnotherPage(url) ||
                // yt-dlp does not know the link and was sent to a page where one has to sign in.
                isPossible && "Unsupported URL" in error.message
    }

/**
 * Whether yt-dlp has found no video in the post behind [url] and has followed a link in it. What
 * goes wrong there says nothing about the pictures of the post.
 */
private fun TaskError.isAboutAnotherPage(url: String): Boolean {
    // There is a video, only the download of it has failed.
    if (step != TaskError.Step.LookUp) return false
    val (extractor, id) = EXTRACTOR.find(message)?.destructured ?: return false
    return PhotoSites.hasLeftPost(url, extractor, id)
}

/** What stands in front of almost every message of yt-dlp, such as `ERROR: [twitter] 20: `. */
private val EXTRACTOR = Regex("""^ERROR: \[([^]]+)](?: (\d+):)?""")

/**
 * Whether gallery-dl could tell of pictures that yt-dlp does not mention, and is there to do so.
 */
internal fun PostLookup.mayFindPicturesBeside(url: String): Boolean =
    isPossible && PhotoSites.mixesPicturesAndVideos(url)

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
            ErrorCategory.BrowserOnly,
            ErrorCategory.Unknown -> 2

            else -> CERTAIN
        }

private const val CERTAIN = 3
