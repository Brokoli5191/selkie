package app.brokoli5191.selkie.engine

import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.rules.ExternalResource

/**
 * Plays the releases of yt-dlp. As on GitHub, `latest` redirects to the address with the tag, and
 * that one redirects to another host, whose addresses say nothing about the release.
 */
class FakeGitHub : ExternalResource() {
    private val site = MockWebServer()
    private val storage = MockWebServer()
    private val latest: MutableMap<String, String> = ConcurrentHashMap()
    private val files: MutableMap<String, ByteArray> = ConcurrentHashMap()

    /** The paths of the files that were fetched from the second host. */
    val fetched = CopyOnWriteArrayList<String>()

    /** Answers in place of the second host unless it returns null. */
    @Volatile var intercept: (file: String) -> MockResponse? = { null }

    val project: String
        get() = site.url("/yt-dlp").toString()

    fun publish(
        version: String,
        ytDlp: String,
        channel: YtDlpChannel = YtDlpChannel.Stable,
        checksums: String = "${sha256(ytDlp)}  yt-dlp\n",
    ) {
        latest[channel.repository] = version
        files["${channel.repository}/$version/yt-dlp"] = ytDlp.toByteArray()
        files["${channel.repository}/$version/SHA2-256SUMS"] = checksums.toByteArray()
    }

    fun goOffline() {
        site.shutdown()
        storage.shutdown()
    }

    override fun before() {
        site.dispatcher = dispatcher { path ->
            val (repository, rest) = path.removePrefix("/yt-dlp/").split("/releases/", limit = 2)
            val name = path.substringAfterLast('/')
            val version = rest.removePrefix("download/").substringBefore('/')
            when {
                repository !in latest -> MockResponse().setResponseCode(404)
                rest == "latest/download/$name" ->
                    redirect("$project/$repository/releases/download/${latest[repository]}/$name")
                "$repository/$version/$name" !in files -> MockResponse().setResponseCode(404)
                else -> {
                    val target = storage.url("/asset?file=$repository/$version/$name")
                    redirect(target.newBuilder().host("127.0.0.1").build().toString())
                }
            }
        }
        storage.dispatcher = dispatcher { path ->
            val file = path.substringAfter("file=")
            fetched += file
            intercept(file) ?: MockResponse().setBody(Buffer().write(files.getValue(file)))
        }
        site.start()
        storage.start()
    }

    override fun after() = goOffline()

    private fun redirect(url: String) =
        MockResponse().setResponseCode(302).setHeader("Location", url)

    private fun dispatcher(answer: (path: String) -> MockResponse) =
        object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = answer(request.path.orEmpty())
        }

    companion object {
        fun sha256(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") {
                "%02x".format(it)
            }
    }
}
