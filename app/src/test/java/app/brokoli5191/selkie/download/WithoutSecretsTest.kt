package app.brokoli5191.selkie.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lines are from real runs of yt-dlp with --verbose and --print-traffic. */
class WithoutSecretsTest {
    private fun assertHidden(line: String) {
        val log = line.withoutSecrets()
        assertFalse(log, "secret" in log || "dXNlcjpz" in log)
    }

    @Test
    fun `hides the cookies of a request but not the rest of it`() {
        val line =
            """send: b'GET /clip.mp4 HTTP/1.1\r\nHost: 127.0.0.1:8797\r\n""" +
                """Cookie: SID=secret; HSID=secret\r\nConnection: keep-alive\r\n\r\n'"""

        assertHidden(line)
        assertTrue("Host: 127.0.0.1:8797" in line.withoutSecrets())
        assertTrue("Connection: keep-alive" in line.withoutSecrets())
    }

    @Test
    fun `hides a cookie that contains a backslash`() {
        assertHidden("""send: b'GET / HTTP/1.1\r\nCookie: J={"a":"x\\nsecret"}\r\n\r\n'""")
    }

    @Test
    fun `hides new cookies`() {
        assertHidden("header: Set-Cookie: SID=secret; Path=/; HttpOnly")
        assertHidden("header: set-cookie: SID=secret")
    }

    @Test
    fun `hides authorization headers`() {
        assertHidden("""send: b'GET / HTTP/1.1\r\nAuthorization: Bearer secret\r\n\r\n'""")
        assertHidden(
            """send: b'CONNECT a.b:443 HTTP/1.1\r\nProxy-Authorization: Basic dXNlcjpz\r\n'""",
        )
        assertHidden(
            "[debug] Command-line config: ['--add-headers', 'Authorization:Bearer secret']",
        )
        assertHidden("Authorization: Bearer secret")
        assertHidden("{'Cookie': 'SID=secret', 'Authorization': 'Bearer secret'}")
    }

    // Some websites know people by something else than cookies.
    @Test
    fun `hides the keys of a website`() {
        val config = "['--add-headers', 'X-Api-Key: secret', '--retries', '3']"
        assertEquals(
            "['--add-headers', 'X-Api-Key: ***', '--retries', '3']",
            config.withoutSecrets(),
        )
        val request =
            """send: b'GET / HTTP/1.1\r\nX-Auth-Token: Token secret\r\nHost: a.test\r\n'"""
        assertEquals(
            """send: b'GET / HTTP/1.1\r\nX-Auth-Token: ***\r\nHost: a.test\r\n'""",
            request.withoutSecrets(),
        )
        assertHidden("""{"access_token": "secret", "expires_in": 3600}""")
        assertHidden("X-CSRFToken: secret")
        assertHidden("yt-dlp --add-headers X-Token:secret --add-headers token:secret")
        assertEquals(
            "HTTP Error 403: https://api.a.test/v1?access_token=***&page=2",
            "HTTP Error 403: https://api.a.test/v1?access_token=secret&page=2".withoutSecrets(),
        )
        assertHidden("['-o', 'extractor.pixiv.refresh-token=secret']")
        assertHidden("""send: b'username=eva&password=secret&next=%2F'""")
    }

    @Test
    fun `hides the password of a certificate`() {
        assertEquals(
            "['--client-certificate-password', ***', '--retries', '3']",
            "['--client-certificate-password', 'my secret', '--retries', '3']".withoutSecrets(),
        )
        assertHidden("['--client-certificate-password=my secret', '--retries', '3']")
        assertHidden("""["--client-certificate-password=it's secret"]""")
        assertHidden("--client-certificate-password secret -x")
    }

    @Test
    fun `hides the cookies that ffmpeg gets`() {
        // Clips and live streams. The argument has line breaks, so there is a line per cookie.
        assertHidden(
            "[debug] ffmpeg command line: ffmpeg -y -loglevel verbose " +
                "-cookies 'SID=secret; path=/; domain=.youtube.com;",
        )
        assertHidden("HSID=secret; path=/; domain=.youtube.com;")
    }

