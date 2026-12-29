package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.download.ConnectionSettings
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryDlArgumentsTest {
    private val arguments = GalleryDlArguments("/native/libffmpeg.so", File("/data/cache.sqlite3"))
    private val url = "https://example.invalid/post/1"

    private fun lookUp(
        connection: ConnectionSettings = ConnectionSettings(),
        url: String = this.url,
    ) = arguments.lookUp(url, connection)

    private fun download(
        connection: ConnectionSettings = ConnectionSettings(),
        numbers: List<Int> = listOf(1, 3, 4),
    ) = arguments.download(url, numbers, File("/staging/parts"), connection)

    private fun List<String>.valueOf(option: String): String {
        assertEquals("$option stands there once", 1, count { it == option })
        return this[indexOf(option) + 1]
    }

    private fun List<String>.settings(): Map<String, String> =
        withIndex()
            .filter { it.value == "--option" }
            .associate { (i, _) ->
                this[i + 1].substringBefore('=') to this[i + 1].substringAfter('=')
            }

    @Test
    fun `nothing but these arguments decides what happens`() {
        for (command in listOf(lookUp(), download())) {
            assertEquals(listOf("--config-ignore", "--no-input", "--no-colors"), command.take(3))
            assertEquals("15", command.valueOf("--http-timeout"))
            assertEquals("3", command.settings()["extractor.retries"])
            assertEquals("/data/cache.sqlite3", command.valueOf("--cache-file"))
            // The link of somebody else could look like an option.
            assertEquals(listOf("--", url), command.takeLast(2))
        }
    }

    @Test
    fun `a link has nothing outside of ASCII in it`() =
        assertEquals(
            "https://example.invalid/%E6%B1%89?a=%C3%A4",
            lookUp(url = "https://example.invalid/汉?a=ä").last(),
        )

    @Test
    fun `asks for a limited number of parts with the page of each`() {
        val command = lookUp()

        assertTrue("--resolve-json" in command)
        assertEquals("1-300", command.valueOf("--range"))
        assertEquals("_extr", command.settings()["metadata-extractor"])
        val keywords = Json.parseToJsonElement(command.settings().getValue("keywords")).jsonObject
        // A form feed tells gallery-dl that this is an expression.
        assertEquals(JsonPrimitive("\u000CE _extr.url"), keywords["selkie_page"])
    }

    @Test
    fun `downloads only the chosen parts`() {
        val command = download()

        assertEquals("1,3,4", command.valueOf("--range"))
        assertEquals("/staging/parts", command.valueOf("--directory"))
        assertTrue("--no-mtime" in command)
        assertEquals("enumerate", command.settings()["skip"])
        // An empty range means everything.
        assertThrows(IllegalArgumentException::class.java) { download(numbers = emptyList()) }
    }

    @Test
    fun `yt-dlp leaves nothing out and is asked once`() {
        val command = download()
        val settings = command.settings()
        val ytDlp =
            Json.parseToJsonElement(settings.getValue("downloader.ytdl.raw-options")).jsonObject

        assertEquals(JsonPrimitive("/native/libffmpeg.so"), ytDlp["ffmpeg_location"])
        assertEquals(JsonPrimitive(false), ytDlp["skip_unavailable_fragments"])
        assertEquals(JsonPrimitive(10), ytDlp["fragment_retries"])
        assertEquals("0", settings["downloader.ytdl.retries"])
        // gallery-dl would believe this one and not the line above.
        assertFalse("--retries" in command)
    }

    @Test
    fun `values that are JSON can be read`() {
        val settings = download().settings()

        assertEquals(
            setOf("start", "skip", "success", "progress", "progress-total"),
            Json.parseToJsonElement(settings.getValue("output.mode")).jsonObject.keys,
        )
    }

    @Test
    fun `uses the cookies without changing them`() {
        assertFalse("--cookies" in lookUp())

        val command = lookUp(ConnectionSettings(cookies = File("/data/cookies.txt")))

        assertEquals("/data/cookies.txt", command.valueOf("--cookies"))
        assertEquals("false", command.settings()["cookies-update"])
        assertEquals("rest", command.settings()["extractor.reddit.api"])
    }

    @Test
    fun `reaches websites the way the settings say`() {
        val connection =
            ConnectionSettings(
                userAgent = "Mozilla/5.0",
                proxy = "socks5://127.0.0.1:9050",
                forceIpv4 = true,
                maxRate = 500,
                verbose = true,
            )

        for (command in listOf(lookUp(connection), download(connection))) {
            assertEquals("Mozilla/5.0", command.valueOf("--user-agent"))
            assertEquals("socks5://127.0.0.1:9050", command.valueOf("--proxy"))
            assertTrue("--force-ipv4" in command)
            assertTrue("--verbose" in command)
        }
        assertEquals("500000", download(connection).valueOf("--limit-rate"))
        assertFalse("--limit-rate" in download(ConnectionSettings(maxRate = 0)))
        assertFalse("--limit-rate" in download())
    }

    @Test
    fun `both ask with the same options so that the numbers fit`() {
        val connection = ConnectionSettings(cookies = File("/data/cookies.txt"))
        val asked = lookUp(connection).settings()
        val downloaded = download(connection).settings()

        assertEquals(asked, downloaded.filterKeys(asked::containsKey))
        assertTrue(downloaded.keys.none { it.startsWith("extractor.") && it !in asked })
    }
}
