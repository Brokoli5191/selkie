package app.brokoli5191.selkie.ui.format

import app.brokoli5191.selkie.download.Format
import app.brokoli5191.selkie.download.MediaStream
import app.brokoli5191.selkie.download.toMediaStream
import java.util.Locale
import kotlin.math.roundToInt

/** What is in a format. */
enum class FormatParts {
    VideoWithSound,
    VideoOnly,
    SoundOnly,
}

/** A format that can be downloaded. */
data class FormatOption(val format: Format, val stream: MediaStream, val parts: FormatParts) {
    val id: String
        get() = stream.formatId

    private val framesPerSecond: Int?
        get() = format.fps?.roundToInt()?.takeIf { it > 0 && stream.hasVideo }

    /** Only if there are more pictures per second than usual. */
    val fastFrames: Int?
        get() = framesPerSecond?.takeIf { it > USUAL_FRAMES.last }

    /** Only if there are so few pictures per second that the video stutters. */
    val slowFrames: Int?
        get() = framesPerSecond?.takeIf { it < USUAL_FRAMES.first }

    /** For example "1080p60". */
    val resolution: String?
        get() = stream.resolution?.let { "${it}p${fastFrames ?: ""}" }

    /** In kbit/s. */
    val bitrate: Int?
        get() = stream.bitrate?.roundToInt()?.takeIf { it > 0 }

    /** Stands for the quality if the website says nothing about it, for example "hd" or "MP4". */
    val name: String
        get() = id.takeIf { it.any(Char::isLetter) } ?: stream.extension.uppercase().ifEmpty { id }

    val codecs: List<String>
        get() = listOfNotNull(codecName(stream.videoCodec), codecName(stream.audioCodec))

    /** The code of the language that is spoken. */
    val spoken: String?
        get() = format.language?.removeSuffix(DESCRIPTION)?.ifEmpty { null }

    /** Whether a voice also tells what can be seen. */
    val isDescription: Boolean
        get() = format.language.orEmpty().endsWith(DESCRIPTION)

    /** Whether somebody speaks it who was there, and not a voice that was put over it later. */
    val isOriginal: Boolean
        get() = notes.any { "original" in it.lowercase() }

    /**
     * Whether loud and quiet parts were brought closer together, for bad speakers. YouTube has such
     * a second version of many sounds.
     */
    val isEvenedOut: Boolean
        get() = "DRC" in notes

    /** What yt-dlp adds. The resolution is not repeated: "HDR" is left of "1080p60 HDR". */
    val notes: List<String>
        get() =
            format.note
                .orEmpty()
                .split(',')
                .map { note ->
                    note
                        .split(' ')
                        .filterNot { resolution != null && RESOLUTION.matches(it) }
                        .joinToString(" ")
                        .trim()
                }
                .filter { it.isNotEmpty() }

    /** The [notes] for a row that names the language already: without "English original". */
    val notesWithoutLanguage: List<String>
        get() {
            // yt-dlp speaks English, whatever the app does.
            val name = spoken?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH) }
            return if (name.isNullOrEmpty()) notes else notes.filterNot { name in it }
        }

    private companion object {
        val USUAL_FRAMES = 20..30
        val RESOLUTION = Regex("""\d{3,4}p\d{0,3}""")
        /** Behind the language of a sound on YouTube. */
        const val DESCRIPTION = "-desc"
    }
}

/** Null if there is nothing to see or to hear in it, as in the small pictures of a seek bar. */
fun Format.toOption(): FormatOption? {
    val stream = toMediaStream()
    val parts =
        when {
            stream.formatId.isEmpty() -> null
            stream.hasVideo && stream.hasAudio -> FormatParts.VideoWithSound
            stream.hasVideo -> FormatParts.VideoOnly
            stream.hasAudio -> FormatParts.SoundOnly
            else -> null
        }
    return parts?.let { FormatOption(this, stream, it) }
}
