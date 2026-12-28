package app.brokoli5191.selkie.errors

import app.brokoli5191.selkie.download.errorMessage
import app.brokoli5191.selkie.engine.ProcessOutput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastSentenceTest {
    private fun ofYtDlp(stderr: String): String? =
        lastSentenceOf(ProcessOutput(1, stderr = stderr).errorMessage())

    private fun ofGalleryDl(stderr: String): String? =
        lastSentenceOf(GalleryDlErrors.messageOf(stderr))

    private val report =
        "please report this issue on  https://github.com/yt-dlp/yt-dlp/issues?q= , filling out " +
            "the appropriate issue template. Confirm you are on the latest version using  yt-dlp -U"

    @Test
    fun `what yt-dlp says about the website`() {
        assertEquals(
            "Your IP address is blocked from accessing this post",
            ofYtDlp(
                "WARNING: [TikTok] The extractor is attempting impersonation\n" +
                    "ERROR: [TikTok] 7000000000000000001: Your IP address is blocked from " +
                    "accessing this post\n",
            ),
        )
        assertEquals(
            "'hello world' is not a valid URL",
            ofYtDlp("ERROR: [generic] 'hello world' is not a valid URL"),
        )
        assertEquals(
            "Video unavailable. Playback on other websites has been disabled by the video owner",
            ofYtDlp(
                "ERROR: [youtube] dQw4w9WgXcQ: Video unavailable. Playback on other websites has " +
                    "been disabled by the video owner",
            ),
        )
        assertEquals(
            "audio conversion failed: Conversion failed!",
            ofYtDlp("ERROR: Postprocessing: audio conversion failed: Conversion failed!"),
        )
    }

    @Test
    fun `nobody has to report anything to yt-dlp`() {
        assertEquals(
            "Iwara says: errors.privateVideo",
            ofYtDlp("ERROR: [iwara] abc: Iwara says: errors.privateVideo; $report"),
        )
        assertEquals(
            "Unable to download webpage: HTTP Error 403: Forbidden",
            ofYtDlp(
                "ERROR: [generic] 403: Unable to download webpage: HTTP Error 403: Forbidden " +
                    "(caused by <HTTPError 403: Forbidden>); $report",
            ),
        )
        assertEquals(
            "Got HTTP Error 403 caused by Cloudflare anti-bot challenge",
            ofYtDlp(
                "ERROR: [generic] Got HTTP Error 403 caused by Cloudflare anti-bot challenge; see " +
                    " https://github.com/yt-dlp/yt-dlp#impersonation  for how to install the " +
                    "required impersonation dependency",
            ),
        )
        assertEquals(
            "Sign in to confirm your age. This video may be inappropriate for some users.",
            ofYtDlp(
                "ERROR: [youtube] a: Sign in to confirm your age. This video may be inappropriate " +
                    "for some users. See  https://github.com/yt-dlp/yt-dlp/wiki/FAQ  for how to " +
                    "manually pass cookies. Also see  https://github.com/yt-dlp/yt-dlp/wiki  .",
            ),
        )
    }

    @Test
    fun `what gallery-dl says, or the reason why a file has failed`() {
        assertEquals(
            "Password required",
            ofGalleryDl("[gofile][error] AuthorizationError: Password required"),
        )
        assertEquals(
            "Failed to extract post (KeyError: 'itemInfo')",
            ofGalleryDl(
                "[tiktok][info] Hello\n[tiktok][error] https://www.tiktok.com/@a/photo/1: Failed " +
                    "to extract post (KeyError: 'itemInfo')",
            ),
        )
        assertEquals(
            "'403 Forbidden' for 'https://example.com/a.png'",
            ofGalleryDl(
                "[downloader.http][warning] '403 Forbidden' for 'https://example.com/a.png'\n" +
                    "[download][error] Failed to download a.png",
            ),
        )
        assertEquals(
            "An unexpected error occurred: KeyError - 'items'.",
            ofGalleryDl(
                "[site][error] An unexpected error occurred: KeyError - 'items'. Please run " +
                    "gallery-dl again with the --verbose flag, copy its output and report this " +
                    "issue on https://codeberg.org/mikf/gallery-dl/issues .",
            ),
        )
    }

    @Test
    fun `the last error counts that is not only the consequence of another one`() {
        assertEquals(
            "This video has been removed by the uploader",
            ofYtDlp(
                "ERROR: [youtube] a: The page needs to be reloaded.\n" +
                    "ERROR: [youtube] b: This video has been removed by the uploader",
            ),
        )
        assertEquals(
            "Got error: HTTP Error 404: Not Found. Giving up after 10 retries",
            ofYtDlp(
                "ERROR: \r[download] Got error: HTTP Error 404: Not Found. Giving up after 10 " +
                    "retries\nERROR: fragment 8 not found, unable to continue\n",
            ),
        )
        assertEquals("Did not get any data blocks", ofYtDlp("ERROR: Did not get any data blocks"))
    }

    @Test
    fun `an option that does not exist`() {
        val usage = "\nUsage: __main__.py [OPTIONS] URL [URL...]\n\n__main__.py: error: "

        assertEquals("no such option: --odd", ofYtDlp(usage + "no such option: --odd\n"))
        assertEquals(
            "unrecognized arguments: --odd",
            ofGalleryDl(usage + "unrecognized arguments: --odd"),
        )
    }

    @Test
    fun `nobody has said why`() {
        val nothing =
            listOf(
                "",
                "WARNING: [youtube] a: Unable to download webpage: HTTP Error 429: Too Many Requests",
                "[site][warning] API responded with 429 Too Many Requests. Using 17s delay.",
                "[download][error] Failed to download No space left on device.jpg",
                "Traceback (most recent call last):\n  File \"/x/job.py\", line 160, in run\nKeyError: 'a'",
                "java.io.IOException: Cannot run program \"python\": error=13, Permission denied",
                "ERROR: [odd] 1: KeyError: 'videoDetails'",
                "[odd][error] AuthorizationError",
            )

        for (text in nothing) {
            assertNull(text, ofYtDlp(text))
            assertNull(text, ofGalleryDl(text))
        }
    }

    @Test
    fun `everything is in one line that is not too long`() {
        assertEquals(
            "'refresh-token' required. Run `gallery-dl oauth:pixiv` to get one.",
            ofGalleryDl(
                "[pixiv][error] AuthenticationError: 'refresh-token' required.\n" +
                    "Run `gallery-dl oauth:pixiv` to get one.",
            ),
        )
        val sentence = "The otters are asleep. "
        assertEquals(
            sentence.repeat(8) + "The otters are…",
            ofYtDlp("ERROR: [odd] 1: " + sentence.repeat(20)),
        )
    }
}
