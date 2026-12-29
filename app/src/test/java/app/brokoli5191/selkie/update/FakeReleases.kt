package app.brokoli5191.selkie.update

import java.security.MessageDigest
import kotlin.time.Duration
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.rules.ExternalResource

/** Plays the releases that Selkie has on GitHub. */
class FakeReleases : ExternalResource() {
    private val server = MockWebServer()
    private val releases = mutableListOf<String>()

    @Volatile var apk = ByteArray(100_000) { (it * 31).toByte() }

    /** Is given instead of the releases unless it is null. */
    @Volatile var answer: MockResponse? = null

    /** What happens to a download on its way. */
    @Volatile var interruption: (MockResponse) -> Unit = {}

    /** How often somebody has asked for the releases. */
    @Volatile
    var checks = 0
        private set

    @Volatile
    var downloads = 0
        private set

    val url: String
        get() = server.url("/releases").toString()

    /** It asks each time, because a test has no minute to wait for. */
    fun client() = ReleaseClient(url, memory = Duration.ZERO)

    /** Puts the present [apk] on the page as the newest version. */
    fun publish(version: String) {
        val sha256 =
            MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
        val assets =
            listOf("universal", "arm64-v8a", "x86_64").joinToString { abi ->
                """
                {"name": "Selkie-$version-$abi.apk", "size": ${apk.size},
                 "digest": "sha256:$sha256", "browser_download_url": "${server.url("/apk")}"}
                """
            }
        releases +=
            """
            {"tag_name": "v$version", "prerelease": ${'-' in version}, "body": "Notes",
             "assets": [$assets]}
            """
    }

    fun goOffline() = server.shutdown()

    override fun before() {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    if (request.path == "/apk") {
                        downloads++
                        MockResponse().setBody(Buffer().write(apk)).also(interruption)
                    } else {
                        checks++
                        answer ?: MockResponse().setBody(releases.toString())
                    }
            }
        server.start()
    }

    override fun after() = goOffline()
}
