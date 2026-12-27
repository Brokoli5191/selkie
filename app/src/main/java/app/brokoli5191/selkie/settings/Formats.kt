package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.download.AudioConversion
import app.brokoli5191.selkie.download.AudioFormat
import app.brokoli5191.selkie.download.AudioQuality
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.VideoFormat

/** What becomes of a new download unless the user picks a format by hand. */
object Formats : SettingGroup() {
    val Start = choice("start_type", StartType.LastUsed)

    val Video = choice("video_format", VideoFormat.Quality)
    val MaxResolution = choice("video_resolution", Resolution.Highest)
    val MergeToMkv = switch("merge_to_mkv", false)

    val Audio = choice("audio_format", AudioChoice.Original)
    val Quality = choice("audio_quality", AudioQuality.Highest)
    val PreferOriginalAudio = switch("prefer_original_audio", true)

    /** Whether [Sorting] counts instead of everything above. */
    val HasOwnSorting = switch("own_sorting", false)
    /** For yt-dlp's `-S`. */
    val Sorting = text("sorting")
}

/** Whether the user's own order of formats counts. An empty one does nothing. */
val Settings.hasOwnSorting: Boolean
    get() = this[Formats.HasOwnSorting] && this[Formats.Sorting].isNotEmpty()

/** What is chosen at first when the sheet for a new download opens. */
enum class StartType {
    LastUsed,
    Video,
    Audio,
}

/** One choice for the user where the download code tells a format from a conversion. */
enum class AudioChoice(val format: AudioFormat, val conversion: AudioConversion) {
    /** The best one, as the website has it. */
    Original(AudioFormat.Any, AudioConversion.None),
    /** Only if the website has it. */
    M4a(AudioFormat.M4a, AudioConversion.None),
    /** Only if the website has it. */
    Opus(AudioFormat.Opus, AudioConversion.None),
    ToMp3(AudioFormat.Any, AudioConversion.Mp3),
    ToM4a(AudioFormat.Any, AudioConversion.M4a),
}
