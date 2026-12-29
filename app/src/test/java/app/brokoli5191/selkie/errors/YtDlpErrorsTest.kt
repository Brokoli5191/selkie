package app.brokoli5191.selkie.errors

import app.brokoli5191.selkie.errors.ErrorCategory.Drm
import app.brokoli5191.selkie.errors.ErrorCategory.FolderProblem
import app.brokoli5191.selkie.errors.ErrorCategory.FormatUnavailable
import app.brokoli5191.selkie.errors.ErrorCategory.GeoBlocked
import app.brokoli5191.selkie.errors.ErrorCategory.LoginRequired
import app.brokoli5191.selkie.errors.ErrorCategory.Network
import app.brokoli5191.selkie.errors.ErrorCategory.StorageFull
import app.brokoli5191.selkie.errors.ErrorCategory.Unavailable
import app.brokoli5191.selkie.errors.ErrorCategory.Unknown
import app.brokoli5191.selkie.errors.ErrorCategory.UnsupportedSite
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpErrorsTest {
    @Serializable
    private data class Sample(
        val category: ErrorCategory,
        val asksForBreak: Boolean = false,
        val text: String,
        val stdout: String = "",
        val source: String,
        val note: String,
    )

    private val samples: List<Sample> =
        javaClass
            .getResource("/errors/yt-dlp.jsonl")!!
            .readText()
            .lines()
            .filter(String::isNotBlank)
            .map(Json::decodeFromString)

    /** Fails with a list of all samples that mean something else once they are [changed]. */
    private fun assertAllRecognized(changed: (String) -> String = { it }) {
        val deviations = samples.mapIndexedNotNull { i, sample ->
            val text = changed(sample.text)
            val expected = sample.category to sample.asksForBreak
            val actual =
                YtDlpErrors.categoryOf(text, changed(sample.stdout)) to
                    YtDlpErrors.asksForBreak(text)
            if (actual == expected) null
            else
                "line ${i + 1}: expected $expected, got $actual (${sample.note})\n" +
                    "    ${sample.text.trim().takeLast(300)}"
        }
        assertEquals(deviations.joinToString("\n"), 0, deviations.size)
    }

    private fun assertCategory(expected: ErrorCategory, vararg lines: String) =
        assertEquals(expected, YtDlpErrors.categoryOf(lines.joinToString("\n", postfix = "\n")))

    @Test fun `knows all collected messages`() = assertAllRecognized()

    @Test
    fun `Windows line endings change nothing`() = assertAllRecognized {
        it.replace("\r\n", "\n").replace("\n", "\r\n")
    }

    @Test
    fun `colors change nothing`() = assertAllRecognized {
        it.replace("ERROR:", "\u001B[0;31mERROR:\u001B[0m")
            .replace("WARNING:", "\u001B[0;33mWARNING:\u001B[0m")
    }

    @Test
    fun `harmless output around the error changes nothing`() {
        val before =
            """
            [debug] Command-line config: ['--verbose', '--', 'https://example.com/private-video']
            [debug] Encodings: locale UTF-8, fs utf-8, pref UTF-8, out utf-8, error utf-8
            WARNING: [youtube] abc: Unable to download webpage: HTTP Error 429: Too Many Requests
            WARNING: [youtube] abc: Some web client https formats have been requested twice. This video is private, sign in to see it

            """
                .trimIndent()
        val after = "\n[debug] Loaded 1810 extractors\n".repeat(500)

        assertAllRecognized { before + it + after }
    }

    @Test
    fun `only a connection that breaks is worth another attempt`() {
        val broken =
            listOf(
                "ERROR: [generic] hang: Unable to download webpage: timed out " +
                    "(caused by TransportError('timed out'))",
                "ERROR: [youtube] abc: Unable to download API page: [Errno 7] No address " +
                    "associated with hostname (caused by TransportError('[Errno 7] No address " +
                    "associated with hostname'))",
            )
        val answers =
            listOf(
                "",
                "ERROR: Unsupported URL: https://example.com",
                "ERROR: [odd] a: Unable to download webpage: HTTP Error 429: Too Many Requests",
                "ERROR: [odd] a: Unable to download webpage: HTTP Error 502: Bad Gateway",
                "ERROR: [youtube] abc: Video unavailable. This content isn't available, try again " +
                    "later. The current session has been rate-limited by YouTube for up to an hour.",
            )

        assertEquals(emptyList<String>(), broken.filterNot(YtDlpErrors::isBrokenConnection))
        assertEquals(emptyList<String>(), answers.filter(YtDlpErrors::isBrokenConnection))
    }

    @Test
    fun `no output has no explanation`() {
        assertCategory(Unknown, "")
        assertCategory(Unknown, " \r\n \n")
    }

    @Test
    fun `warnings alone explain nothing`() =
        assertCategory(
            Unknown,
            "WARNING: [youtube] abc: Unable to download webpage: HTTP Error 429: Too Many Requests",
            "WARNING: [youtube] abc: Sign in to confirm your age. ERROR: This video is DRM protected",
            "WARNING: unable to write data: [Errno 28] No space left on device",
        )

    @Test
    fun `a failed thumbnail is not the reason`() =
        assertCategory(
            Unavailable,
            "WARNING: [youtube] Unable to download video thumbnail 41: HTTP Error 404: Not Found",
            "WARNING: [youtube] Unable to download video thumbnail 40: The read operation timed out",
            "ERROR: [youtube] abc: Video unavailable. This video has been removed by the uploader",
        )

    @Test
    fun `SponsorBlock without a connection is a network problem`() =
        assertCategory(
            Network,
            "ERROR: Preprocessing: Unable to communicate with SponsorBlock API: <urlopen error timed out>",
        )

    @Test
    fun `the same reason twice is still one reason`() =
        assertCategory(
            GeoBlocked,
            "ERROR: [youtube] a: The uploader has not made this video available in your country",
            "WARNING: [youtube] b: No title found in player responses",
            "ERROR: [youtube] b: The uploader has not made this video available in your country",
        )

    @Test
    fun `two different reasons are no reason`() =
        assertCategory(
            Unknown,
            "ERROR: [youtube] a: The uploader has not made this video available in your country",
            "ERROR: [youtube] b: Video unavailable. This video has been removed by the uploader",
        )

    @Test
    fun `a full phone explains the errors that follow`() =
        assertCategory(
            StorageFull,
            "ERROR: unable to write data: [Errno 28] No space left on device",
            "",
            "ERROR: The downloaded file is empty",
            "ERROR: [youtube] b: Private video. Sign in if you've been granted access to this video",
        )

    @Test
    fun `an error in the middle of a long log is found`() {
        val noise = List(3000) { "[hls @ 0x7f] Opening 'https://example.com/$it.ts' for reading" }

        assertCategory(
            Drm,
            *noise.toTypedArray(),
            "ERROR: [example] abc: This video is DRM protected",
            "",
            *noise.toTypedArray(),
        )
    }

    @Test
    fun `the name of a file does not explain anything`() {
        assertCategory(
            FolderProblem,
            "ERROR: unable to open for writing: [Errno 13] Permission denied: " +
                "'/storage/emulated/0/Download/Selkie/tmp/1/This video is private - timed out.mp4.part'",
        )
        assertCategory(
            Unknown,
            "ERROR: Postprocessing: Error opening input file /storage/emulated/0/Download/Selkie/" +
                "This video is DRM protected, HTTP Error 429, sign in.mp4.",
        )
        assertCategory(
            Unknown,
            "ERROR: Cannot write video description file /storage/emulated/0/Private video.description",
        )
    }

    // There are many tutorials with a title like this one. When ffmpeg downloads a stream, all of
    // its output is in the log, with the name of the file.
    @Test
    fun `a video about full disks does not fill the phone`() =
        assertCategory(
            Unknown,
            "Output #0, mp4, to 'file:/storage/emulated/0/Download/Selkie/tmp/1/parts/" +
                "How to fix No space left on device [abc].mp4.part':",
            "[https @ 0x7f] HTTP error 403 Forbidden",
            "ERROR: ffmpeg exited with code 8",
        )

    @Test
    fun `a video about read-only disks does not break the folder`() =
        assertCategory(
            Unknown,
            "Output #0, mp4, to 'file:/storage/emulated/0/Download/Selkie/tmp/1/parts/" +
                "Read-only file system on Linux, solved [abc].mp4.part':",
            "[https @ 0x7f] HTTP error 403 Forbidden",
            "ERROR: ffmpeg exited with code 8",
        )

    @Test
    fun `ffmpeg says that the phone is full`() =
        assertCategory(
            StorageFull,
            "av_interleaved_write_frame(): No space left on device",
            "[out#0/mp4 @ 0x7f] Error writing trailer: No space left on device",
            "Conversion failed!",
            "ERROR: ffmpeg exited with code 228",
        )

    @Test
    fun `an unclear message from ffmpeg stays unclear`() {
        assertCategory(Unknown, "ERROR: Postprocessing: Conversion failed!")
        assertCategory(Unknown, "ERROR: Postprocessing: Stream #0:1 -> #0:1 (copy)")
        assertCategory(
            Unknown,
            "ERROR: Postprocessing: Error opening input files: Permission denied",
        )
        assertCategory(Unknown, "ERROR: ffmpeg exited with code 1")
    }

    @Test
    fun `words in a link do not explain anything`() =
        assertCategory(
            UnsupportedSite,
            "ERROR: Unsupported URL: https://example.com/this-video-is-private?e=timed out&x=HTTP Error 429",
        )

    @Test
    fun `a video can have a suspicious ID`() {
        assertCategory(
            Unknown,
            "ERROR: [generic] private-video-drm-geo: Unable to download webpage: " +
                "HTTP Error 403: Forbidden (caused by <HTTPError 403: Forbidden>)",
        )
    }

    @Test
    fun `an unknown message in another language stays unknown`() {
        assertCategory(Unknown, "ERROR: [youtube] abc: Dieses Video ist leider gerade nicht da.")
        assertCategory(Unknown, "ERROR: [vk] 1_2: Видеозапись доступна только друзьям")
        assertCategory(Unknown, "ERROR: [NaverTV] 1: 연령 제한이 있는 콘텐츠입니다")
    }

    @Test
    fun `a private video needs no login although yt-dlp mentions one`() =
        assertCategory(
            Unavailable,
            "ERROR: [youtube] abc: Private video. Sign in if you\u2019ve been granted access to " +
                "this video. Use --cookies-from-browser or --cookies for the authentication. See  " +
                "https://github.com/yt-dlp/yt-dlp/wiki/FAQ  for how to manually pass cookies",
        )

    @Test
    fun `a crash of Python stays unknown`() =
        assertCategory(
            Unknown,
            "WARNING: [youtube] abc: This video is private",
            "Traceback (most recent call last):",
            "  File \"/data/user/0/app/files/yt-dlp/__main__.py\", line 17, in <module>",
            "    yt_dlp.main()",
            "ModuleNotFoundError: No module named '_ctypes'",
        )

    @Test
    fun `a crash of Python can be about the folder`() =
        assertCategory(
            FolderProblem,
            "Traceback (most recent call last):",
            "  File \"/data/user/0/app/files/yt-dlp/yt_dlp/utils/_utils.py\", line 200, in open",
            "    f = open(name, 'w')",
            "OSError: [Errno 30] Read-only file system: '/storage/1234-5678/a.txt'",
        )

    @Test
    fun `a crash about the private files of the app is no problem of the folder`() =
        assertCategory(
            Unknown,
            "Traceback (most recent call last):",
            "  File \"/data/user/0/app/files/yt-dlp/yt_dlp/cache.py\", line 60, in store",
            "PermissionError: [Errno 13] Permission denied: '/data/user/0/app/cache/yt-dlp/x.json'",
        )

    @Test
    fun `a missing format has no other explanation`() {
        assertCategory(
            FormatUnavailable,
            "ERROR: [youtube] abc: Requested format is not available. Use --list-formats for a list",
        )
        assertCategory(
            Unknown,
            "WARNING: [youtube] abc: Some tv client https formats have been skipped as they are DRM protected",
            "ERROR: [youtube] abc: Requested format is not available. Use --list-formats for a list",
        )
    }

    @Test
    fun `a login for one video and a limit for the next do not mix`() =
        assertCategory(
            Unknown,
            "ERROR: [youtube] a: Sign in to confirm your age. This video may be inappropriate",
            "ERROR: [youtube] b: Video unavailable. This content isn't available, try again later",
        )

    @Test
    fun `a login is needed for members`() =
        assertCategory(
            LoginRequired,
            "ERROR: [youtube] abc: This video is available to this channel's members on level: " +
                "Private Club (or any higher level). Join this channel to get access",
        )

    // extractor/tv4.py names two reasons in one sentence.
    @Test
    fun `a message with two possible reasons stays unknown`() =
        assertCategory(
            Unknown,
            "ERROR: [TV4] 123: This video is not available from your location due to " +
                "geo-restriction, or not being authenticated",
            "This video is available in Sweden.",
            "You might want to use a VPN or a proxy server (with --proxy) to workaround.",
        )

    // An outdated yt-dlp

    private val forbidden = "ERROR: unable to download video data: HTTP Error 403: Forbidden"
    private val noFormat =
        "ERROR: [youtube] abc: Requested format is not available. Use --list-formats for a list"
    private val pleaseSignIn =
        "ERROR: [youtube] abc: Please sign in. Use --cookies-from-browser or --cookies for the " +
            "authentication. See  https://github.com/yt-dlp/yt-dlp/wiki/FAQ  for how to"

    /** What yt-dlp says if YouTube does not know the app any more that it claims to be. */
    private val badRequest =
        "[youtube] abc: Unable to download API page: HTTP Error 400: Bad Request " +
            "(caused by <HTTPError 400: Bad Request>)"

    /** On some websites, yt-dlp says this before every video, and mostly all goes well then. */
    private val noBrowser =
        "WARNING: [TikTok] The extractor is attempting impersonation, but no impersonate target " +
            "is available. If you encounter errors, then see  https://github.com/yt-dlp\n"

    // With the messages of version 2026.12.12, which a local server has provoked.
    @Test
    fun `a newer yt-dlp may help although the message can mean something else`() {
        val refusal =
            "WARNING: [youtube] YouTube said: ERROR - Precondition check failed.\n" +
                "WARNING: [youtube] HTTP Error 400: Bad Request. Retrying (3/3)...\n"
        val skipped =
            "WARNING: [youtube] abc: Some web client https formats have been skipped as they are " +
                "missing a URL. YouTube is forcing SABR streaming for this client.\n"
        val outdated =
            listOf(
                forbidden,
                "ERROR: \r[download] Got error: HTTP Error 403: Forbidden. Giving up after 10 " +
                    "retries\nERROR: fragment 2 not found, unable to continue",
                skipped + noFormat,
                refusal + "ERROR: $badRequest",
                "ERROR: [youtube] YouTube said: Precondition check failed.",
                refusal + "WARNING: $badRequest\n" + pleaseSignIn,
                // This one leaves no doubt.
                "ERROR: [youtube] abc: nsig extraction failed: Some formats may be missing",
                // The website has changed, or it shows another page to what is no browser.
                noBrowser +
                    "ERROR: [TikTok] 72: Unexpected response from webpage request; please report " +
                    "this issue on  https://github.com/yt-dlp/yt-dlp/issues?q= ",
                noBrowser + "ERROR: [tiktok:user] mira: Unable to extract secondary user ID.",
                // The website has let yt-dlp in, only the file is refused.
                noBrowser + forbidden,
                "ERROR: The downloaded file is empty",
                "\n\nERROR: Did not get any data blocks",
                "ERROR: [youtube] abc: The page needs to be reloaded.",
                "ERROR: [youtube] abc: The following content is not available on this app.. Watch " +
                    "on the latest version of YouTube.",
                noBrowser +
                    "ERROR: [facebook] 103: No video found. Check if this post is accessible in " +
                    "your browser without being logged-in. If it is not, then use " +
                    "--cookies-from-browser or --cookies for the authentication.",
                "ERROR: [BiliBili] BV12: Unable to download JSON metadata: HTTP Error 412: " +
                    "Precondition Failed (caused by <HTTPError 412: Precondition Failed>)",
                // This is about the subtitles, on YouTube every time.
                "WARNING: The extractor specified to use impersonation for this download, but no " +
                    "impersonate target is available. If you encounter errors, then see\n" +
                    forbidden,
            )

        assertEquals(emptyList<String>(), outdated.filterNot(YtDlpErrors::mayBeOutdated))
    }

    @Test
    fun `a newer yt-dlp may help if the old one stumbles over an answer`() {
        val exceptions =
            listOf(
                "TypeError: 'NoneType' object is not subscriptable",
                "TypeError: 'NoneType' object is not iterable",
                "AttributeError: 'NoneType' object has no attribute 'get'",
                "TypeError: argument of type 'NoneType' is not iterable",
                "TypeError: argument of type 'NoneType' is not a container or iterable",
                "TypeError: expected string or bytes-like object, got 'NoneType'",
                "TypeError: the JSON object must be str, bytes or bytearray, not NoneType",
                "TypeError: string indices must be integers, not 'str'",
                "TypeError: unsupported operand type(s) for +: 'NoneType' and 'str'",
                "TypeError: int() argument must be a string, a bytes-like object or a real " +
                    "number, not 'NoneType'",
                "TypeError: can only concatenate str (not \"NoneType\") to str",
            )
        // yt-dlp goes on after errors unless somebody forbids it, and then only the text is left.
        val messages = exceptions.map { "ERROR: ${it.substringAfter(": ")}" }
        val tracebacks = exceptions.map {
            "Traceback (most recent call last):\n  File \"start_yt_dlp.py\", line 9, in <module>\n$it"
        }

        assertEquals(emptyList<String>(), messages.filterNot(YtDlpErrors::mayBeOutdated))
        assertEquals(emptyList<String>(), tracebacks.filterNot(YtDlpErrors::mayBeOutdated))
    }

    @Test
    fun `a newer yt-dlp does not help against everything`() {
        val others =
            listOf(
                "",
                "WARNING: $badRequest",
                noFormat,
                pleaseSignIn,
                "WARNING: $badRequest\nERROR: [youtube] abc: Sign in to confirm you're not a bot",
                "ERROR: [generic] 403: Unable to download webpage: HTTP Error 403: Forbidden",
                "ERROR: [Bluesky] 3a: Unable to download JSON metadata: HTTP Error 400: Bad Request",
                "ERROR: unable to download video data: HTTP Error 404: Not Found",
                "ERROR: unable to download video data: The read operation timed out",
                "ERROR: unable to download video data: The read operation timed out\n" +
                    "ERROR: The downloaded file is empty",
                "$forbidden\nERROR: [youtube] b: Video unavailable",
                noBrowser +
                    "ERROR: [XHamster] a: Unable to download webpage: HTTP Error 403: Forbidden",
                "ERROR: [Bandcamp] 1: The extractor is attempting impersonation, but no " +
                    "impersonate target is available. See  https://github.com/yt-dlp",
                // Neither ffmpeg nor a title has anything to do with the website.
                "ERROR: Postprocessing: 'NoneType' object has no attribute 'get'",
                "ERROR: [generic] 7: No media in \"'NoneType' object is not iterable\"",
                "ImportError: dlopen failed: library \"libssl.so.3\" not found: needed by _ssl.so",
            )

        assertEquals(emptyList<String>(), others.filter(YtDlpErrors::mayBeOutdated))
    }

    // The words are the ones in the aria2c of the app.
    @Test
    fun `aria2c says on its own that a video is refused`() {
        val exit = "ERROR: aria2c exited with code 22"
        fun answer(status: Int) =
            "Exception: [HttpSkipResponseCommand.cc:239] errorCode=22 The response status is not " +
                "successful. status=$status"

        assertTrue(YtDlpErrors.mayBeOutdated(exit, answer(403)))
        assertFalse(YtDlpErrors.mayBeOutdated(exit, answer(410)))
        // One of several links in a command, and another one that is gone.
        val gone = "ERROR: [youtube] b: Video unavailable"
        assertFalse(YtDlpErrors.mayBeOutdated("$exit\n$gone", answer(403)))
    }
}
