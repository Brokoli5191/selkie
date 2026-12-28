package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatSorterTest {
    private fun DownloadPreferences.fields(decodesAv1: Boolean = true): List<String> =
        formatSorter(decodesAv1).split(',')

    private val types = listOf(MediaType.Video, MediaType.Audio)

    /** Every combination of what the settings offer. */
    private val choices: List<DownloadPreferences> =
        types
            .map { DownloadPreferences(type = it) }
            .flatMap { VideoFormat.entries.map { format -> it.copy(videoFormat = format) } }
            .flatMap { Resolution.entries.map { resolution -> it.copy(resolution = resolution) } }
            .flatMap { AudioFormat.entries.map { format -> it.copy(audioFormat = format) } }
            .flatMap { AudioQuality.entries.map { quality -> it.copy(audioQuality = quality) } }

    @Test
    fun `the language comes first, whatever else the user prefers`() = choices.forEach {
        if (it.type == MediaType.Video || it.formatSorter(true).isNotEmpty()) {
            assertEquals("$it", "lang", it.fields().first())
        }
    }

    // YouTube brings an order of its own, in which the language stands almost at the end.
    @Test
    fun `the language also counts for audio without any preset`() {
        assertEquals("lang", DownloadPreferences(type = MediaType.Audio).formatSorter(true))
    }

    @Test
    fun `the language is left out if the user does not care about it`() = choices.forEach {
        assertFalse("$it", "lang" in it.copy(preferOriginalAudio = false).fields())
    }

    @Test
    fun `an order that the user typed in stays as it is`() {
        val typed = "+size, br ,res:720"

        for (choice in choices.map { it.copy(customSorting = typed) }) {
            assertEquals(typed, choice.formatSorter(true))
            assertEquals(typed, choice.copy(preferOriginalAudio = false).formatSorter(true))
        }
    }

    @Test
    fun `quality puts the resolution before the codec`() =
        Resolution.entries.forEach {
            val fields =
                DownloadPreferences(videoFormat = VideoFormat.Quality, resolution = it).fields()

            assertEquals(listOf("lang", it.sorting, "vcodec:av01"), fields)
        }

    @Test
    fun `compatibility puts the codec before the resolution`() {
        val fields =
            DownloadPreferences(videoFormat = VideoFormat.Compatible, resolution = Resolution.P2160)
                .fields()

        assertTrue(fields.indexOf("vcodec:h264") in 0 until fields.indexOf("res:2160"))
    }

    @Test
    fun `a phone that is slow with AV1 gets VP9`() {
        val fields = DownloadPreferences().fields(decodesAv1 = false)

        assertTrue("vcodec:vp9.2" in fields)
        assertFalse("vcodec:av01" in fields)
    }

    @Test
    fun `music is not sorted by its picture`() {
        val fields =
            DownloadPreferences(
                    type = MediaType.Audio,
                    resolution = Resolution.P720,
                    audioFormat = AudioFormat.M4a,
                    audioQuality = AudioQuality.Kbps128,
                )
                .fields()

        assertEquals(listOf("lang", "acodec:aac", "abr~128"), fields)
    }

    private val picture = Format("137", height = 1080.0, vcodec = "avc1.640028", acodec = "none")
    private val sound = Format("250-9", vcodec = "none", acodec = "opus", language = "de")

    @Test
    fun `a format that was picked is described in case that its ID is gone`() {
        val both = picture.copy(formatId = "22", acodec = "mp4a.40.2", language = "en")

        assertEquals(
            "(137/bv[height=1080][vcodec^=avc1])+" +
                """(250-9[language=?"de"]/ba[acodec^=opus][language="de"][tbr<=64.703]/""" +
                """ba[acodec^=opus][language="de"])""",
            listOf(picture, sound.copy(tbr = 64.703)).toSelector(),
        )
        assertEquals(
            """(22[language=?"en"]/b[height=1080][vcodec^=avc1][acodec^=mp4a][language="en"])""",
            listOf(both).toSelector(),
        )
    }

    @Test
    fun `it does not matter how a website writes VP9`() {
        val selectors =
            listOf("vp9", "vp09.00.40.08").map {
                listOf(picture.copy(vcodec = it)).toSelector()
            }

        assertEquals("(137/bv[height=1080][vcodec^=vp])", selectors.distinct().single())
    }

    @Test
    fun `without a language the words in the ID have to be the same`() {
        for (unknown in listOf(null, "")) {
            val german = sound.copy(formatId = "hls-128k-Deutsch", language = unknown)

            assertEquals(
                """(hls-128k-Deutsch/ba[acodec^=opus][format_id~="^hls.\d+k.Deutsch$"])""",
                listOf(german).toSelector(),
            )
        }
    }

    @Test
    fun `a picture is not described if nobody knows how large it is`() {
        val picture = Format("hd", acodec = "none")

        assertEquals("hd", listOf(picture).toSelector())
        assertEquals("""hd[language=?"de"]""", listOf(picture.copy(language = "de")).toSelector())
    }

    @Test
    fun `a video and a song are not the same`() {
        val video = DownloadPreferences(type = MediaType.Video)

        assertTrue(video.choosesLike(video))
        assertFalse(video.choosesLike(video.copy(type = MediaType.Audio)))
        assertFalse(video.choosesLike(video.copy(resolution = Resolution.P720)))
    }

    @Test
    fun `without a picture it does not matter which of both somebody wants`() {
        val video = DownloadPreferences(type = MediaType.Video)
        val song = video.copy(type = MediaType.Audio)

        assertTrue(video.choosesLike(song, isSoundOnly = true))
        assertTrue(song.choosesLike(video, isSoundOnly = true))
        assertTrue(video.choosesLike(song.copy(resolution = Resolution.P720), isSoundOnly = true))
        assertFalse(
            video.choosesLike(song.copy(audioFormat = AudioFormat.Opus), isSoundOnly = true),
        )
    }

    @Test
    fun `a video for old players also gets another sound`() {
        val video = DownloadPreferences(videoFormat = VideoFormat.Compatible)
        val song = video.copy(type = MediaType.Audio)

        assertFalse(video.choosesLike(song, isSoundOnly = true))
        assertTrue(video.choosesLike(video, isSoundOnly = true))
        assertTrue(song.choosesLike(song, isSoundOnly = true))
    }
}
