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

    fun choose(option: FormatOption, offer: OfferedFormats): FormatDraft =
        change(offer) { choose(option, offer.usualSound) }

    fun leaveOutVideo(offer: OfferedFormats): FormatDraft =
        change(offer) { withoutVideo(offer.usualSound) }

    private fun change(offer: OfferedFormats, to: Combination.() -> Combination): FormatDraft {
        val chosen = (chosenFrom(offer) ?: Combination()).to().ids
        // With the same formats as in the suggestion it counts as untouched.
        return copy(formats = chosen.takeUnless { it == offer.suggestion?.ids })
    }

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
        return FormatChoice(
            formats =
                when {
                    formats != null -> offer.combinationOf(formats).formats.map { it.format }
                    // The very same list tells the task that nobody has picked anything.
                    offer.suggestion != null -> info.suggestedFormats
                    else -> emptyList()
                },
            clips = listOfNotNull(clip?.takeIf { it.seconds < info.length }),
            splitByChapter = splitsChapters,
            title = title,
            subtitles = written.map { it.pattern },
            automaticSubtitles = automatic.map { it.pattern },
        )
    }

    /** What will be downloaded in bytes, or null if nobody knows. A clip needs only its share. */
    fun sizeFrom(offer: OfferedFormats, info: VideoInfo): Long? {
        val size = chosenFrom(offer)?.size ?: return null
        return if (clip == null || info.length == 0) size else size * clip.seconds / info.length
    }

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
