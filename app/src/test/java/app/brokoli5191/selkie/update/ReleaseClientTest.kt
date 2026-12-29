package app.brokoli5191.selkie.update

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReleaseClientTest {

    @get:Rule val server = MockWebServer()
    @get:Rule val folder = TemporaryFolder()

    private lateinit var client: ReleaseClient

    private val apk = ByteArray(200_000) { (it * 31).toByte() }
    private val apkSha256 =
        MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }

    @Before
    fun setUp() {
        client = ReleaseClient(server.url("/releases").toString())
    }

    private fun asset(size: Int = apk.size, sha256: String? = apkSha256) =
        ReleaseAsset(
            name = "Selkie-1.0.1-arm64-v8a.apk",
            size = size.toLong(),
            digest = sha256?.let { "sha256:$it" },
            downloadUrl = server.url("/apk").toString(),
        )

    private fun enqueueApk() = server.enqueue(MockResponse().setBody(Buffer().write(apk)))

    @Test
    fun `no release yet is an empty list`() {
        server.enqueue(MockResponse().setBody("[]"))
        assertEquals(emptyList<GitHubRelease>(), runBlocking { client.releases() })
    }

    @Test
    fun `an invisible repository is an empty list`() {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))
        assertEquals(emptyList<GitHubRelease>(), runBlocking { client.releases() })
    }

    @Test
    fun `asks again after a minute, as GitHub wants it`() {
        val time = TestTimeSource()
        val patient = ReleaseClient(server.url("/releases").toString(), time = time)
        fun ask() = runBlocking { patient.releases() }.map { it.version.toString() }
        for (version in listOf("1.0.1", "1.0.2")) {
            server.enqueue(MockResponse().setBody("""[{"tag_name":"v$version"}]"""))
        }

        val first = ask()
        time += 50.seconds
        val again = ask()
        time += 10.seconds
        val later = ask()

        assertEquals(
            listOf(listOf("1.0.1"), listOf("1.0.1"), listOf("1.0.2")),
            listOf(first, again, later),
        )
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `whoever got no answer can ask again at once`() {
        server.enqueue(MockResponse().setResponseCode(403))
        server.enqueue(MockResponse().setBody("[]"))
        assertThrows(IOException::class.java) { runBlocking { client.releases() } }

        assertEquals(emptyList<GitHubRelease>(), runBlocking { client.releases() })
    }

    @Test
    fun `a rate limit is an error, not an answer`() {
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"message":"limit"}"""))
        assertThrows(IOException::class.java) { runBlocking { client.releases() } }
    }

    @Test
    fun `reads what the updater needs and ignores the rest`() {
        server.enqueue(
            MockResponse()
                .setBody(
                    """
                    [{"tag_name":"v1.0.1","name":"Selkie 1.0.1","draft":false,"prerelease":false,
                      "body":"Notes","html_url":"https://example.invalid","author":{"id":1},
                      "assets":[{"name":"Selkie-1.0.1-universal.apk","size":5,"digest":null,
                      "browser_download_url":"https://example.invalid/a.apk","state":"uploaded"}]}]
                    """,
                ),
        )
        val release = runBlocking { client.releases() }.single()
        assertEquals("1.0.1", release.version.toString())
        assertEquals("Notes", release.body)
        assertEquals("Selkie-1.0.1-universal.apk", release.assets.single().name)
    }

    @Test
    fun `downloads the file and reports progress up to the end`() {
        enqueueApk()
        val target = File(folder.root, "apk/latest.apk")
        val states = runBlocking { client.download(asset(), target).toList() }

        assertEquals(ApkDownload.Progress(0), states.first())
        assertTrue(ApkDownload.Progress(100) in states)
        assertEquals(ApkDownload.Finished(target), states.last())
        assertArrayEquals(apk, target.readBytes())
        assertEquals(listOf(target), target.parentFile?.listFiles()?.toList())
    }

    @Test fun `a wrong checksum leaves nothing behind`() = assertDownloadFails(asset(sha256 = "00"))

    @Test
    fun `a wrong size leaves nothing behind`() =
        assertDownloadFails(asset(size = apk.size + 1, sha256 = null))

    private fun assertDownloadFails(asset: ReleaseAsset) {
        enqueueApk()
        val target = File(folder.root, "latest.apk")
        assertThrows(IOException::class.java) {
            runBlocking { client.download(asset, target).toList() }
        }
        assertEquals(emptyList<File>(), folder.root.listFiles()?.toList())
    }
}
