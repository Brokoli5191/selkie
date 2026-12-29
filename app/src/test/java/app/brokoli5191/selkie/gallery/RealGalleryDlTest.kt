package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.download.ConnectionSettings
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.FFMPEG
import app.brokoli5191.selkie.download.FakeConnections
import app.brokoli5191.selkie.download.FakeMediaLibrary
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.PartDownloader
import app.brokoli5191.selkie.download.PostRunner
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.RecordedUpdates
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskRunner
import app.brokoli5191.selkie.download.need
import app.brokoli5191.selkie.download.realProcesses
import app.brokoli5191.selkie.download.start
import app.brokoli5191.selkie.engine.EngineSetup
import app.brokoli5191.selkie.engine.PythonRuntime
import app.brokoli5191.selkie.engine.YtDlpGate
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.media.MediaType
import java.io.File
import java.net.InetAddress
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.AfterClass
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.ClassRule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Runs the real gallery-dl from the folder `$GALLERY_DL_PACKAGES`, the way the app does. Skipped if
 * there is none. All its connections go through a server in this test, which plays every website.
 *
 * The pages here are for its generic extractor, which only looks for pictures in the text of a
 * page. How real websites are read is checked with recorded answers in [PostReaderTest].
 */
class RealGalleryDlTest {
    private lateinit var folder: File
    private lateinit var library: FakeMediaLibrary
    private lateinit var logs: TaskLogs
    private lateinit var connections: FakeConnections
    private val updates = RecordedUpdates()
    private val history = mutableListOf<Pair<MediaInfo, List<String>>>()

    private val ffmpeg = runCatching { start(listOf("which", "ffmpeg")) }.getOrDefault("ffmpeg")
    private val arguments by lazy { GalleryDlArguments(ffmpeg, File(folder, "cache.sqlite3")) }
    private val lookup by lazy { PostLookup(galleryDl, arguments, connections) }

    @Before
    fun setUp() {
        folder = temporary.newFolder()
        library = FakeMediaLibrary(File(folder, "staging"), File(folder, "saved"))
        logs = TaskLogs(File(folder, "logs"))
        connections = FakeConnections(ConnectionSettings(proxy = proxy))
        website.reset()
    }

    private fun lookUp(url: String = PAGE) = runBlocking { lookup.lookUp(url) }

    private fun runner() =
        PostRunner(
            lookup,
            PartDownloader(galleryDl, arguments, connections, isOnline = { true }),
            library,
            logs,
            remember = { _, info, files, _ -> history += info to files },
        )

    /** @param numbers the parts to download, or null for a link that nobody has looked at */
    private fun task(vararg numbers: Int, url: String = PAGE): Task {
        if (numbers.isEmpty()) {
            return Task(url, Task.Job.Media(DownloadPreferences()), id = "1")
        }
        val post = (lookUp(url) as PostLookup.Result.Found).post
        val chosen = post.parts.filter { it.number in numbers }
        val job = Task.Job.Post(DownloadPreferences(), chosen)
        website.requests.clear()
        return Task(url, job, info = post.toMediaInfo(chosen), id = "1")
    }

    private fun run(task: Task) = runBlocking { runner().run(task, updates) }

    private fun saved() = library.target.list().orEmpty().sorted()

    private fun TaskRunner.Result.error(): TaskError = (this as TaskRunner.Result.Failed).error

    private fun TaskRunner.Result.missing() = (this as TaskRunner.Result.Completed).missing

    // Lookups

    @Test
    fun `finds the parts of a page in their order`() {
        val post = (lookUp() as PostLookup.Result.Found).post

        assertEquals("Garden", post.title)
        assertEquals(
            listOf(MediaType.Image, MediaType.Image, MediaType.Video, MediaType.Image),
            post.parts.map(PostPart::type),
        )
        assertEquals(listOf(1, 2, 3, 4), post.parts.map(PostPart::number))
        assertEquals(setOf(PAGE), post.parts.mapTo(mutableSetOf(), PostPart::page))
        assertEquals("https://garden.test/one.jpg", post.parts.first().previewUrl)
        assertEquals(listOf("GET $PAGE"), website.requests.map { it.what })
    }

    @Test
    fun `tells why there is no answer`() {
        val broken = lookUp("http://garden.test/nothing-here.html") as PostLookup.Result.Failed
        assertEquals(ErrorCategory.Unavailable, broken.error.category)
        assertTrue(broken.error.message, "404 Not Found" in broken.error.message)

        assertEquals(PostLookup.Result.Nothing, lookUp("http://garden.test/text.html"))
    }

