package app.brokoli5191.selkie.ui.format

import androidx.compose.runtime.saveable.Saver
import app.brokoli5191.selkie.download.FormatChoice
import app.brokoli5191.selkie.download.VideoClip
import app.brokoli5191.selkie.download.VideoInfo
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Everything that somebody has chosen on the page so far. */
@Serializable
data class FormatDraft(
    /** The codes of all subtitles that are wanted. */
    val languages: List<String> = emptyList(),
    val remembersLanguages: Boolean = false,
    /** Empty to keep the original one. */
    val title: String = "",
    /** The IDs of those that were picked by hand, or null for what yt-dlp suggests. */
    val formats: List<String>? = null,
    val clip: VideoClip? = null,
    val splitsChapters: Boolean = false,
) {
    /** Null if nobody can tell yet what yt-dlp will take. */
    fun chosenFrom(offer: OfferedFormats): Combination? =
        if (formats == null) offer.suggestion else offer.combinationOf(formats)

    fun choose(option: FormatOption, offer: OfferedFormats): FormatDraft {
        // The lists do not tick what is only suggested. A tap on it there means that somebody wants
        // it, and does not take it away.
        val isSuggested = formats == null && offer.suggestion?.contains(option) == true
        return change(offer) { if (isSuggested) this else choose(option, offer.usualSound) }
    }

    fun leaveOutVideo(offer: OfferedFormats): FormatDraft =
        change(offer) { withoutVideo(offer.usualSound) }

    private fun change(offer: OfferedFormats, to: Combination.() -> Combination): FormatDraft =
        copy(formats = (chosenFrom(offer) ?: Combination()).to().ids)

    fun toggle(language: SubtitleLanguage): FormatDraft =
        copy(
            languages =
                if (language.code in languages) languages - language.code
                else languages + language.code,
        )

    /** @param title what somebody has typed. A file name has no place for line breaks. */
    fun rename(title: String, info: VideoInfo): FormatDraft {
        val name = title.replace(Regex("""\s+"""), " ").trim()
        return copy(title = if (name == info.title) "" else name)
    }

    fun toChoice(
        info: VideoInfo,
        offer: OfferedFormats,
        offeredLanguages: List<SubtitleLanguage>,
    ): FormatChoice {
        val wanted = offeredLanguages.filter { it.code in languages }
        val (automatic, written) = wanted.partition { it.isAutomatic }
        val chosen = chosenFrom(offer)
        return FormatChoice(
            formats =
                when {
                    chosen == null -> emptyList()
                    // The very same list tells the task that nobody wants anything else.
                    chosen.ids == offer.suggestion?.ids -> info.suggestedFormats
                    else -> chosen.formats.map { it.format }
                },
            clips = listOfNotNull(partOf(info)),
            splitByChapter = splitsChapters,
            title = title,
            subtitles = written.map { it.pattern },
            automaticSubtitles = automatic.map { it.pattern },
        )
    }

    /** The part that somebody wants, or null if that is the whole video. */
    private fun partOf(info: VideoInfo): VideoClip? = clip?.takeIf { it.seconds < info.length }

    /** What will be downloaded in bytes, or null if nobody knows. A clip needs only its share. */
    fun sizeFrom(offer: OfferedFormats, info: VideoInfo): Long? {
        val size = chosenFrom(offer)?.size ?: return null
        val part = partOf(info) ?: return size
        return size * part.seconds / info.length
    }

    /** Whether it can also be another size than [sizeFrom] says. */
    fun isEstimateFrom(offer: OfferedFormats, info: VideoInfo): Boolean =
        partOf(info) != null || chosenFrom(offer)?.isEstimate == true

    companion object {
        val Saver: Saver<FormatDraft, String> =
            Saver(
                save = { Json.encodeToString(it) },
                restore = { Json.decodeFromString<FormatDraft>(it) },
            )
    }
}

/** In seconds, or 0 if it is not known. */
val VideoInfo.length: Int
    get() = duration?.roundToInt()?.coerceAtLeast(0) ?: 0
