package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.YtDlp
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.YtDlpErrors
import app.brokoli5191.selkie.gallery.PhotoSites
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.Staging
import java.io.File
import java.net.InetAddress
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.AfterClass
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.ClassRule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Hands the arguments to the yt-dlp that comes with the app and looks at the files. Skipped on
 * computers without Python 3, its package mutagen or ffmpeg.
 */
class RealYtDlpTest {
    private val arguments = YtDlpArguments("/etc/cert.pem") { false }
    private val forPhonesWithAv1 = YtDlpArguments("/etc/cert.pem") { true }
    private val runner = realProcesses()
    private lateinit var folder: File
    private lateinit var staging: Staging

    @Before
    fun setUp() {
        folder = temporary.newFolder()
        // yt-dlp takes some of the paths for templates.
        staging = newStaging("100% (%(id)s)")
        server.reset()
    }

    private fun newStaging(name: String) = Staging(File(folder, name)).apply { create() }

    // Plain downloads

    @Test
    fun `a video arrives under its name and nothing else is left`() {
        val result = download(url("small.mp4"))

        assertEquals(listOf("small [small].mp4"), result.media)
        assertEquals(emptyList<String>(), staging.parts.names())
        assertEquals(emptyList<String>(), staging.images.names())
        assertEquals(setOf("video", "audio"), streams("small [small].mp4", "codec_type").toSet())
    }

    @Test
    fun `the video is described before it is downloaded`() {
        val info = download(url("small.mp4")).announced.single().whole

        assertEquals("small", info.title)
        assertEquals("Generic", info.extractor)
        assertEquals(url("small.mp4"), info.webpageUrl)
        assertFalse(info.isAudioOnly)
    }

    @Test
    fun `the progress of two streams never goes back`() {
        val result = download(known = dubbedVideo())

        val fractions =
            result.progress.filter { it.stage == Progress.Stage.Downloading }.map { it.fraction!! }
        assertEquals(fractions.sorted(), fractions)
        assertEquals(1f, fractions.last(), 0.001f)
        assertEquals(Progress.Stage.Processing, result.progress.last().stage)
    }

    @Test
    fun `a stopped download goes on where it was`() = runBlocking {
        server.isSlow = true
        val isUnderWay = CompletableDeferred<Unit>()
        val command = command(url("small.mp4"))
        val job =
            launch(Dispatchers.IO) {
                runner.run(YT_DLP + command, environment) {
                    val line = ProgressParser.parse(it) as? ProgressLine.Transfer
                    if ((line?.fraction ?: 0f) > 0.1f) isUnderWay.complete(Unit)
                    true
                }
            }
        withTimeout(20.seconds) { isUnderWay.await() }

        job.cancelAndJoin()

        val part = staging.parts.walk().single(File::isFile).length()
        assertTrue(part in 1 until server.sizeOf("small.mp4"))
        server.reset()
        assertEquals(listOf("small [small].mp4"), download(url("small.mp4")).media)
        assertTrue(server.requests.any { it.getHeader("Range") == "bytes=$part-" })
        assertEquals(6.0, duration("small [small].mp4"), 0.3)
    }

    /** What [FAKE_ARIA2C] gets if somebody calls it. */
    private val receivedByAria2c by lazy { File(folder, "bin/arguments.txt") }

    private fun downloadWithAria2c(
        url: String,
        maxRate: Int? = null,
        known: File? = null,
        preferences: DownloadPreferences = DownloadPreferences(),
    ): Result {
        val programs = receivedByAria2c.parentFile!!.apply { mkdirs() }
        val aria2c = File(programs, "libaria2c.so")
        aria2c.writeText(FAKE_ARIA2C)
        aria2c.setExecutable(true)
        return download(
            url,
            preferences,
            connection = ConnectionSettings(useAria2c = true, maxRate = maxRate),
            known = known,
            environment = mapOf("PATH" to "${programs.path}:${System.getenv("PATH")}"),
        )
    }

    @Test
    fun `aria2c gets the certificates and its progress is understood`() {
        val result = downloadWithAria2c(url("small.mp4"), maxRate = 700)

        assertEquals(listOf("small [small].mp4"), result.media)
        val received = receivedByAria2c.readLines()
        assertTrue("--ca-certificate=/etc/cert.pem" in received)
        // A summary would be several lines every second, and the log has room for 2000.
        assertTrue("--summary-interval=0" in received)
        assertTrue(received.any { it == "--max-overall-download-limit=700000" || it == "700000" })
        assertTrue(result.progress.any { it.fraction == 0.4f && it.secondsLeft == 1 })
    }

    // If the connection breaks, it would begin anew in the same file, without a word.
    @Test
    fun `aria2c gets nothing that goes on for ever`() {
        val stream = info(video("1", 360, "mp4v"), extra = """"is_live":true,""")
        assertEquals(1, downloadWithAria2c(url("page"), known = stream).media.size)
        assertFalse("The website calls it live", receivedByAria2c.exists())

        staging = newStaging("radio")
        server.hidesSizes = true
        assertEquals(1, downloadWithAria2c(url("small.mp4")).media.size)
        assertFalse("Only the server knows it", receivedByAria2c.exists())
    }

    // Too many requests in a row are refused.
    @Test
    fun `nobody asks for the size of subtitles before aria2c gets them`() {
        val result =
            downloadWithAria2c(
                url("page"),
                known = info(video("1", 360, "mp4v")),
                preferences = DownloadPreferences(subtitles = SubtitlePreferences("en")),
            )

        assertTrue("${result.media}", result.media.any { it.endsWith(".mp4") })
        assertEquals(1, server.requests.count { it.file() == "/en.vtt" })
    }

    @Test
    fun `the archive remembers a video and skips it the next time`() {
        val connection = ConnectionSettings(archive = File(folder, "archive.txt"))
        download(url("small.mp4"), connection = connection)
        staging = newStaging("second")

        val again = download(url("small.mp4"), connection = connection)

        assertEquals(emptyList<String>(), again.media)
        assertTrue("has already been recorded in the archive" in again.output.stdout)
    }

    // Formats

    @Test
    fun `the original audio wins over a dubbed one with a better codec`() {
        val result = download(known = dubbedVideo())

        assertEquals(listOf("248", "140-0"), result.formats)
        assertEquals(listOf("vp9", "aac"), streams(result.media.single(), "codec_name"))
    }

    @Test
    fun `the better codec wins if the language does not matter`() {
        val result =
            download(
                known = dubbedVideo(),
                preferences = DownloadPreferences(preferOriginalAudio = false),
            )

        assertEquals(listOf("248", "251-1"), result.formats)
        assertEquals(listOf("vp9", "opus"), streams(result.media.single(), "codec_name"))
    }

    // Only streams with sound have a language, and YouTube still has small ones with both.
    @Test
    fun `the original audio does not cost the resolution`() {
        val result = download(known = dubbedVideo(SMALL_WITH_SOUND))

        assertEquals(listOf("248", "140-0"), result.formats)
    }

    // YouTube has AV1 only up to 480p for many older videos.
    @Test
    fun `the better codec does not cost the resolution`() {
        val known =
            info(
                video("397", 480, "av01.0.04M.08", file = "small.mp4"),
                video("137", 1080, "avc1.640028"),
                video("248", 1080, "vp9", file = "large.webm"),
                audio("140", "en", 10, "mp4a.40.2", "en.m4a"),
            )

        val result = download(known = known, arguments = forPhonesWithAv1)

        assertEquals(listOf("248", "140"), result.formats)
    }

    // YouTube often has nothing in one piece but a small video, and the large ones as lists.
    @Test
    fun `what plays everywhere does not have to be in one piece`() {
        val large =
            SMALL_WITH_SOUND.replace("\"18\"", "\"96\"")
                .replace("\"height\":360", "\"height\":1080")
                .replace("\"https\"", "\"m3u8_native\"")
                .replace("small.mp4", "large.m3u8")

        val result =
            download(
                known = info(SMALL_WITH_SOUND, large, video("248", 1080, "vp9", "large.webm")),
                preferences = DownloadPreferences(videoFormat = VideoFormat.Compatible),
            )

        assertEquals(listOf("96"), result.formats)
    }

    // Most websites say nothing about the language.
    @Test
    fun `without a language yt-dlp takes what it always takes`() {
        val known =
            info(
                video("small", 360, "avc1", file = "small.mp4"),
                video("large", 1080, "avc1.640028"),
                audio("high", "", -1, "mp4a.40.2", "en.m4a").withoutLanguage(),
                audio("low", "", -1, "mp4a.40.2", "en.m4a")
                    .withoutLanguage()
                    .replace("\"quality\":3", "\"quality\":1"),
            )

        val result = download(known = known)

        assertEquals(listOf("large", "high"), result.formats)
    }

    @Test
    fun `a website that only has complete files gives the best of them`() {
        val large =
            SMALL_WITH_SOUND.replace("\"18\"", "\"22\"").replace("\"height\":360", "\"height\":720")

        val result = download(known = info(SMALL_WITH_SOUND, large))

        assertEquals(listOf("22"), result.formats)
    }

