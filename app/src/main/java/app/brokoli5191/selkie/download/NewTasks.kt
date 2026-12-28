package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.net.toHttpsUrl
import kotlin.math.roundToInt

/** What the user picked on the page that shows all formats of a video. */
data class FormatChoice(
    val formats: List<Format>,
    val clips: List<VideoClip> = emptyList(),
    val splitByChapter: Boolean = false,
    /** Empty to keep the original one. */
    val title: String = "",
    /** All that are wanted, also those that the settings ask for. */
    val subtitles: List<String> = emptyList(),
    val automaticSubtitles: List<String> = emptyList(),
) {
    val hasSubtitles: Boolean
        get() = subtitles.isNotEmpty() || automaticSubtitles.isNotEmpty()
}

/**
 * Downloads what is behind [link] the way [preferences] say.
 *
 * @param lookedUpFor what the suggestion of yt-dlp was made for. If that was something else, nobody
 *   can tell yet which formats it will take.
 * @param images the pictures next to it, see [Task.Job.Media]
 */
fun VideoInfo.toTask(
    link: String,
    preferences: DownloadPreferences,
    lookedUpFor: DownloadPreferences,
    images: List<PostPart>?,
): Task {
    val info = toMediaInfo()
    val isStillRight = preferences.choosesLike(lookedUpFor, isSoundOnly)
    val known = if (isStillRight) info else info.copy(streams = emptyList())
    return Task(
        url = link,
        job = Task.Job.Media(preferences, images = images?.withoutPreviews()),
        info = known.withImages(images.orEmpty()),
    )
}

/**
 * Downloads all videos of a post at once.
 *
 * @param images the pictures next to them, see [Task.Job.Media]
 */
fun PlaylistResult.toTask(
    link: String,
    preferences: DownloadPreferences,
    images: List<PostPart>?,
): Task =
    Task(
        url = link,
        job = Task.Job.Media(preferences, images = images?.withoutPreviews()),
        info = toMediaInfo().copy(count = count).withImages(images.orEmpty()),
    )

/** What yt-dlp has found, to stand next to the pictures that only gallery-dl knows. */
fun VideoInfo.toParts(): List<PostPart> {
    val type = if (isSoundOnly) MediaType.Audio else MediaType.Video
    return listOf(toMediaInfo().toPart(type, number = 1, position = 1, siblings = 1))
}

/**
 * The same for several videos. The number of a part is the one that [toTasks] needs, and yt-dlp
 * also counts what it cannot show.
 */
fun PlaylistResult.toParts(): List<PostPart> {
    val videos = entries.orEmpty().withIndex().filter { it.value != null }
    return videos.mapIndexedNotNull { i, (index, entry) ->
        entry
            ?.let { describe(it, index + 1) }
            ?.toPart(MediaType.Video, index + 1, position = i + 1, siblings = videos.size)
    }
}

private fun MediaInfo.toPart(type: MediaType, number: Int, position: Int, siblings: Int) =
    PostPart(
        type = type,
        page = webpageUrl,
        number = number,
        position = position,
        siblings = siblings,
        previewUrl = thumbnailUrl,
        duration = duration,
    )

/** @param chosen the parts that somebody wants, in the order of the post */
fun Post.toTask(link: String, preferences: DownloadPreferences, chosen: List<PostPart>): Task =
    Task(
        url = link,
        job = Task.Job.Post(preferences, chosen.withoutPreviews()),
        info = toMediaInfo(chosen),
    )

/** Nobody looks at them any more in a task, and their addresses can be very long. */
internal fun List<PostPart>.withoutPreviews(): List<PostPart> = map { it.copy(previewUrl = "") }

/**
 * @param preferences the settings, for everything that cannot be chosen on that page. With the ones
 *   for subtitles if [choice] has any.
 */
