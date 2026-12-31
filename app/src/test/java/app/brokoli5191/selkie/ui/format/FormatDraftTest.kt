package app.brokoli5191.selkie.ui.format

import androidx.compose.runtime.saveable.SaverScope
import app.brokoli5191.selkie.download.FormatChoice
import app.brokoli5191.selkie.download.VideoClip
import app.brokoli5191.selkie.settings.DownloadKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatDraftTest {
    private val info = FormatSamples.video
    private val offer = OfferedFormats(info, DownloadKind.Video)
    private val subtitles = info.subtitleLanguages()

    private fun option(id: String) = offer.combinationOf(listOf(id)).formats.single()

    private fun FormatDraft.choice() = toChoice(info, offer, subtitles)

    private fun FormatChoice.ids() = formats.map { it.formatId }

    @Test
    fun `whoever changes nothing gets what yt-dlp suggests`() {
        assertEquals(FormatChoice(info.suggestedFormats), FormatDraft().choice())
    }

    @Test
    fun `yt-dlp decides if nobody knows its suggestion`() {
        val offer = OfferedFormats(info, DownloadKind.Audio, willFit = false)

        val choice = FormatDraft().toChoice(info, offer, subtitles)

        assertEquals(FormatChoice(emptyList()), choice)
        assertNull(FormatDraft().sizeFrom(offer, info))
    }

    @Test
    fun `a chosen video keeps the suggested sound`() {
        val draft = FormatDraft().choose(option("302"), offer)

        assertEquals(listOf("302", "140"), draft.choice().ids())
    }

    // Then the settings still apply, for example the one that makes MP3 files.
    @Test
    fun `whoever picks the suggested formats by hand wants nothing else`() {
        val info = info.copy(requestedFormats = info.suggestedFormats.map { it.copy(note = "") })
        val offer = OfferedFormats(info, DownloadKind.Video)

        val draft = FormatDraft().choose(option("302"), offer).choose(option("399"), offer)

        assertEquals(listOf("399", "140"), draft.formats)
        assertEquals(info.suggestedFormats, draft.toChoice(info, offer, subtitles).formats)
    }

    // The lists do not tick it before that, so nobody could know that the tap takes it away.
    @Test
    fun `the first tap on a suggested sound does not take it away`() {
        val draft = FormatDraft().choose(option("140"), offer)

        assertEquals(listOf("399", "140"), draft.formats)
        assertEquals(listOf("399"), draft.choose(option("140"), offer).formats)
    }

    @Test
    fun `a sound is added to the suggested video`() {
        val draft = FormatDraft().choose(option("251"), offer)

        assertEquals(listOf("399", "140", "251"), draft.choice().ids())
    }

    @Test
    fun `without the suggested video its sound is left`() {
        val draft = FormatDraft().leaveOutVideo(offer)

        assertEquals(listOf("140"), draft.choice().ids())
        assertEquals(listOf("251"), draft.choose(option("251"), offer).choice().ids())
        assertEquals(listOf("399", "140"), draft.choose(option("399"), offer).choice().ids())
    }

    @Test
    fun `subtitles are handed over as patterns and sorted by who wrote them`() {
        val draft =
            FormatDraft(languages = listOf("de")).toggle(subtitles.first { it.code == "nl" })
        val automatic = draft.toggle(subtitles.first { it.isAutomatic })

        assertEquals(listOf("de", "nl"), draft.choice().subtitles)
        assertEquals(emptyList<String>(), draft.choice().automaticSubtitles)
        assertEquals(listOf("en-orig"), automatic.choice().automaticSubtitles)
        assertEquals(
            listOf("nl"),
            draft.toggle(subtitles.first { it.code == "de" }).choice().subtitles,
        )
    }

    @Test
    fun `a title that was not changed is not a new one`() {
        assertEquals("", FormatDraft(title = "Old").rename(info.title, info).title)
        assertEquals("", FormatDraft(title = "Old").rename("  ", info).title)
        assertEquals("My caves", FormatDraft().rename(" My\ncaves ", info).choice().title)
    }

    @Test
    fun `a clip as long as the video is no clip`() {
        assertEquals(emptyList<VideoClip>(), FormatDraft(clip = VideoClip(0, 754)).choice().clips)
        assertEquals(
            listOf(VideoClip(10, 754)),
            FormatDraft(clip = VideoClip(10, 754)).choice().clips,
        )
    }

    @Test
    fun `a clip needs its share of the size`() {
        val half = FormatDraft(clip = VideoClip(0, 377))
        assertEquals(184_200_000L, FormatDraft().sizeFrom(offer, info))
        assertEquals(92_100_000L, half.sizeFrom(offer, info))
        assertFalse(FormatDraft().isEstimateFrom(offer, info))
        assertTrue("The other half can need more", half.isEstimateFrom(offer, info))
        val all = FormatDraft(clip = VideoClip(0, info.length))
        assertEquals(184_200_000L, all.sizeFrom(offer, info))
        assertFalse("It is the whole video", all.isEstimateFrom(offer, info))
    }

    @Test
    fun `everything survives when Android closes the app`() {
        val draft =
            FormatDraft(
                languages = listOf("en", "de"),
                remembersLanguages = true,
                title = "Caves \"and\" more",
                formats = listOf("399", "251"),
                clip = VideoClip(1, 2),
                splitsChapters = true,
            )

        val saved = with(FormatDraft.Saver) { SaverScope { true }.save(draft) }

        assertEquals(draft, FormatDraft.Saver.restore(saved!!))
    }

    @Test
    fun `a bare file is handed over as it is`() {
        val file = FormatSamples.file
        val offer = OfferedFormats(file, DownloadKind.Video)

        val choice = FormatDraft().toChoice(file, offer, emptyList())

        assertEquals(file.suggestedFormats, choice.formats)
        assertEquals(0, file.length)
    }
}