    @Test
    fun `music is in the original language without any preset`() {
        val result =
            download(
                known = dubbedVideo(),
                preferences = DownloadPreferences(type = MediaType.Audio),
            )

        assertEquals(listOf("140-0"), result.formats)
    }

    @Test
    fun `a video keeps all audio tracks that were picked`() {
        val result =
            download(
                known = dubbedVideo(),
                preferences =
                    DownloadPreferences(formatId = "137+140-0+251-1", keepAllAudioTracks = true),
            )

        assertEquals(
            listOf("video", "audio", "audio"),
            streams(result.media.single(), "codec_type"),
        )
        assertEquals(listOf("137", "140-0", "251-1"), result.formats)
    }

    // YouTube has the same sound in many languages, and yt-dlp only numbers them.
    @Test
    fun `a sound that was picked stays in its language although it has another number now`() {
        val picture = video("137", 1080, "avc1.640028")
        fun sounds(language: String, number: Int) =
            listOf("250" to 64.7, "251" to 128.5).map { (id, bitrate) ->
                audio("$id-$number", language, -1, "opus", "de.webm", bitrate)
            }
        val seen = listOf(picture) + sounds("de", 0) + sounds("en", 1)
        val japanese = listOf(picture) + sounds("ja", 0)

        val result = pickAndWait(listOf("137", "250-0"), seen, japanese + sounds("de", 1))

        assertEquals(listOf("137", "250-1"), result.formats)
        staging = newStaging("without German")
        val without = pickAndWait(listOf("137", "250-0"), seen, japanese)
        assertEquals(emptyList<String>(), without.media)
        assertEquals(
            ErrorCategory.FormatUnavailable,
            YtDlpErrors.categoryOf(without.output.stderr),
        )
    }

    @Test
    fun `a format that was picked is found again under another ID`() {
        fun formats(number: Int) =
            listOf(
                video("dash-${number}v", 640, "vp09.00.30.08", bitrate = 300.0),
                video("dash-${number + 1}v", 1280, "vp09.00.31.08", bitrate = 700.0),
                video("dash-${number + 2}v", 1280, "vp09.00.31.08", bitrate = 1500.0),
                audio("dash-${number}ad", "", -1, "mp4a.40.5", "en.m4a").withoutLanguage(),
            )

        val result = pickAndWait(listOf("dash-11v", "dash-10ad"), formats(10), formats(20))

        assertEquals(listOf("dash-21v", "dash-20ad"), result.formats)
    }

    @Test
    fun `a sound with another name does not replace the one that was picked`() {
        fun sound(name: String) =
            audio("audio-$name", "", -1, "mp4a.40.2", "en.m4a").withoutLanguage()

        val result =
            pickAndWait(
                ids = listOf("audio-German"),
                seen = listOf(sound("German"), sound("English")),
                later = listOf(sound("English")),
            )

        assertEquals(emptyList<String>(), result.media)
        assertEquals(ErrorCategory.FormatUnavailable, YtDlpErrors.categoryOf(result.output.stderr))
    }

    // The container is chosen before it is clear that there is no picture.
    @Test
    fun `a song stays a song although videos become MKV`() {
        val result = download(url("en.m4a"), preferences = DownloadPreferences(mergeToMkv = true))

        assertEquals(listOf("en [en].m4a"), result.media)
    }

    @Test
    fun `a file is all there if nobody says what it is`() {
        for ((name, original) in mapOf("picture" to "cover.png", "film" to "small.mp4")) {
            server.add(name, File(temporary.root, original).readBytes())
            for (mergeToMkv in listOf(false, true)) {
                staging = newStaging("$name $mergeToMkv")

                val result = download(url(name), DownloadPreferences(mergeToMkv = mergeToMkv))

                assertFalse("If it succeeds, all this is not needed", result.output.succeeded)
                assertEquals(1, result.announced.single().count)
                assertEquals(original.substringAfter('.'), staging.finishUnknownFile())
                val file = File(staging.media, staging.media.names().single())
                assertEquals("$name [$name].${file.extension}", file.name)
                assertArrayEquals(File(temporary.root, original).readBytes(), file.readBytes())
                assertEquals(emptyList<String>(), staging.parts.names())
            }
        }
    }

    // Links can expire or belong to another network than the one the phone is in now.
    @Test
    fun `asks again if the links from the lookup do not work any more`() {
        val known = info(video("137", 1080, "avc1", file = "gone.mp4"), page = url("small.mp4"))

        val result = download(known = known)

        assertEquals(listOf("small [small].mp4"), result.media)
        assertTrue(result.output.stderr, result.output.succeeded)
    }

    // Music

    @Test
    fun `music becomes an MP3 with its cover and tags`() {
        val result =
            download(
                known = dubbedVideo(),
                preferences =
                    DownloadPreferences(
                        type = MediaType.Audio,
                        audioConversion = AudioConversion.Mp3,
                    ),
            )

        assertEquals(listOf("Clip [abc].mp3"), result.media)
        assertEquals(emptyList<String>(), staging.images.names())
        assertEquals(listOf("mp3", "mjpeg"), streams("Clip [abc].mp3", "codec_name"))
        val tags = tags("Clip [abc].mp3")
        assertEquals("Clip", tags["title"])
        assertNull(tags["album"])
        assertEquals("Uploader", tags["artist"])
        assertTrue(tags["date"].orEmpty().startsWith("2024"))
    }

    @Test
    fun `nothing is left of the video if its conversion was stopped before`() {
        val unfinished = File(staging.parts, "small [small].mp4")
        File(temporary.root, "small.mp4").copyTo(unfinished)

        val result =
            download(url("small.mp4"), preferences = DownloadPreferences(type = MediaType.Audio))

        assertEquals(listOf("small [small].m4a"), result.media)
        assertEquals(emptyList<String>(), staging.parts.names())
    }

    @Test
    fun `an unknown date is left out`() {
        val known = info(audio("140", "en", 10, "mp4a.40.2", "en.m4a"), extra = "")

        val result =
            download(known = known, preferences = DownloadPreferences(type = MediaType.Audio))

        assertFalse("date" in tags(result.media.single()))
    }

    @Test
    fun `a cover is cropped to a square`() {
        for (cover in listOf("cover.png", "cover.jpg")) {
            staging = newStaging(cover)

            download(
                known = dubbedVideo(cover = cover),
                preferences =
                    DownloadPreferences(
                        type = MediaType.Audio,
                        cropArtwork = true,
                        saveThumbnail = true,
                    ),
            )

            val image = File(staging.images, staging.images.names().single())
            assertEquals(cover, listOf("180", "180"), probe(image, "stream=width,height"))
        }
    }

    // Subtitles and pictures

    @Test
    fun `subtitles are put into the video`() {
        val result =
            download(
                known = dubbedVideo(),
                preferences =
                    DownloadPreferences(
                        subtitles = SubtitlePreferences(languages = "en", embed = true),
                        mergeToMkv = true,
                    ),
            )

        assertEquals(listOf("Clip [abc].mkv"), result.media)
        assertEquals(listOf("eng"), subtitleLanguages("Clip [abc].mkv"))
    }

    @Test
    fun `subtitles are saved next to the video in the wanted format`() {
        val result =
            download(
                known = dubbedVideo(),
                preferences =
                    DownloadPreferences(
                        subtitles =
                            SubtitlePreferences(
                                languages = "en",
                                conversion = SubtitleConversion.Srt,
                            ),
                    ),
            )

        assertEquals(listOf("Clip [abc].en.srt", "Clip [abc].mkv"), result.media)
        assertTrue("00:00:00,000 --> 00:00:02,000" in staging.media.text("Clip [abc].en.srt"))
    }

    // "Also those that were generated by a machine", not "only".
    @Test
    fun `automatic subtitles do not push the real ones out of the video`() {
        val result =
            download(
                known = dubbedVideo(),
                preferences =
                    DownloadPreferences(
                        subtitles =
                            SubtitlePreferences(
                                languages = "en,de",
                                automatic = true,
                                embed = true,
                            ),
                        mergeToMkv = true,
                    ),
            )

        assertEquals(listOf("Clip [abc].mkv"), result.media)
        assertEquals(listOf("eng", "deu"), subtitleLanguages("Clip [abc].mkv"))
    }

    // YouTube does so, and then there would be no video either.
    @Test
    fun `a website that refuses many requests at once still gives the subtitles`() {
        server.refusesHaste = true

        val result =
            download(
                known = dubbedVideo(),
                preferences =
                    DownloadPreferences(
                        subtitles = SubtitlePreferences(languages = "en,de", automatic = true),
                    ),
            )

        assertTrue(result.output.stderr, result.output.succeeded)
        assertEquals(listOf("Clip [abc].de.vtt", "Clip [abc].en.vtt"), result.media.dropLast(1))
    }

