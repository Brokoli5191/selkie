package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.util.toHttpsUrl
import kotlin.math.roundToInt

/** What the user picked on the page that shows all formats of a video. */
data class FormatChoice(
    val formats: List<Format>,
    val clips: List<VideoClip> = emptyList(),
    val splitByChapter: Boolean = false,
    /** Empty to keep the original one. */
    val title: String = "",
    val subtitles: List<String> = emptyList(),
    val automaticSubtitles: List<String> = emptyList(),
)

/** @param preferences the settings, for everything that cannot be chosen on that page */
fun VideoInfo.toTask(preferences: DownloadPreferences, choice: FormatChoice): Task {
    val info = toMediaInfo(choice.formats)
    val languages = choice.subtitles + choice.automaticSubtitles
    val subtitles =
        if (languages.isEmpty()) preferences.subtitles
        else
            (preferences.subtitles ?: SubtitlePreferences()).copy(
                languages = languages.joinToString(","),
                automatic = choice.automaticSubtitles.isNotEmpty(),
            )
    return Task(
        url = originalUrl ?: info.webpageUrl,
        job =
            Task.Job.Media(
                preferences.copy(
                    type = if (info.isAudioOnly) MediaType.Audio else preferences.type,
                    // yt-dlp makes the same choice again if it is told nothing. And only then do
                    // the settings apply, for example the one that turns music into MP3 files.
                    formatId =
                        if (choice.formats == suggestedFormats) ""
                        else choice.formats.joinToString("+") { it.formatId.orEmpty() },
                    keepAllAudioTracks = info.streams.count { !it.hasVideo } > 1,
                    clips = choice.clips,
                    splitByChapter = choice.splitByChapter,
                    title = choice.title,
                    subtitles = subtitles,
                ),
            ),
        info = info,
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
                    preferences,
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
private val PlaylistEntry.pageUrl: String?
    get() = url?.takeIf {
        (type == "url" || type == "url_transparent") &&
            (it.startsWith("https://") || it.startsWith("http://"))
    }

private fun PlaylistResult.describe(entry: PlaylistEntry, position: Int) =
    MediaInfo(
        id = entry.id.orEmpty(),
        extractor = entry.ieKey.orEmpty(),
        title = entry.title ?: "${title.orEmpty()} – $position",
        uploader = entry.uploader ?: entry.channel ?: uploader ?: channel.orEmpty(),
        webpageUrl = entry.pageUrl ?: webpageUrl.orEmpty(),
        thumbnailUrl = entry.thumbnails?.lastOrNull()?.url.toHttpsUrl(),
        duration = entry.duration?.takeIf { it > 0 }?.roundToInt(),
    )
