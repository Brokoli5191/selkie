package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.media.MediaType
import java.io.File
import java.net.InetAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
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
 * What a task still saves if the yt-dlp that comes with the app fails at something around the
 * download. Skipped on computers without Python 3, its package mutagen or ffmpeg.
 */
class RealMediaRunnerTest {
    @get:Rule val temporary = TemporaryFolder()

    private val requests = CopyOnWriteArrayList<String>()
    private val server = MockWebServer()
    private val logs by lazy { TaskLogs(File(temporary.root, "logs")) }

    @Before
    fun start() {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val name = request.requestUrl!!.pathSegments.last()
                    requests += name
                    val file = File(files.root, name)
                    return if (file.exists())
                        MockResponse().setBody(Buffer().write(file.readBytes()))
                    else MockResponse().setResponseCode(404)
                }
            }
        server.start(InetAddress.getByName("127.0.0.1"), 0)
    }

    @After fun stop() = server.shutdown()

    private fun url(name: String) = "http://127.0.0.1:${server.port}/$name"

    /** What an earlier lookup has found. */
    private fun known(
        file: String,
        cover: String = "cover.jpg",
        subtitles: List<String> = emptyList(),
    ): File {
        val video = if (file.endsWith(".mp4")) "avc1" else "none"
        val texts = subtitles.joinToString {
            val language = it.substringBefore('.')
            """"$language":[{"ext":"${it.substringAfter('.')}","url":"${url(it)}"}]"""
        }
        return temporary.newFile().apply {
            writeText(
                """
                {"id":"abc","title":"Clip","extractor":"odd","extractor_key":"Odd","duration":2,
                "webpage_url":"${url("page")}","original_url":"${url("page")}",
                "thumbnails":[{"id":"0","url":"${url(cover)}"}],"subtitles":{$texts},
                "chapters":[{"start_time":0,"end_time":1,"title":"One"},
                            {"start_time":1,"end_time":2,"title":"Two"}],
                "formats":[{"format_id":"1","url":"${url(file)}","protocol":"http",
                "ext":"${file.substringAfter('.')}","vcodec":"$video","acodec":"mp4a.40.2"}]}
                """
                    .trimIndent(),
            )
        }
    }

    /** What yt-dlp says about a [page] if somebody looks at it first. */
    private fun lookUp(page: String): File {
        val arguments =
            YtDlpArguments("") { false }
                .lookUp(url(page), DownloadPreferences(), ConnectionSettings(), false)
        val answer = runBlocking { realProcesses().run(YT_DLP + arguments, ENVIRONMENT) }
        return temporary.newFile().apply { writeText(answer.stdout) }
    }

    /** Returns what is in the folder of the user in the end. */
    private fun save(
        known: File?,
        preferences: DownloadPreferences = DownloadPreferences(),
        page: String = "page",
        item: PlaylistItem? = null,
    ): List<File> {
        val result = run(known, preferences, page, item)
        assertTrue("$result", result is TaskRunner.Result.Completed)
        val files = (result as TaskRunner.Result.Completed).files.map(::File)
        return files.flatMap { it.walk().filter(File::isFile).sorted() }
    }

    private fun run(
        known: File?,
        preferences: DownloadPreferences,
        page: String,
        item: PlaylistItem?,
    ): TaskRunner.Result {
        val connections = FakeConnections()
        val library = FakeMediaLibrary(temporary.newFolder(), temporary.newFolder())
        val runner =
            MediaRunner(
                FakeYtDlp { arguments, onLine ->
                    realProcesses().run(YT_DLP + arguments, ENVIRONMENT, onLine = onLine)
                },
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
                { _, _, _ -> known },
                { _, _, _, _ -> },
            )
        val task = Task(url(page), Task.Job.Media(preferences, item), id = "1")
        return runBlocking { withTimeout(60.seconds) { runner.run(task, RecordedUpdates()) } }
    }

    /** An MP4 has the names of the chapters in a stream as well. */
    private fun codecs(file: File): List<String> = probe(file, "stream=codec_name") - "bin_data"

    private val asMp3 =
        DownloadPreferences(type = MediaType.Audio, audioConversion = AudioConversion.Mp3)

    // ffmpeg believes a name, and many websites have a JPEG that they call a PNG.
    @Test
    fun `a song keeps a cover that is not what it is called`() {
        for (preferences in listOf(asMp3, asMp3.copy(audioConversion = AudioConversion.None))) {
            val song = save(known("sound.m4a", cover = "jpeg.png"), preferences).single()

            assertEquals(song.name, listOf("mjpeg"), codecs(song) - "mp3" - "aac")
        }
    }

    @Test
    fun `a song is saved without a cover that is no picture`() {
        for (preferences in listOf(asMp3, asMp3.copy(audioConversion = AudioConversion.None))) {
            val song = save(known("sound.m4a", cover = "page.jpg"), preferences).single()

            assertEquals(song.name, 1, codecs(song).size)
            assertEquals("Clip", probe(song, "format_tags=title").single())
        }
    }

    @Test
    fun `a video is saved without a cover that is no picture`() {
        val video =
            save(
                known("video.mp4", cover = "page.jpg"),
                DownloadPreferences(embedThumbnail = true),
            )

        assertEquals(listOf("mpeg4", "aac"), codecs(video.single()))
        assertEquals("It is there already", 1, requests.count { it == "video.mp4" })
    }

    private fun saveWith(subtitles: SubtitlePreferences, vararg files: String): List<String> {
        requests.clear()
        val known = known("video.mp4", subtitles = files.asList())
        saved = save(known, DownloadPreferences(subtitles = subtitles))
        return saved.map(File::getName).sorted().map { it.removePrefix("Clip [abc].") }
    }

    private var saved = emptyList<File>()

    private fun languages() =
        probe(
            saved.single { it.name.endsWith(".mp4") },
            "stream_tags=language",
            "-select_streams",
            "s",
        )

    @Test
    fun `a video is saved although nobody can convert its subtitles`() {
        val all = SubtitlePreferences(languages = "all", conversion = SubtitleConversion.Vtt)

        assertEquals(listOf("en.vtt", "fr.srt", "mp4"), saveWith(all, "en.vtt", "fr.srt"))

        assertEquals("It is there already", 1, requests.count { it == "video.mp4" })
    }

    @Test
    fun `a video is saved next to subtitles that cannot be put into it`() {
        val all = SubtitlePreferences(languages = "all", embed = true)

        assertEquals(listOf("fr.srt", "mp4"), saveWith(all, "fr.srt"))

        assertEquals("It is there already", 1, requests.count { it == "video.mp4" })
    }

    // BiliBili has what people write into a video in an XML file, and TV stations have TTML.
    @Test
    fun `subtitles that ffmpeg cannot read do not keep the others out of the video`() {
        val all = SubtitlePreferences(languages = "all", embed = true)
        val asSrt = SubtitlePreferences("all", conversion = SubtitleConversion.Srt)

        assertEquals(
            listOf("de.ttml", "mp4", "zh.xml"),
            saveWith(all, "de.ttml", "en.vtt", "zh.xml"),
        )
        assertEquals(listOf("eng"), languages())
        assertEquals(listOf("en.srt", "mp4", "zh.xml"), saveWith(asSrt, "en.vtt", "zh.xml"))
    }

    // yt-dlp forgets to move them out of the folder for unfinished files.
    @Test
    fun `the subtitles of a TV station can be converted`() {
        for (conversion in listOf(SubtitleConversion.Srt, SubtitleConversion.Vtt)) {
            val german = SubtitlePreferences("de", conversion = conversion)

            assertEquals(listOf("de.${conversion.format}", "mp4"), saveWith(german, "de.ttml"))

            assertTrue("Servus" in saved.single { !it.name.endsWith(".mp4") }.readText())
        }
    }

    // For ffmpeg, an .m4a file is one for the iPod, and that has no place for this sound.
    @Test
    fun `Dolby sound is saved with its tags and its cover`() {
        val known = known("dolby.m4a", cover = "cover.jpg")

        val song = save(known, DownloadPreferences(type = MediaType.Audio)).single()

        assertEquals("Clip [abc].m4a", song.name)
        assertEquals(listOf("eac3", "mjpeg"), codecs(song))
        assertEquals("Clip", probe(song, "format_tags=title").single())
        assertEquals("It is there already", 1, requests.count { it == "dolby.m4a" })
    }

    @Test
    fun `Dolby sound can be cut`() {
        val known = known("dolby.m4a", cover = "cover.jpg")
        val music = DownloadPreferences(type = MediaType.Audio)

        val chapters = save(known, music.copy(splitByChapter = true))
        val clip = save(known, music.copy(clips = listOf(VideoClip(0, 1))))

        assertEquals(
            listOf("01 - One.m4a", "02 - Two.m4a", "Clip.m4a"),
            chapters.map(File::getName),
        )
        for (file in chapters + clip) assertEquals(file.name, "eac3", codecs(file).first())
        val titles = chapters.map { probe(it, "format_tags=title").single() }
        assertEquals(listOf("One", "Two", "Clip"), titles)
    }

    // With an answer from before, yt-dlp ends in another way.
    @Test
    fun `the parts of a video are saved one by one if they do not fit together`() {
        val page = "show/video.mp4+silent.mp4"

        for (known in listOf(null, lookUp(page))) {
            requests.clear()
            val parts = save(known, page = page)

            assertEquals(listOf("Part 1 [1].mp4", "Part 2 [2].mp4"), parts.map(File::getName))
            assertEquals(listOf("mpeg4", "aac", "mpeg4"), parts.flatMap(::codecs))
            assertEquals("They are there already", listOf("video.mp4", "silent.mp4"), requests)
        }
    }

    @Test
    fun `the parts of a video become one if they fit together`() {
        val video = save(known = null, page = "show/video.mp4+video.mp4").single()

        assertEquals("Show [show].mp4", video.name)
        assertEquals(4.0, probe(video, "format=duration").single().toDouble(), 0.3)
    }

    // Each of them has a cover by then.
    @Test
    fun `the parts of a song become one as well`() {
        val music = DownloadPreferences(type = MediaType.Audio)

        for (parts in listOf("sound.m4a+sound.m4a", "video.mp4+video.mp4")) {
            val song = save(known = null, music, page = "show/$parts").single()

            assertEquals("Show [show].m4a", song.name)
            assertEquals(listOf("aac", "mjpeg"), codecs(song))
            assertEquals(4.0, probe(song, "format=duration").single().toDouble(), 0.3)
        }
    }

    // yt-dlp can embed a cover in an .opus file, but ffmpeg can not.
    @Test
    fun `the parts are saved one by one if ffmpeg cannot join them`() {
        val music = DownloadPreferences(type = MediaType.Audio)

        val songs = save(known = null, music, page = "show/sound.opus+sound.opus")

        assertEquals(listOf("Part 1 [1].opus", "Part 2 [2].opus"), songs.map(File::getName))
        assertEquals(listOf("opus", "mjpeg", "opus", "mjpeg"), songs.flatMap(::codecs))
    }

    @Test
    fun `one part of a video has its own name`() {
        val part = PlaylistItem("Show", index = 2, isPicked = true)

        val video = save(known = null, page = "show/video.mp4+silent.mp4", item = part).single()

        assertEquals("Part 2 [2].mp4", video.name)
    }

    @Test
    fun `somebody has to choose from the videos on a page that yt-dlp does not know`() {
        val result = run(known = null, DownloadPreferences(), page = "news.html", item = null)

        assertEquals(
            ErrorCategory.Playlist,
            (result as? TaskRunner.Result.Failed)?.error?.category,
        )

        val second = PlaylistItem("News", index = 2, isPicked = true)
        val video = save(known = null, page = "news.html", item = second).single()
        assertEquals("News (2) [news-2].mp4", video.name)
    }

    private companion object {
        /** A website that hands out one video in several files, as BiliBili and SOOP do. */
        const val SHOW =
            """
from yt_dlp.extractor.common import InfoExtractor

class SelkieShowIE(InfoExtractor):
    _VALID_URL = r'(?P<server>http://127\.0\.0\.1:\d+)/show/(?P<id>.+)'

    def _real_extract(self, url):
        server, files = self._match_valid_url(url).group('server', 'id')
        parts = [{
            'id': str(number),
            'title': f'Part {number}',
            'url': f'{server}/{file}',
            'thumbnail': f'{server}/cover.jpg',
        } for number, file in enumerate(files.split('+'), 1)]
        return self.playlist_result(parts, 'show', 'Show', multi_video=True)
"""

        @ClassRule @JvmField val files = TemporaryFolder()

        /** yt-dlp finds the [SHOW] in there. */
        val ENVIRONMENT by lazy { WITHOUT_PROXY + ("PYTHONPATH" to files.root.path) }

        @BeforeClass
        @JvmStatic
        fun prepare() {
            need("Python 3", YT_DLP + "--version")
            need("The Python package mutagen", listOf("python3", "-c", "import mutagen"))
            need("ffmpeg", FFMPEG + "-version")

            val picture = listOf("-f", "lavfi", "-i", "testsrc=d=2:r=10:s=320x180")
            val sound = listOf("-f", "lavfi", "-i", "sine=d=2")
            generate("video.mp4", picture + sound + listOf("-c:v", "mpeg4"))
            generate("silent.mp4", picture + listOf("-c:v", "mpeg4"))
            generate("sound.m4a", sound)
            generate("sound.opus", sound)
            generate("dolby.m4a", sound + listOf("-c:a", "eac3", "-f", "mp4"))
            generate("cover.jpg", picture + listOf("-frames:v", "1"))
            File(files.root, "cover.jpg").copyTo(File(files.root, "jpeg.png"))
            File(files.root, "page.jpg").writeText("<html><body>Not found</body></html>")
            File(files.root, "en.vtt").writeText("WEBVTT\n\n00:00.000 --> 00:01.000\nHello\n")
            File(files.root, "fr.srt").writeText("<html><body>Not found</body></html>")
            File(files.root, "zh.xml").writeText("""<i><d p="1,1,25,0">Hello</d></i>""")
            File(files.root, "de.ttml")
                .writeText(
                    """<tt xmlns="http://www.w3.org/ns/ttml"><body><div>""" +
                        """<p begin="00:00:00.000" end="00:00:01.000">Servus</p>""" +
                        "</div></body></tt>",
                )
            File(files.root, "news.html")
                .writeText(
                    "<html><head><title>News</title></head><body>" +
                        """<video src="video.mp4"></video><video src="silent.mp4"></video>""" +
                        "</body></html>",
                )
            val plugins = File(files.root, "yt_dlp_plugins/extractor").apply { mkdirs() }
            File(plugins, "show.py").writeText(SHOW)
        }

        private fun generate(name: String, options: List<String>) {
            start(FFMPEG + options + File(files.root, name).path)
        }
    }
}