    // Many websites are asked for subtitles only if yt-dlp was told that somebody wants them.
    @Test
    fun `an earlier lookup does not cost the subtitles`() {
        val preferences =
            DownloadPreferences(
                subtitles = SubtitlePreferences(languages = "en,de", automatic = true),
            )
        val environment = mapOf("PYTHONPATH" to plugin())
        val link = url("plugin/1")
        val answer = lookUp(link, preferences, environment = environment)

        val result = download(link, preferences, known = answer, environment = environment)

        assertEquals(
            listOf("Plugin [1].de.vtt", "Plugin [1].en.vtt", "Plugin [1].mp4"),
            result.media,
        )
    }

    @Test
    fun `a saved thumbnail goes to a folder of its own`() {
        val result =
            download(
                known = dubbedVideo(cover = "cover.jpg"),
                preferences = DownloadPreferences(saveThumbnail = true, folderPerWebsite = true),
            )

        assertEquals(listOf("Youtube/Clip [abc].mkv"), result.media)
        assertEquals(listOf("Youtube/Clip [abc].png"), staging.images.names())
    }

    // Parts of a video

    @Test
    fun `every clip becomes a file`() {
        val result =
            download(
                url("small.mp4"),
                DownloadPreferences(clips = listOf(VideoClip(0, 2), VideoClip(3, 6))),
            )

        assertEquals(listOf("small [0-2].mp4", "small [3-6].mp4"), result.media)
        assertEquals(2.0, duration("small [0-2].mp4"), 0.3)
        assertEquals(3.0, duration("small [3-6].mp4"), 0.3)
    }

    /** Only a [SocksProxy] leads there. */
    private fun hiddenUrl(name: String) = "http://videos.example:${server.port}/$name"

    /** ffmpeg downloads a clip itself, and it always asks for the names of songs. */
    private val requestsOfFfmpeg
        get() = server.requests.filter { it.getHeader("Icy-MetaData") != null }

    // ffmpeg does not know such proxies. It would go around them, and nobody would hear about it.
    @Test
    fun `a clip comes through a SOCKS proxy that wants a login`() {
        val clip = DownloadPreferences(clips = listOf(VideoClip(1, 4)))
        for (kind in listOf("socks5", "SOCKS5h")) {
            staging = newStaging(kind)
            server.reset()
            SocksProxy(login = "mira:p@ss").use { proxy ->
                val connection = ConnectionSettings(proxy = "$kind://mira:p%40ss@${proxy.address}")

                val result = download(hiddenUrl("small.mp4"), clip, connection = connection)

                assertEquals(result.output.stderr, listOf("small [1-4].mp4"), result.media)
                assertEquals(3.0, duration("small [1-4].mp4"), 0.3)
                assertTrue("ffmpeg was there", requestsOfFfmpeg.isNotEmpty())
                assertEquals(setOf("videos.example:${server.port}"), proxy.destinations.toSet())
            }
        }
    }

    @Test
    fun `nothing goes around a proxy that refuses the login`() {
        val clip = DownloadPreferences(clips = listOf(VideoClip(1, 4)))
        val known = info(video("1", 360, "mp4v").replace(url("large.mp4"), hiddenUrl("large.mp4")))
        SocksProxy(login = "mira:p@ss").use { proxy ->
            val connection = ConnectionSettings(proxy = "socks5://mira:wrong@${proxy.address}")
            // With the known video, ffmpeg is the first who needs the proxy.
            for (file in listOf(null, known)) {
                val page = if (file == null) hiddenUrl("small.mp4") else url("page")
                val result = download(page, clip, connection = connection, known = file)

                assertEquals(emptyList<String>(), result.media)
                assertEquals(
                    result.output.stderr,
                    ErrorCategory.ProxyRefused,
                    YtDlpErrors.categoryOf(result.output.stderr),
                )
            }
            assertEquals(emptyList<String>(), proxy.destinations)
        }
        assertEquals(emptyList<RecordedRequest>(), requestsOfFfmpeg)
    }

    // Every app on the phone can reach the one that leads ffmpeg there.
    @Test
    fun `the way to a SOCKS proxy has a password that is in no log`() {
        SocksProxy().use { proxy ->
            val target = File(folder, "Command").apply { mkdirs() }
            val config = File(folder, "config.txt")
            val connection = ConnectionSettings(proxy = "socks5://${proxy.address}")
            val template = "--verbose --download-sections *1-4"
            val link = hiddenUrl("small.mp4")
            config.writeText(
                arguments.commandConfig(listOf(link), template, connection, target, false),
            )

            val output = execute(arguments.command(listOf(link), config, File(folder, "a"), false))

            assertTrue(output.stderr, output.succeeded)
            assertTrue("ffmpeg says what it does", "@ 0x" in output.stderr)
            val password = Regex("ffmpeg:[0-9a-f]{8}|Basic [A-Za-z0-9+/]{8}")
            assertFalse(password.containsMatchIn(output.stderr + output.stdout))
        }
    }

    @Test
    fun `a clip does not get the chapters of the whole video`() {
        for (type in listOf(MediaType.Video, MediaType.Audio)) {
            staging = newStaging("$type")
            val preferences = DownloadPreferences(type = type, clips = listOf(VideoClip(1, 3)))

            val result = download(known = dubbedVideo(), preferences = preferences)

            assertEquals("$type", emptyList<String>(), chapters(result.media.single()))
        }
    }

    // yt-dlp takes the length of the clip for the end of the last chapter, which can begin later.
    @Test
    fun `a clip that was made on YouTube does not fail because of its chapters`() {
        val known =
            info(
                video("137", 1080, "avc1.640028"),
                audio("140", "en", 10, "mp4a.40.2", "en.m4a"),
                extra = """"section_start":1,"section_end":3,""",
            )
        known.writeText(known.readText().replace(""""end_time":6,""", ""))
        for (type in listOf(MediaType.Video, MediaType.Audio)) {
            staging = newStaging("$type")

            val result =
                download(
                    "https://www.youtube.com/clip/UgkxZ1",
                    DownloadPreferences(type = type),
                    known = known,
                )

            assertTrue(result.output.stderr, result.output.succeeded)
            assertEquals("$type", 2.0, duration(result.media.single()), 0.3)
            assertEquals("$type", emptyList<String>(), chapters(result.media.single()))
        }
    }

    /** Six words, one for each second. */
    private fun videoWithWords(vararg formats: String): File =
        info(*formats).apply { writeText(readText().replace("/en.vtt", "/words.vtt")) }

    @Test
    fun `a clip gets the words that are said in it`() {
        val mp4 =
            videoWithWords(
                video("137", 1080, "avc1.640028"),
                audio("140", "en", 10, "mp4a.40.2", "en.m4a"),
            )

        val result =
            download(
                known = mp4,
                preferences =
                    DownloadPreferences(
                        clips = listOf(VideoClip(1, 3), VideoClip(4, 6)),
                        subtitles =
                            SubtitlePreferences(
                                languages = "en",
                                conversion = SubtitleConversion.Srt,
                            ),
                    ),
            )

        assertTrue(result.output.stderr, result.output.succeeded)
        assertEquals(4, result.media.size)
        val words = "1\n00:00:00,000 --> 00:00:01,000\n%s\n\n2\n00:00:01,000 --> 00:00:02,000\n%s"
        for ((clip, two) in
            mapOf("1-3" to listOf("two", "three"), "4-6" to listOf("five", "six"))) {
            assertEquals(
                words.format(*two.toTypedArray()),
                staging.media.text("Clip [$clip].en.srt").trim(),
            )
        }
    }

    // BBC has nothing but TTML. And nobody needs subtitles with the times of the whole video.
    @Test
    fun `the words fit a clip in every format that somebody can cut`() {
        val known =
            info(video("137", 1080, "avc1.640028"), audio("140", "en", 10, "mp4a.40.2", "en.m4a"))
        known.writeText(
            known
                .readText()
                .replace(
                    """"en":[{"ext":"vtt","url":"${url("en.vtt")}"}]""",
                    """"en":[{"ext":"ttml","url":"${url("words.ttml")}"}],
                        "fr":[{"ext":"json","url":"${url("words.json")}"}]""",
                ),
        )

        val result =
            download(
                known = known,
                preferences =
                    DownloadPreferences(
                        clips = listOf(VideoClip(4, 6)),
                        subtitles = SubtitlePreferences(languages = "en,fr"),
                    ),
            )

        assertTrue(result.output.stderr, result.output.succeeded)
        assertEquals(setOf("Clip [4-6].mp4", "Clip [4-6].en.srt"), result.media.toSet())
        assertEquals(
            "1\n00:00:00,000 --> 00:00:01,000\nfive\n\n" + "2\n00:00:01,000 --> 00:00:02,000\nsix",
            staging.media.text("Clip [4-6].en.srt").trim(),
        )
    }

