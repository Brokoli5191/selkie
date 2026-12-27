package app.brokoli5191.selkie.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.AudioConversion
import app.brokoli5191.selkie.download.AudioQuality
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.settings.AudioChoice
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Settings

/** What videos look like with these settings, for example "Up to 1080p, plays everywhere". */
@Composable
@ReadOnlyComposable
fun videoFormatText(settings: Settings): String {
    if (settings[Formats.HasOwnSorting]) return stringResource(R.string.own_sorting)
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

/** What songs sound like with these settings, for example "MP3, 192 kbps". */
@Composable
@ReadOnlyComposable
fun audioFormatText(settings: Settings): String {
    val choice = settings[Formats.Audio]
    val hasOwnSorting = settings[Formats.HasOwnSorting]
    if (hasOwnSorting && choice.conversion == AudioConversion.None) {
        return stringResource(R.string.own_sorting)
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
    val limit =
        when {
            quality == AudioQuality.Highest || hasOwnSorting -> null
            // Among several streams yt-dlp takes the one that comes close.
            choice.conversion == AudioConversion.None ->
                stringResource(R.string.up_to, quality.label)
            else -> quality.label
        }
    return listOfNotNull(format, limit).joinToString().ifEmpty {
        stringResource(R.string.best_quality)
    }
}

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

/** What yt-dlp is going to take, for example "1080p, about 84 MB". Null if it did not say. */
@Composable
@ReadOnlyComposable
fun MediaInfo.formatText(): String? {
    val stream = streams.find { it.hasVideo } ?: streams.firstOrNull()
    val name = stream?.resolution?.let { "${it}p" } ?: stream?.extension?.uppercase()
    val size = size?.let { stringResource(R.string.about_size, sizeText(it)) }
    return listOfNotNull(name?.ifEmpty { null }, size).joinToString().ifEmpty { null }
}
