package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import java.io.File
import java.net.InetAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.ClassRule
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Records a live stream with the yt-dlp that comes with the app. Every second, the stream has a new
 * fragment of one second. Skipped on computers without Python 3 or ffmpeg.
 */
class RealLiveTest {
    @get:Rule val temporary = TemporaryFolder()

    private enum class State {
        Live,
        Unreachable,
        Forbidden,
        Ended,
        Over,
    }

    @Volatile private var state = State.Live
    private val begin = TimeSource.Monotonic.markNow()

    private val newest: Int
        get() = begin.elapsedNow().inWholeSeconds.toInt() + 5

    /** From this fragment on, the sound has another sampling rate. */
    @Volatile private var change = Int.MAX_VALUE

    /** Fragments that somebody has got. */
    private val sent = CopyOnWriteArrayList<String>()
    @Volatile private var refused = 0
    private val server = MockWebServer()

    @Before
    fun start() {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    when (state) {
                        State.Live,
                        State.Ended -> answer(request.requestUrl!!.pathSegments.last())
                        State.Over -> MockResponse().setResponseCode(404)
                        State.Unreachable ->
                            MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)

                        State.Forbidden -> {
                            refused++
                            MockResponse().setResponseCode(403)
                        }
                    }
            }
        server.start(InetAddress.getByName("127.0.0.1"), 0)
    }

    @After fun stop() = server.shutdown()

    private fun answer(name: String): MockResponse {
        if (name == LIST) {
            return MockResponse()
                .addHeader("Content-Type", "application/vnd.apple.mpegurl")
                .setBody(list())
        }
        sent += name
        return MockResponse().setBody(Buffer().write(File(videos.root, name).readBytes()))
    }

    /** The newest five fragments. While the stream is live, nothing says that they are the last. */
    private fun list(): String {
        val newest = newest
        val head =
            listOf("#EXTM3U", "#EXT-X-VERSION:3", "#EXT-X-TARGETDURATION:1") +
                "#EXT-X-MEDIA-SEQUENCE:${newest - 4}"
        val fragments =
            (newest - 4..newest).flatMap {
                val folder = if (it < change) "clip" else "other"
                listOf("#EXTINF:1.0,", "$folder${it % LENGTH}.ts")
            }
        val end = if (state == State.Ended) listOf("#EXT-X-ENDLIST") else emptyList()
        return (head + fragments + end).joinToString("\n", postfix = "\n")
    }

    private val library by lazy {
        FakeMediaLibrary(File(temporary.root, "staging"), File(temporary.root, "saved"))
    }
    private val updates = RecordedUpdates()
    private val history = mutableListOf<Pair<MediaInfo, List<String>>>()
    private val url by lazy { "http://127.0.0.1:${server.port}/$LIST" }
    private val ytDlp = FakeYtDlp { arguments, onLine ->
        realProcesses().run(YT_DLP + arguments, WITHOUT_PROXY, onLine = onLine)
    }

    /** @param knownInfo what an earlier lookup has found */
    private suspend fun record(
        knownInfo: (url: String, isSignedIn: Boolean) -> File? = { _, _ -> null },
    ): TaskRunner.Result {
        val connections = FakeConnections()
        val logs = TaskLogs(File(temporary.root, "logs"))
        val remember: Remember = { _, info, files, _ -> history += info to files }
        val media =
            MediaRunner(
                ytDlp,
                YtDlpArguments("") { false },
                connections,
                LookupRetries({ true }),
                PartDownloader(
                    FakeGalleryDl { end(64) },
                    GalleryDlArguments("ffmpeg", File("/cache")),
                    connections,
                    isOnline = { true },
                ),
                library,
                logs,
                knownInfo,
                remember,
            )
        val task = Task(url, Task.Job.Media(DownloadPreferences()), id = "1")
        return LiveRunner(media, realRecordings(), library, logs, { true }, remember)
            .run(task, updates)
    }

    private suspend fun Deferred<*>.waitUntil(what: String, condition: () -> Boolean) {
        val start = TimeSource.Monotonic.markNow()
        while (!condition()) {
            check(!isCompleted) { "Over before $what: ${await()}" }
            check(start.elapsedNow() < 30.seconds) { "Not in time: $what" }
            delay(50.milliseconds)
        }
    }

    /** What is in the folder of the user in the end. */
    private suspend fun Deferred<TaskRunner.Result>.files(): List<File> {
        val result = withTimeout(30.seconds) { await() }
        assertTrue("$result", result is TaskRunner.Result.Completed)
        val files = (result as TaskRunner.Result.Completed).files
        assertEquals(files, history.single().second)
        assertTrue(history.single().first.isLive)
        return files.map(::File)
    }

    /** Ten for each second. */
    private fun File.pictures(): Int =
        probe(this, "stream=nb_read_packets", "-count_packets", "-select_streams", "v")
            .first()
            .toInt()

    /** How many seconds it takes to listen to it. */
    private fun File.sound(): Double {
        val sound = arrayOf("-count_packets", "-select_streams", "a")
        val (samples, pieces) = probe(this, "stream=sample_rate,nb_read_packets", *sound)
        return pieces.toDouble() * 1024 / samples.toInt()
    }

    @Test
    fun `a recording gets over a broken connection and ends when somebody says so`() = runBlocking {
        val recording = async(Dispatchers.IO) { record() }
        recording.waitUntil("the first part") { sent.size >= 5 }

        state = State.Unreachable
        recording.waitUntil("its end") {
            library.staging("1", hidden = false).recordings.isNotEmpty()
        }
        val first = sent.size
        // Some websites need a moment until everything is in order again.
        state = State.Forbidden
        recording.waitUntil("another attempt") { refused > 0 }
        state = State.Live
        recording.waitUntil("the second part") { sent.size >= first + 5 }
        updates.stop()

        val pictures = recording.files().map { it.pictures() }
        assertEquals("$pictures", 2, pictures.size)
        // The last fragment may be on its way, and ffmpeg can hold back a few pictures.
        assertTrue("$pictures of ${sent.size} s", pictures.all { it >= 30 })
        assertTrue("$pictures of ${sent.size} s", pictures.sum() >= sent.size * 10 - 40)
    }

    @Test
    fun `both parts are there when the stream is over`() = runBlocking {
        val recording = async(Dispatchers.IO) { record() }
        recording.waitUntil("the first part") { sent.size >= 5 }

        state = State.Unreachable
        recording.waitUntil("its end") {
            library.staging("1", hidden = false).recordings.isNotEmpty()
        }
        val first = sent.size
        state = State.Live
        recording.waitUntil("the second part") { sent.size >= first + 3 }
        state = State.Ended

        val files = recording.files()
        assertEquals(listOf(first * 10, (sent.size - first) * 10), files.map { it.pictures() })
        assertTrue("$files", files.all { "mp4" in probe(it, "format=format_name").single() })
    }

    @Test
    fun `everybody sees how long a recording is while it goes on`() = runBlocking {
        val recording = async(Dispatchers.IO) { record() }
        fun lengths() = updates.progress.mapNotNull { it.secondsRecorded }
        recording.waitUntil("the length of the first part") { lengths().any { it >= 5 } }

        state = State.Unreachable
        recording.waitUntil("its end") {
            library.staging("1", hidden = false).recordings.isNotEmpty()
        }
        val first = lengths().last()
        state = State.Live
        recording.waitUntil("the length of both") { lengths().last() >= first + 5 }
        state = State.Ended

        val seconds = recording.files().sumOf { it.pictures() } / 10
        val lengths = lengths()
        assertEquals("It never goes back", lengths.sorted(), lengths)
        // ffmpeg says it once a second, and the end of the first part is missing.
        assertTrue("$lengths of $seconds s", lengths.last() in seconds - 5..seconds)
    }

    @Test
    fun `a stream that is not there any more is over`() = runBlocking {
        val recording = async(Dispatchers.IO) { record() }
        recording.waitUntil("the recording") { sent.size >= 5 }

        state = State.Over

        assertEquals(sent.size * 10, recording.files().single().pictures())
    }

    @Test
    fun `the sound keeps its speed until the stream is over`() = runBlocking {
        val recording = async(Dispatchers.IO) { record() }
        recording.waitUntil("the recording") { sent.size >= 3 }

        change = newest + 1
        recording.waitUntil("the other sound") { sent.count { it.startsWith("other") } >= 5 }
        state = State.Ended

        val video = recording.files().single()
        assertTrue("$sent", sent.first().startsWith("clip"))
        assertEquals(sent.size * 10, video.pictures())
        assertEquals(sent.size.toDouble(), video.sound(), 0.2)
    }

    @Test
    fun `the title has the time only once after a look at the stream`() = runBlocking {
        val lookup =
            MediaLookup(
                ytDlp,
                YtDlpArguments("") { false },
                FakeConnections(),
                LookupRetries({ true }),
                File(temporary.root, "lookups"),
            )
        val seen = lookup.lookUp(url, DownloadPreferences())
        assertTrue("$seen", (seen as? MediaLookup.Result.Media)?.info?.isLive == true)

        val recording = async(Dispatchers.IO) { record(lookup::find) }
        recording.waitUntil("the recording") { sent.size >= 3 }
        state = State.Ended
        recording.files()

        assertTrue("The answer was used", ytDlp.calls.any { "--load-info-json" in it })
        val title = history.single().first.title
        assertTrue(title, Regex("""live \d{4}-\d\d-\d\d \d\d:\d\d""").matches(title))
    }

    private companion object {
        @ClassRule @JvmField val videos = TemporaryFolder()

        const val LIST = "live.m3u8"
        const val LENGTH = 60

        @BeforeClass
        @JvmStatic
        fun prepare() {
            need("Python 3", YT_DLP + "--version")
            need("ffmpeg", FFMPEG + "-version")
            for ((name, rate) in listOf("clip" to 48000, "other" to 44100)) {
                start(
                    FFMPEG +
                        listOf("-f", "lavfi", "-i", "testsrc=d=$LENGTH:r=10:s=320x180") +
                        listOf("-f", "lavfi", "-i", "sine=d=$LENGTH:r=$rate") +
                        listOf("-c:v", "mpeg2video", "-g", "10", "-c:a", "aac") +
                        listOf("-f", "hls", "-hls_time", "1", "-hls_list_size", "0") +
                        File(videos.root, "$name.m3u8").path,
                )
            }
        }
    }
}