    // The picture can only begin where it does not build on earlier ones. An MP4 file hides what
    // is too much, and in any other one the clip begins early.
    @Test
    fun `the words fit a clip that begins before the wanted moment`() {
        val mp4 = video("137", 1080, "avc1.640028", file = "rare.mp4")
        val m4a = audio("140", "en", 10, "mp4a.40.2", "en.m4a")
        val webm = video("248", 1080, "vp9", file = "rare.webm")
        val opus = audio("251", "de", -1, "opus", "de.webm")
        val files =
            listOf(
                Triple("mp4", listOf(mp4, m4a), DownloadPreferences()),
                Triple("webm", listOf(webm, opus), DownloadPreferences()),
                Triple("mkv", listOf(mp4, m4a), DownloadPreferences(mergeToMkv = true)),
                Triple("opus", listOf(opus), DownloadPreferences(type = MediaType.Audio)),
            )
        for ((ending, formats, preferences) in files) {
            staging = newStaging(ending)

            val result =
                download(
                    known = videoWithWords(*formats.toTypedArray()),
                    preferences =
                        preferences.copy(
                            clips = listOf(VideoClip(4, 6)),
                            subtitles = SubtitlePreferences(languages = "en"),
                        ),
                )

            assertEquals(
                setOf("Clip [4-6].$ending", "Clip [4-6].en.vtt"),
                result.media.toSet(),
            )
            val words = staging.media.text("Clip [4-6].en.vtt").split("\n\n")
            val five = words.single { it.trim().endsWith("five") }.substringBefore(" -->")
            val clip = duration("Clip [4-6].$ending") - 2
            assertEquals(ending, clip, five.substringAfter(':').toDouble(), 0.2)
            assertEquals(ending, ending != "mp4", clip > 0.5)
        }
    }

    @Test
    fun `nobody has to say something in a clip`() {
        val known = dubbedVideo()
        val preferences =
            DownloadPreferences(
                clips = listOf(VideoClip(3, 5)),
                subtitles = SubtitlePreferences(languages = "en", embed = true),
            )

        val result = download(known = known, preferences = preferences)

        assertTrue(result.output.stderr, result.output.succeeded)
        assertEquals(1, result.media.size)
        assertEquals(emptyList<String>(), subtitleLanguages(result.media.single()))
    }

    @Test
    fun `a clip only loses the advertisements that are in it`() {
        val preferences =
            DownloadPreferences(clips = listOf(VideoClip(2, 6)), sponsorBlock = "sponsor")

        val result =
            download(
                known = dubbedVideo(),
                preferences = preferences,
                environment = mapOf("PYTHONPATH" to plugin(ADVERTISEMENTS)),
            )

        assertTrue(result.output.stderr, result.output.succeeded)
        assertEquals(3.0, duration(result.media.single()), 0.3)
    }

    @Test
    fun `chapters become files next to the whole video`() {
        val result =
            download(
                known = dubbedVideo(),
                preferences = DownloadPreferences(splitByChapter = true),
            )

        val parts = listOf("Clip/01 - One： A⧸B.mkv", "Clip/02 - Two.mkv")
        assertEquals(parts + "Clip/Clip.mkv", result.media)
        // Without encoding again, a cut can only be made at certain frames.
        assertTrue(duration(parts.last()) in 2.5..4.5)
        // None of them says anything about the others.
        assertEquals(listOf("One: A/B", "Two"), parts.map { tags(it)["title"] })
        assertEquals(emptyList<String>(), parts.flatMap(::chapters))
        assertEquals("Clip", tags("Clip/Clip.mkv")["title"])
        assertEquals(listOf("One: A/B", "Two"), chapters("Clip/Clip.mkv"))
    }

    // Somebody splits a concert and wants songs that a player shows as one album.
    @Test
    fun `the chapters of music become songs`() {
        val music = DownloadPreferences(type = MediaType.Audio, splitByChapter = true)
        val m4a = audio("140", "en", 10, "mp4a.40.2", "en.m4a")
        val sources =
            mapOf(
                "opus" to (audio("251", "en", 10, "opus", "de.webm") to music),
                "m4a" to (m4a to music),
                "mp3" to (m4a to music.copy(audioConversion = AudioConversion.Mp3)),
                "flac" to (audio("raw", "en", 10, "flac", "en.flac") to music),
            )
        for ((ending, source) in sources) {
            staging = newStaging(ending)
            val (format, preferences) = source

            val result = download(known = info(format), preferences = preferences)

            assertTrue(result.output.stderr, result.output.succeeded)
            val songs = listOf("Clip/01 - One： A⧸B.$ending", "Clip/02 - Two.$ending")
            assertEquals(songs + "Clip/Clip.$ending", result.media)
            songs.forEachIndexed { index, song ->
                val tags = tags(song)
                assertEquals(song, listOf("One: A/B", "Two")[index], tags["title"])
                assertEquals(song, "${index + 1}/2", tags["track"])
                assertEquals(song, "Clip", tags["album"])
                assertEquals(song, "Uploader", tags["artist"])
                assertEquals(song, emptyList<String>(), chapters(song))
                assertEquals(song, listOf(ending, "mjpeg"), streams(song, "codec_name").map(::kind))
                assertEquals(song, 3.0, duration(song), 0.2)
            }
            assertEquals(ending, "Clip", tags("Clip/Clip.$ending")["title"])
        }
    }

    private fun kind(codec: String) = if (codec == "aac") "m4a" else codec

    @Test
    fun `an album of its own stays the album of all chapters`() {
        val known =
            info(
                audio("251", "en", 10, "opus", "de.webm"),
                extra = """"album":"Own album",""",
            )

        val music = DownloadPreferences(type = MediaType.Audio, splitByChapter = true)
        val result = download(known = known, preferences = music)

        assertEquals(
            listOf("Own album", "Own album", "Own album"),
            result.media.map { tags(it)["album"] },
        )
    }

    @Test
    fun `the chapters of a song without tags have none either`() {
        val music =
            DownloadPreferences(
                type = MediaType.Audio,
                splitByChapter = true,
                embedMetadata = false,
            )

        val result =
            download(
                known = info(audio("140", "en", 10, "mp4a.40.2", "en.m4a")),
                preferences = music,
            )

        assertEquals(3, result.media.size)
        for (song in result.media) assertNull(song, tags(song)["title"])
    }

    // Many players and file managers sort by name.
    @Test
    fun `a hundred chapters stay in their order`() {
        val script =
            """
            import runpy, sys
            starter, yt_dlp, name = sys.argv[1:]
            sys.path.insert(0, yt_dlp)
            from yt_dlp import YoutubeDL
            from yt_dlp.postprocessor.ffmpeg import FFmpegSplitChaptersPP
            runpy.run_path(starter)['make_songs'](YoutubeDL, FFmpegSplitChaptersPP)
            splitter = FFmpegSplitChaptersPP(YoutubeDL({'outtmpl': {'chapter': name}, 'quiet': True}))
            chapter = {'title': 'Song', 'start_time': 0, 'end_time': 1}
            for count in (99, 100, 1000):
                info = {'title': 'Clip', 'ext': 'opus', 'chapters': [chapter] * count}
                print(splitter._ffmpeg_args_for_chapter(7, chapter, info)[0])
            """
                .trimIndent()
        val name =
            command(url("page"), DownloadPreferences(splitByChapter = true))
                .single { it.startsWith("chapter:") }
                .removePrefix("chapter:")
        val starter = "src/main/res/raw/start_yt_dlp.py"

        val names =
            start(
                listOf("python3", "-c", script, starter, System.getProperty("ytDlp")!!) +
                    File(folder, name).path,
            )

        assertEquals(
            listOf("07 - Song.opus", "007 - Song.opus", "0007 - Song.opus"),
            names.lines().map { it.substringAfterLast('/') },
        )
    }

    @Test
    fun `a part of a FLAC file knows how long it is`() {
        val result =
            download(
                known = info(audio("raw", "en", 10, "flac", "en.flac")),
                preferences =
                    DownloadPreferences(
                        type = MediaType.Audio,
                        clips = listOf(VideoClip(2, 4)),
                    ),
            )

        assertEquals(listOf("Clip [2-4].flac"), result.media)
        assertEquals(2.0, duration(result.media.single()), 0.2)
    }

    // Names

    @Test
    fun `a title may contain anything`() {
        val title = """-"50%" \ a: b/c 🦭 %(id)s \1"""

        val result = download(url("small.mp4"), DownloadPreferences(title = title))

        val file = result.media.single()
        assertEquals("""-＂50%＂ ⧹ a： b⧸c 🦭 %(id)s ⧹1 [small].mp4""", file)
        assertEquals(title, tags(file)["title"])
        assertEquals(title, result.announced.single().info.title)
    }

    @Test
    fun `a title of nothing but question marks is not too long for a name`() {
        val title = "?".repeat(200)

        val file = download(url("small.mp4"), DownloadPreferences(title = title)).media.single()

        // In a name each of them takes three bytes.
        assertEquals("？".repeat(OutputTemplate.MAX_TITLE_BYTES / 3) + " [small].mp4", file)
        assertEquals(title, tags(file)["title"])
    }

