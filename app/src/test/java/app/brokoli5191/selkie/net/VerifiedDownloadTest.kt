package app.brokoli5191.selkie.net

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VerifiedDownloadTest {
    @get:Rule val server = MockWebServer()
    @get:Rule val folder = TemporaryFolder()

    private val http = OkHttpClient.Builder().readTimeout(500.milliseconds.toJavaDuration()).build()
    private val content = ByteArray(300_000) { (it * 31).toByte() }
    private val sha256 =
        MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
    private val target by lazy { File(folder.root, "file") }

    private fun answer() = MockResponse().setBody(Buffer().write(content))

    private fun download(
        sha256: String? = this.sha256,
        size: Long? = null,
        target: File = this.target,
        onProgress: suspend (Int) -> Unit = {},
    ) = runBlocking {
        withTimeout(20.seconds) {
            http.download(server.url("/file").toString(), target, sha256, size, onProgress)
        }
    }

    /** The download fails, and a file from before is still there, alone and unchanged. */
    private fun assertFails(sha256: String? = this.sha256, size: Long? = null) {
        target.writeText("from before")

        assertThrows(IOException::class.java) { download(sha256, size) }

        assertEquals("from before", target.readText())
        assertEquals(listOf(target), folder.root.listFiles()?.toList())
    }

    @Test
    fun `replaces an older file and creates missing folders`() {
        val deep = File(folder.root, "a/b/file")
        repeat(2) {
            server.enqueue(answer())
            download(target = deep)
            assertArrayEquals(content, deep.readBytes())
            assertEquals(listOf(deep), deep.parentFile?.listFiles()?.toList())
            deep.writeText("older")
        }
    }

    @Test
    fun `a longer rest of an interrupted download does not get into the file`() {
        File(folder.root, "file.part").writeBytes(ByteArray(content.size * 2))
        server.enqueue(answer())

        download()

        assertArrayEquals(content, target.readBytes())
    }

    @Test
    fun `the checksum may have capital letters`() {
        server.enqueue(answer())

        download(sha256 = sha256.uppercase())

        assertArrayEquals(content, target.readBytes())
    }

    @Test
    fun `progress only goes up, says nothing twice and ends at 100`() {
        server.enqueue(answer())
        val progress = mutableListOf<Int>()

        download { progress += it }

        assertEquals(progress.distinct().sorted(), progress)
        assertEquals(100, progress.last())
    }

    @Test
    fun `works without knowing the length`() {
        server.enqueue(MockResponse().setChunkedBody(Buffer().write(content), 10_000))

        download(size = content.size.toLong())

        assertArrayEquals(content, target.readBytes())
    }

    @Test
    fun `a wrong checksum keeps the file from before`() {
        server.enqueue(answer())
        assertFails(sha256 = sha256.reversed())
    }

    @Test
    fun `a wrong size keeps the file from before`() {
        server.enqueue(MockResponse().setChunkedBody(Buffer().write(content), 10_000))
        assertFails(sha256 = null, size = content.size - 1L)
    }

    @Test
    fun `an error page keeps the file from before`() {
        server.enqueue(answer().setResponseCode(500))
        assertFails(sha256 = null)
    }

    @Test
    fun `a connection that breaks off keeps the file from before`() {
        server.enqueue(answer().setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        assertFails(sha256 = null)
    }

    @Test
    fun `a server that falls silent keeps the file from before`() {
        server.enqueue(answer().throttleBody(100_000, 1, TimeUnit.HOURS))
        assertFails()
    }

    @Test
    fun `canceling in the middle keeps the file from before`() = runBlocking {
        target.writeText("from before")
        server.enqueue(answer().throttleBody(5_000, 20, TimeUnit.MILLISECONDS))
        val halfway = CompletableDeferred<Unit>()
        val url = server.url("/file").toString()
        val job = launch {
            http.download(url, target, sha256) { if (it > 5) halfway.complete(Unit) }
        }
        withTimeout(10.seconds) { halfway.await() }
        assertTrue(File(folder.root, "file.part").exists())

        withTimeout(10.seconds) { job.cancelAndJoin() }

        assertEquals("from before", target.readText())
        assertEquals(listOf(target), folder.root.listFiles()?.toList())
    }
}
