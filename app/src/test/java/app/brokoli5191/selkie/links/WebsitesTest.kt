package app.brokoli5191.selkie.links

import androidx.test.core.app.ApplicationProvider
import okhttp3.OkHttp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WebsitesTest {
    @Before
    fun setUp() {
        OkHttp.initialize(ApplicationProvider.getApplicationContext())
    }

    private fun assertWebsite(website: String, vararg links: String) =
        assertEquals(links.associateWith { website }, links.associateWith(::websiteBehind))

    @Test
    fun `YouTube has many addresses`() =
        assertWebsite(
            "youtube.com",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ",
            "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ",
        )

    @Test
    fun `short links and mirrors belong to their website`() {
        assertWebsite(
            "x.com",
            "https://x.com/selkie/status/1",
            "https://twitter.com/selkie/status/1",
            "https://mobile.twitter.com/selkie/status/1",
            "https://fxtwitter.com/selkie/status/1",
        )
        assertWebsite("reddit.com", "https://v.redd.it/abc", "https://old.reddit.com/r/otters")
        assertWebsite(
            "tiktok.com",
            "https://vm.tiktok.com/abc",
            "https://www.tiktok.com/@a/video/1",
        )
    }

    @Test
    fun `each website has a name of its own`() {
        assertWebsite("example.co.uk", "https://media.example.co.uk/1", "http://example.co.uk")
        // They only end the same way.
        assertWebsite("notyoutu.be", "https://notyoutu.be/dQw4w9WgXcQ")
        assertWebsite("192.168.0.10", "http://192.168.0.10:8096/video.mp4")
    }

    @Test
    fun `without a link there is no website`() {
        assertNull(websiteBehind("ytsearch:otters"))
        assertNull(websiteBehind(""))
    }
}
