package app.brokoli5191.selkie.ui.playlist

import app.brokoli5191.selkie.download.PlaylistEntry
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.download.Thumbnail
import app.brokoli5191.selkie.ui.playlist.PlaylistSamples.video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistVideosTest {
    private fun videos(vararg entries: PlaylistEntry?) =
        PlaylistVideos(PlaylistSamples.playlist(*entries), 300)

    private fun videos(playlist: PlaylistResult) = PlaylistVideos(playlist, pictureWidth = 300)

    private fun List<ListedVideo>.positions() = map { it.position }

    @Test
    fun `videos that are gone keep their place`() {
        val videos = videos(PlaylistSamples.withLosses)

        assertEquals((1..7).toList(), videos.all.positions())
        assertEquals(
            listOf(null, Loss.Private, null, Loss.Deleted, Loss.Unknown, null, null),
            videos.all.map { it.loss },
        )
        assertEquals(setOf(1, 3, 6, 7), videos.available)
    }

    @Test
    fun `the pictures of a post are no videos that are gone`() {
        val first = PlaylistEntry(id = "1", title = "A")
        val second = PlaylistEntry(id = "2", title = "B")

        val videos = videos(PlaylistResult(entries = listOf(first, null, second)))

        assertEquals(listOf(1, 3), videos.all.positions())
        assertEquals(setOf(1, 3), videos.firstChoice)
    }

    @Test
    fun `nothing is shown of a video that is gone`() {
        val gone = video("[Private video]", picture = 3)

        assertEquals(ListedVideo(position = 1, loss = Loss.Private), videos(gone).all.single())
    }

    @Test
    fun `a playlist can have nothing in it`() {
        val videos = videos(PlaylistResult(title = "Empty"))

        assertEquals(emptyList<ListedVideo>(), videos.all)
        assertEquals(emptySet<Int>(), videos.firstChoice)
        assertNull(videos.uploader)
    }

    @Test
    fun `everything is chosen at first if it is not much`() {
        assertEquals((1..50).toSet(), videos(PlaylistSamples.playlist(50)).firstChoice)
        assertEquals(emptySet<Int>(), videos(PlaylistSamples.playlist(51)).firstChoice)
        // What is gone does not count.
        val entries = PlaylistSamples.playlist(50).entries.orEmpty() + null
        assertEquals(50, videos(*entries.toTypedArray()).firstChoice.size)
    }

    @Test
    fun `an uploader is only named if it is somebody else`() {
        val own = video("A", uploader = "Coast and Tide")
        val other = video("B", uploader = "Slow Windows")

        val videos = videos(own, other, video("C"))

        assertEquals(listOf(null, "Slow Windows", null), videos.all.map { it.uploader })
        assertEquals("Coast and Tide", videos.uploader)
    }

    @Test
    fun `if all videos come from the same person it is said only once`() {
        val entries = listOf(video("A", uploader = "Otter"), video("B", uploader = "Otter"), null)

        val videos = videos(PlaylistResult(entries = entries))

        assertEquals("Otter", videos.uploader)
        assertEquals(listOf(null, null, null), videos.all.map { it.uploader })
    }

    @Test
    fun `a title has no line breaks and can be missing`() {
        val videos = videos(video(" A trip\n\n  to the sea "), video(null), video(" "))

        assertEquals(listOf("A trip to the sea", null, null), videos.all.map { it.title })
    }

    @Test
    fun `a length that nobody knows is not shown`() {
        val videos = videos(video("A", seconds = null), video("B", seconds = 0), video("C", 61))

        assertEquals(listOf(null, null, 61), videos.all.map { it.length })
    }

    @Test
    fun `takes the smallest picture that is large enough`() {
        fun pictureOf(vararg widths: Int): String? {
            val thumbnails = widths.map { Thumbnail("http://odd.test/$it", width = it.toDouble()) }
            return videos(video("A").copy(thumbnails = thumbnails)).all.single().picture
        }

        assertEquals("https://odd.test/336", pictureOf(168, 336, 1280))
        assertEquals("https://odd.test/246", pictureOf(168, 246))
        // Nobody knows how large they are, but the last one is the best.
        assertEquals("https://odd.test/0", pictureOf(0))
        assertNull(pictureOf())
        assertNull(videos(video("A").copy(thumbnails = null)).all.single().picture)
    }

    @Test
    fun `finds videos by words in any order`() {
        val videos =
            videos(
                video("How sea caves are made"),
                video("Caves without the sea", uploader = "Beyoncé"),
                video("Night train"),
                null,
            )

        assertEquals(listOf(1, 2), videos.search("caves SEA").positions())
        assertEquals(listOf(2), videos.search("beyonce").positions())
        assertEquals(listOf(3), videos.search("  tra ").positions())
        assertEquals(emptyList<Int>(), videos.search("submarine").positions())
        assertEquals(videos.all, videos.search(" "))
    }

    @Test
    fun `finds a video by its number`() {
        val videos = videos(PlaylistSamples.playlist(300))

        assertEquals(listOf(250), videos.search("250").positions())
        // As an Arabic keyboard writes it.
        assertEquals(listOf(250), videos.search("٢٥٠").positions())
    }
}