    @Test
    fun `knows a website that it does not know`() = runBlocking {
        val strict = PostLookup(plainGalleryDl, arguments, connections)

        val result = strict.lookUp(PAGE) as PostLookup.Result.Failed

        assertEquals(ErrorCategory.UnsupportedSite, result.error.category)
        assertTrue(website.requests.isEmpty())
    }

    @Test
    fun `says that there is no connection`() {
        connections = FakeConnections(ConnectionSettings(proxy = "http://127.0.0.1:9"))

        val result = lookUp() as PostLookup.Result.Failed

        assertEquals(ErrorCategory.Network, result.error.category)
    }

    // Downloads

    @Test
    fun `downloads what was chosen and gives it good names`() {
        val result = run(task(1, 3, 4))

        assertEquals(0, result.missing())
        // The number is that of the picture among all pictures, and not of the file.
        assertEquals(listOf("Garden 1.jpg", "Garden 3.png", "Garden.mp4"), saved())
        assertArrayEquals(
            website.contentOf("/one.jpg"),
            File(library.target, "Garden 1.jpg").readBytes(),
        )
        assertFalse(website.requests.any { "two.jpg" in it.what })
        assertEquals(1f, updates.progress.dropLast(1).last().fraction!!, 0.001f)
        assertTrue(logs.read("1").toString(), logs.read("1").none { "@selkie@" in it })
        assertEquals(3, history.single().second.size)
    }

    @Test
    fun `needs no preview`() {
        val result = run(task())

        assertEquals(0, result.missing())
        assertEquals(4, saved().size)
        assertEquals("Garden", updates.found.single().title)
        assertEquals(4, updates.found.single().parts.size)
    }

    @Test
    fun `the extension is that of the content`() {
        website.add("/one.jpg", website.contentOf("/real.png"))

        run(task(1))

        assertTrue(saved().toString(), saved().single().endsWith(" 1.png"))
    }

    @Test
    fun `saves the others if one is gone`() {
        val task = task(1, 2, 3)
        website.remove("/two.jpg")

        val result = run(task)

        assertEquals(1, result.missing())
        assertEquals(2, saved().size)
        assertTrue(logs.read("1").any { "404 Not Found" in it })
    }

    @Test
    fun `says why nothing is there`() {
        val task = task(2)
        website.remove("/two.jpg")

        val error = run(task).error()

        assertEquals(ErrorCategory.Unavailable, error.category)
        assertEquals(TaskError.Step.Download, error.step)
        assertTrue(error.message, "404 Not Found" in error.message)
    }

    @Test
    fun `the progress moves within a large file`() {
        website.isSlow = true

        run(task(3))

        val fractions = updates.progress.mapNotNull { it.fraction }
        assertEquals(fractions.sorted(), fractions)
        assertTrue("$fractions", fractions.any { it > 0.05f && it < 0.95f })
        assertTrue(updates.progress.any { (it.bytesPerSecond ?: 0) > 0 })
    }

    @Test
    fun `a stopped download goes on where it was`() = runBlocking {
        val task = task(1, 3)
        website.isSlow = true
        val isUnderWay = CompletableDeferred<Unit>()
        val watcher =
            object : TaskRunner.Updates by updates {
                override fun progress(progress: Progress) {
                    // The picture is there, and a part of the video.
                    if ((progress.fraction ?: 0f) > 0.6f) isUnderWay.complete(Unit)
                }
            }
        val job = launch(Dispatchers.IO) { runner().run(task, watcher) }
        withTimeout(30.seconds) { isUnderWay.await() }

        job.cancelAndJoin()

        val part = library.staging("1", hidden = false).parts.walk().single(File::isFile).length()
        assertTrue(part in 1 until website.contentOf("/clip.mp4").size)
        website.isSlow = false
        website.requests.clear()
        val result = runner().run(task, updates)

        assertEquals(0, result.missing())
        assertFalse(website.requests.any { "one.jpg" in it.what })
        assertTrue(website.requests.any { it.range == "bytes=$part-" })
        val video = saved().single { it.endsWith(".mp4") }
        assertArrayEquals(
            website.contentOf("/clip.mp4"),
            File(library.target, video).readBytes(),
        )
    }

    @Test
    fun `reads the cookies and leaves the file alone`() {
        val cookies = File(folder, "cookies.txt")
        val expires = System.currentTimeMillis() / 1000 + 100_000
        val text =
            "# Netscape HTTP Cookie File\n" +
                "garden.test\tFALSE\t/\tFALSE\t$expires\tsession\tsecret-value\n"
        cookies.writeText(text)
        connections = FakeConnections(ConnectionSettings(proxy = proxy, cookies = cookies))

        run(task(1))

        assertEquals("session=secret-value", website.requests.first().cookie)
        assertEquals(text, cookies.readText())
        assertTrue(logs.read("1").none { "secret-value" in it })
    }

