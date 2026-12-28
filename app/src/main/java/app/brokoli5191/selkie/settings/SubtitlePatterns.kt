package app.brokoli5191.selkie.settings

import java.util.Locale

/*
 * yt-dlp wants the languages of subtitles as a list of regular expressions, for example
 * "de.*,en.*". Everywhere else in Selkie, a language is its code.
 */

/** The language that people speak in a video. YouTube marks it this way. */
internal const val ORIGINAL_LANGUAGE = ".*-orig"

/** What most people want: the language of their [phone], English and the original. */
internal fun usualPatterns(phone: Locale): String =
    listOf(phone.code, "en", ORIGINAL_LANGUAGE).distinct().joinToString(",") { patternOf(it) }

/** Finds the variants of a language as well, for example `en-GB`. */
internal fun patternOf(language: String): String =
    SpecialPatterns[language] ?: if (LanguageCode.matches(language)) "$language.*" else language

private val LanguageCode = Regex("[a-z]{2,3}")

/** The code of the language that [part] stands for, or [part] itself if it says anything else. */
internal fun languageOf(part: String): String {
    val pattern = part.lowercase()
    return SpecialPatterns.entries.find { it.value == pattern }?.key
        ?: PlainPattern.matchEntire(pattern)?.groupValues?.get(1)
        ?: part
}

/** A code, or a code with everything that can follow it. */
private val PlainPattern = Regex("""([a-z]{2,3})(?:\.\*)?""")

private val SpecialPatterns =
    mapOf(
        // Not Filipino, which is "fil".
        "fi" to "fi(-.*)?",
        // Websites use old and new codes for these two.
        "he" to "(he|iw).*",
        "no" to "(no|nb|nn).*",
    )

/** Without the country, for example `de`. */
internal val Locale.code: String
    get() =
        when (val code = toLanguageTag().substringBefore('-')) {
            // The two ways to write Norwegian.
            "nb",
            "nn" -> "no"
            else -> code
        }
