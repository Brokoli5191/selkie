package app.brokoli5191.selkie.engine

import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test

class YtDlpReleasesTest {
    @get:Rule val github = FakeGitHub()

    private val sum = "64dc23fcd1838b1c085d20b4e60c63add7d8847f93348f58f28dc91ddf9a07cf"
    private val otherSum = sum.reversed()

    private fun latest(channel: YtDlpChannel = YtDlpChannel.Stable) = runBlocking {
        YtDlpReleases(OkHttpClient(), github.project).latest(channel)
    }

    private fun publish(checksums: String) =
        github.publish("2026.12.12", "zip", checksums = checksums)

    private fun assertFails() {
        assertThrows(IOException::class.java) { latest() }
    }

    @Test
    fun `reads the version from the redirect and the checksum from the file`() {
        publish("$sum  yt-dlp\n")

        val url = "${github.project}/yt-dlp/releases/download/2026.12.12/yt-dlp"
        assertEquals(YtDlpRelease("2026.12.12", url, sum), latest())
    }

    @Test
    fun `nightly builds come from their own repository and have a longer version`() {
        publish("$sum  yt-dlp\n")
        github.publish("2026.12.20.232717", "zip", YtDlpChannel.Nightly)

        val release = latest(YtDlpChannel.Nightly)

        val releases = "${github.project}/yt-dlp-nightly-builds/releases"
        assertEquals("2026.12.20.232717", release.version)
        assertEquals("$releases/download/2026.12.20.232717/yt-dlp", release.url)
    }

    @Test
    fun `does not take the checksum of a file with a similar name`() {
        publish(
            """
            $otherSum  yt-dlp.exe
            $otherSum  yt-dlp.tar.gz
            $otherSum  yt-dlp_linux
            $otherSum  _yt-dlp
            $sum  yt-dlp
            $otherSum  yt-dlp_macos
            """
                .trimIndent(),
        )

        assertEquals(sum, latest().sha256)
    }

    @Test
    fun `understands line ends of Windows and the mark for binary files`() {
        publish("$otherSum *yt-dlp.exe\r\n$sum *yt-dlp\r\n")

        assertEquals(sum, latest().sha256)
    }

    @Test
    fun `a list without yt-dlp is an error`() {
        publish("$otherSum  yt-dlp.exe\n$otherSum  yt-dlp_linux\n")

        assertFails()
    }

    @Test
    fun `a checksum that is cut off is an error`() {
        publish("${sum.drop(1)}  yt-dlp\n")

        assertFails()
    }

    @Test
    fun `a missing release is an error`() {
        assertFails()
    }

    @Test
    fun `an error of the second host is an error`() {
        publish("$sum  yt-dlp\n")
        github.intercept = { MockResponse().setResponseCode(503).setBody("$sum  yt-dlp\n") }

        assertFails()
    }

    @Test
    fun `the login page of a hotel is no release`() {
        publish("$sum  yt-dlp\n")
        github.intercept = { MockResponse().setBody("<html>Welcome, please log in</html>") }

        assertFails()
    }

    @Test
    fun `an answer without a redirect has no version and is an error`() {
        // Asking the second host directly leaves out the address with the tag.
        publish("$sum  yt-dlp\n")
        val http =
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val answer = chain.proceed(chain.request())
                    answer.newBuilder().priorResponse(null).build()
                }
                .build()

        assertThrows(IOException::class.java) {
            runBlocking { YtDlpReleases(http, github.project).latest(YtDlpChannel.Stable) }
        }
    }

    @Test
    fun `no network is an error`() {
        publish("$sum  yt-dlp\n")
        github.goOffline()

        assertFails()
    }
}
