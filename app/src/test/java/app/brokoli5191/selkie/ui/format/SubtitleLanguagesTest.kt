package app.brokoli5191.selkie.ui.format

import app.brokoli5191.selkie.download.SubtitleFormat
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.ui.fakeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleLanguagesTest {
    private val settings = fakeSettings()

    private fun written(vararg codes: String) = codes.map { SubtitleLanguage(it) }

    private fun automatic(vararg codes: String) = codes.map {
        SubtitleLanguage(it, isAutomatic = true)
    }

    private fun List<SubtitleLanguage>.codes() = map { it.code }

    @Test
    fun `automatic ones do not count if a person has written them`() {
        val format = listOf(SubtitleFormat("vtt", name = "Something"))
        val info =
            VideoInfo(
                subtitles = mapOf("de" to format, "fr" to emptyList()),
                automaticCaptions = mapOf("de" to format, "en" to format),
            )

        assertEquals(
            listOf(
                SubtitleLanguage("de", isAutomatic = false, "Something"),
                SubtitleLanguage("en", isAutomatic = true, "Something"),
            ),
            info.subtitleLanguages(),
        )
    }

    @Test
    fun `a live stream has no subtitles for what is still to come`() {
        val chat = mapOf("live_chat" to listOf(SubtitleFormat("json")))

        assertEquals(
            emptyList<SubtitleLanguage>(),
            VideoInfo(subtitles = chat, isLive = true).subtitleLanguages(),
        )
        assertEquals(listOf("live_chat"), VideoInfo(subtitles = chat).subtitleLanguages().codes())
    }

    @Test
    fun `patterns have to match the whole code`() {
        val languages = written("en", "en-US", "en-orig", "de", "den", "zh-Hans")

        assertEquals(listOf("en", "en-US", "en-orig"), languages.matching("en.*,.*-orig").codes())
        assertEquals(listOf("en"), languages.matching("en").codes())
        assertEquals(listOf("en", "den"), languages.matching(".*en").codes())
        assertEquals(listOf("zh-Hans"), languages.matching("ZH-hans").codes())
        assertEquals(emptyList<String>(), languages.matching("fr").codes())
    }

    @Test
    fun `a minus takes away what was chosen before it`() {
        val languages = written("en", "de", "live_chat")

        assertEquals(listOf("en", "de"), languages.matching("all, -live_chat").codes())
        assertEquals(listOf("de"), languages.matching("de").codes())
        assertEquals(listOf("en", "de", "live_chat"), languages.matching("-de,all").codes())
        assertEquals(emptyList<String>(), languages.matching("all,-all").codes())
    }

    @Test
    fun `a pattern that makes no sense chooses nothing`() {
        assertEquals(listOf("de"), written("en", "de").matching("e[n,de").codes())
    }

    @Test
    fun `without any pattern yt-dlp takes a single one`() {
        assertEquals(listOf("en-GB"), written("de", "en-GB").matching("").codes())
        assertEquals(listOf("en"), written("en-GB", "en").matching(" , ").codes())
        assertEquals(listOf("en"), (written("de") + automatic("en")).matching("").codes())
        assertEquals(listOf("de"), (written("de") + automatic("fr")).matching("").codes())
        assertEquals(emptyList<String>(), written().matching("").codes())
    }

    @Test
    fun `begins with what the settings ask for`() {
        val languages = written("en", "de") + automatic("en-orig")
        settings[Subtitles.Languages] = "en.*,.*-orig"

        assertEquals(emptyList<String>(), languages.askedFor(settings).codes())

        settings[Subtitles.IsOn] = true
        assertEquals(listOf("en"), languages.askedFor(settings).codes())

        settings[Subtitles.Automatic] = true
        assertEquals(listOf("en", "en-orig"), languages.askedFor(settings).codes())
    }

    @Test
    fun `the pattern of a code finds nothing else`() {
        val code = "en.x+(1),|"
        val languages = written(code, "en.xx(1),|", "en")

        assertEquals(listOf(code), languages.matching(languages.first().pattern).codes())
        assertEquals("de", SubtitleLanguage("de").pattern)
        assertEquals("zh-Hans", SubtitleLanguage("zh-Hans").pattern)
    }

    @Test
    fun `remembers languages beside those that are there`() {
        settings[Subtitles.IsOn] = true
        settings[Subtitles.Languages] = "en.*,.*-orig"

        settings.remember(written("de", "nl"))

        assertEquals("en.*,.*-orig,de,nl", settings[Subtitles.Languages])
        assertFalse(settings[Subtitles.Automatic])
        assertEquals(
            listOf("en", "de"),
            written("en", "fr", "de").askedFor(settings).codes(),
        )
    }

    @Test
    fun `nobody gets languages that were set while subtitles were off`() {
        settings.remember(automatic("de"))

        assertEquals("de", settings[Subtitles.Languages])
        assertTrue(settings[Subtitles.IsOn])
        assertTrue(settings[Subtitles.Automatic])
    }

    @Test
    fun `remembering nothing changes nothing`() {
        settings.remember(emptyList())

        assertFalse(settings[Subtitles.IsOn])
        assertEquals(Subtitles.Languages.default, settings[Subtitles.Languages])
    }
}
