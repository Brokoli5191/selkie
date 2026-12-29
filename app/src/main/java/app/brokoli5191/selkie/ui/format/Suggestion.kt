package app.brokoli5191.selkie.ui.format

import app.brokoli5191.selkie.download.AudioConversion
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Subtitles

/**
 * What kind of file the [suggestion] of yt-dlp becomes. The settings can ask for another one.
 *
 * @param hasSubtitles whether any are chosen for this download
 */
fun VideoInfo.containerOf(
    suggestion: Combination,
    kind: DownloadKind,
    settings: Settings,
    hasSubtitles: Boolean,
): String {
    val isVideo = kind != DownloadKind.Audio && suggestion.formats.any { it.stream.hasVideo }
    val embedsSubtitles = hasSubtitles && settings[Subtitles.Embed]
    return if (isVideo && (settings[Formats.MergeToMkv] || embedsSubtitles)) "mkv" else ext
}

/** What the settings turn the sound into. If it is that already, yt-dlp only copies it. */
fun Combination.conversionFor(kind: DownloadKind, settings: Settings): AudioConversion {
    val conversion = settings[Formats.Audio].conversion
    val codecs = formats.map { codecName(it.stream.audioCodec) }
    val isDone =
        when (conversion) {
            AudioConversion.None -> true
            AudioConversion.Mp3 -> "MP3" in codecs
            AudioConversion.M4a -> "AAC" in codecs
        }
    return if (kind != DownloadKind.Audio || isDone) AudioConversion.None else conversion
}
