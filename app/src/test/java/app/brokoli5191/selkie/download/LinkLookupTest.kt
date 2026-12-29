package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.gallery.postJson
import app.brokoli5191.selkie.media.MediaType
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The messages are real ones of yt-dlp 2026.12.12 and gallery-dl 1.32.23. */
class LinkLookupTest {
    @get:Rule val temporary = TemporaryFolder()

    private var ytDlp = FakeYtDlp { _, _ -> video(VIDEO) }
    private var galleryDl = FakeGalleryDl { nothing() }

    private val lookup: LinkLookup
        get() {
            val connections = FakeConnections()
            return LinkLookup(
                MediaLookup(
                    ytDlp,
                    YtDlpArguments("") { false },
                    connections,
                    LookupRetries({ true }),
                    temporary.root,
                ),
                PostLookup(galleryDl, GalleryDlArguments("ffmpeg", File("/cache")), connections),
                isBlocked = { it == blocked },
                isProxyOut = { isProxyOut },
            )
        }

    private var blocked = ""
    private var isProxyOut = false

    private val tikTok = "https://vm.tiktok.com/ZGdhVtER2/"
    private val photo = "https://www.tiktok.com/@mira.garten/photo/7240000000000000630"
    private val tweet = "https://x.com/mira/status/20"
    private val other = "https://odd.test/x1"

    private fun lookUp(url: String): LinkLookup.Result = runBlocking {
        lookup.lookUp(url, DownloadPreferences())
    }

    private fun video(fields: String) =
        ProcessOutput(0, """{"id": "x1", "title": "T", "_type": "video", $fields}""")

