package app.brokoli5191.selkie.links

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
}
