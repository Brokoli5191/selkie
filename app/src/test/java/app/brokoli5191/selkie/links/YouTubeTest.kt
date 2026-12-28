package app.brokoli5191.selkie.links

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeTest {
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
}
