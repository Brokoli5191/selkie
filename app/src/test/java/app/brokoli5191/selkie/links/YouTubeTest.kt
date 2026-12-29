package app.brokoli5191.selkie.links

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeTest {
    @Test
    fun `knows the addresses of YouTube`() {
        listOf(
                "https://www.youtube.com/playlist?list=PL1",
                "http://m.youtube.com/@mira",
                "https://music.youtube.com/watch?v=x1",
                "https://youtu.be/x1?si=a",
                "https://www.youtube-nocookie.com/embed/x1",
            )
            .forEach { assertTrue(it, it.leadsToYouTube) }
        listOf(
                "https://notyoutube.com/watch?v=x1",
                "https://youtube.com.example.com/watch?v=x1",
                "https://example.com/?url=https://www.youtube.com/watch?v=x1",
                "ytsearch:otters",
                "",
            )
            .forEach { assertFalse(it, it.leadsToYouTube) }
    }

    @Test
    fun `knows the clips that people make on YouTube`() {
        listOf(
                "https://www.youtube.com/clip/UgkxZ1",
                "https://youtube.com/clip/UgkxZ1?si=a",
                "http://m.youtube.com/clip/UgkxZ1/",
            )
            .forEach { assertTrue(it, it.isYouTubeClip) }
        listOf(
                "https://www.youtube.com/watch?v=clip",
                "https://www.youtube.com/@clip/videos",
                "https://www.twitch.tv/clip/Odd",
                "https://notyoutube.com/clip/UgkxZ1",
                "https://example.com/?url=https://www.youtube.com/clip/UgkxZ1",
                "ytsearch:clip",
                "",
            )
            .forEach { assertFalse(it, it.isYouTubeClip) }
    }

    @Test
    fun `finds the video of a mix`() {
        val links =
            mapOf(
                "https://www.youtube.com/playlist?list=RDdQw4w9WgXcQ" to
                    "https://www.youtube.com/watch?list=RDdQw4w9WgXcQ&v=dQw4w9WgXcQ",
                "https://youtube.com/playlist?list=RDMM-_abcdefghi&si=a" to
                    "https://youtube.com/watch?list=RDMM-_abcdefghi&si=a&v=-_abcdefghi",
                "https://music.youtube.com/playlist?list=RDAMVMdQw4w9WgXcQ" to
                    "https://music.youtube.com/watch?list=RDAMVMdQw4w9WgXcQ&v=dQw4w9WgXcQ",
                // The video begins with MM itself.
                "https://www.youtube.com/playlist?list=RDMMabcdefghi" to
                    "https://www.youtube.com/watch?list=RDMMabcdefghi&v=MMabcdefghi",
            )

        links.forEach { (mix, address) ->
            assertTrue(mix, mix.isBareMix)
            assertEquals(address, mix.withVideoOfMix)
        }
    }

    @Test
    fun `other playlists stay as they are`() {
        listOf(
                "https://www.youtube.com/playlist?list=PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf",
                // These are made by YouTube as well, but not around a video.
                "https://www.youtube.com/playlist?list=RDCLAK5uy_kmPRjHDECIcuVwnKsx2Ng7fyNgFKWNJFs",
                "https://www.youtube.com/playlist?list=RDMM",
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ",
                "https://www.youtube.com/playlist",
                "https://example.com/playlist?list=RDdQw4w9WgXcQ",
                "ytsearch:mix",
                "",
            )
            .forEach {
                assertFalse(it, it.isBareMix)
                assertEquals(it, it.withVideoOfMix)
            }
    }
}
