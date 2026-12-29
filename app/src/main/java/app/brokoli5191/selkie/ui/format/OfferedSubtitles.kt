package app.brokoli5191.selkie.ui.format

import app.brokoli5191.selkie.R
import java.text.Collator
import java.util.Locale

/**
 * The subtitles of a video in the order of the page: first what is chosen at the beginning, then
 * those that a person wrote, then the automatic ones. The languages of whoever uses the phone come
 * before all others.
 *
 * @param usual what is chosen at the beginning
 * @param spoken the codes of the languages that the phone is set to
 * @param locale the language that the names are in
 * @param textOf looks up a text and puts something into it
 */
class OfferedSubtitles(
    languages: List<SubtitleLanguage>,
    private val usual: List<SubtitleLanguage>,
    private val spoken: List<String>,
    private val locale: Locale,
    private val textOf: (id: Int, argument: String) -> String,
) {
    private val names: Map<String, String> = namesOf(languages)

    val usualCodes: List<String>
        get() = usual.map { it.code }

    val all: List<SubtitleLanguage> =
        languages.sortedWith(
            compareBy<SubtitleLanguage>(
                    { it !in usual },
                    SubtitleLanguage::isAutomatic,
                    { it.code == LIVE_CHAT },
                    ::rankOf,
                )
                .thenBy(Collator.getInstance(locale), ::nameOf),
        )

    fun nameOf(language: SubtitleLanguage): String = names.getValue(language.code)

    /** Those that nobody would get without choosing them, out of [chosen]. */
    fun newIn(chosen: List<String>): List<SubtitleLanguage> = all.filter {
        it.code in chosen && it !in usual
    }

    /**
     * Out of [chosen], those that the settings have to name from now on. As long as they name none,
     * yt-dlp takes one by itself, and it does not do that any more once another one is named.
     *
     * @param named the list in the settings
     */
    fun toRemember(chosen: List<String>, named: String): List<SubtitleLanguage> {
        val new = newIn(chosen)
        return if (new.isEmpty() || named.split(',').any(String::isNotBlank)) new
        else all.filter { it.code in chosen }
    }

    /** Those that get a place on the page: a few that a person wrote, and all of [picked]. */
    fun inView(picked: List<String>): List<SubtitleLanguage> {
        val first = all.filterNot { it.isAutomatic }.take(IN_VIEW)
        return first + all.filter { it.code in picked && it !in first }
    }

    fun search(text: String): List<SubtitleLanguage> = all.filter {
        nameOf(it).contains(text.trim(), ignoreCase = true) ||
            it.code.startsWith(text.trim(), ignoreCase = true)
    }

    private fun rankOf(language: SubtitleLanguage): Int =
        spoken.indexOf(language.code.substringBefore('-')).let { if (it < 0) spoken.size else it }

    /** Different ones for each code, even if two of them are in the same language. */
    private fun namesOf(languages: List<SubtitleLanguage>): Map<String, String> {
        val names = languages.associate { it.code to describe(it) }
        val counts = names.values.groupingBy { it }.eachCount()
        return names.mapValues { (code, name) ->
            if (counts.getValue(name) > 1) "$name, $code" else name
        }
    }

    private fun describe(language: SubtitleLanguage): String {
        val code = language.code
        val name =
            when {
                code == LIVE_CHAT -> textOf(R.string.format_live_chat, "")
                code.endsWith(ORIGINAL) ->
                    textOf(
                        R.string.format_language_original,
                        languageName(code.removeSuffix(ORIGINAL), locale),
                    )

                else -> languageName(code, locale, language.givenName)
            }
        return if (language.isAutomatic) textOf(R.string.format_language_automatic, name) else name
    }

    companion object {
        /** More of them than this need a way to search. */
        const val IN_VIEW = 5
        /** What people have written while a video was live. yt-dlp treats it like subtitles. */
        private const val LIVE_CHAT = "live_chat"
        /** Behind the language that is spoken in a video on YouTube. */
        private const val ORIGINAL = "-orig"
    }
}

/**
 * What people call a language.
 *
 * @param locale the language that the name shall be in
 * @param givenName what a website calls it. It helps if the code is not a common one.
 */
fun languageName(code: String, locale: Locale, givenName: String? = null): String {
    val tag = code.replace('_', '-')
    val language = Locale.forLanguageTag(tag)
    // What nobody knows is only repeated. "de-en" is German made from English, not a country.
    val isKnown =
        language.language.isNotEmpty() &&
            !language.getDisplayLanguage(locale).equals(language.language, ignoreCase = true) &&
            (language.country.isEmpty() || language.getDisplayCountry(locale) != language.country)
    // YouTube puts more into the code if there is a second one in the same language.
    val hasMore = language.toLanguageTag().count { it == '-' } != tag.count { it == '-' }
    val name = language.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    return when {
        !isKnown -> givenName ?: code
        hasMore -> givenName ?: "$name, $code"
        else -> name
    }
}

/**
 * The names of several languages by their code. A country is only part of it if there is more than
 * one for the same language.
 */
fun languageNames(codes: List<String>, locale: Locale): Map<String, String> {
    val names = codes.associateWith { languageName(it.substringBefore('-'), locale) }
    val counts = names.values.groupingBy { it }.eachCount()
    return names.mapValues { (code, name) ->
        if (counts.getValue(name) > 1) languageName(code, locale) else name
    }
}
