package app.brokoli5191.selkie.history

import app.brokoli5191.selkie.media.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EarlierDownloadsTest {
    private val video =
        HistoryEntry(
            id = 1,
            title = "Lanterns",
            url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            website = "Youtube",
            mediaId = "dQw4w9WgXcQ",
            sharedUrl = "https://youtu.be/dQw4w9WgXcQ?si=abc",
            duration = 180,
        )

    private fun find(wanted: Wanted, vararg entries: HistoryEntry): List<HistoryEntry> =
        EarlierDownloads(entries.asList()).of(wanted)

    private fun assertFound(wanted: Wanted, entry: HistoryEntry = video) =
        assertEquals("$wanted", listOf(entry), find(wanted, entry))

    private fun assertNotFound(wanted: Wanted, entry: HistoryEntry = video) =
        assertEquals("$wanted", emptyList<HistoryEntry>(), find(wanted, entry))

    private fun lookedUp(website: String, id: String, vararg links: String) =
        Wanted(links.toSet(), website, id)

    @Test
    fun `the ID of the website decides, whatever the link looks like`() {
        assertFound(lookedUp("Youtube", "dQw4w9WgXcQ", "https://sho.rt/1"))
        // Seal wrote some names in small letters.
        assertFound(lookedUp("youtube", "dQw4w9WgXcQ", "https://sho.rt/1"))

        assertNotFound(lookedUp("Youtube", "dqw4w9wgxcq", "https://sho.rt/1"))
        assertNotFound(lookedUp("Vimeo", "dQw4w9WgXcQ", "https://sho.rt/1"))
        assertNotFound(lookedUp("Youtube", "", "https://sho.rt/1"))
    }

    @Test
    fun `both programs mean the same website`() {
        val byYtDlp =
            HistoryEntry(1, "a", website = "XiaoHongShu", mediaId = "6411cf99", duration = 5)
        assertFound(lookedUp("Xiaohongshu", "6411cf99", "http://xhslink.com/a"), byYtDlp)
        val byGalleryDl = HistoryEntry(1, "a", website = "TikTok", mediaId = "724")
        assertFound(lookedUp("TikTok", "724", "https://vm.tiktok.com/ZMa/"), byGalleryDl)
    }

    @Test
    fun `an ID that is made of the address says nothing`() {
        for (website in listOf("Generic", "Unknown", "", "HTML5MediaEmbed")) {
            val entry =
                HistoryEntry(
                    id = 1,
                    title = "a",
                    url = "https://example.com/holiday/video.mp4",
                    website = website,
                    mediaId = "video",
                    sharedUrl = "https://example.com/holiday/video.mp4",
                    duration = 5,
                )
            assertNotFound(lookedUp(website, "video", "https://example.org/video.mp4"), entry)
            assertFound(lookedUp("Generic", "video", "http://example.com/holiday/video.mp4"), entry)
        }
    }

    @Test
    fun `without an ID the address decides`() {
        // This is all that Seal has stored.
        val old = HistoryEntry(1, "a", url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertFound(lookedUp("Youtube", "dQw4w9WgXcQ", "https://youtu.be/dQw4w9WgXcQ"), old)
        assertFound(Wanted("https://youtu.be/dQw4w9WgXcQ?si=x"), old)
        assertNotFound(Wanted("https://youtu.be/9bZkp7q19f0"), old)
        assertNotFound(Wanted(""), HistoryEntry(1, "b"))
    }

    @Test
    fun `each link of both can be the one that they share`() {
        val entry =
            video.copy(website = "Generic", url = "https://a.com/1", sharedUrl = "https://t.co/1")
        assertFound(Wanted("https://t.co/1"), entry)
        assertFound(Wanted("https://a.com/1"), entry)
        assertFound(lookedUp("Generic", "1", "https://t.co/2", "https://a.com/1"), entry)
        assertNotFound(lookedUp("Generic", "1", "https://t.co/2", "https://a.com/2"), entry)
    }

    @Test
    fun `a post has one ID for its video and another one for itself`() {
        val page = "https://x.com/mira/status/894001459754180609"
        val byYtDlp = video.copy(url = page, website = "Twitter", mediaId = "894001383103733760")
        val byGalleryDl =
            HistoryEntry(1, "a", url = page, website = "Twitter", mediaId = "894001459754180609")
        val shared = "https://twitter.com/i/status/894001459754180609?s=20"
        assertFound(lookedUp("Twitter", "894001459754180609", shared), byYtDlp)
        assertFound(lookedUp("Twitter", "894001383103733760", shared), byGalleryDl)
    }

    @Test
    fun `a channel shows another live stream every day`() {
        val page = "https://www.twitch.tv/mira"
        val yesterday =
            HistoryEntry(
                1,
                "a",
                url = page,
                website = "TwitchStream",
                mediaId = "1",
                sharedUrl = page,
                isLive = true,
            )
        assertNotFound(lookedUp("TwitchStream", "2", page), yesterday)
        // The same stream has gone on since then.
        assertNotFound(lookedUp("TwitchStream", "1", page), yesterday)
        assertNotFound(Wanted(page), yesterday)
    }

    @Test
    fun `somebody shows other stories every day`() {
        fun saved(page: String, id: String = "") =
            HistoryEntry(
                id = 1,
                title = "Mira",
                url = page,
                website = "Instagram",
                mediaId = id,
                sharedUrl = page,
            )

        val all = "https://www.instagram.com/stories/mira/"
        for (link in listOf(all, "https://instagram.com/stories/mira?igsh=a")) {
            assertNotFound(Wanted(link), saved(all))
            assertNotFound(lookedUp("Instagram", "", link), saved(all))
        }
        val story = "https://www.instagram.com/stories/mira/3510000000000000001/"
        assertFound(Wanted(story), saved(story, "DC2Bmc5nwAB"))
        // These stay as they are.
        val highlight = "https://www.instagram.com/stories/highlights/17000000000000001/"
        assertFound(Wanted(highlight), saved(highlight))
    }

    @Test
    fun `nobody has to know the length of a video`() {
        val page = "https://bsky.app/profile/mira.test/post/3l3vgf77uco2g"
        val video =
            HistoryEntry(
                1,
                "a",
                url = page,
                website = "Bluesky",
                mediaId = "3l3vgf77uco2g",
                sharedUrl = page,
            )
        assertFound(Wanted(page), video)
        assertFound(lookedUp("Bluesky", "3l3vgf77uco2g", page), video)
    }

    @Test
    fun `without a lookup nobody knows whether one part is all of a post`() {
        val page = "https://x.com/mira/status/7"
        val part = video.copy(url = page, website = "Twitter", mediaId = "8", sharedUrl = "")
        assertNotFound(Wanted(page), part)
        assertFound(Wanted(page), part.copy(sharedUrl = "https://t.co/1"))
    }

    @Test
    fun `a post with missing files is not there`() {
        assertNotFound(Wanted(video.url), video.copy(missing = 1))
        assertNotFound(lookedUp("Youtube", "dQw4w9WgXcQ", video.url), video.copy(missing = 1))
    }

    @Test
    fun `each download comes once and the latest first`() {
        val latest = video.copy(id = 3)
        val other = video.copy(id = 2, url = "https://vimeo.com/1", sharedUrl = "", mediaId = "1")
        val wanted = lookedUp("Youtube", "dQw4w9WgXcQ", video.url, video.sharedUrl)
        assertEquals(listOf(latest, video), find(wanted, latest, other, video))
    }

    @Test
    fun `a copy has all files of a type`() {
        val copy =
            SavedCopy(
                listOf(
                    HistoryFile("a.jpg", MediaType.Image),
                    HistoryFile("b.jpg", MediaType.Image),
                    HistoryFile("a.mp3", MediaType.Audio),
                ),
            )
        assertTrue(copy.has(MediaType.Audio))
        assertTrue(copy.has(MediaType.Image, 2))
        assertFalse(copy.has(MediaType.Image, 3))
        assertFalse(copy.has(MediaType.Video))
    }
}
