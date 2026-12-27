package app.brokoli5191.selkie.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.AudioConversion
import app.brokoli5191.selkie.download.AudioQuality
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.MediaStream
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.AudioChoice
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Settings

/**
 * What videos look like with these settings, for example "Up to 1080p, plays everywhere".
 *
 * @param suggestion what yt-dlp is going to take. Once that is known, it says more than the
 *   settings.
 */
@Composable
@ReadOnlyComposable
fun videoFormatText(settings: Settings, suggestion: MediaInfo? = null): String {
    val suggested = suggestion?.videoText()
    if (suggested != null) return suggested
    if (settings.usesOwnSorting) return stringResource(R.string.own_sorting)
    val resolution = settings[Formats.MaxResolution]
    val limit =
        when (resolution) {
            Resolution.Highest -> null
            Resolution.Lowest -> stringResource(R.string.lowest_resolution)
            else -> stringResource(R.string.up_to, resolution.label)
        }
    return when (settings[Formats.Video]) {
        VideoFormat.Quality -> limit ?: stringResource(R.string.best_quality)
        VideoFormat.Compatible ->
            if (limit == null) stringResource(R.string.plays_everywhere)
            else stringResource(R.string.and_plays_everywhere, limit)
    }
}

/**
 * What songs sound like with these settings, for example "MP3, 192 kbps".
 *
 * @param suggestion what yt-dlp is going to take. If that gets converted, nobody can tell yet what
 *   will come of it.
 */
@Composable
@ReadOnlyComposable
fun audioFormatText(settings: Settings, suggestion: MediaInfo? = null): String {
    val choice = settings[Formats.Audio]
    val isConverted = choice.conversion != AudioConversion.None
    if (!isConverted) {
        val suggested = suggestion?.audioText()
        if (suggested != null) return suggested
        if (settings.usesOwnSorting) return stringResource(R.string.own_sorting)
    }
    val format =
        when (choice) {
            AudioChoice.Original -> null
            AudioChoice.M4a -> "M4A"
            AudioChoice.Opus -> "Opus"
            AudioChoice.ToMp3 -> "MP3"
            AudioChoice.ToM4a -> stringResource(R.string.convert_to, "M4A")
        }
    val quality = settings[Formats.Quality]
    return when {
        quality == AudioQuality.Highest -> format ?: stringResource(R.string.best_quality)
        isConverted -> "$format, ${quality.label}"
        // Among several streams yt-dlp takes the one that comes close.
        format == null -> stringResource(R.string.up_to, quality.label)
        else -> stringResource(R.string.and_up_to, format, quality.label)
    }
}

/** Without any text the switch does nothing. */
private val Settings.usesOwnSorting: Boolean
    get() = this[Formats.HasOwnSorting] && this[Formats.Sorting].isNotEmpty()

val Resolution.label: String
    @Composable
    @ReadOnlyComposable
    get() =
        when (this) {
            Resolution.Highest -> stringResource(R.string.highest)
            Resolution.Lowest -> stringResource(R.string.lowest)
            Resolution.P2160 -> "2160p"
            Resolution.P1440 -> "1440p"
            Resolution.P1080 -> "1080p"
            Resolution.P720 -> "720p"
            Resolution.P480 -> "480p"
            Resolution.P360 -> "360p"
        }

val AudioQuality.label: String
    @Composable
    @ReadOnlyComposable
    get() =
        when (this) {
            AudioQuality.Highest -> stringResource(R.string.highest)
            AudioQuality.Kbps192 -> stringResource(R.string.kbps, 192)
            AudioQuality.Kbps128 -> stringResource(R.string.kbps, 128)
            AudioQuality.Kbps64 -> stringResource(R.string.kbps, 64)
            AudioQuality.Kbps32 -> stringResource(R.string.kbps, 32)
        }

/** For example "1080p, about 84 MB". Null if yt-dlp did not say what it is going to take. */
@Composable
@ReadOnlyComposable
private fun MediaInfo.videoText(): String? {
    val stream = streams.find { it.hasVideo } ?: streams.firstOrNull() ?: return null
    val name = stream.resolution?.let { "${it}p" } ?: stream.extension.uppercase()
    return withSize(name)
}

/** For example "Opus, about 3 MB". */
@Composable
@ReadOnlyComposable
private fun MediaInfo.audioText(): String? {
    val name = streams.find { it.hasAudio }?.songFormat ?: return null
    // If there is a picture as well, the song is only a small part of it.
    return if (isAudioOnly) withSize(name) else name
}

@Composable
@ReadOnlyComposable
private fun MediaInfo.withSize(name: String): String? {
    val size = size?.let { stringResource(R.string.about_size, sizeText(it)) }
    return listOfNotNull(name.ifEmpty { null }, size).joinToString().ifEmpty { null }
}

/**
 * What kind of file a song becomes. yt-dlp takes it out of a file that is made for videos, and then
 * the codec decides.
 */
private val MediaStream.songFormat: String?
    get() {
        val codec = audioCodec.orEmpty().substringBefore('.').lowercase()
        val name =
            when {
                MediaType.ofFile(".$extension") == MediaType.Audio -> extension
                codec == "mp4a" || codec == "aac" -> "m4a"
                codec == "vorbis" -> "ogg"
                else -> codec
            }
        return if (name == "opus") "Opus" else name.uppercase().ifEmpty { null }
    }
