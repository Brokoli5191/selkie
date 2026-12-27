package app.brokoli5191.selkie.ui.format

import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Format
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.ui.format.FormatParts.SoundOnly
import app.brokoli5191.selkie.ui.format.FormatParts.VideoOnly
import app.brokoli5191.selkie.ui.format.FormatParts.VideoWithSound
import app.brokoli5191.selkie.ui.format.FormatSamples.both
import app.brokoli5191.selkie.ui.format.FormatSamples.picture
import app.brokoli5191.selkie.ui.format.FormatSamples.sound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfferedFormatsTest {
    private val offer = OfferedFormats(FormatSamples.video, DownloadKind.Video)

    private fun offerOf(vararg formats: Format, kind: DownloadKind = DownloadKind.Video) =
        OfferedFormats(VideoInfo(formats = formats.asList()), kind)

    private fun OfferedFormats.idsOf(parts: FormatParts) = groups[parts].orEmpty().map { it.id }

    @Test
    fun `puts every format into one of three groups`() {
        assertEquals(listOf(VideoWithSound, VideoOnly, SoundOnly), offer.groups.keys.toList())
        assertEquals(listOf("18"), offer.idsOf(VideoWithSound))
        assertEquals(18, offer.idsOf(VideoOnly).size)
        assertEquals(5, offer.idsOf(SoundOnly).size)
        assertFalse(offer.groups.values.flatten().any { it.id == "sb0" })
    }

    @Test
    fun `sounds come first for somebody who only wants to hear it`() {
        val offer = OfferedFormats(FormatSamples.video, DownloadKind.Audio)

        assertEquals(listOf(SoundOnly, VideoWithSound), offer.groups.keys.toList())
    }

    @Test
    fun `a group that would be empty is not there`() {
        val offer = OfferedFormats(FormatSamples.song, DownloadKind.Audio)

        assertEquals(setOf(SoundOnly), offer.groups.keys)
        assertEquals(emptyMap<Any, Any>(), offerOf().groups)
        assertEquals(
            emptyMap<Any, Any>(),
            OfferedFormats(VideoInfo(formats = null), DownloadKind.Video).groups,
        )
    }

    @Test
    fun `videos begin with the best one`() {
        // Among equal ones that of yt-dlp counts, which knows more about codecs.
        assertEquals(
            listOf("399", "303", "299", "398", "302", "298", "397"),
            offer.idsOf(VideoOnly).take(7),
        )
    }

    @Test
    fun `videos without a known resolution come last`() {
        val offer = offerOf(both("small", 360), both("unknown", null), both("large", 720))

        assertEquals(listOf("large", "small", "unknown"), offer.idsOf(VideoWithSound))
    }

    @Test
    fun `sounds begin with the best one of the original language`() {
        val offer =
            offerOf(
                sound("de low", 50.0, "opus", language = "de", languagePreference = -1.0),
                sound("en low", 50.0, "opus", language = "en", languagePreference = 10.0),
                sound("de high", 130.0, "opus", language = "de", languagePreference = -1.0),
                sound(
                    "en drc",
                    131.0,
                    "opus",
                    language = "en",
                    languagePreference = 10.0,
                    note = "DRC",
                ),
                sound("en high", 130.0, "opus", language = "en", languagePreference = 10.0),
                sound("en told", 130.0, "opus", language = "en-desc", languagePreference = -10.0),
            )

        assertEquals(
            listOf("en high", "en low", "en drc", "de high", "de low", "en told"),
            offer.idsOf(SoundOnly),
        )
    }

    @Test
    fun `suggests what yt-dlp takes`() {
        assertEquals(listOf("399", "140"), offer.suggestion?.ids)
        // The suggestion alone says nothing about the pictures per second.
        assertEquals("1080p60", offer.suggestion?.formats?.first()?.resolution)
        assertEquals("140", offer.usualSound?.id)
    }

    @Test
    fun `a suggestion for something else does not count`() {
        val offer = OfferedFormats(FormatSamples.video, DownloadKind.Audio, willFit = false)

        assertNull(offer.suggestion)
        assertTrue(offer.hasChoice)
    }

    @Test
    fun `a bare file is a suggestion without anything else to choose`() {
        val offer = OfferedFormats(FormatSamples.file, DownloadKind.Video)

        assertEquals(listOf("0"), offer.suggestion?.ids)
        assertFalse(offer.hasChoice)
    }

    @Test
    fun `a single format in the list is the suggestion itself`() {
        val info = VideoInfo(formats = listOf(both("hd", 720)), formatId = "hd", ext = "mp4")

        assertFalse(OfferedFormats(info, DownloadKind.Video).hasChoice)
    }

    @Test
    fun `each half of a suggestion can be picked alone`() {
        val halves = listOf(FormatSamples.english, FormatSamples.best)
        val offer = OfferedFormats(FormatSamples.video.copy(formats = halves), DownloadKind.Video)

        assertEquals(listOf("399", "140"), offer.suggestion?.ids)
        assertTrue(offer.hasChoice)
    }

    @Test
    fun `says that a video without sound will be silent`() {
        val silent = offer.combinationOf(listOf("303"))

        assertEquals(R.string.format_silent, offer.hintFor(SoundOnly, silent))
        assertEquals(R.string.format_sound_is_added, offer.hintFor(VideoOnly, silent))
        assertNull(offer.hintFor(VideoWithSound, silent))
        assertNull(offer.hintFor(SoundOnly, offer.suggestion))
    }

    @Test
    fun `says it at the video if there are no sounds to choose from`() {
        val offer = offerOf(picture("a", 720, "avc1"), both("b", 360))

        val silent = offer.combinationOf(listOf("a"))

        assertEquals(R.string.format_silent, offer.hintFor(VideoOnly, silent))
        assertNull(offer.hintFor(VideoOnly, offer.combinationOf(listOf("b"))))
    }

    @Test
    fun `says nothing about silence if there is no sound at all`() {
        val offer = offerOf(picture("a", 720, "avc1"))

        assertNull(offer.hintFor(VideoOnly, offer.combinationOf(listOf("a"))))
    }

    @Test
    fun `says what several sounds are good for`() {
        val both = offer.combinationOf(listOf("303", "140", "251"))

        assertEquals(R.string.format_several_sounds, offer.hintFor(SoundOnly, both))
    }

    @Test
    fun `says that a video becomes a song if that is what somebody wants`() {
        val offer = OfferedFormats(FormatSamples.video, DownloadKind.Audio)

        assertEquals(R.string.format_only_sound_is_saved, offer.hintFor(VideoWithSound, null))
    }

    @Test
    fun `shows the six best ones and those that are chosen`() {
        val videos = offer.groups.getValue(VideoOnly)

        assertEquals(videos.take(6), videos.best(chosen = null))
        assertEquals(
            videos.take(6) + videos.first { it.id == "160" },
            videos.best(offer.combinationOf(listOf("160"))),
        )
    }

    @Test
    fun `shows seven at once instead of a row that leads to a single one`() {
        val videos = offer.groups.getValue(VideoOnly)

        assertEquals(7, videos.take(7).best(chosen = null).size)
        assertEquals(6, videos.take(8).best(chosen = null).size)
    }

    @Test
    fun `leaves out formats that are not offered`() {
        assertEquals(listOf("140"), offer.combinationOf(listOf("gone", "140")).ids)
    }
}
