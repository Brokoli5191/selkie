package app.brokoli5191.selkie.ui.settings

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.MultiChoiceDialog
import app.brokoli5191.selkie.ui.text.joined
import java.text.Collator
import java.util.Locale

/*
 * yt-dlp wants the languages of subtitles as a list of regular expressions. Most people want to
 * tick "German". So every part of the list is either a language that Selkie knows, or it is left
 * exactly as somebody wrote it.
 */

/** The language that people speak in a video. YouTube marks it this way. */
internal const val ORIGINAL_LANGUAGE = ".*-orig"

private const val ALL_LANGUAGES = "all"

/** What [patterns] asks for: codes of languages, and all patterns that are more than that. */
internal fun subtitleLanguages(patterns: String): List<String> =
    patterns.parts().map(::languageOf).distinct()

/** Changes [patterns] so that it asks for the [chosen] ones. The others stay as they are. */
internal fun withSubtitleLanguages(patterns: String, chosen: Set<String>): String {
    val kept = patterns.parts().filter { languageOf(it) in chosen }
    val added = chosen - subtitleLanguages(patterns).toSet()
    return (kept + added.map(::patternOf)).joinToString(",")
}

/** The first part that is no regular expression. yt-dlp would refuse every download then. */
internal fun unreadablePattern(patterns: String): String? =
    patterns.parts().find { runCatching { Regex(it.removePrefix("-")) }.isFailure }

/** The same without anything between the parts that does not belong there. */
internal fun tidyPatterns(patterns: String): String = patterns.parts().joinToString(",")

private fun String.parts(): List<String> = split(',').map(String::trim).filter(String::isNotEmpty)

/** The code of the language that [part] stands for, or [part] itself if it says anything else. */
private fun languageOf(part: String): String {
    val pattern = part.lowercase()
    return SpecialPatterns.entries.find { it.value == pattern }?.key
        ?: PlainPattern.matchEntire(pattern)?.groupValues?.get(1)
        ?: part
}

/** A code, or a code with everything that can follow it. */
private val PlainPattern = Regex("""([a-z]{2,3})(?:\.\*)?""")

/** Finds the variants of a language as well, for example `en-GB`. */
private fun patternOf(language: String): String =
    SpecialPatterns[language] ?: if (LanguageCode.matches(language)) "$language.*" else language

private val LanguageCode = Regex("[a-z]{2,3}")

private val SpecialPatterns =
    mapOf(
        // Not Filipino, which is "fil".
        "fi" to "fi(-.*)?",
        // Websites use old and new codes for these two.
        "he" to "(he|iw).*",
        "no" to "(no|nb|nn).*",
    )

/** Those that most subtitles are written in. */
private val UsualLanguages =
    ("ar bg bn bs cs da de el en es et fa fi fil fr he hi hr hu id it ja ko lt lv mk ms nl no pl " +
            "pt ro ru sk sl sq sr sv ta te th tr uk ur vi zh")
        .split(' ')

/** The languages of a list for yt-dlp in words, for example "English, German". */
@Composable
internal fun subtitleLanguagesText(patterns: String): String {
    val names = subtitleLanguages(patterns).map { subtitleLanguageName(it) }
    val shown = names.take(if (names.size > MAX_NAMES) MAX_NAMES - 1 else MAX_NAMES)
    val more = names.size - shown.size
    return when {
        names.isEmpty() -> stringResource(R.string.subtitles_no_language)
        more == 0 -> shown.joined()
        else -> pluralStringResource(R.plurals.subtitles_and_more, more, shown.joined(), more)
    }
}

private const val MAX_NAMES = 4

@Composable
private fun subtitleLanguageName(language: String): String =
    when (language) {
        ORIGINAL_LANGUAGE -> stringResource(R.string.subtitles_original)
        ALL_LANGUAGES -> stringResource(R.string.all_languages)
        else -> languageName(language, LocalConfiguration.current.locales[0])
    }

/** What a language is called in another one. A pattern has no name and is shown as it is. */
internal fun languageName(code: String, inLanguage: Locale): String {
    if (!LanguageTag.matches(code)) return code
    val name = Locale.forLanguageTag(code).getDisplayName(inLanguage)
    return if (name.isEmpty() || name.equals(code, ignoreCase = true)) code
    else name.replaceFirstChar { it.titlecase(inLanguage) }
}

/** With a country or a script, for example `pt-BR`. */
private val LanguageTag = Regex("[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,8})*")

/**
 * What can be ticked: first what is there already and what the phone speaks, then all others by
 * their names.
 */
internal fun languagesToChoose(
    patterns: String,
    phoneLanguages: List<Locale>,
    inLanguage: Locale,
): List<String> {
    val byName =
        UsualLanguages.sortedWith(
            compareBy(Collator.getInstance(inLanguage)) { languageName(it, inLanguage) },
        )
    val phone = phoneLanguages.map { it.code }
    return (subtitleLanguages(patterns) + ORIGINAL_LANGUAGE + phone + byName).distinct()
}

private val Locale.code: String
    get() =
        when (val code = toLanguageTag().substringBefore('-')) {
            // The two ways to write Norwegian.
            "nb",
            "nn" -> "no"
            else -> code
        }

/** Asks for the languages of subtitles. */
@Composable
internal fun SubtitleLanguagesDialog(
    patterns: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val options = remember {
        val phone = Resources.getSystem().configuration.locales
        languagesToChoose(
            patterns = patterns,
            phoneLanguages = List(phone.size()) { phone[it] },
            inLanguage = locale,
        )
    }
    MultiChoiceDialog(
        title = stringResource(R.string.subtitles_languages),
        options = options,
        selected = subtitleLanguages(patterns).toSet(),
        onConfirm = { onSave(withSubtitleLanguages(patterns, it)) },
        label = { subtitleLanguageName(it) },
        onDismiss = onDismiss,
        explanation = {
            if (it == ORIGINAL_LANGUAGE) stringResource(R.string.subtitles_original_desc) else null
        },
    )
}
