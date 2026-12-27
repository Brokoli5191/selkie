package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.util.Format
import app.brokoli5191.selkie.util.PlaylistEntry
import app.brokoli5191.selkie.util.PlaylistResult
import app.brokoli5191.selkie.util.VideoClip
import app.brokoli5191.selkie.util.VideoInfo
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
                    formatId = choice.formats.joinToString("+") { it.formatId.orEmpty() },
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
        // Some extractors give only an ID, which means nothing without the playlist around it.
        val ownUrl = entry.url?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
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

private fun PlaylistResult.describe(entry: PlaylistEntry, position: Int) =
    MediaInfo(
        id = entry.id.orEmpty(),
        extractor = entry.ieKey.orEmpty(),
        title = entry.title ?: "${title.orEmpty()} – $position",
        uploader = entry.uploader ?: entry.channel ?: uploader ?: channel.orEmpty(),
        webpageUrl = entry.url.orEmpty(),
        thumbnailUrl = entry.thumbnails?.lastOrNull()?.url.toHttpsUrl(),
        duration = entry.duration?.takeIf { it > 0 }?.roundToInt(),
    )