    @Test
    fun `follows the network settings`() {
        connections =
            FakeConnections(
                ConnectionSettings(proxy = proxy, userAgent = "Garden/1.0", maxRate = 40),
            )
        val task = task(3)

        val begin = System.nanoTime()
        run(task)
        val seconds = (System.nanoTime() - begin) / 1e9

        assertTrue(website.requests.all { it.userAgent == "Garden/1.0" })
        // 200 KiB at 40 KiB per second
        assertTrue("$seconds s", seconds > 3)
    }

    /**
     * Puts a video of eight seconds on a page, with a fragment for each second.
     *
     * @return what is in the video if nothing is missing
     */
    private fun addVideoInFragments(): ByteArray {
        need("ffmpeg", FFMPEG + "-version")
        val video = File(folder, "video").apply(File::mkdir)
        start(
            FFMPEG +
                listOf("-f", "lavfi", "-i", "testsrc=d=8:r=10:s=320x180") +
                listOf("-c:v", "mpeg2video", "-g", "10") +
                listOf("-f", "hls", "-hls_time", "1", "-hls_list_size", "0") +
                listOf("-hls_segment_type", "fmp4", File(video, "clip.m3u8").path),
        )
        for (file in video.listFiles()!!) website.add("/${file.name}", file.readBytes())
        // A page of Nitter, because gallery-dl accepts it from any address.
        website.add(
            "/i/status/1",
            """
            <div class="main-tweet"><a class="fullname" href="/gardener" title="Gardener"></a>
            <span class="tweet-date"><a href="/gardener/status/1#m"></a></span>
            <div class="tweet-content">Garden</div>
            <div class="attachments"><video data-url="/clip.m3u8"></video></div>
            <div class="tweet-stats"></div>
                            </div>
                          </div></div></div>
            """
                .trimIndent()
                .encodeToByteArray(),
        )
        return (listOf("/init.mp4") + List(8) { "/clip$it.m4s" })
            .map(website::contentOf)
            .reduce(ByteArray::plus)
    }

    private fun video() = File(library.target, saved().single()).readBytes()

    @Test
    fun `a video in fragments is complete even if the website refuses one at first`() {
        val whole = addVideoInFragments()
        val task = task(1, url = POST)
        website.refused["/clip3.m4s"] = 1

        val result = run(task)

        assertEquals(0, result.missing())
        assertArrayEquals(whole, video())
        assertEquals(2, website.requests.count { "/clip3.m4s" in it.what })
    }

    @Test
    fun `a video in fragments that has failed begins anew`() {
        val whole = addVideoInFragments()
        val task = task(1, url = POST)
        website.refused["/clip3.m4s"] = Int.MAX_VALUE

        assertEquals(ErrorCategory.Network, run(task).error().category)

        assertEquals(3, website.requests.count { "/i/status/1" in it.what })
        website.refused.clear()
        assertEquals(0, run(task).missing())
        assertArrayEquals(whole, video())
    }

    /** What the server has been asked for. */
    private class Request(val what: String, request: RecordedRequest) {
        val range: String? = request.getHeader("Range")
        val cookie: String? = request.getHeader("Cookie")
        val userAgent: String? = request.getHeader("User-Agent")
    }

    /** A proxy that never asks anybody else. */
    private class Website : Dispatcher() {
        private val files = mutableMapOf<String, ByteArray>()
        val requests = CopyOnWriteArrayList<Request>()
        @Volatile var isSlow = false

        /** How often it still refuses some of its files. */
        val refused = ConcurrentHashMap<String, Int>()

        fun add(path: String, content: ByteArray) {
            files[path] = content
        }

        fun remove(path: String) {
            files -= path
        }

        fun contentOf(path: String): ByteArray = files.getValue(path)

        fun reset() {
            requests.clear()
            isSlow = false
            refused.clear()
            files.clear()
            val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
            val png = "\u0089PNG\r\n\u001A\n".toByteArray(Charsets.ISO_8859_1)
            val mp4 = byteArrayOf(0, 0, 0, 24) + "ftypisom".encodeToByteArray()
            add("/one.jpg", jpeg + ByteArray(5_000) { 1 })
            add("/two.jpg", jpeg + ByteArray(6_000) { 2 })
            add("/real.png", png + ByteArray(7_000) { 3 })
            add("/clip.mp4", mp4 + ByteArray(200 * 1024) { it.toByte() })
            add(
                "/post.html",
                """
                <html><head><title>Garden</title></head><body>
                <img src="/one.jpg"><img src="/two.jpg">
                <video src="/clip.mp4"></video><img src="/real.png">
                </body></html>
                """
                    .trimIndent()
                    .encodeToByteArray(),
            )
            add("/text.html", "<html><title>Text</title>Only words</html>".encodeToByteArray())
        }

