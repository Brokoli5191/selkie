package app.brokoli5191.selkie.ui.format

import app.brokoli5191.selkie.R
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class OfferedSubtitlesTest {
    private fun written(vararg codes: String) = codes.map { SubtitleLanguage(it) }

    private fun automatic(vararg codes: String) = codes.map {
        SubtitleLanguage(it, isAutomatic = true)
    }

    private fun offer(
        languages: List<SubtitleLanguage>,
        usual: List<SubtitleLanguage> = emptyList(),
        spoken: List<String> = listOf("en"),
        locale: Locale = Locale.ENGLISH,
    ) =
        OfferedSubtitles(languages, usual, spoken, locale) { id, language ->
            when (id) {
                R.string.format_live_chat -> "Live chat"
                R.string.format_language_original -> "$language, original"
                R.string.format_language_automatic -> "$language, automatic"
                else -> error("Not used here")
            }
        }

    private fun List<SubtitleLanguage>.codes() = map { it.code }

    private fun OfferedSubtitles.names() = all.map(::nameOf)

    @Test
    fun `begins with chosen ones and with languages that somebody speaks`() {
        val languages = written("cs", "de", "en", "live_chat", "nl", "bg")

        val offer = offer(languages, usual = written("nl"), spoken = listOf("de", "en"))

        assertEquals(listOf("nl", "de", "en", "bg", "cs", "live_chat"), offer.all.codes())
        assertEquals(listOf("nl"), offer.usualCodes)
    }

    @Test
    fun `automatic ones come after those that a person wrote`() {
        val offer = offer(automatic("en-orig", "bg") + written("sv"))

        assertEquals(
            listOf("Swedish", "English, original, automatic", "Bulgarian, automatic"),
            offer.names(),
        )
    }

    @Test
    fun `names are in the language of the app and sorted by it`() {
        val offer = offer(written("sv", "am", "arz", "bg"), locale = Locale.GERMAN)

        assertEquals(
            listOf("Ägyptisches Arabisch", "Amharisch", "Bulgarisch", "Schwedisch"),
            offer.names(),
        )
    }

    @Test
    fun `tells apart two in the same language`() {
        val languages =
            listOf(
                SubtitleLanguage("en", givenName = "English"),
                SubtitleLanguage("en-US"),
                SubtitleLanguage("en-nP7-2PuUl7o", givenName = "English - for the deaf"),
                SubtitleLanguage("eng"),
            )

        assertEquals(
            setOf(
                "English, en",
                "English (United States)",
                "English - for the deaf",
                "English, eng",
            ),
            offer(languages).names().toSet(),
        )
    }

    @Test
    fun `an unknown code is explained by the website or stands for itself`() {
        assertEquals("Klingon", languageName("x-odd", Locale.ENGLISH, "Klingon"))
        assertEquals("track 1", languageName("track 1", Locale.ENGLISH))
        // YouTube has made German subtitles out of the English ones.
        assertEquals(
            "German from English",
            languageName("de-en", Locale.ENGLISH, "German from English"),
        )
        assertEquals("Spanish (Latin America)", languageName("es-419", Locale.ENGLISH, "Spanish"))
        assertEquals("Portuguese (Brazil)", languageName("pt_BR", Locale.ENGLISH))
    }

    @Test
    fun `a country is named only if it makes a difference`() {
        assertEquals(
            mapOf("en-US" to "English", "de-DE" to "German"),
            languageNames(listOf("en-US", "de-DE"), Locale.ENGLISH),
        )
        assertEquals(
            mapOf(
                "es-ES" to "Spanish (Spain)",
                "es-419" to "Spanish (Latin America)",
                "de-DE" to "German",
            ),
            languageNames(listOf("es-ES", "es-419", "de-DE"), Locale.ENGLISH),
        )
        assertEquals(1, languageNames(listOf("en-US", "en-US"), Locale.ENGLISH).size)
    }

    @Test
    fun `a few have a place on the page and picked ones as well`() {
        val offer = offer(written("bg", "cs", "da", "de", "en", "et", "fi") + automatic("en-orig"))

        assertEquals(listOf("en", "bg", "cs", "da", "et"), offer.inView(emptyList()).codes())
        assertEquals(
            listOf("en", "bg", "cs", "da", "et", "fi", "en-orig"),
            offer.inView(listOf("en-orig", "fi", "en")).codes(),
        )
    }

    @Test
    fun `finds a language by its name or its code`() {
        val offer = offer(written("de", "da", "en-US") + automatic("en-orig"))

        assertEquals(listOf("de"), offer.search(" germ").codes())
        assertEquals(listOf("en-US", "en-orig"), offer.search("EN-").codes())
        assertEquals(listOf("en-orig"), offer.search("auto").codes())
        assertEquals(offer.all, offer.search(""))
        assertEquals(emptyList<String>(), offer.search("xyz").codes())
    }

    @Test
    fun `with no language in the settings, everything that is marked is remembered`() {
        val offer = offer(written("de", "en", "nl"), usual = written("en"))

        assertEquals(listOf("en", "de"), offer.toRemember(listOf("en", "de"), " , ").codes())
        assertEquals(listOf("de"), offer.toRemember(listOf("en", "de"), "en.*").codes())
        assertEquals(emptyList<String>(), offer.toRemember(listOf("en"), "").codes())
    }

    @Test
    fun `knows which ones the settings do not ask for`() {
        val offer = offer(written("de", "en", "nl"), usual = written("en"))

        assertEquals(listOf("nl"), offer.newIn(listOf("en", "nl")).codes())
        assertEquals(emptyList<String>(), offer.newIn(listOf("en")).codes())
    }
}
