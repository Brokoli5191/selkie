package app.brokoli5191.selkie.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaTypeTest {
    @Test
    fun `the last extension counts`() {
        assertEquals(MediaType.Video, MediaType.ofFile("My song.mp3 (live).mp4"))
        assertEquals(MediaType.Audio, MediaType.ofFile("Vol. 1.5.opus"))
        assertEquals(MediaType.Image, MediaType.ofFile("/a.mp4/cover.webp"))
    }

    @Test
    fun `capital letters make no difference`() =
        assertEquals(MediaType.Video, MediaType.ofFile("DCIM_0001.MP4"))

    @Test
    fun `files around a video are no media`() {
        assertNull(MediaType.ofFile("Clip.en.vtt"))
        assertNull(MediaType.ofFile("Clip.info.json"))
        assertNull(MediaType.ofFile("Clip.mp4.part"))
        assertNull(MediaType.ofFile("Clip.mp4.ytdl"))
    }

    @Test
    fun `a name without an extension tells nothing`() {
        assertNull(MediaType.ofFile("mp4"))
        assertNull(MediaType.ofFile("Clip."))
        assertNull(MediaType.ofFile(""))
    }
}
