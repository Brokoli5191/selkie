package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.ui.fakeSettings
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitlesTest {
    private val settings = fakeSettings()
    private val before = Locale.getDefault()

    @After fun restoreLanguage() = Locale.setDefault(before)

    private fun languagesOn(phone: String): String {
        Locale.setDefault(Locale.forLanguageTag(phone))
        return settings[Subtitles.Languages]
    }

    @Test
    fun `subtitles are in the language of the phone, in English and in the original`() {
        assertEquals("de.*,en.*,.*-orig", languagesOn("de-AT"))
        assertEquals("fil.*,en.*,.*-orig", languagesOn("fil-PH"))
        assertEquals("(no|nb|nn).*,en.*,.*-orig", languagesOn("nb-NO"))
    }

    @Test
    fun `nobody gets English twice`() {
        assertEquals("en.*,.*-orig", languagesOn("en-GB"))
    }

    @Test
    fun `whoever has chosen languages keeps them`() {
        settings[Subtitles.Languages] = "nl.*"

        assertEquals("nl.*", languagesOn("de-AT"))
    }
}