    private fun ytDlpFails(message: String) {
        ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1, stderr = "ERROR: $message") }
    }

    private fun galleryDlFinds(vararg extensions: String) {
        galleryDl = FakeGalleryDl {
            answer(postJson(*extensions))
            end()
        }
    }

    private fun FakeGalleryDl.Run.nothing(): ProcessOutput {
        answer("[]")
        return end()
    }

    private fun galleryDlFails(line: String, exitCode: Int = 0) {
        galleryDl = FakeGalleryDl {
            print(line)
            answer("[]")
            end(exitCode)
        }
    }

    private fun galleryDlIsMissing() {
        galleryDl = FakeGalleryDl { error("It is not there") }
        galleryDl.version.value = null
    }

    private fun LinkLookup.Result.error() = (this as LinkLookup.Result.Failed).error

    private fun LinkLookup.Result.pictures() = (this as LinkLookup.Result.Pictures).post

    @Test
    fun `gallery-dl has nothing to do with a video`() {
        for (url in listOf(tikTok, tweet, other)) {
            assertEquals("T", (lookUp(url) as LinkLookup.Result.Media).info.title)
        }

        assertTrue(galleryDl.calls.isEmpty())
    }

    @Test
    fun `yt-dlp has nothing to do with an obvious photo link`() {
        galleryDlFinds("jpg", "jpg", "mp3")

        assertEquals(2, lookUp(photo).pictures().count(MediaType.Image))
        assertTrue(ytDlp.calls.isEmpty())
    }

    // Otherwise it would take a minute until everybody has given up.
    @Test
    fun `nobody tries what Android does not allow`() {
        for (url in listOf(other, photo)) {
            blocked = url
            val playlist = runBlocking { lookup.lookUpPlaylist(url, DownloadPreferences()) }

            assertEquals(ErrorCategory.LocalNetwork, playlist.error().category)
            assertEquals(ErrorCategory.LocalNetwork, lookUp(url).error().category)
        }

        assertTrue(ytDlp.calls.isEmpty())
        assertTrue(galleryDl.calls.isEmpty())
    }

    @Test
    fun `the proxy is to blame if nobody answers there`() {
        val refused = "Unable to download webpage: <urlopen error [Errno 111] Connection refused>"
        ytDlp = FakeYtDlp { _, _ ->
            ProcessOutput(1, "", "ERROR: [generic] a: $refused (caused by TransportError(''))")
        }
        fun categories() =
            listOf(
                lookUp(other).error().category,
                runBlocking { lookup.lookUpPlaylist(other, DownloadPreferences()) }
                    .error()
                    .category,
            )
        assertEquals(List(2) { ErrorCategory.Network }, categories())

        isProxyOut = true
        assertEquals(List(2) { ErrorCategory.ProxyUnreachable }, categories())
    }

    @Test
    fun `if there is only music on TikTok, the pictures are missing`() {
        ytDlp = FakeYtDlp { _, _ -> video(MUSIC) }
        galleryDlFinds("jpg", "jpg", "mp3")

        assertEquals(3, lookUp(tikTok).pictures().parts.size)
    }

    @Test
    fun `music from elsewhere is just music`() {
        ytDlp = FakeYtDlp { _, _ -> video(MUSIC) }

        val result = lookUp("https://soundcloud.com/mira/song")

        assertEquals(null, (result as LinkLookup.Result.Media).problem)
        assertTrue(galleryDl.calls.isEmpty())
    }

    @Test
    fun `without the component there still is the music`() {
        ytDlp = FakeYtDlp { _, _ -> video(MUSIC) }
        galleryDlIsMissing()

        val result = lookUp(tikTok) as LinkLookup.Result.Media

        assertEquals("T", result.info.title)
        assertEquals(ErrorCategory.ComponentMissing, result.problem?.error?.category)
    }

    @Test
    fun `a post without a video goes to gallery-dl`() {
        ytDlpFails("[twitter] 20: No video could be found in this tweet")
        galleryDlFinds("jpg")

        assertEquals(1, lookUp(tweet).pictures().parts.size)
    }

    @Test
    fun `a website that yt-dlp does not know goes to gallery-dl`() {
        ytDlpFails("Unsupported URL: https://odd.test/x1")
        galleryDlFinds("jpg")

        assertEquals(1, lookUp(other).pictures().parts.size)
    }

    @Test
    fun `a playlist without any video goes to gallery-dl`() {
        ytDlp = FakeYtDlp { _, _ ->
            ProcessOutput(0, """{"_type": "playlist", "id": "a", "title": "A", "entries": []}""")
        }
        galleryDlFinds("jpg", "jpg")

        assertEquals(2, lookUp("https://imgur.com/x1").pictures().parts.size)
    }

    // yt-dlp calls every picture of such a post an error of its own and tells people to report it.
    @Test
    fun `a post on Instagram brings its pictures although there is a video in it`() {
        val noFormats = "No video formats found!; please report this issue on  https://github.com"
        ytDlp = FakeYtDlp { _, _ ->
            ProcessOutput(
                1,
                """{"_type": "playlist", "id": "a", "title": "A", "entries": [null, null]}""",
                "ERROR: [Instagram] BqvsDleB3lV: $noFormats\nERROR: [Instagram] BqvsDleB3lX: $noFormats",
            )
        }
        galleryDlFinds("jpg", "mp4", "jpg")

        assertEquals(3, lookUp("https://www.instagram.com/p/BqvsDleB3lV/").pictures().parts.size)
    }

    @Test
    fun `a story that is a picture goes to gallery-dl`() {
        ytDlp = FakeYtDlp { _, _ -> ProcessOutput(0, "null\n") }
        galleryDlFinds("jpg")
        val story = "https://www.instagram.com/stories/mira/1922949326347663701/"

        assertEquals(1, lookUp(story).pictures().parts.size)
    }

    private fun facebookHasNoVideo() =
        ytDlpFails("[facebook] 1: No video found; please report this issue on  https://github.com")

    @Test
    fun `a post on Facebook goes to gallery-dl although yt-dlp takes itself for broken`() {
        facebookHasNoVideo()
        galleryDlFinds("jpg", "jpg")

        assertEquals(2, lookUp("https://www.facebook.com/mira/posts/1").pictures().parts.size)
    }

    @Test
    fun `a video on Facebook that nobody finds needs a newer yt-dlp`() {
        facebookHasNoVideo()

        for (page in listOf("mira/posts/1", "watch/?v=1")) {
            val error = lookUp("https://www.facebook.com/$page").error()
            assertEquals(page, ErrorCategory.ExtractorBroken, error.category)
        }
        assertEquals("There are no pictures next to a video", 1, galleryDl.calls.size)
    }

    // Real answers for posts that announce a song, an article, a blocked video, a talk that has not
    // begun, a broadcast that is over, and for one that quotes a post that is gone.
    private val behindLinks =
        listOf(
            "[DRM] The requested site is known to use DRM protection. It will NOT be supported.",
            "[generic] 3XFyRcp: Unable to download webpage: Failed to resolve 'gone.test' " +
                "([Errno -2] Name or service not known) (caused by TransportError('Failed'))",
            "[Substack] statement: Unable to extract json string; please report this issue on ",
            "[youtube] dQw4w9WgXcQ: Video unavailable. The uploader has not made this video " +
                "available in your country",
            "[youtube] dQw4w9WgXcQ: Sign in to confirm your age.",
            "[twitter:spaces] 1eaKbrQbjoRKX: Twitter Space not started yet",
            "[twitter:broadcast] 1ypJdZLbqQkKW: This broadcast is no longer available",
            "[twitter] 19: Requested tweet is unavailable",
        )

    @Test
    fun `whatever is wrong with a link in a post, its pictures are there`() {
        galleryDlFinds("jpg", "jpg")

        for (message in behindLinks) {
            ytDlpFails(message)
            assertEquals(message, 2, lookUp(tweet).pictures().parts.size)
        }
    }

    @Test
    fun `without pictures the error of the linked page stays`() {
        val expected =
            listOf(
                ErrorCategory.Drm,
                ErrorCategory.Network,
                ErrorCategory.ExtractorBroken,
                ErrorCategory.GeoBlocked,
                ErrorCategory.LoginRequired,
                ErrorCategory.NotYetBegun,
                ErrorCategory.Unavailable,
                ErrorCategory.Unavailable,
            )

        val categories = behindLinks.map { message ->
            ytDlpFails(message)
            lookUp(tweet).error().category
        }

        assertEquals(expected, categories)
        // The still of a video on Pinterest is no answer, and elsewhere there are no pictures.
        val asked = galleryDl.calls.size
        for (url in listOf("https://pin.it/Hvt8hgT", other)) {
            ytDlpFails(behindLinks.first())
            assertEquals(ErrorCategory.Drm, lookUp(url).error().category)
        }
        assertEquals(asked, galleryDl.calls.size)
    }

    @Test
    fun `an error that has nothing to do with pictures stays`() {
        val messages =
            mapOf(
                "Unable to download JSON metadata: HTTP Error 503: X (caused by)" to
                    ErrorCategory.Network,
                "Requested tweet is unavailable" to ErrorCategory.Unavailable,
            )
        for ((message, category) in messages) {
            ytDlpFails("[twitter] 20: $message")
            assertEquals(category, lookUp(tweet).error().category)
        }
        assertTrue(galleryDl.calls.isEmpty())
    }

    @Test
    fun `gallery-dl gets a chance if yt-dlp was sent to a login page`() {
        ytDlpFails("Unsupported URL: https://example.com/accounts/login/?next=%2Fp%2F5")

        galleryDlFinds("jpg")
        assertEquals(1, lookUp(other).pictures().parts.size)
        galleryDlFails("[example][error] NotFoundError: Requested post could not be found")
        assertEquals(ErrorCategory.LoginRequired, lookUp(other).error().category)
        galleryDlIsMissing()
        assertEquals(ErrorCategory.LoginRequired, lookUp(other).error().category)
    }

    private val video = "https://www.tiktok.com/@mira/video/7240000000000000630"

    /** TikTok only lets browsers in, and yt-dlp cannot pass for one on Android. */
    private val turnedAway =
        "WARNING: [TikTok] The extractor is attempting impersonation, but no impersonate target " +
            "is available. If you encounter errors, then see  https://github.com/yt-dlp\n" +
            "ERROR: [TikTok] 7240000000000000630: Unexpected response from webpage request; " +
            "please report this issue on  https://github.com/yt-dlp/yt-dlp/issues?q= "

    @Test
    fun `gallery-dl gets a chance where TikTok turns yt-dlp away`() {
        galleryDlFinds("mp4")

        // Nobody knows how the next yt-dlp is going to say it.
        for (answer in listOf(turnedAway, turnedAway.lines().last())) {
            ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1, stderr = answer) }
            assertEquals(1, lookUp(video).pictures().count(MediaType.Video))
        }
    }

    @Test
    fun `if gallery-dl does not get in either, the clearer error is shown`() {
        ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1, stderr = turnedAway) }

        assertEquals(ErrorCategory.BrowserOnly, lookUp(video).error().category)
        galleryDlFails("[tiktok][error] HttpError: '403 Forbidden' for '$video'", 4)
        assertEquals(ErrorCategory.BrowserOnly, lookUp(video).error().category)
        galleryDlFails(
            "[tiktok][error] $video: Failed to extract post (AuthorizationError: HTTP redirect " +
                "to login page ('https://www.tiktok.com/login'))",
        )
        assertEquals(ErrorCategory.LoginRequired, lookUp(video).error().category)
        galleryDlIsMissing()
        assertEquals(ErrorCategory.BrowserOnly, lookUp(video).error().category)
    }

    @Test
    fun `asks for the component only where there can be pictures`() {
        ytDlpFails("[twitter] 20: No video could be found in this tweet")
        galleryDlIsMissing()

        assertEquals(ErrorCategory.ComponentMissing, lookUp(tweet).error().category)
        assertEquals(ErrorCategory.ComponentMissing, lookUp(photo).error().category)
        assertEquals(ErrorCategory.NoVideoInPost, lookUp(other).error().category)
    }

    @Test
    fun `nobody has to install anything because of an unclear error`() {
        ytDlpFails("[Instagram] abc: Instagram sent an empty media response")
        galleryDlIsMissing()

        val error = lookUp("https://www.instagram.com/p/abc/").error()

        assertEquals(ErrorCategory.Unknown, error.category)
        assertTrue("empty media response" in error.message)
    }

    @Test
    fun `shows the error that says more`() {
        ytDlpFails("[twitter] 20: No video could be found in this tweet")
        galleryDlFails("[twitter][error] AuthRequired: 'authenticated cookies' required", 16)
        assertEquals(ErrorCategory.LoginRequired, lookUp(tweet).error().category)
    }

    @Test
    fun `both have said something that can help`() {
        val unknown = "ERROR: Unsupported URL: "
        ytDlp = FakeYtDlp { arguments, _ ->
            ProcessOutput(1, stderr = "WARNING: odd\n$unknown${arguments.last()}")
        }
        galleryDlFails("[tiktok][error] HttpError: '403 Forbidden' for 'https://odd.test'")

        val first = (lookUp(other) as LinkLookup.Result.Failed).log.lines()
        val second = (lookUp(photo) as LinkLookup.Result.Failed).log.lines()

        val ofGalleryDl = "[tiktok][error] HttpError: '403 Forbidden' for 'https://odd.test'"
        assertEquals(listOf("WARNING: odd", "$unknown$other", ofGalleryDl), first)
        // Here gallery-dl was the first to be asked.
        assertEquals(listOf(ofGalleryDl, "WARNING: odd", "$unknown$photo"), second)
    }

    @Test
    fun `keeps the error of yt-dlp if gallery-dl does not know the website`() {
        ytDlpFails("Unsupported URL: https://odd.test/x1")
        galleryDl = FakeGalleryDl { end(64) }

        val error = lookUp(other).error()

        assertEquals(ErrorCategory.UnsupportedSite, error.category)
        assertTrue(other in error.message)
    }

    @Test
    fun `a post with nothing but text has no video`() {
        ytDlpFails("[twitter] 20: No video could be found in this tweet")

        val error = lookUp(tweet).error()

        assertEquals(ErrorCategory.NoVideoInPost, error.category)
        assertTrue("this tweet" in error.message)
    }

    @Test
    fun `yt-dlp is the second choice for a photo link`() {
        assertEquals("T", (lookUp(photo) as LinkLookup.Result.Media).info.title)
    }

    @Test
    fun `gallery-dl is not asked twice about a photo link`() {
        ytDlpFails("Unsupported URL: $photo")
        galleryDlFails("[tiktok][error] HttpError: '403 Forbidden' for '$photo'")

        val error = lookUp(photo).error()

        assertEquals(1, galleryDl.calls.size)
        assertEquals(ErrorCategory.Unknown, error.category)
        assertTrue("403 Forbidden" in error.message)
    }

    // Pictures next to a video, which yt-dlp does not mention

    @Test
    fun `finds the pictures beside a video`() = runBlocking {
        galleryDlFinds("mp4", "jpg")

        assertEquals(2, lookup.lookUpPicturesBeside(tweet)?.parts?.size)
        assertNull(lookup.lookUpPicturesBeside(tikTok))
        assertNull(lookup.lookUpPicturesBeside(other))
        assertEquals(1, galleryDl.calls.size)
    }

    @Test
    fun `the still of a video on Pinterest is not one of them`() = runBlocking {
        galleryDlFinds("jpg")

        assertNull(lookup.lookUpPicturesBeside("https://at.pinterest.com/pin/422281210695064/"))
        assertEquals(1, lookup.lookUpPicturesBeside(tweet)?.parts?.size)
    }

    @Test
    fun `is silent if there are none or nobody can tell`() = runBlocking {
        galleryDlFinds("mp4", "mp4")
        assertNull(lookup.lookUpPicturesBeside(tweet))

        galleryDl.version.value = null
        assertNull(lookup.lookUpPicturesBeside(tweet))
    }

    private companion object {
        const val VIDEO = """"formats": [{"format_id": "0", "vcodec": "h264", "acodec": "aac"}]"""
        const val MUSIC = """"formats": [{"format_id": "0", "vcodec": "none", "acodec": "mp3"}]"""
    }
}
