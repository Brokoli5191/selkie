package app.brokoli5191.selkie.ui.format

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.AudioConversion
import app.brokoli5191.selkie.service.joined
import app.brokoli5191.selkie.service.toSizeText
import java.util.Locale

/** What a row says about a format: the quality large, for example "1080p60", all else small. */
data class FormatLabel(val quality: String, val details: String)

/** Puts formats into words. */
class FormatLabels(private val context: Context, private val locale: Locale) {

    /** The labels for a group by the ID of the format. No two of them are the same. */
    fun of(group: List<FormatOption>): Map<String, FormatLabel> {
        val names = languageNames(group.mapNotNull { it.spoken }, locale)
        val labels = group.associate { option ->
            option.id to describe(option, language = names[option.spoken].takeIf { names.size > 1 })
        }
        val counts = labels.values.groupingBy { it }.eachCount()
        return labels.mapValues { (id, label) ->
            // Some websites have the same thing on two servers.
            if (counts.getValue(label) == 1) label
            else
                label.copy(
                    details = listOf(label.details, id).filter(String::isNotEmpty).joined(),
                )
        }
    }

    /**
     * One label for everything that ends up in a file.
     *
     * @param container what kind of file it will be
     * @param conversion what happens to the sound after the download
     */
    fun ofWhole(
        combination: Combination,
        container: String,
        conversion: AudioConversion = AudioConversion.None,
    ): FormatLabel {
        val quality = qualityOf(combination.formats.first())
        val codecs = combination.formats.flatMap { it.codecs }
        val details =
            detailsOf(
                quality,
                codecs + container + sizeText(combination.size, combination.isEstimate),
            )
        return FormatLabel(quality, details.convertedBy(conversion))
    }

    /**
     * For a sound that is taken out of a [video], because the website does not have it alone.
     *
     * @param conversion what happens to it after the download
     */
    fun ofSoundIn(
        video: FormatOption,
        conversion: AudioConversion = AudioConversion.None,
    ): FormatLabel {
        val quality = context.getString(R.string.format_sound)
        val facts =
            listOf(
                codecName(video.stream.audioCodec),
                context.getString(R.string.format_from_video, qualityOf(video)),
                sizeText(video.stream.size, video.stream.isEstimate),
            )
        return FormatLabel(quality, detailsOf(quality, facts).convertedBy(conversion))
    }

    private fun String.convertedBy(conversion: AudioConversion): String {
        val target = conversion.format?.uppercase() ?: return this
        return context.getString(R.string.format_converted, this, target)
    }

    /** @param language what to call the language, or null if it does not need to be named */
    private fun describe(option: FormatOption, language: String?): FormatLabel {
        val quality =
            listOfNotNull(language?.let { option.withKind(it) }, qualityOf(option)).joined()
        val amount =
            sizeText(option.stream.size, option.stream.isEstimate)
                ?: option.bitrate?.takeIf { option.resolution != null }?.let(::bitrateText)
        val frames = option.slowFrames?.let { context.getString(R.string.format_frames, it) }
        val notes = if (language == null) option.notes else option.notesWithoutLanguage
        return FormatLabel(
            quality = quality,
            details =
                detailsOf(
                    quality,
                    option.codecs + option.stream.extension + frames + amount + notes,
                ),
        )
    }

    private fun qualityOf(option: FormatOption): String =
        option.resolution ?: option.bitrate?.let(::bitrateText) ?: option.name

    private fun bitrateText(bitrate: Int) = context.getString(R.string.kbps, bitrate)

    private fun sizeText(size: Long?, isEstimate: Boolean): String? {
        val text = size?.toSizeText(context)
        return if (text != null && isEstimate) context.getString(R.string.about_size, text)
        else text
    }

    /** Leaves out what is empty and what has been said, such as the codec of an MP3 file. */
    private fun detailsOf(quality: String, facts: List<String?>): String =
        facts
            .filterNotNull()
            .filterNot { it.isEmpty() || it.equals(quality, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .joined()

    private fun List<String>.joined() = joined(context)

    /** Adds to the name of a language what sets this sound apart from others in it. */
    private fun FormatOption.withKind(language: String): String =
        when {
            isDescription -> context.getString(R.string.format_language_described, language)
            isOriginal -> context.getString(R.string.format_language_original, language)
            else -> language
        }
}

@Composable
internal fun rememberFormatLabels(): FormatLabels {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) { FormatLabels(context, configuration.locales[0]) }
}
