package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.download.SubtitleConversion
import java.util.Locale

object Subtitles : SettingGroup() {
    val IsOn = switch("subtitles", false)
    /** Codes or patterns for them, separated by commas, for yt-dlp's `--sub-langs`. */
    val Languages = text("subtitle_languages") { usualPatterns(phone = Locale.getDefault()) }
    /** Also those that a machine has written down. */
    val Automatic = switch("automatic_subtitles", false)
    /** Also those that YouTube has translated by itself. */
    val Translated = switch("translated_subtitles", false)
    val Embed = switch("embed_subtitles", false)
    /** Files next to the video as well, although the subtitles are in there. */
    val KeepFiles = switch("subtitle_files", false)
    val Conversion = choice("subtitle_format", SubtitleConversion.None)
}