    @Test
    fun `hides the cookies of a format`() {
        // From --dump-json, which somebody can use in a command. The quotes belong to the cookie.
        val json =
            """{"formats": [{"format_id": "0", "cookies": "tt=\"secret; 1\"; Domain=.a.test; """ +
                """Path=/; Expires=1830000000; id=secret; Domain=.a.test; Path=/", "ext": "mp4"}]}"""
        assertEquals(
            """{"formats": [{"format_id": "0", "cookies": "***", "ext": "mp4"}]}""",
            json.withoutSecrets(),
        )

        // The way Python writes it, for example with --print formats.
        assertHidden("""[{'cookies': 'tt="secret"; Domain=.a.test; Path=/', 'ext': 'mp4'}]""")
        // And --print "%(cookies)s".
        assertHidden("tt=secret; Domain=.a.test; Path=/; Expires=1830000000; id=secret; Domain=a")
        assertHidden("tt=secret; Domain=.a.test; Path=/; Secure")
    }

    @Test
    fun `hides a line of a file with cookies that Python cannot read`() {
        val line = """'.a.test\tFALSE\t/\tTRUE\t0\tsession\tsecret'"""
        assertEquals(
            "WARNING: skipping cookie file entry ***",
            "WARNING: skipping cookie file entry due to invalid length 6: $line".withoutSecrets(),
        )
        assertEquals(
            "ERROR: invalid Netscape format cookies file ***",
            "ERROR: invalid Netscape format cookies file '/a/cookies.txt': $line".withoutSecrets(),
        )
    }

    // The answer of a website can be one line of several megabytes.
    @Test(timeout = 20_000)
    fun `does not take long for a very long line`() {
        val url = """{"url": "https://a.test/?a=${"x".repeat(200)}", "path": "/"}, """

        for (part in
            listOf("x", "a=b", "a:b@", "\\", "x=1; ", "Cookie: ", "a://b", "token", "a-", url)) {
            part.repeat(500_000 / part.length).withoutSecrets()
        }
    }

    @Test
    fun `hides the login of a proxy`() {
        assertHidden("[debug] Proxy map: {'all': 'http://user:secret@127.0.0.1:1'}")
        assertHidden("['--proxy', 'socks5h://user:secret@host.test:1080', '--retries', '3']")
        assertHidden("ERROR: Failed to parse: http://user:secret@127.0.0.1:99999")
    }

    @Test
    fun `hides a proxy password with an at sign`() {
        // yt-dlp takes everything up to the last one for the login.
        assertHidden("[debug] Proxy map: {'all': 'http://user:pass@secret@127.0.0.1:1'}")
    }

    @Test
    fun `hides the login of a proxy without a scheme`() {
        // yt-dlp accepts that and puts http:// in front of it.
        assertHidden("[debug] Proxy map: {'all': 'user:secret@127.0.0.1:1'}")
        assertHidden("['--proxy', 'user:secret@127.0.0.1:1', '--retries', '3']")
        assertHidden("['--proxy=user:secret@127.0.0.1:1', '--retries', '3']")
        assertHidden("Cannot connect to the proxy (user:secret@127.0.0.1:1)")
    }

    @Test
    fun `leaves everything else as it is`() {
        val lines =
            listOf(
                "[youtube] Extracting URL: https://www.youtube.com/@handle/videos",
                "[download] Destination: mail@example.com likes cookies [abc].mp4",
                "ERROR: Use --cookies-from-browser or --cookies for the authentication.",
                "[debug] Command-line config: ['--cookies', '/data/user/0/cookies.txt', '-v']",
                "[debug] [youtube] [pot] PO Token Providers: none",
                "WARNING: This format needs a GVS PO Token which was not provided.",
                "ERROR: This video is protected by a password, use the --video-password option",
                "#EXT-X-KEY:METHOD=AES-128,URI=\"https://a.test/key.bin\"",
                "ERROR: [vimeo] 1: Failed to fetch macos OAuth token: HTTP Error 429: Too Many",
                "WARNING: Unable to get token: <urlopen error timed out>",
            )

        assertEquals(lines, lines.map(String::withoutSecrets))
    }
}
