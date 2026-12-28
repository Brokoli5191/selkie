package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import java.io.File
import java.net.InetAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.time.Duration.Companion.seconds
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
 * Downloads a video of eight seconds with the yt-dlp that comes with the app, from a server that
 * does not always answer. Mostly it has one fragment for each second. Skipped on computers without
 * Python 3 or ffmpeg.
 */
class RealFragmentsTest {
    @get:Rule val temporary = TemporaryFolder()

    private val server = MockWebServer()
    private val requests = CopyOnWriteArrayList<String>()

    /** The connection breaks when somebody asks for the fragments with these numbers. */
    @Volatile private var unreachable = emptySet<Int>()

    /** What the server answers instead of these. */
    @Volatile private var refused = emptyMap<Int, Int>()

    /** The connection breaks behind this many bytes of the video in one piece. */
    @Volatile private var end = Int.MAX_VALUE

    /** Between two attempts of yt-dlp. In the app, that would take a minute and a half. */
    private var pause = "0"

    private var program = YT_DLP
    private var options = emptyList<String>()

    private val library by lazy {
        FakeMediaLibrary(File(temporary.root, "staging"), File(temporary.root, "saved"))
    }
    private val updates = RecordedUpdates()
    private val connections = FakeConnections(ConnectionSettings(concurrentFragments = 8))
    private val arguments = YtDlpArguments("") { false }
    private val retries = LookupRetries({ true })
    private val processes = realProcesses()
    private val ytDlp = FakeYtDlp { arguments, onLine ->
        val command = program + options + arguments.map { it.replace("linear=1:5", pause) }
        processes.run(command, WITHOUT_PROXY, onLine = onLine)
    }
    private val lookup by lazy {
        MediaLookup(ytDlp, arguments, connections, retries, File(temporary.root, "lookups"))
    }