        override fun dispatch(request: RecordedRequest): MockResponse {
            // GET http://garden.test/one.jpg HTTP/1.1
            val (method, url) = request.requestLine.split(' ')
            requests += Request("$method $url", request)
            val path = "/" + url.substringAfter("://").substringAfter('/', "")
            val content = files[path] ?: return NOT_FOUND
            val refusals = refused.getOrDefault(path, 0)
            if (refusals > 0) {
                refused[path] = refusals - 1
                return MockResponse().setResponseCode(403)
            }
            val start = request.getHeader("Range")?.removeSurrounding("bytes=", "-")?.toInt() ?: 0
            val response =
                MockResponse()
                    .setHeader("Content-Type", if (path.endsWith("html")) "text/html" else "x/y")
                    .setBody(Buffer().write(content, start, content.size - start))
            if (start > 0) {
                response
                    .setResponseCode(206)
                    .setHeader("Content-Range", "bytes $start-${content.size - 1}/${content.size}")
            }
            if (isSlow) response.throttleBody(8 * 1024, 100, TimeUnit.MILLISECONDS)
            return response
        }
    }

    /**
     * Lets gallery-dl look at pages of any website, which it does only if somebody asks for it, and
     * without the pauses of yt-dlp.
     */
    private class ForAnyWebsite(private val real: GalleryDl) : GalleryDl by real {
        override suspend fun run(
            arguments: List<String>,
            limit: Duration,
            answer: ((String) -> Unit)?,
            onLine: (String) -> Boolean,
        ) = real.run(OPTION + arguments.map { it.replace(PAUSE, ":0") }, limit, answer, onLine)

        private companion object {
            val OPTION = listOf("--option", "extractor.generic.enabled=true")
            val PAUSE = Regex(""":3(?=[,}])""")
        }
    }

    companion object {
        @ClassRule @JvmField val temporary = TemporaryFolder()

        private const val PAGE = "http://garden.test/post.html"
        private const val POST = "nitter:http://garden.test/gardener/status/1"
        private val NOT_FOUND = MockResponse().setStatus("HTTP/1.1 404 Not Found")
        private val website = Website()
        private val server = MockWebServer().apply { dispatcher = website }
        private lateinit var plainGalleryDl: GalleryDl
        private lateinit var galleryDl: GalleryDl
        private lateinit var proxy: String

        @BeforeClass
        @JvmStatic
        fun prepare() {
            val packages = System.getenv("GALLERY_DL_PACKAGES")?.let(::File)
            val isThere = packages != null && File(packages, "gallery_dl/__main__.py").exists()
            // On GitHub nobody would notice that the tests are skipped.
            if (System.getenv("CI") != null) assertTrue("gallery-dl is missing", isThere)
            assumeTrue("gallery-dl is missing", isThere)

            val native = temporary.newFolder("native")
            val python = File(native, "libpython.so")
            // These are for the Python in the app, and would only confuse another one.
            python.writeText(
                "#!/bin/sh\nunset PYTHONHOME LD_LIBRARY_PATH SSL_CERT_FILE\nexec python3 \"$@\"\n",
            )
            python.setExecutable(true)
            val installed = InstalledGalleryDl(temporary.newFolder("gallery-dl"))
            runBlocking {
                installed.replace(listOf(InstalledPackage("gallery-dl", "1.32.23", ""))) { target ->
                    for (file in packages!!.listFiles().orEmpty()) {
                        Files.createSymbolicLink(File(target, file.name).toPath(), file.toPath())
                    }
                }
            }
            val runtime =
                PythonRuntime(
                    nativeLibraries = native,
                    packages = temporary.newFolder("packages"),
                    ytDlp = File(System.getProperty("ytDlp")!!),
                    temporary = temporary.newFolder("tmp"),
                )
            val setup = EngineSetup {}
            plainGalleryDl =
                PythonGalleryDl(realProcesses(), runtime, installed, YtDlpGate(), setup)
            galleryDl = ForAnyWebsite(plainGalleryDl)
            server.start(InetAddress.getByName("127.0.0.1"), 0)
            proxy = "http://127.0.0.1:${server.port}"
        }

        @AfterClass
        @JvmStatic
        fun stop() {
            if (::proxy.isInitialized) server.shutdown()
        }
    }
}