    @Test
    fun `the title of a playlist becomes a folder and an album`() {
        val titles =
            mapOf(
                // yt-dlp takes a single word for the name of a field.
                "Music" to "Music",
                """-"50%": a/b 🦭 %(id)s""" to """-＂50%＂： a⧸b 🦭 %(id)s""",
            )

        for ((title, name) in titles) {
            staging = newStaging("playlist")
            val result =
                download(
                    known = dubbedVideo(),
                    preferences =
                        DownloadPreferences(type = MediaType.Audio, folderPerPlaylist = true),
                    item = PlaylistItem(title, index = 7, isPicked = false),
                )

            assertEquals("$name/Clip [abc]", result.media.single().substringBeforeLast('.'))
            val tags = tags(result.media.single())
            assertEquals(title, tags["album"])
            assertEquals("Various Artists", tags["album_artist"])
            assertEquals("7", tags["track"])
            staging.delete()
        }
    }

    @Test
    fun `a song keeps its own album in a playlist`() {
        for (extension in listOf(AudioConversion.Mp3, AudioConversion.M4a, AudioConversion.None)) {
            staging = newStaging("$extension")
            val result =
                download(
                    known =
                        info(
                            audio("251", "en", 10, "opus", "de.webm"),
                            extra = """"album":"Own","album_artists":["Band"],""",
                        ),
                    preferences =
                        DownloadPreferences(type = MediaType.Audio, audioConversion = extension),
                    item = PlaylistItem("Mix", index = 1, isPicked = false),
                )

            val tags = tags(result.media.single())
            assertEquals("Own", tags["album"])
            assertEquals("Band", tags["album_artist"])
        }
    }

    @Test
    fun `a song from a playlist without a title has a number as well`() {
        val result =
            download(
                known = dubbedVideo(),
                preferences = DownloadPreferences(type = MediaType.Audio),
                item = PlaylistItem("", index = 7, isPicked = false),
            )

        assertEquals("7", tags(result.media.single())["track"])
    }

    // Several videos behind one link

    @Test
    fun `a page with two videos is one download with two files`() {
        val result = download(url("two.html"))

        assertEquals(
            listOf("Holiday (1) [two-1].mp4", "Holiday (2) [two-2].mp4"),
            result.media,
        )
        assertEquals(listOf(1 to 2, 2 to 2), result.announced.map { it.position to it.count })
        val post = result.announced.map { it.whole }.distinct().single()
        assertEquals("Holiday", post.title)
        assertEquals("two", post.id)
        assertEquals(2, post.count)
    }

    @Test
    fun `says that something is live`() {
        fun stream(extra: String) = info(video("137", 1080, "avc1.640028"), extra = extra)
        val live = download(known = stream(""""is_live":true,"""))
        assertTrue(live.announced.single().whole.isLive)

        staging = newStaging("second")
        val over = download(known = stream(""""live_status":"was_live","""))
        assertFalse(over.announced.single().whole.isLive)
    }

    // Nobody answers at this address, so the error is the first thing that the extractor says.
    @Test
    fun `yt-dlp does not follow the links in a post with pictures`() {
        val offline = ConnectionSettings(proxy = "http://127.0.0.1:9")
        val posts =
            mapOf(
                "https://x.com/mira/status/20" to "ERROR: [twitter] 20: ",
                "https://bsky.app/profile/bsky.app/post/3kh5rarr3gn2n" to
                    "ERROR: [Bluesky] 3kh5rarr",
            )
        for ((post, name) in posts) {
            val extractor = PhotoSites.extractorOfPost(post)
            val inPost = download(post, connection = offline, extractor = extractor).output
            assertTrue(inPost.stderr, inPost.errorMessage().startsWith(name))

            for (link in listOf(url("two.html"), "https://x.com/i/spaces/1eaKbrQbjoRKX")) {
                val linked = download(link, connection = offline, extractor = extractor).output
                val category = YtDlpErrors.categoryOf(linked.stderr)
                assertEquals(linked.stderr, ErrorCategory.UnsupportedSite, category)
            }
        }
        assertTrue("Nobody has looked there", server.requests.isEmpty())
    }

    @Test
    fun `yt-dlp leaves out the video of another post`() {
        val environment = mapOf("PYTHONPATH" to plugin(X.replace("SERVER", url(""))))
        fun save(number: String): Result {
            staging = newStaging(number)
            val post = "https://x.com/mira/status/$number"
            return download(
                post,
                extractor = "twitter",
                postNumber = number,
                environment = environment,
            )
        }

        assertEquals("its own", 1, save("20").media.size)
        assertEquals("one that it quotes", 1, save("21").media.size)
        val linked = save("22")
        assertTrue(linked.output.stderr, linked.output.succeeded)
        assertEquals("one that it links to", emptyList<String>(), linked.media)
        val reason = "does not pass filter (display_id=22), skipping .."
        assertTrue(linked.output.stdout, linked.output.stdout.trimEnd().endsWith(reason))
    }

    // The picture would end up between the videos and count as one of them.
    @Test
    fun `the picture of a whole page is not mistaken for a medium`() {
        val result = download(url("two.html"), DownloadPreferences(saveThumbnail = true))

        assertEquals(listOf("mp4", "mp4"), result.media.map { it.substringAfterLast('.') })
    }

    @Test
    fun `a link to a feed downloads nothing`() {
        val result = download(url("feed.xml"))

        assertTrue(result.output.succeeded)
        assertEquals(emptyList<String>(), result.media)
        assertEquals(emptyList<AnnouncedMedia>(), result.announced)
        assertTrue("[download] Downloading playlist: Feed" in result.output.stdout)
    }

    @Test
    fun `looking at a feed does not look at its entries`() {
        val answer = lookUp(url("feed.xml"), wholePlaylist = true)

        val playlist = json.decodeFromString<PlaylistResult>(answer.readText())
        assertEquals(listOf("One", "Two"), playlist.entries?.map { it?.title })
        assertEquals(listOf("/feed.xml"), server.requests.map { it.file() }.distinct())
    }

    @Test
    fun `an entry of a feed has the title that the feed gives it`() {
        val answer = lookUp(url("feed.xml"), wholePlaylist = true)
        val playlist = json.decodeFromString<PlaylistResult>(answer.readText())
        val task = playlist.toTasks(listOf(2), DownloadPreferences()).single()
        val job = task.job as Task.Job.Media

        val result = download(task.url, job.preferences, job.item)

        assertEquals(url("large.mp4"), task.url)
        assertEquals(listOf("Two [large].mp4"), result.media)
        assertEquals("Two", result.announced.single().whole.title)
    }

    // The task leads to the playlist if the entry has no link that works without it.
    @Test
    fun `an entry can be picked out of a playlist by its position`() {
        val item = PlaylistItem("Feed", index = 2, isPicked = true)

        val result = download(url("feed.xml"), DownloadPreferences(folderPerPlaylist = true), item)

        assertEquals(listOf("Feed/Two [large].mp4"), result.media)
    }

    // Such entries carry the link to the bare file, without a title and without the headers that
    // the website may ask for.
    @Test
    fun `an entry that is no page of its own keeps its title`() {
        val answer = lookUp(url("two.html"), wholePlaylist = true)
        val playlist = json.decodeFromString<PlaylistResult>(answer.readText())
        val task = playlist.toTasks(listOf(2), DownloadPreferences()).single()

        val result = download(task.url, item = (task.job as Task.Job.Media).item)

        assertEquals(listOf("Holiday (2) [two-2].mp4"), result.media)
    }

    // Commands

    @Test
    fun `a command uses the settings, whatever characters are in them`() {
        val target = File(folder, """100% "My" 'videos' # 1""")
        val userAgent = """Sel'kie "1" #2 ${'$'}HOME \ %(id)s"""
        val connection =
            ConnectionSettings(
                proxy = """http://o'neill:p"%25${'$'}HOME@127.0.0.1:${server.port}""",
                userAgent = userAgent,
            )

        // This address does not exist, so it only works through the proxy.
        val saved = runCommand("http://media.invalid/small.mp4", "", connection, target)

        assertEquals(listOf(File(target, "small [small].mp4").path), saved)
        val request = server.requests.last()
        assertEquals(userAgent, request.getHeader("User-Agent"))
        val login = request.getHeader("Proxy-Authorization").orEmpty().substringAfter("Basic ")
        assertEquals("""o'neill:p"%${'$'}HOME""", String(Base64.getDecoder().decode(login)))
    }

    @Test
    fun `a template has the last word`() {
        val template =
            """
            # The settings say something else.
            --add-headers "User-Agent:Template" -P "${folder.path}/other"  # comment
            -o "%(id)s-own.%(ext)s"
            """
                .trimIndent()

        val saved =
            runCommand(
                "${url("small.mp4")} ${url("large.mp4")}",
                template,
                ConnectionSettings(userAgent = "Settings"),
                File(folder, "usual"),
            )

        val other = File(folder, "other").path
        assertEquals(listOf("$other/small-own.mp4", "$other/large-own.mp4"), saved)
        assertEquals("Template", server.requests.last().getHeader("User-Agent"))
    }