    @Before
    fun start() {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val name = request.requestUrl!!.pathSegments.last()
                    requests += name
                    return answer(name, request.getHeader("Range"))
                }
            }
        server.start(InetAddress.getByName("127.0.0.1"), 0)
    }

    @After fun stop() = server.shutdown()

    private fun answer(name: String, range: String?): MockResponse {
        val number = NUMBER.find(name)?.value?.toInt()
        refused[number]?.let {
            return MockResponse().setResponseCode(it)
        }
        val gone = MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
        if (number in unreachable) return gone
        // By then all fragments are there that can be reached.
        if (name == KEY) return MockResponse().setBody(KEY).setHeadersDelay(1, TimeUnit.SECONDS)
        val content = File(videos.root, name).readBytes()
        val response = MockResponse().addHeader("Accept-Ranges", "bytes")
        if (name != WHOLE) return response.setBody(Buffer().write(content))

        val begin = range?.removePrefix("bytes=")?.substringBefore('-')?.toInt() ?: 0
        if (begin >= end) return gone
        val part = content.copyOfRange(begin, minOf(end, content.size))
        if (range != null) {
            val place = "bytes $begin-${content.lastIndex}/${content.size}"
            response.setResponseCode(206).addHeader("Content-Range", place)
        }
        return response
            .addHeader("Content-Type", "video/mp4")
            .setBody(Buffer().write(part))
            .setHeader("Content-Length", content.size - begin)
            .setSocketPolicy(SocketPolicy.DISCONNECT_AT_END)
    }

    private fun url(name: String) = "http://127.0.0.1:${server.port}/$name"

    private fun runner() =
        MediaRunner(
            ytDlp,
            arguments,
            connections,
            retries,
            PartDownloader(
                FakeGalleryDl { end(64) },
                GalleryDlArguments("ffmpeg", File("/cache")),
                connections,
                isOnline = { true },
            ),
            library,
            TaskLogs(File(temporary.root, "logs")),
            lookup::find,
            { _, _, _, _ -> },
        )

    private fun download(name: String = LIST, clip: VideoClip? = null): TaskRunner.Result {
        val job = Task.Job.Media(DownloadPreferences(clips = listOfNotNull(clip)))
        val task = Task(url(name), job, info = updates.found.lastOrNull() ?: MediaInfo(), id = "1")
        return runBlocking { withTimeout(60.seconds) { runner().run(task, updates) } }
    }

    /** What the sheet does before the download, so yt-dlp already has an answer. */
    private fun lookUp() {
        val result = runBlocking { lookup.lookUp(url(LIST), DownloadPreferences()) }
        assertTrue("$result", result is MediaLookup.Result.Media)
    }

    /** The category of the error. Nothing may be left that the next attempt takes for a video. */
    private fun TaskRunner.Result.error(): ErrorCategory {
        assertTrue("$this", this is TaskRunner.Result.Failed)
        val finished = library.staging("1", hidden = false).media.list().orEmpty().toList()
        assertEquals(emptyList<String>(), finished)
        return (this as TaskRunner.Result.Failed).error.category
    }

    private fun TaskRunner.Result.file(): File {
        assertTrue("$this", this is TaskRunner.Result.Completed)
        return File((this as TaskRunner.Result.Completed).files.single())
    }

    private fun TaskRunner.Result.seconds(): Double =
        probe(file(), "format=duration").single().toDouble()

    /** Ten for each second. A gap in the middle does not make a video any shorter. */
    private fun TaskRunner.Result.pictures(): Int =
        probe(file(), "stream=nb_read_packets", "-count_packets").first().toInt()

    @Test
    fun `a video goes on where the connection has broken`() {
        lookUp()
        unreachable = setOf(5, 6, 7)

        assertEquals(ErrorCategory.Network, download().error())

        unreachable = emptySet()
        requests.clear()
        assertEquals(8.0, download().seconds(), 0.3)
        assertEquals("only what was missing", listOf(5, 6, 7), fragments())
    }

    @Test
    fun `the same goes for a video that nobody has looked at before`() {
        unreachable = setOf(5, 6, 7)

        assertEquals(ErrorCategory.Network, download().error())

        unreachable = emptySet()
        assertEquals(8.0, download().seconds(), 0.3)
    }

    @Test
    fun `yt-dlp does not go on with the gaps of aria2c`() {
        end = 20_000
        assertEquals(ErrorCategory.Network, download(WHOLE).error())
        // aria2c loads many places at once, so there is something at the end already.
        val file = part(".part")
        file.writeBytes(ByteArray(File(videos.root, WHOLE).length().toInt() - 1_000))
        File(file.path + ".aria2").writeText("what is missing")

        end = Int.MAX_VALUE
        assertEquals(80, download(WHOLE).pictures())
    }

    /** The unfinished file of the video or its count. */
    private fun part(ending: String) =
        library.staging("1", hidden = false).parts.listFiles()!!.single {
            it.name.endsWith(ending)
        }

    @Test
    fun `yt-dlp counts only what is in the video`() {
        // The only encryption that yt-dlp can do on every computer.
        options = listOf("--extractor-args", "generic:hls_key=${url(KEY)}")
        unreachable = setOf(1)

        assertEquals(ErrorCategory.Network, download(ENCRYPTED).error())

        unreachable = emptySet()
        requests.clear()
        assertEquals(80, download(ENCRYPTED).pictures())
        assertEquals("only what was missing", listOf(1), fragments())
    }

    @Test
    fun `a video does not have twice what was not counted any more`() {
        unreachable = setOf(5)
        assertEquals(ErrorCategory.Network, download().error())
        part(".part").appendBytes(File(videos.root, "clip5.ts").readBytes())

        unreachable = emptySet()
        assertEquals(80, download().pictures())
    }

    @Test
    fun `a video without a count begins anew`() {
        unreachable = setOf(5)
        assertEquals(ErrorCategory.Network, download().error())
        part(".ytdl").writeText("")

        unreachable = emptySet()
        assertEquals(80, download().pictures())
    }

    // An update can bring one at any time.
    @Test
    fun `so does a video if yt-dlp counts in a new way`() {
        program = startYtDlp(newYtDlp())
        unreachable = setOf(5)
        assertEquals(ErrorCategory.Network, download().error())

        unreachable = emptySet()
        requests.clear()
        assertEquals(80, download().pictures())
        assertEquals((0..5).toList(), fragments())
    }

    /** The yt-dlp that comes with the app, but somebody has worked on its count. */
    private fun newYtDlp(): File {
        val file = temporary.newFile("yt-dlp")
        val function = "    def _append_fragment(self, ctx, frag_content):\n"
        ZipFile(System.getProperty("ytDlp")!!).use { old ->
            ZipOutputStream(file.outputStream()).use { new ->
                for (entry in old.entries()) {
                    var content = old.getInputStream(entry).readBytes()
                    if (entry.name == "yt_dlp/downloader/fragment.py") {
                        val text = content.decodeToString()
                        assertTrue(function in text)
                        content = text.replace(function, "$function        # New\n").toByteArray()
                    }
                    new.putNextEntry(ZipEntry(entry.name))
                    new.write(content)
                }
            }
        }
        return file
    }

    /** The numbers of the fragments that somebody has asked for. */
    private fun fragments() =
        requests.mapNotNull { NUMBER.find(it)?.value?.toInt() }.distinct().sorted()

    // ffmpeg gets nothing out of the middle of such a list.
    @Test
    fun `a clip can come from a list of MP4 files`() {
        val clip = VideoClip(3, 6)

        assertEquals(30, download(MP4, clip).pictures())
        assertEquals((3..5).toList(), fragments())
    }

    @Test
    fun `picture and sound of a clip can have a list each`() {
        val saved = download(BOTH, VideoClip(3, 6)).file()

        assertEquals(listOf("video", "audio"), probe(saved, "stream=codec_type"))
        for (length in probe(saved, "stream=duration")) assertEquals(3.0, length.toDouble(), 0.05)
    }

    @Test
    fun `the fragments of a clip go on where the connection has broken`() {
        val clip = VideoClip(2, 7)
        unreachable = setOf(5, 6)

        assertEquals(ErrorCategory.Network, download(MP4, clip).error())

        unreachable = emptySet()
        requests.clear()
        assertEquals(50, download(MP4, clip).pictures())
        assertEquals("only what was missing", listOf(5, 6), fragments())
    }

    @Test
    fun `a clip from a list of MP4 files may lack a piece as well`() {
        val clip = VideoClip(1, 7)
        refused = mapOf(5 to 404)

        assertEquals(50, download(MP4, clip).pictures())
    }

    @Test
    fun `a video may lack what its website does not have`() {
        lookUp()

        for (missing in listOf(7, 3)) {
            refused = mapOf(missing to 404)
            assertEquals("without $missing", 70, download().pictures())
        }
    }

    // The links have become too old, for example.
    @Test
    fun `a video that ends in the middle is none`() {
        refused = (4..7).associateWith { 403 }

        assertEquals(ErrorCategory.Unknown, download().error())

        refused = emptyMap()
        assertEquals(8.0, download().seconds(), 0.3)
    }

    @Test
    fun `nobody waits long for what a website does not have`() {
        pause = "0.3"
        refused = mapOf(7 to 404)

        assertEquals(70, download().pictures())

        // Three times until the first attempt ends, and six times in the second one. It can take a
        // moment to stop yt-dlp.
        val count = requests.count { it == "clip7.ts" }
        assertTrue("$count", count in 9..11)
    }

    @Test
    fun `a clip may lack one piece that its website does not have`() {
        val clip = VideoClip(1, 7)
        val all = download(clip = clip).pictures()

        refused = mapOf(5 to 404)
        assertEquals(all - 10, download(clip = clip).pictures())

        refused = (4..7).associateWith { 403 }
        assertEquals(ErrorCategory.Unknown, download(clip = clip).error())
    }

    @Test
    fun `a clip is not cut off either`() {
        val clip = VideoClip(1, 7)
        unreachable = setOf(5, 6, 7)

        assertEquals(ErrorCategory.Network, download(clip = clip).error())

        unreachable = emptySet()
        assertEquals(6.0, download(clip = clip).seconds(), 0.6)
    }

    @Test
    fun `a clip from a video in one piece is not cut off`() {
        val clip = VideoClip(1, 7)
        end = File(videos.root, WHOLE).length().toInt() / 2

        assertEquals(ErrorCategory.Network, download(WHOLE, clip).error())

        end = Int.MAX_VALUE
        assertEquals(6.0, download(WHOLE, clip).seconds(), 0.6)
    }

    private companion object {
        @ClassRule @JvmField val videos = TemporaryFolder()

        const val LIST = "clip.m3u8"
        const val WHOLE = "whole.mp4"

        /** The same video as in the list, but smaller. */
        const val ENCRYPTED = "encrypted.m3u8"

        /** The same video in MP4 files, and one with its sound in a list of its own. */
        const val MP4 = "pieces.m3u8"
        const val SOUND = "sound.m3u8"
        const val BOTH = "both.m3u8"
        const val KEY = "sixteen-letters!"

        /** In front of the ending, `clip3.ts` for example. */
        val NUMBER = Regex("""\d+(?=\.(ts|m4s)$)""")

        @BeforeClass
        @JvmStatic
        fun prepare() {
            need("Python 3", YT_DLP + "--version")
            need("ffmpeg", FFMPEG + "-version")
            val picture =
                listOf("-f", "lavfi", "-i", "testsrc=d=8:r=10:s=320x180") +
                    listOf("-c:v", "mpeg2video", "-g", "10")
            val list = listOf("-f", "hls", "-hls_time", "1", "-hls_list_size", "0")
            start(FFMPEG + picture + list + File(videos.root, LIST).path)
            val key = File(videos.root, KEY).apply { writeText(KEY) }
            val keyInfo = File(videos.root, "key.txt").apply { writeText("$KEY\n$key\n") }
            val small = listOf("-s", "64x36", "-hls_key_info_file", keyInfo.path)
            start(FFMPEG + picture + small + list + File(videos.root, ENCRYPTED).path)
            prepareMp4(picture, list)
            // With the index first, so that it does not need the end of the file.
            start(FFMPEG + picture + listOf("-movflags", "+faststart", "${videos.root}/$WHOLE"))
        }

        private fun prepareMp4(picture: List<String>, list: List<String>) {
            val sound = listOf("-f", "lavfi", "-i", "sine=440:d=8", "-c:a", "aac")
            for ((name, source) in mapOf(MP4 to picture, SOUND to sound)) {
                val begin = "${name.substringBefore('.')}-begin.mp4"
                val files = listOf("-hls_segment_type", "fmp4", "-hls_fmp4_init_filename", begin)
                start(FFMPEG + source + list + files + File(videos.root, name).path)
            }
            File(videos.root, BOTH)
                .writeText(
                    """
                    #EXTM3U
                    #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",NAME="a",DEFAULT=YES,URI="$SOUND"
                    #EXT-X-STREAM-INF:BANDWIDTH=300000,CODECS="avc1,mp4a",AUDIO="a"
                    $MP4
                    """
                        .trimIndent(),
                )
        }
    }
}
