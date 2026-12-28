package app.brokoli5191.selkie.ui.format

import app.brokoli5191.selkie.download.SubtitleFormat
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Subtitles
import java.util.regex.PatternSyntaxException

/**
 * Subtitles that a video has.
 *
 * @param code usually of a language, but it can be anything that a website came up with
 * @param isAutomatic whether a machine wrote them
 * @param givenName what the website calls them
 */
data class SubtitleLanguage(
    val code: String,
    val isAutomatic: Boolean = false,
    val givenName: String? = null,
) {
    /**
     * Finds only this one. yt-dlp splits its list of languages at the commas and reads what is left
     * as regular expressions.
     */
    val pattern: String
        get() = code.replace(SPECIAL) { "\\" + it.value }.replace(',', '.')

    private companion object {
        val SPECIAL = Regex("""[\\^$.|?*+()\[\]{}]""")
    }
}

/**
 * All of them, first those that a person wrote. An automatic one with the same code as one of these
 * is not there for yt-dlp. A live stream has none for what is still to come.
 */
fun VideoInfo.subtitleLanguages(): List<SubtitleLanguage> =
    if (isLive == true) emptyList()
    else
        subtitles.toLanguages(isAutomatic = false) +
            automaticCaptions.filterKeys { it !in subtitles }.toLanguages(isAutomatic = true)

private fun Map<String, List<SubtitleFormat>>.toLanguages(isAutomatic: Boolean) = filterValues {
    it.isNotEmpty()
}
    .map { (code, formats) ->
        SubtitleLanguage(code, isAutomatic, formats.firstNotNullOfOrNull { it.name })
    }

/** Those that are downloaded if nobody chooses any. */
fun List<SubtitleLanguage>.askedFor(settings: Settings): List<SubtitleLanguage> {
    if (!settings[Subtitles.IsOn]) return emptyList()
    val offered = if (settings[Subtitles.Automatic]) this else filterNot { it.isAutomatic }
    return offered.matching(settings[Subtitles.Languages])
}

/**
 * Makes the same choice as yt-dlp for `--sub-langs`.
 *
 * @param patterns regular expressions for the whole code or "all", one after the other. Those with
 *   a minus in front take away what the ones before have chosen.
 */
fun List<SubtitleLanguage>.matching(patterns: String): List<SubtitleLanguage> {
    val wanted = patterns.split(',').map(String::trim).filter(String::isNotEmpty)
    if (wanted.isEmpty()) return listOfNotNull(usual())
    return wanted
        .fold(emptySet<SubtitleLanguage>()) { chosen, pattern ->
            val found = matchingOne(pattern.removePrefix("-"))
            if (pattern.startsWith('-')) chosen - found.toSet() else chosen + found
        }
        .toList()
}

private fun List<SubtitleLanguage>.matchingOne(pattern: String): List<SubtitleLanguage> {
    if (pattern == "all") return this
    val regex =
        try {
            Regex(pattern, RegexOption.IGNORE_CASE)
        } catch (_: PatternSyntaxException) {
            // Anything can be written in the settings.
            return emptyList()
        }
    return filter { regex.matches(it.code) }
}

/** What yt-dlp takes if it is not told any language. */
private fun List<SubtitleLanguage>.usual(): SubtitleLanguage? =
    filterNot { it.isAutomatic }.english() ?: english() ?: firstOrNull()

private fun List<SubtitleLanguage>.english(): SubtitleLanguage? =
    find { it.code == "en" } ?: find { it.code.startsWith("en") }

/** From now on [languages] are downloaded with every video that has them. */
fun Settings.remember(languages: List<SubtitleLanguage>) {
    if (languages.isEmpty()) return
    // As long as subtitles are off, nobody gets what is written there.
    val before = if (this[Subtitles.IsOn]) this[Subtitles.Languages] else ""
    val patterns = before.split(',').map(String::trim) + languages.map { it.pattern }
    this[Subtitles.Languages] = patterns.filter(String::isNotEmpty).distinct().joinToString(",")
    if (languages.any { it.isAutomatic }) this[Subtitles.Automatic] = true
    this[Subtitles.IsOn] = true
}
