package app.brokoli5191.selkie.ui.format

import androidx.annotation.StringRes
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Format
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.DownloadKind

/**
 * Everything that can be chosen for a video.
 *
 * @param kind if somebody only wants to hear it, sounds come first, and a video without any is of
 *   no use
 * @param willFit whether the formats that yt-dlp has suggested are those it is going to take
 */
class OfferedFormats(
    info: VideoInfo,
    private val kind: DownloadKind,
    willFit: Boolean = true,
) {
    private val options: List<FormatOption> =
        info.formats
            .orEmpty()
            // yt-dlp puts the best one at the end.
            .asReversed()
            .mapNotNull(Format::toOption)
            .distinctBy { it.id }

    /** In the order of the page. Each group begins with the best one. */
    val groups: Map<FormatParts, List<FormatOption>> =
        partsFor(kind)
            .associateWith { parts ->
                options
                    .filter { it.parts == parts }
                    .sortedWith(if (parts == FormatParts.SoundOnly) bySound else byPicture)
            }
            .filterValues { it.isNotEmpty() }

    private val sounds: List<FormatOption> = groups[FormatParts.SoundOnly].orEmpty()

    // The list says more about a format than the suggestion does.
    private val suggested: List<FormatOption> =
        info.suggestedFormats.mapNotNull { format ->
            options.find { it.id == format.formatId } ?: format.toOption()
        }

    /** What yt-dlp takes by itself, or null if nobody knows. */
    val suggestion: Combination? =
        Combination(suggested).takeIf { willFit && suggested.isNotEmpty() }

    /** Goes with a video as long as nobody picks another one. */
    val usualSound: FormatOption? =
        suggested.find { it.parts == FormatParts.SoundOnly } ?: sounds.firstOrNull()

    /** Whether anything else can be picked than the suggestion, be it only a part of it. */
    val hasChoice: Boolean
        get() {
            val offered = groups.values.flatten()
            return offered.size > 1 || offered.any { suggestion == null || it !in suggestion }
        }

    /** Whether there is a sound that can be saved without any video. */
    val hasSounds: Boolean
        get() = sounds.isNotEmpty()

    /** A sentence about what the choice means, for the group that it is about. */
    @StringRes
    fun hintFor(parts: FormatParts, chosen: Combination?): Int? {
        val isSilent = chosen?.isSilent == true
        return when (parts) {
            FormatParts.VideoWithSound ->
                R.string.format_only_sound_is_saved.takeIf { kind == DownloadKind.Audio }

            FormatParts.VideoOnly ->
                when {
                    hasSounds -> R.string.format_sound_is_added
                    // If there is no sound at all, the name of the group says enough.
                    isSilent && FormatParts.VideoWithSound in groups -> R.string.format_silent
                    else -> null
                }

            FormatParts.SoundOnly ->
                when {
                    isSilent -> R.string.format_silent
                    chosen?.hasSeveralSounds == true -> R.string.format_several_sounds
                    else -> null
                }
        }
    }

    /** @param ids of formats that are offered. Others are left out. */
    fun combinationOf(ids: List<String>): Combination {
        val known = (options + suggested).associateBy { it.id }
        return Combination(ids.mapNotNull(known::get))
    }
}

/**
 * As much of a group as fits its importance: the best ones and those of [chosen].
 *
 * @return all of them if there is only one more
 */
fun List<FormatOption>.best(chosen: Combination?): List<FormatOption> {
    val best = filterIndexed { index, option ->
        index < FORMATS_IN_VIEW || (chosen != null && option in chosen)
    }
    return if (size - best.size > 1) best else this
}

private fun partsFor(kind: DownloadKind): List<FormatParts> =
    if (kind == DownloadKind.Audio) listOf(FormatParts.SoundOnly, FormatParts.VideoWithSound)
    else FormatParts.entries

/** Formats that are equal in this keep the order of yt-dlp, which also knows about codecs. */
private val byPicture: Comparator<FormatOption> =
    compareByDescending<FormatOption> { it.stream.resolution ?: 0 }
        .thenByDescending { it.fastFrames ?: 0 }
        .thenByDescending { it.languagePreference }

/** The original language comes first, and all sounds of a language stay together. */
private val bySound: Comparator<FormatOption> =
    compareByDescending<FormatOption> { it.languagePreference }
        .thenBy { it.spoken.orEmpty() }
        .thenBy { it.isEvenedOut }
        .thenByDescending { it.bitrate ?: 0 }

/** yt-dlp counts it as -1 if a website does not say anything. */
private val FormatOption.languagePreference: Double
    get() = format.languagePreference ?: -1.0

private const val FORMATS_IN_VIEW = 6