fun VideoInfo.toTask(preferences: DownloadPreferences, choice: FormatChoice): Task {
    val info = toMediaInfo(choice.formats)
    val languages = choice.subtitles + choice.automaticSubtitles
    val subtitles =
        if (!choice.hasSubtitles) null
        else
            (preferences.subtitles ?: SubtitlePreferences()).copy(
                languages = languages.joinToString(","),
                automatic = choice.automaticSubtitles.isNotEmpty(),
            )
    val chosen =
        preferences.copy(
            type = if (info.isAudioOnly) MediaType.Audio else preferences.type,
            // yt-dlp makes the same choice again if it is told nothing. And only then do the
            // settings apply, for example the one that turns music into MP3 files.
            formatId =
                if (choice.formats == suggestedFormats) ""
                else choice.formats.joinToString("+") { it.formatId.orEmpty() },
            keepAllAudioTracks = info.streams.count { !it.hasVideo } > 1,
            clips = choice.clips,
            splitByChapter = choice.splitByChapter,
            title = choice.title,
            subtitles = subtitles,
        )
    return Task(
        url = originalUrl ?: info.webpageUrl,
        job = Task.Job.Media(chosen, images = emptyList()),
        info = info.cutTo(choice.clips),
    )
}

/** @param positions the chosen entries, counted from 1 */
fun PlaylistResult.toTasks(positions: List<Int>, preferences: DownloadPreferences): List<Task> =
    positions.mapNotNull { position ->
        val entry = entries?.getOrNull(position - 1) ?: return@mapNotNull null
        val ownUrl = entry.pageUrl
        Task(
            url = ownUrl ?: originalUrl ?: webpageUrl.orEmpty(),
            job =
                Task.Job.Media(
                    preferences.copy(title = entry.betterTitle.orEmpty()),
                    PlaylistItem(title.orEmpty(), index = position, isPicked = ownUrl == null),
                ),
            info = describe(entry, position),
        )
    }

/**
 * The page of an entry, or null if it has none and can only be reached through its playlist. Some
 * extractors give only an ID. Others give the complete video, and then the link leads to the bare
 * file: it would lose its title, and the link may be dead before it is the turn of the task.
 */
internal val PlaylistEntry.pageUrl: String?
    get() = url?.takeIf {
        (type == "url" || type == "url_transparent") &&
            (it.startsWith("https://") || it.startsWith("http://"))
    }

/**
 * The title of an entry if its playlist knows it better than the page behind it. The feed of a
 * podcast has the titles, and its links lead to bare files. yt-dlp believes the playlist as well,
 * but only while it follows the links by itself.
 */
private val PlaylistEntry.betterTitle: String?
    get() = title.takeIf { type == "url_transparent" }

fun PlaylistResult.toMediaInfo(): MediaInfo =
    MediaInfo(
        extractor = extractorKey.orEmpty(),
        title = title.orEmpty(),
        uploader = uploader ?: channel.orEmpty(),
        webpageUrl = webpageUrl ?: originalUrl.orEmpty(),
        thumbnailUrl = entries.orEmpty().firstNotNullOfOrNull { it?.thumbnailUrl }.orEmpty(),
    )

/** The last one is the largest. */
private val PlaylistEntry.thumbnailUrl: String?
    get() = thumbnails?.lastOrNull()?.url.toHttpsUrl().ifEmpty { null }

private fun PlaylistResult.describe(entry: PlaylistEntry, position: Int) =
    MediaInfo(
        id = entry.id.orEmpty(),
        extractor = entry.ieKey.orEmpty(),
        title = entry.title ?: title?.let { "$it – $position" }.orEmpty(),
        uploader = entry.uploader ?: entry.channel ?: uploader ?: channel.orEmpty(),
        webpageUrl = entry.pageUrl ?: webpageUrl.orEmpty(),
        thumbnailUrl = entry.thumbnailUrl.orEmpty(),
        duration = entry.duration?.takeIf { it > 0 }?.roundToInt(),
    )
