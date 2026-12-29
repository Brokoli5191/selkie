package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.storage.files
import java.io.File
import java.net.InetAddress
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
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
 * fragment of one second, for HLS as well as for DASH. There is also a radio station. Skipped on
 * computers without Python 3 or ffmpeg.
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
        when (name) {
            LIST ->
                return MockResponse()
                    .addHeader("Content-Type", "application/vnd.apple.mpegurl")
                    .setBody(list())

            MANIFEST ->
                return MockResponse()
                    .addHeader("Content-Type", "application/dash+xml")
                    .setBody(manifest())

            RADIO -> return radio()
            SONG -> return song()
            COVER -> return MockResponse().setBody("<html><body>Not found</body></html>")
        }
        val number = name.substringAfterLast('-', "").substringBefore('.').toIntOrNull() ?: 0
        if (number > age) return MockResponse().setResponseCode(404)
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

    /**
     * Says when the stream has begun, and the names of the fragments follow from that. ffmpeg reads
     * some of them in advance, and it only finds its way if the stream is older than what is left
     * of it.
     */
    private fun manifest(): String {
        val live =
            mapOf(
                "type" to "dynamic",
                "availabilityStartTime" to
                    Instant.now().truncatedTo(ChronoUnit.SECONDS).minusSeconds(age.toLong()),
                "minimumUpdatePeriod" to "PT1S",
                "timeShiftBufferDepth" to "PT15S",
                "suggestedPresentationDelay" to "PT10S",
            )
        return File(videos.root, "video.mpd")
            .readText()
            .replace("type=\"static\"", live.map { "${it.key}=\"${it.value}\"" }.joinToString(" "))
            .replace(Regex("""mediaPresentationDuration="[^"]*""""), "")
    }

    private val age
        get() = newest + 15

    /** Says neither that it is live nor how long it is, and loses everybody after half a minute. */
    private fun radio(): MockResponse {
        val now = begin.elapsedNow().inWholeSeconds * BYTES_PER_SECOND
        val rest = File(videos.root, SONG).readBytes().drop(now.toInt()).toByteArray()
        return withoutSize(rest)
            .throttleBody(10_000, 100, TimeUnit.MILLISECONDS)
            .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
    }

    /** A file whose size nobody knows. The connection can break in the middle of it. */
    private fun song(): MockResponse {
        val policy =
            if (state == State.Ended) SocketPolicy.KEEP_OPEN
            else SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY
        return withoutSize(File(videos.root, SONG).readBytes()).setSocketPolicy(policy)
    }

    private fun withoutSize(sound: ByteArray): MockResponse =
        MockResponse()
            .addHeader("Content-Type", "audio/mpeg")
            .setChunkedBody(Buffer().write(sound), 1000)

    private val library by lazy {
        FakeMediaLibrary(File(temporary.root, "staging"), File(temporary.root, "saved"))
    }
    private val staging
        get() = library.staging("1", hidden = false)

    private val updates = RecordedUpdates()
    private val history = mutableListOf<Pair<MediaInfo, List<String>>>()

    private fun url(name: String) = "http://127.0.0.1:${server.port}/$name"

    private val ytDlp = FakeYtDlp { arguments, onLine ->
        realProcesses().run(YT_DLP + arguments, WITHOUT_PROXY, onLine = onLine)
    }

    /** @param knownInfo what an earlier lookup has found */
    private suspend fun record(
        name: String = LIST,
        preferences: DownloadPreferences = DownloadPreferences(),
        url: String = url(name),
        proxy: String = "",
        knownInfo: (String, DownloadPreferences, Boolean) -> File? = { _, _, _ -> null },
    ): TaskRunner.Result {
        val connections = FakeConnections(ConnectionSettings(proxy = proxy))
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
        val task = Task(url, Task.Job.Media(preferences), id = "1")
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
    private suspend fun Deferred<TaskRunner.Result>.files(isLive: Boolean = true): List<File> {
        val result = withTimeout(30.seconds) { await() }
        assertTrue("$result", result is TaskRunner.Result.Completed)
        val files = (result as TaskRunner.Result.Completed).files
        assertEquals(files, history.single().second)
        assertEquals("It is only a part of it", isLive, history.single().first.isLive)
        return files.map(::File)
    }

    /** Ten for each second. */
    private fun File.pictures(): Int =
        probe(this, "stream=nb_read_packets", "-count_packets", "-select_streams", "v")
            .first()
            .toInt()

    private fun File.seconds(): Double = probe(this, "format=duration").single().toDouble()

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
        recording.waitUntil("its end") { staging.recordings.isNotEmpty() }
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
        recording.waitUntil("its end") { staging.recordings.isNotEmpty() }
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
        recording.waitUntil("its end") { staging.recordings.isNotEmpty() }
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
        val seen = lookup.lookUp(url(LIST), DownloadPreferences())
        assertTrue("$seen", (seen as? MediaLookup.Result.Media)?.info?.isLive == true)

        val recording = async(Dispatchers.IO) { record(knownInfo = lookup::find) }
        recording.waitUntil("the recording") { sent.size >= 3 }
        state = State.Ended
        recording.files()

        assertTrue("The answer was used", ytDlp.calls.any { "--load-info-json" in it })
        val title = history.single().first.title
        assertTrue(title, Regex("""live \d{4}-\d\d-\d\d \d\d:\d\d""").matches(title))
    }

    // Whatever has failed, yt-dlp then asks the website again, and that has only the last seconds.
    @Test
    fun `a recording is whole although its cover is no picture`() = runBlocking {
        val known = temporary.newFile("known.json")
        known.writeText(
            """
            {"id":"abc","title":"Stream","extractor":"odd","extractor_key":"Odd","is_live":true,
            "webpage_url":"${url(LIST)}","original_url":"${url(LIST)}",
            "thumbnails":[{"id":"0","url":"${url(COVER)}"}],
            "formats":[{"format_id":"1","url":"${url(LIST)}","protocol":"m3u8_native",
            "ext":"mp4","vcodec":"mpeg2video","acodec":"mp4a.40.2"}]}
            """
                .trimIndent(),
        )
        val recording =
            async(Dispatchers.IO) {
                record(preferences = DownloadPreferences(embedThumbnail = true)) { _, _, _ ->
                    known
                }
            }
        recording.waitUntil("the recording") { sent.size >= 8 }

        state = State.Ended

        val video = recording.files().single()
        assertEquals(sent.size * 10, video.pictures())
    }

    // ffmpeg writes the index of an MP4 at its end, and one for Dolby sound not at the beginning.
    @Test
    fun `a stream over DASH can end at any time even if nobody has looked at it`() = runBlocking {
        val recording = async(Dispatchers.IO) { record(MANIFEST) }
        // Each fragment has either the picture or the sound of a second.
        fun seconds() = sent.distinct().count { it.startsWith("chunk-0") }
        recording.waitUntil("the recording") { seconds() >= 8 }

        updates.stop()

        val pictures = recording.files().single().pictures()
        assertTrue("$pictures of ${seconds()} s", pictures >= 50)
    }

    // ffmpeg does not know such a proxy, and nobody else finds this website.
    @Test
    fun `a stream comes through a SOCKS proxy and can end at any time`() = runBlocking {
        SocksProxy().use { proxy ->
            val recording =
                async(Dispatchers.IO) {
                    record(
                        url = "http://live.example:${server.port}/$LIST",
                        proxy = "socks5://${proxy.address}",
                    )
                }
            recording.waitUntil("the recording") { sent.size >= 8 }

            updates.stop()

            val pictures = recording.files().single().pictures()
            // The last fragment may be on its way, and ffmpeg can hold back a few pictures.
            assertTrue("$pictures of ${sent.size} s", pictures >= sent.size * 10 - 20)
            assertEquals(setOf("live.example:${server.port}"), proxy.destinations.toSet())
        }
    }

    // yt-dlp would begin anew in the same file.
    @Test
    fun `internet radio is live even if nobody says so`() = runBlocking {
        val recording = async(Dispatchers.IO) { record(RADIO) }
        recording.waitUntil("the end of the first part") { staging.recordings.isNotEmpty() }
        recording.waitUntil("the second part") {
            staging.parts.files().any { it.length() > 50_000 }
        }

        updates.stop()

        val (first, second) = recording.files().map { it.seconds() }
        // yt-dlp was still waiting for the rest of a block.
        assertTrue("$first s", first > LENGTH / 3)
        assertTrue("$second s", second > 2)
    }

    // Until it ends, it looks like internet radio.
    @Test
    fun `a file is whole even if the server does not say how large it is`() = runBlocking {
        state = State.Ended

        val sound = async(Dispatchers.IO) { record(SONG) }.files(isLive = false).single()

        assertEquals(LENGTH.toDouble(), sound.seconds(), 0.5)
    }

    // It begins anew, and a stream would go on.
    @Test
    fun `such a file is there only once if the connection breaks`() = runBlocking {
        val recording = async(Dispatchers.IO) { record(SONG) }
        recording.waitUntil("the break") { staging.recordings.isNotEmpty() }
        state = State.Ended

        val sound = recording.files(isLive = false).single()

        assertEquals(LENGTH.toDouble(), sound.seconds(), 0.5)
    }

    private companion object {
        @ClassRule @JvmField val videos = TemporaryFolder()

        const val LIST = "live.m3u8"
        const val MANIFEST = "live.mpd"
        const val RADIO = "radio.mp3"
        const val SONG = "song.mp3"
        const val BYTES_PER_SECOND = 16_000
        const val COVER = "cover.jpg"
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
            start(
                FFMPEG +
                    listOf("-f", "lavfi", "-i", "testsrc=d=$LENGTH:r=10:s=320x180") +
                    listOf("-f", "lavfi", "-i", "sine=d=$LENGTH") +
                    listOf("-c:v", "mpeg4", "-g", "10", "-c:a", "ac3") +
                    listOf("-f", "dash", "-seg_duration", "1", "-use_timeline", "0") +
                    listOf("-adaptation_sets", "id=0,streams=v id=1,streams=a") +
                    listOf("-init_seg_name", "init-\$RepresentationID\$.m4s") +
                    listOf("-media_seg_name", "chunk-\$RepresentationID\$-\$Number\$.m4s") +
                    File(videos.root, "video.mpd").path,
            )
            start(
                FFMPEG +
                    listOf("-f", "lavfi", "-i", "sine=d=$LENGTH", "-c:a", "libmp3lame") +
                    listOf("-b:a", "128k", File(videos.root, SONG).path),
            )
        }
    }
}
