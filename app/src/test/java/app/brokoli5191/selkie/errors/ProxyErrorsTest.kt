package app.brokoli5191.selkie.errors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** What the programs really say behind small proxies that refuse something. */
class ProxyErrorsTest {
    @Test
    fun `yt-dlp says in many ways that the proxy has refused it`() {
        val page = "ERROR: [generic] a: Unable to download webpage: "
        val urlopen = "$page<urlopen error "
        val end = "please report this issue on  https://github.com/yt-dlp/yt-dlp/issues"
        for (log in
            listOf(
                "${page}HTTP Error 407: Proxy Authentication Required (caused by <HTTPError 407: " +
                    "Proxy Authentication Required>)",
                "${urlopen}Tunnel connection failed: 407 Proxy Authentication Required> (caused " +
                    "by ProxyError('<urlopen error Tunnel connection failed: 407>')); $end",
                "${urlopen}Tunnel connection failed: 403 Forbidden> (caused by ProxyError(''))",
                "${urlopen}[Errno 255] all offered authentication methods were rejected> " +
                    "(caused by ProxyError('')); $end",
                "${urlopen}[Errno 254] unknown username or invalid password> (caused by " +
                    "ProxyError('')); $end",
                "${urlopen}[Errno 2] connection not allowed by ruleset> (caused by ProxyError(''))",
                "${urlopen}[Errno 93] request rejected because the client program and identd " +
                    "report different user-ids> (caused by ProxyError(''))",
                "[https @ 0x55d0] HTTP error 407 Proxy Authentication Required\n" +
                    "ERROR: ffmpeg exited with code 1",
                "WARNING: The proxy does not lead to a.example: [Errno 254] unknown username or " +
                    "invalid password\nERROR: ffmpeg exited with code 1",
                "ERROR: ffmpeg cannot use this proxy: [Errno 98] Address already in use\n" +
                    "ERROR: ffmpeg exited with code 1",
            )) {
            assertEquals(log, ErrorCategory.ProxyRefused, YtDlpErrors.categoryOf(log))
            assertFalse(log, YtDlpErrors.mayBeOutdated(log))
        }
    }

    @Test
    fun `gallery-dl often says it only in a warning`() {
        val refused =
            "SOCKSHTTPSConnection(host='a', port=443): Failed to establish a new connection"
        for (log in
            listOf(
                "[pinterest][warning]  ProxyError: 407 Proxy Authentication Required\n" +
                    "[pinterest][error] AbortExtraction: API request failed",
                "[twitter][warning]  ProxyError: 407 Proxy Authentication Required (1/5)\n" +
                    "[twitter][error] An unexpected error occurred: KeyError - 'guest_token'.",
                "[a][error] HttpError: 'NewConnectionError: $refused: SOCKS5 authentication failed'",
                "[a][error] HttpError: 'NewConnectionError: $refused: All offered SOCKS5 " +
                    "authentication methods were rejected'",
                "[a][error] HttpError: 'NewConnectionError: $refused: No username/password " +
                    "supplied. Server requested username/password authentication'",
                "[a][error] HttpError: 'NewConnectionError: $refused: 0x5d: Request rejected " +
                    "because the client program and identd report different user-ids'",
            )) {
            assertEquals(log, ErrorCategory.ProxyRefused, GalleryDlErrors.categoryOf(log, 4))
        }
    }

    // It has let Selkie through, and what comes behind it can be over soon.
    @Test
    fun `a proxy that finds no website has refused nothing`() {
        val page = "ERROR: [generic] a: Unable to download webpage: <urlopen error "
        for (log in
            listOf(
                "${page}Tunnel connection failed: 502 Bad Gateway> (caused by ProxyError(''))",
                "$page[Errno 5] Connection refused> (caused by ProxyError(''))",
                "$page[Errno 1] general SOCKS server failure> (caused by ProxyError(''))",
            )) {
            assertEquals(log, ErrorCategory.Network, YtDlpErrors.categoryOf(log))
        }
        val gallery = "[downloader.http][warning] ProxyError: 502 Bad Gateway (1/1)\n"
        assertEquals(
            ErrorCategory.Network,
            GalleryDlErrors.categoryOf("${gallery}[download][error] Failed to download a.jpg", 4),
        )
    }
}
