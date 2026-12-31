package app.brokoli5191.selkie.ui.format

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.Format
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.AudioChoice
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.format.FormatSamples.both
import app.brokoli5191.selkie.ui.format.FormatSamples.picture
import app.brokoli5191.selkie.ui.format.FormatSamples.sound
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FormatLabelsTest {
    private val labels =
        FormatLabels(ApplicationProvider.getApplicationContext<Context>(), Locale.ENGLISH)
    private val settings = fakeSettings()

    /** Numbers and units are held together by another kind of space. */
    private fun FormatLabel.texts() =
        quality.replace('\u00A0', ' ') to details.replace('\u00A0', ' ')

    private fun labelsOf(vararg formats: Format) =
        labels.of(formats.map { it.toOption()!! }).values.map { it.texts() }

    private fun labelOf(format: Format) = labelsOf(format).single()

    private fun suggestionOf(
        info: VideoInfo,
        kind: DownloadKind = DownloadKind.Video,
        hasSubtitles: Boolean = false,
    ) =
        labels
            .ofSuggestion(
                OfferedFormats(info, kind).suggestion!!,
                info,
                kind,
                settings,
                hasSubtitles,
            )
            .texts()

    @Test
    fun `a video is known by its resolution`() {
        assertEquals(
            "1080p60" to "VP9, webm, 184 MB",
            labelOf(picture("303", 1080, "vp9", 184.0, fps = 60, note = "1080p60")),
        )
        assertEquals("360p" to "H.264, AAC, mp4, 39 MB", labelOf(both("18", 360, 39.0, "360p")))
        assertEquals(
            "144p" to "H.264, mp4, 8 fps, 300 kbps",
            labelOf(picture("597", 144, "avc1", fps = 8, bitrate = 300.0)),
        )
    }

    @Test
    fun `a size that only follows from the bitrate is not an exact one`() {
        val video = both("18", 360, note = "360p").copy(fileSizeApprox = 39e6)

        assertEquals("360p" to "H.264, AAC, mp4, about 39 MB", labelOf(video))
    }

    @Test
    fun `a sound is known by its bitrate`() {
        assertEquals(
            "131 kbps" to "Opus, webm, 12 MB, medium",
            labelOf(sound("251", 130.6, "opus", 12.3, note = "medium")),
        )
        // The kind of file says nothing new about an MP3.
        assertEquals(
            "128 kbps" to "MP3",
            labelOf(sound("mp3", 128.0, "mp3", extension = "mp3")),
        )
    }

    @Test
    fun `a website can say hardly anything`() {
        assertEquals("hd" to "mp4", labelOf(Format("hd", ext = "mp4")))
        assertEquals("MP4" to "", labelOf(Format("0", ext = "mp4")))
    }

    @Test
    fun `languages are named if there are several`() {
        val original =
            sound("1", 128.0, "opus", 5.0, note = "English original, low", language = "en-US")
        val dubbed = sound("2", 128.0, "opus", 5.0, note = "German, low", language = "de-DE")
        val described =
            sound("3", 128.0, "opus", 5.0, note = "English descriptive", language = "en-US-desc")

        assertEquals(
            listOf(
                "English, original, 128 kbps" to "Opus, webm, 5.0 MB, low",
                "German, 128 kbps" to "Opus, webm, 5.0 MB, low",
                "English, audio description, 128 kbps" to "Opus, webm, 5.0 MB",
            ),
            labelsOf(original, dubbed, described),
        )
        assertEquals("128 kbps", labelOf(original).first)
    }

    @Test
    fun `the same thing on two servers can be told apart`() {
        val first = both("hls-1", 720)
        val second = both("hls-2", 720)

        assertEquals(
            listOf("720p" to "H.264, AAC, mp4, hls-1", "720p" to "H.264, AAC, mp4, hls-2"),
            labelsOf(first, second),
        )
    }

    @Test
    fun `a number is not torn away from its unit`() {
        val label =
            labels.of(listOf(sound("251", 130.6, "opus", 12.3).toOption()!!)).values.single()

        assertEquals("131\u00A0kbps", label.quality)
        assertEquals("Opus, webm, 12\u00A0MB", label.details)
    }

    @Test
    fun `the suggestion says what the finished file is`() {
        assertEquals("1080p60" to "AV1, AAC, mp4, 184 MB", suggestionOf(FormatSamples.video))
        assertEquals("MP4" to "", suggestionOf(FormatSamples.file))
        assertEquals(
            "912 kbps" to "FLAC, 24 MB",
            suggestionOf(FormatSamples.song, DownloadKind.Audio),
        )
    }

    @Test
    fun `the settings can ask for another kind of file`() {
        settings[Formats.MergeToMkv] = true
        assertEquals("1080p60" to "AV1, AAC, mkv, 184 MB", suggestionOf(FormatSamples.video))
        assertEquals("FLAC, 24 MB", suggestionOf(FormatSamples.song, DownloadKind.Audio).second)

        settings[Formats.MergeToMkv] = false
        fun withSubtitles() = suggestionOf(FormatSamples.video, hasSubtitles = true).second
        assertEquals("AV1, AAC, mp4, 184 MB", withSubtitles())

        settings[Subtitles.Embed] = true
        assertEquals("AV1, AAC, mkv, 184 MB", withSubtitles())

        // The video has none, or nobody wants them for this one.
        settings[Subtitles.IsOn] = true
        assertEquals("AV1, AAC, mp4, 184 MB", suggestionOf(FormatSamples.video).second)
    }

    @Test
    fun `the suggestion says if the sound gets converted`() {
        settings[Formats.Audio] = AudioChoice.ToMp3
        assertEquals(
            "FLAC, 24 MB, converted to MP3",
            suggestionOf(FormatSamples.song, DownloadKind.Audio).second,
        )
        // That setting is only about songs.
        assertEquals("AV1, AAC, mp4, 184 MB", suggestionOf(FormatSamples.video).second)

        val mp3 =
            VideoInfo(formatId = "mp3", ext = "mp3", vcodec = "none", acodec = "mp3", tbr = 128.0)
        assertEquals("128 kbps" to "MP3", suggestionOf(mp3, DownloadKind.Audio))
    }

    @Test
    fun `a sound can be taken out of a video`() {
        val info =
            VideoInfo(
                formats = listOf(both("hd", 720, 8.2)),
                formatId = "hd",
                ext = "mp4",
            )

        assertEquals(
            "Sound only" to "AAC, from a video in 720p, 8.2 MB",
            suggestionOf(info, DownloadKind.Audio),
        )
    }
}
