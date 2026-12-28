package app.brokoli5191.selkie.ui.settings

import app.brokoli5191.selkie.settings.ORIGINAL_LANGUAGE
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleLanguagesTest {
    /** Whether yt-dlp takes subtitles with this [code]. It compares the whole code. */
    private fun String.finds(code: String): Boolean = split(',').any { Regex(it).matches(code) }

    @Test
    fun `every language of the list finds itself and its variants`() {
        val languages = languagesToChoose("", emptyList(), Locale.ENGLISH) - ORIGINAL_LANGUAGE
        for (language in languages) {
            val pattern = withSubtitleLanguages("", setOf(language))

            assertTrue(pattern, pattern.finds(language))
            assertTrue(pattern, pattern.finds("$language-XY"))
            for (other in languages - language) assertFalse(pattern, pattern.finds(other))
        }
    }

    @Test
    fun `websites may use old codes`() {
        assertTrue(withSubtitleLanguages("", setOf("he")).finds("iw"))
        assertTrue(withSubtitleLanguages("", setOf("no")).finds("nb"))
    }

    @Test
    fun `from ticks to patterns and back`() {
        val all = languagesToChoose("", emptyList(), Locale.ENGLISH)

        assertEquals(all, subtitleLanguages(withSubtitleLanguages("", all.toSet())))
        assertEquals("de.*,en.*", withSubtitleLanguages("", linkedSetOf("de", "en")))
        assertEquals("", withSubtitleLanguages("en.*,.*-orig", emptySet()))
    }

    @Test
    fun `patterns that somebody wrote survive`() {
        val patterns = "en.*,-live_chat,pt-BR,de-(AT|CH),.*-orig,all"
        val ticked = subtitleLanguages(patterns)
        assertEquals(
            listOf("en", "-live_chat", "pt-BR", "de-(AT|CH)", ORIGINAL_LANGUAGE, "all"),
            ticked,
        )

        assertEquals(patterns, withSubtitleLanguages(patterns, ticked.toSet()))
        assertEquals("$patterns,fr.*", withSubtitleLanguages(patterns, ticked.toSet() + "fr"))
        assertEquals(
            "-live_chat,pt-BR,de-(AT|CH),.*-orig,all",
            withSubtitleLanguages(patterns, ticked.toSet() - "en"),
        )
    }

    @Test
    fun `a language is the same however it is written`() {
        assertEquals(listOf("en"), subtitleLanguages("en, EN.* ,,en.*"))
        assertEquals("en,en.*,de.*", withSubtitleLanguages("en,en.*", setOf("en", "de")))
        assertEquals("de.*", withSubtitleLanguages("en,en.*", setOf("de")))
    }

    @Test
    fun `mistakes in a pattern are found`() {
        assertEquals("en-(GB|US", unreadablePattern("de.*,en-(GB|US"))
        assertEquals("*", unreadablePattern("*"))
        assertNull(unreadablePattern("de.*,en-(GB|US),-live_chat,"))
        assertEquals("de.*,-live_chat", tidyPatterns(" de.* ,, -live_chat,"))
    }

    @Test
    fun `languages have names and patterns stay as they are`() {
        assertEquals("German", languageName("de", Locale.ENGLISH))
        assertEquals("Deutsch", languageName("de", Locale.GERMAN))
        assertEquals("Français", languageName("fr", Locale.FRENCH))
        assertEquals("Portuguese (Brazil)", languageName("pt-BR", Locale.ENGLISH))
        for (pattern in listOf("xx", "en-(GB|US)", "-live_chat", "a.*")) {
            assertEquals(pattern, languageName(pattern, Locale.ENGLISH))
        }
    }

    @Test
    fun `what is ticked and what the phone speaks comes first`() {
        val phone = listOf("de-AT", "nb-NO", "en-US").map(Locale::forLanguageTag)

        val options = languagesToChoose("fr.*,-live_chat", phone, Locale.ENGLISH)

        assertEquals(
            listOf("fr", "-live_chat", ORIGINAL_LANGUAGE, "de", "no", "en", "sq", "ar"),
            options.take(8),
        )
        assertEquals(options.distinct(), options)
    }
}
