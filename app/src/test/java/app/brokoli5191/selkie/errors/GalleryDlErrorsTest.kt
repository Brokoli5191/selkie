package app.brokoli5191.selkie.errors

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryDlErrorsTest {
    @Serializable
    private data class Sample(
        val category: ErrorCategory,
        val asksForBreak: Boolean = false,
        val exitCode: Int,
        val text: String,
        val source: String,
        val note: String,
    )

    private val samples: List<Sample> =
        javaClass
            .getResource("/errors/gallery-dl.jsonl")!!
            .readText()
            .lines()
            .filter(String::isNotBlank)
            .map(Json::decodeFromString)

    private fun assertAllRecognized(changed: (String) -> String = { it }) {
        val deviations = samples.mapIndexedNotNull { i, sample ->
            val text = changed(sample.text)
            val expected = sample.category to sample.asksForBreak
            val actual =
                GalleryDlErrors.categoryOf(text, sample.exitCode) to
                    GalleryDlErrors.asksForBreak(text, sample.exitCode)
            if (actual == expected) null
            else
                "line ${i + 1}: expected $expected, got $actual (${sample.note})\n" +
                    "    ${sample.text.trim().takeLast(300)}"
        }
        assertEquals(deviations.joinToString("\n"), 0, deviations.size)
    }

    @Test fun `knows all collected messages`() = assertAllRecognized()

    @Test
    fun `Windows line endings change nothing`() = assertAllRecognized {
        it.replace("\n", "\r\n")
    }

    @Test
    fun `colors change nothing`() = assertAllRecognized {
        it.replace("][error]", "][error]\u001B[0m").replace("\u001B[0m", "").lines().joinToString(
            "\n",
        ) { line ->
            if (line.startsWith("[")) "\u001B[1;31m$line" else line
        }
    }

    @Test
    fun `harmless output around the error changes nothing`() {
        val before =
            """
            [gallery-dl][debug] Version 1.32.23
            [gallery-dl][debug] Starting DownloadJob for 'https://example.com/private/404'
            [cookies][debug] Loading cookies from '/data/cookies.txt'
            [site][warning] Login required for videos of a higher quality
            [site][info] Waiting for 5 seconds (429 Too Many Requests)
            """
                .trimIndent()

        assertAllRecognized { if (it.startsWith("[")) "$before\n$it" else it }
    }

    @Test
    fun `knows whether yt-dlp has failed for gallery-dl`() {
        val fragment = "[downloader.ytdl][error] fragment 4 not found, unable to continue (2/1)"

        assertTrue(GalleryDlErrors.areOfYtDlp("[site][info] Hello\n$fragment"))
        assertFalse(GalleryDlErrors.areOfYtDlp("[downloader.ytdl][warning] Hello"))
        assertFalse(GalleryDlErrors.areOfYtDlp("[downloader.http][error] Hello"))
    }

    @Test
    fun `the message is about the errors and their reasons`() {
        val log =
            """
            [site][warning] Something else
            [downloader.http][warning] '404 Not Found' for 'https://example.com/a.png'
            [download][error] Failed to download a.png
            """
                .trimIndent()

        assertEquals(
            "[download][error] Failed to download a.png\n" +
                "'404 Not Found' for 'https://example.com/a.png'",
            GalleryDlErrors.messageOf(log),
        )
        assertEquals("only this", GalleryDlErrors.messageOf("only this\n"))
    }
}