    @Test
    fun `a command can be run anyway, whatever archive blocks it`() {
        val target = File(folder, "archived")
        val ofSettings = File(folder, "archive.txt")
        val ofTemplate = File(folder, "own.txt")
        val connection = ConnectionSettings(archive = ofSettings)
        for (template in listOf("", "--download-archive \"${ofTemplate.path}\"")) {
            val first = runCommand(url("small.mp4"), template, connection, target)
            first.forEach { File(it).delete() }
            assertEquals(
                emptyList<String>(),
                runCommand(url("small.mp4"), template, connection, target),
            )

            val again = runCommand(url("small.mp4"), template, connection, target, again = true)

            assertEquals(first, again)
            again.forEach { File(it).delete() }
        }
    }

    // With a name from Selkie, yt-dlp would ignore most of these.
    @Test
    fun `a command can name its files in every way that yt-dlp knows`() {
        val target = File(folder, "names")
        val own = File(folder, "own.conf").apply { writeText("""-o "%(id)s-own.%(ext)s"""") }
        val names =
            mapOf(
                "-o %(id)s.video" to "small.video",
                "--id" to "small.mp4",
                "--config-locations '${own.path}'" to "small-own.mp4",
                "--compat-options filename" to "small-small.mp4",
                "--restrict-filenames" to "small-[small].mp4",
            )

        for ((template, name) in names) {
            val saved = runCommand(url("small.mp4"), template, ConnectionSettings(), target)

            assertEquals(template, listOf(File(target, name).path), saved)
        }
    }

    // Nobody can save a file with one of these on Android.
    @Test
    fun `a command can have every sign around the name of a video`() {
        val target = File(folder, "signs")
        val names =
            mapOf(
                """-o 'What? "%(id)s": <1|2>*.%(ext)s'""" to "What？ ＂small＂： ＜1｜2＞＊.mp4",
                """-o "Inc./%(id)s\\1..%(ext)s"""" to "Inc./small⧹1..mp4",
            )

        for ((template, name) in names) {
            val saved = runCommand(url("small.mp4"), template, ConnectionSettings(), target)

            assertEquals(template, listOf(File(target, name).path), saved)
        }
    }

    // Android takes 255 bytes for a name, and most computers do as well.
    @Test
    fun `a command names files as briefly as other downloads`() {
        val title = "long".repeat(60)
        server.add("$title.mp4", File(temporary.root, "small.mp4").readBytes())
        val whole = File(folder, "whole")
        val parts = File(folder, "parts")
        val known = info(video("137", 1080, "avc1.640028"), extra = """"title":"$title",""")

        runCommand(url("$title.mp4"), "", ConnectionSettings(), whole)
        assertEquals(download(url("$title.mp4")).media, whole.names())

        val chapters = "--load-info-json '${known.path}' --split-chapters"
        runCommand(url("page"), chapters, ConnectionSettings(), parts)
        assertEquals("The video and its two chapters", 3, parts.names().size)
    }

    @Test
    fun `a command with a playlist says how much of it is there`() {
        val target = File(folder, "gaps")
        // The first video is there, but what --exec does with it fails.
        val template = """--download-archive done.txt --exec "case {} in *One*) false;; esac""""

        val result = runTask(url("gaps.xml"), template, target)

        val error = (result as TaskRunner.Result.Failed).error
        assertEquals(error.message, TaskError.Partial(saved = 2, failed = 1), error.partial)
        // A relative path leads to where the files are.
        assertTrue("done.txt" in target.names())
    }

    // The examples of yt-dlp all save at home, and that would be the folder with Python in it.
    @Test
    fun `a command that saves at home saves where the other files are`() {
        val target = File(folder, "home")

        val named = runTask(url("small.mp4"), """-o "~/My Videos/%(title)s.%(ext)s"""", target)
        val placed = runTask(url("small.mp4"), "-P ~/Other", target)

        assertEquals(
            TaskRunner.Result.Completed(listOf("$target/My Videos/small.mp4")),
            named,
        )
        assertEquals(
            TaskRunner.Result.Completed(listOf("$target/Other/small [small].mp4")),
            placed,
        )
    }

    @Test
    fun `a command that stops early has not failed`() {
        val target = File(folder, "early")

        val result = runTask(url("feed.xml"), "--max-downloads 1", target)

        assertEquals(TaskRunner.Result.Completed(listOf("$target/One [small].mp4")), result)
    }

    @Test
    fun `a command that stops at the archive can be run anyway`() {
        val target = File(folder, "existing")
        val template = "--download-archive done.txt --break-on-existing"
        val first = runTask(url("feed.xml"), template, target)
        assertEquals(2, (first as TaskRunner.Result.Completed).files.size)

        val blocked = runTask(url("feed.xml"), template, target)

        assertEquals(
            ErrorCategory.AlreadyInArchive,
            (blocked as TaskRunner.Result.Failed).error.category,
        )
        assertEquals(first, runTask(url("feed.xml"), template, target, again = true))
    }

    // A link behind them at the end of a command is not theirs.
    @Test
    fun `knows options that take no value`() {
        val script =
            """
            import sys
            sys.path.insert(0, sys.argv[1])
            from yt_dlp.options import create_parser
            parser = create_parser()
            for group in [parser, *parser.option_groups]:
                for option in group.option_list:
                    if option.takes_value():
                        print(*option._short_opts, *option._long_opts, sep='\n')
            """
                .trimIndent()

        val withValue =
            start(listOf("python3", "-c", script, System.getProperty("ytDlp")!!)).lines()

        assertTrue("--referer" in withValue)
        assertEquals(emptyList<String>(), withValue.filter(CommandText.WithoutValue::matches))
    }

    // The Python in the app looks for a shell that only Termux has.
    @Test
    fun `--exec runs its command with the shell of Android`() {
        val used = File(folder, "used.txt")
        val shell = File(folder, "sh")
        shell.writeText("#!/bin/sh\necho \"$2 \$KEPT \$LD_LIBRARY_PATH\" > \"${used.path}\"\n")
        shell.setExecutable(true)
        val script =
            """
            import os, runpy, subprocess, sys
            runpy.run_path(sys.argv[1])['use_shell'](subprocess.Popen, sys.argv[2])
            env = {**os.environ, 'KEPT': 'and more', 'LD_LIBRARY_PATH': '/app'}
            subprocess.Popen('echo from the command', shell=True, env=env).wait()
            """
                .trimIndent()
        val starter = "src/main/res/raw/start_yt_dlp.py"

        // With the libraries of the app, many programs of Android do not start.
        start(listOf("python3", "-c", script, starter, shell.path))
        assertEquals("echo from the command and more", used.readText().trim())

        // Without that shell, everything stays as it is.
        used.delete()
        start(listOf("python3", "-c", script, starter, File(folder, "no-sh").path))
        assertFalse(used.exists())
    }

    // yt-dlp takes the sound out of the video that it finds, and would then delete it.
    @Test
    fun `a command leaves alone what was there before`() {
        val target = File(folder, "videos").apply { mkdirs() }
        File(temporary.root, "small.mp4").copyTo(File(target, "small [small].mp4"))

        val saved = runCommand(url("small.mp4"), FOR_SOUND, ConnectionSettings(), target)

        assertEquals(listOf(File(target, "small [small].wav").path), saved)
        assertEquals(listOf("small [small].mp4", "small [small].wav"), target.names())
    }

    @Test
    fun `a command leaves nothing behind that it has downloaded itself`() {
        val target = File(folder, "songs")

        runCommand(url("small.mp4"), FOR_SOUND, ConnectionSettings(), target)

        assertEquals(listOf("small [small].wav"), target.names())
    }

    private fun runCommand(
        urls: String,
        template: String,
        connection: ConnectionSettings,
        target: File,
        again: Boolean = false,
    ): List<String> {
        val config = File(folder, "config.txt")
        val results = File(folder, "100% (%(id)s).txt")
        val links = urls.split(' ')
        config.writeText(arguments.commandConfig(links, template, connection, target, false))
        results.delete()
        val output = execute(arguments.command(links, config, results, again))
        assertTrue(output.stderr, output.succeeded)
        return if (results.exists()) results.readLines() else emptyList()
    }

    /** Runs a command as the queue does it. */
    private fun runTask(
        url: String,
        template: String,
        target: File,
        again: Boolean = false,
    ) = runBlocking {
        val ytDlp =
            object : YtDlp {
                override suspend fun run(
                    arguments: List<String>,
                    directory: File?,
                    onLine: (String) -> Boolean,
                ) =
                    runner.run(
                        YT_DLP + arguments,
                        environment,
                        directory = directory,
                        onLine = onLine,
                    )
            }
        val commands =
            CommandRunner(
                ytDlp,
                arguments,
                FakeConnections(ConnectionSettings()),
                folder = { target },
                restrictFilenames = { false },
                FakeMediaLibrary(folder, folder),
                TaskLogs(File(folder, "logs")),
                File(folder, "commands"),
                savedCommand = { null },
            )
        val updates =
            object : TaskRunner.Updates {
                override fun found(info: MediaInfo, images: List<PostPart>?) = Unit

                override fun progress(progress: Progress) = Unit
            }
        val job = Task.Job.Command(CommandTemplate(1, "All", template), again = again)
        commands.run(Task(url, job, id = "1"), updates)
    }

    // Helpers

    private class Result(
        val output: ProcessOutput,
        val media: List<String>,
        val announced: List<AnnouncedMedia>,
        val progress: List<Progress>,
    ) {
        val formats = announced.singleOrNull()?.info?.streams?.map { it.formatId }
    }

    private fun command(
        url: String,
        preferences: DownloadPreferences = DownloadPreferences(),
        item: PlaylistItem? = null,
        connection: ConnectionSettings = ConnectionSettings(),
        known: File? = null,
        extractor: String? = null,
        postNumber: String? = null,
        arguments: YtDlpArguments = this.arguments,
    ) =
        arguments.download(
            url,
            item,
            preferences,
            connection,
            staging,
            known,
            extractor,
            postNumber,
        )

    private fun download(
        url: String = url("page"),
        preferences: DownloadPreferences = DownloadPreferences(),
        item: PlaylistItem? = null,
        connection: ConnectionSettings = ConnectionSettings(),
        known: File? = null,
        extractor: String? = null,
        postNumber: String? = null,
        environment: Map<String, String> = emptyMap(),
        arguments: YtDlpArguments = this.arguments,
    ): Result {
        val lines = mutableListOf<String>()
        val command =
            command(url, preferences, item, connection, known, extractor, postNumber, arguments)
        val output = execute(command, environment) { lines += it }
        val announced =
            if (staging.info.exists()) staging.info.readLines().map(MediaInfoReader::parse)
            else emptyList()
        val tracker = ProgressTracker(preferences.clips.map(VideoClip::seconds))
        announced.firstOrNull()?.let(tracker::begin)
        return Result(
            output,
            staging.media.names(),
            announced,
            lines.mapNotNull(tracker::update),
        )
    }

    /** Picks formats that a website has [seen], and downloads them when it answers with [later]. */
    private fun pickAndWait(ids: List<String>, seen: List<String>, later: List<String>): Result {
        val info = YtDlpJson.decodeFromString<VideoInfo>(info(*seen.toTypedArray()).readText())
        val picked = ids.map { id -> info.formats.orEmpty().single { it.formatId == id } }
        val job = info.toTask(DownloadPreferences(), FormatChoice(picked)).job as Task.Job.Media
        return download(known = info(*later.toTypedArray()), preferences = job.preferences)
    }

    /** Returns the file with the answer. */
    private fun lookUp(
        url: String,
        preferences: DownloadPreferences = DownloadPreferences(),
        wholePlaylist: Boolean = false,
        environment: Map<String, String> = emptyMap(),
    ): File {
        val command = arguments.lookUp(url, preferences, ConnectionSettings(), wholePlaylist)
        val output = execute(command, environment)
        assertTrue(output.stderr, output.succeeded)
        return File(folder, "answer.json").apply { writeText(output.stdout) }
    }

    private fun execute(
        arguments: List<String>,
        more: Map<String, String> = emptyMap(),
        onLine: (String) -> Unit = {},
    ): ProcessOutput = runBlocking {
        withTimeout(60.seconds) {
            runner.run(YT_DLP + arguments, environment + more) {
                onLine(it)
                true
            }
        }
    }

    private fun File.names(): List<String> =
        walk().filter(File::isFile).map { it.relativeTo(this).path }.sorted().toList()

    private fun File.text(name: String): String = File(this, name).readText()

    private fun streams(name: String, field: String): List<String> =
        probe(File(staging.media, name), "stream=$field")

    private fun subtitleLanguages(name: String): List<String> =
        probe(File(staging.media, name), "stream_tags=language", "-select_streams", "s")

    private fun chapters(name: String): List<String> =
        probe(File(staging.media, name), "chapter_tags=title")

    private fun duration(name: String): Double =
        probe(File(staging.media, name), "format=duration").single().toDouble()

    /** From the file and its streams, because Opus keeps the tags there. */
    private fun tags(name: String): Map<String, String> {
        val command =
            listOf("ffprobe", "-v", "error", "-of", "default=nw=1", "-show_entries") +
                listOf("stream_tags:format_tags", File(staging.media, name).path)
        return start(command).lines().associate {
            it.removePrefix("TAG:").substringBefore('=').lowercase() to it.substringAfter('=')
        }
    }

    /** Prepares what a lookup would have answered. */
    private fun info(
        vararg formats: String,
        page: String = url("page"),
        cover: String = "cover.png",
        extra: String = """"upload_date":"20240229",""",
    ): File {
        val file = File(folder, "known.json")
        file.writeText(
            """
            {"id":"abc","title":"Clip","extractor":"youtube","extractor_key":"Youtube",$extra
            "webpage_url":"$page","original_url":"$page","uploader":"Uploader","duration":6,
            "thumbnails":[{"id":"0","url":"${url(cover)}"}],
            "chapters":[{"start_time":0,"end_time":3,"title":"One: A/B"},
                        {"start_time":3,"end_time":6,"title":"Two"}],
            "subtitles":{"en":[{"ext":"vtt","url":"${url("en.vtt")}"}]},
            "automatic_captions":{"de":[{"ext":"vtt","url":"${url("en.vtt")}"}]},
            "_format_sort_fields":["quality","res","fps","hdr:12","source","vcodec","channels",
                                   "acodec","lang","proto"],
            "formats":[${formats.joinToString()}]}
            """
                .trimIndent(),
        )
        return file
    }

    /** In English, with a German version that has the better codec, as YouTube describes it. */
    private fun dubbedVideo(vararg more: String, cover: String = "cover.png"): File =
        info(
            *more,
            video("137", 1080, "avc1.640028"),
            video("248", 1080, "vp9", file = "large.webm"),
            audio("140-0", "en", 10, "mp4a.40.2", "en.m4a"),
            audio("251-1", "de", -1, "opus", "de.webm"),
            cover = cover,
        )

    private fun video(
        id: String,
        height: Int,
        codec: String,
        file: String = "large.mp4",
        bitrate: Double? = null,
    ) =
        """{"format_id":"$id","url":"${url(file)}","ext":"${file.substringAfter('.')}",
            "vcodec":"$codec","tbr":$bitrate,
            "acodec":"none","height":$height,"protocol":"https","quality":9,
            "language":null,"language_preference":-1,"filesize":${server.sizeOf(file)}}"""

    private fun audio(
        id: String,
        language: String,
        preference: Int,
        codec: String,
        file: String,
        bitrate: Double? = null,
    ) =
        """{"format_id":"$id","url":"${url(file)}","ext":"${file.substringAfter('.')}",
            "vcodec":"none","acodec":"$codec","tbr":$bitrate,"protocol":"https","quality":3,
            "language":"$language","language_preference":$preference,
            "filesize":${server.sizeOf(file)}}"""

    private fun String.withoutLanguage() = replace("\"language\":\"\"", "\"language\":null")

    /** A website whose extractor works like most of them. Returns the folder for Python. */
    private fun plugin(content: String = PLUGIN): String {
        val root = File(folder, "plugin")
        File(root, "yt_dlp_plugins/extractor").mkdirs()
        File(root, "yt_dlp_plugins/extractor/selkie.py").writeText(content)
        return root.path
    }

    /** Serves files, whole or in part, also as a proxy. */
    private class MediaServer : Dispatcher() {
        private val files = mutableMapOf<String, ByteArray>()
        private val server = MockWebServer()
        val requests = CopyOnWriteArrayList<RecordedRequest>()
        @Volatile var isSlow = false
        @Volatile var hidesSizes = false
        /** Whether a second request for subtitles within a second is one too many. */
        @Volatile var refusesHaste = false
        private var lastSubtitles = 0L

        val port: Int
            get() = server.port

        fun start() {
            server.dispatcher = this
            server.start(InetAddress.getByName("127.0.0.1"), 0)
        }

        fun stop() = server.shutdown()

        fun reset() {
            requests.clear()
            isSlow = false
            hidesSizes = false
            refusesHaste = false
        }

        fun add(name: String, content: ByteArray) {
            files[name] = content
        }

        fun sizeOf(name: String): Long = files[name]?.size?.toLong() ?: 0

        override fun dispatch(request: RecordedRequest): MockResponse {
            requests += request
            val name = request.file().removePrefix("/")
            val content = files[name] ?: return MockResponse().setResponseCode(404)
            if (refusesHaste && name.endsWith(".vtt")) {
                val last = lastSubtitles
                lastSubtitles = System.nanoTime()
                if (lastSubtitles - last < 1_000_000_000) {
                    return MockResponse().setResponseCode(429)
                }
            }
            val response = MockResponse().addHeader("Accept-Ranges", "bytes")
            val type = TYPES[name.substringAfterLast('.')] ?: "application/octet-stream"
            response.addHeader("Content-Type", type)
            if (isSlow) response.throttleBody(4_000, 100, TimeUnit.MILLISECONDS)

            if (hidesSizes) return response.setChunkedBody(Buffer().write(content), 1000)
            val range = RANGE.matchEntire(request.getHeader("Range").orEmpty())
            if (range == null) return response.setBody(Buffer().write(content))
            val start = range.groupValues[1].toInt()
            val end = range.groupValues[2].toIntOrNull() ?: content.lastIndex
            if (start > content.lastIndex) return response.setResponseCode(416)
            val part = content.copyOfRange(start, minOf(end, content.lastIndex) + 1)
            return response
                .setResponseCode(206)
                .addHeader("Content-Range", "bytes $start-${start + part.size - 1}/${content.size}")
                .setBody(Buffer().write(part))
        }

        private companion object {
            val RANGE = Regex("""bytes=(\d+)-(\d*)""")
            val TYPES =
                mapOf(
                    "mp4" to "video/mp4",
                    "m4a" to "audio/mp4",
                    "webm" to "audio/webm",
                    "png" to "image/png",
                    "jpg" to "image/jpeg",
                    "vtt" to "text/vtt",
                    "html" to "text/html",
                    "xml" to "application/rss+xml",
                )
        }
    }

    companion object {
        @ClassRule @JvmField val temporary = TemporaryFolder()

        private val json = Json { ignoreUnknownKeys = true }
        private val server = MediaServer()
        private val environment = WITHOUT_PROXY

        private val SMALL_WITH_SOUND
            get() =
                """{"format_id":"18","url":"${url("small.mp4")}","ext":"mp4","height":360,
                    "vcodec":"avc1.42001E","acodec":"mp4a.40.2","protocol":"https","quality":5,
                    "language":"en","language_preference":10}"""

        private const val FOR_SOUND = "--extract-audio --audio-format wav"

        private const val PLUGIN =
            """
from yt_dlp.extractor.common import InfoExtractor

class SelkieTestIE(InfoExtractor):
    _VALID_URL = r'(?P<server>http://127\.0\.0\.1:\d+)/plugin/(?P<id>\d+)'

    def _get_subtitles(self, url):
        return {'en': [{'url': url, 'ext': 'vtt'}]}

    def _get_automatic_captions(self, url):
        return {'de': [{'url': url, 'ext': 'vtt'}]}

    def _real_extract(self, url):
        server, video_id = self._match_valid_url(url).group('server', 'id')
        return {
            'id': video_id,
            'title': 'Plugin',
            'url': server + '/small.mp4',
            'subtitles': self.extract_subtitles(server + '/en.vtt'),
            'automatic_captions': self.extract_automatic_captions(server + '/en.vtt'),
        }
"""

        /** What people have told SponsorBlock about a video: there are two in it. */
        private const val ADVERTISEMENTS =
            """
from yt_dlp.postprocessor.sponsorblock import SponsorBlockPP

SponsorBlockPP._get_sponsor_segments = lambda *_: [
    {'segment': time, 'category': 'sponsor', 'actionType': 'skip', 'videoDuration': 6}
    for time in ([0, 1], [3, 4])]
"""

        /** What X says about three posts. Everything else is up to yt-dlp. */
        private const val X =
            """
from yt_dlp.extractor.twitter import TwitterIE

VIDEO = {'extended_entities': {'media': [{
    'type': 'video',
    'id_str': '7',
    'video_info': {'variants': [{'content_type': 'video/mp4', 'url': 'SERVERsmall.mp4'}]},
}]}}
LINK = {'entities': {'urls': [{'expanded_url': 'https://twitter.com/other/status/20'}]}}
POSTS = {'20': VIDEO, '21': {'quoted_status': VIDEO}, '22': LINK}

TwitterIE._extract_status = lambda self, number: {'full_text': 'Post ' + number, **POSTS[number]}
"""

        private const val FAKE_ARIA2C =
            """#!/usr/bin/env python3
import os, sys, urllib.request
arguments = sys.argv[1:]
if '-v' not in arguments:
    with open(os.path.join(os.path.dirname(__file__), 'arguments.txt'), 'w') as f:
        f.write('\n'.join(arguments))
    print('[#2089b0 40KiB/100KiB(40%) CN:1 DL:115KiB ETA:1s]', flush=True)
    folder = arguments[arguments.index('--dir') + 1]
    with open(os.path.join(folder, arguments[arguments.index('--out') + 1]), 'wb') as f:
        f.write(urllib.request.urlopen(arguments[-1]).read())
"""

        private fun url(name: String) = "http://127.0.0.1:${server.port}/$name"

        private fun RecordedRequest.file(): String =
            requestLine.split(' ')[1].replace(Regex("^http://[^/]+"), "")

        @BeforeClass
        @JvmStatic
        fun prepare() {
            need("Python 3", YT_DLP + "--version")
            // Comes with the Python in the app and writes the tags and covers of songs.
            need("The Python package mutagen", listOf("python3", "-c", "import mutagen"))
            need("ffmpeg", FFMPEG + "-version")

            val picture = "testsrc=d=6:r=10:s"
            val sound = listOf("-f", "lavfi", "-i", "sine=d=6")
            val mpeg4 = listOf("-c:v", "mpeg4", "-g", "10")
            generate("small.mp4", lavfi("$picture=320x180") + sound + mpeg4)
            generate("large.mp4", lavfi("$picture=640x360") + mpeg4)
            generate("large.webm", lavfi("$picture=640x360") + VP9)
            // Both have only two pictures at which a clip can begin.
            generate("rare.webm", lavfi("$picture=640x360") + VP9.dropLast(1) + "30")
            generate("rare.mp4", lavfi("$picture=640x360") + mpeg4.dropLast(1) + "30")
            generate("en.m4a", sound)
            generate("en.flac", sound)
            generate("de.webm", sound + listOf("-c:a", "libopus"))
            generate("cover.png", lavfi("$picture=320x180") + listOf("-frames:v", "1"))
            generate("cover.jpg", lavfi("$picture=320x180") + listOf("-frames:v", "1"))
            server.add("en.vtt", "WEBVTT\n\n00:00.000 --> 00:02.000\nHello\n".encodeToByteArray())
            val said = listOf("one", "two", "three", "four", "five", "six")
            val words = said.mapIndexed { second, word ->
                "00:0$second.000 --> 00:0${second + 1}.000\n$word\n"
            }
            server.add(
                "words.vtt",
                (listOf("WEBVTT\n") + words).joinToString("\n").encodeToByteArray(),
            )
            val paragraphs = said.mapIndexed { second, word ->
                """<p begin="00:00:0$second.000" end="00:00:0${second + 1}.000">$word</p>"""
            }
            server.add(
                "words.ttml",
                paragraphs
                    .joinToString("", """<tt xmlns="http://www.w3.org/ns/ttml"><body><div>""")
                    .plus("</div></body></tt>")
                    .encodeToByteArray(),
            )
            server.add("words.json", "[]".encodeToByteArray())
            server.start()
            server.add(
                "two.html",
                """
                <html><head><title>Holiday</title>
                <meta property="og:image" content="${url("cover.png")}"></head><body>
                <video src="${url("small.mp4")}"></video>
                <video src="${url("large.mp4")}"></video></body></html>
                """
                    .trimIndent()
                    .encodeToByteArray(),
            )
            server.add(
                "gaps.xml",
                """
                <?xml version="1.0"?><rss version="2.0"><channel><title>Gaps</title>
                <item><title>One</title><link>${url("small.mp4")}</link></item>
                <item><title>Two</title><link>${url("gone.mp4")}</link></item>
                <item><title>Three</title><link>${url("large.mp4")}</link></item>
                </channel></rss>
                """
                    .trimIndent()
                    .encodeToByteArray(),
            )
            server.add(
                "feed.xml",
                """
                <?xml version="1.0"?><rss version="2.0"><channel><title>Feed</title>
                <item><title>One</title><link>${url("small.mp4")}</link></item>
                <item><title>Two</title><link>${url("large.mp4")}</link></item>
                </channel></rss>
                """
                    .trimIndent()
                    .encodeToByteArray(),
            )
        }

        @AfterClass @JvmStatic fun stop() = server.stop()

        private val VP9 =
            listOf("-c:v", "libvpx-vp9", "-deadline", "realtime", "-cpu-used", "8", "-g", "10")

        private fun lavfi(source: String) = listOf("-f", "lavfi", "-i", source)

        private fun generate(name: String, options: List<String>) {
            val file = File(temporary.root, name)
            start(FFMPEG + options + file.path)
            server.add(name, file.readBytes())
        }
    }
}
