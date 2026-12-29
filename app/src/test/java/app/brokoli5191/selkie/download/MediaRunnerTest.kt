package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The lines of yt-dlp are from real runs of version 2026.12.12. */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaRunnerTest {
    @get:Rule val temporary = TemporaryFolder()

    private var unfinished = File("")
    private val library by lazy {
        FakeMediaLibrary(unfinished, File(temporary.root, "saved"))
    }
    private val logs by lazy { TaskLogs(File(temporary.root, "logs")) }
    private val connections = FakeConnections()
    /** Earlier answers, by whether there were cookies for them. */
    private val known = mutableMapOf<Boolean, File>()
    private val history = mutableListOf<Pair<MediaInfo, List<String>>>()
    private val updates = RecordedUpdates()
    private var attempts = 0

    /** Brings a picture for each part that it is asked for. */
    private var galleryDl = FakeGalleryDl {
        for (number in valueOf("--range").split(',')) {
            val file = File(valueOf("--directory"), "$number.jpg")
            file.writeText(number)
            print("@selkie@ begins")
            print("@selkie@ finished ${file.path}")
        }
        end()
    }
    private var isOnline = true

    @Before
    fun setUp() {
        unfinished = File(temporary.root, "staging")
    }

    /** One run of yt-dlp, which can do what a real one does. */
    private inner class Run(val arguments: List<String>, private val onLine: (String) -> Boolean) {
        private val staging = library.staging("1", hidden = false)

        fun print(vararg lines: String) = lines.forEach { onLine(it) }

        fun announce(json: String) {
            print("""[info] Writing '{"info":%(.{id,title})j}' to: ${staging.info}""")
            staging.info.appendText(json + "\n")
        }

        fun finish(name: String) {
            print("[download] Destination: ${staging.parts}/$name")
            print(
                "selkie-transfer|0|finished|1|1|NA|NA|NA|NA|NA",
                "selkie-processing|MoveFiles|started|mp4",
            )
            File(staging.media, name).writeText(name)
        }

        fun fail(vararg errors: String): ProcessOutput {
            print(*errors)
            return ProcessOutput(1, stderr = errors.joinToString("\n"))
        }
    }

    private fun runner(
        ytDlp: FakeYtDlp,
        remember: Remember,
    ) =
        MediaRunner(
            ytDlp,
            YtDlpArguments("") { false },
            connections,
            LookupRetries({ true }),
            PartDownloader(
                galleryDl,
                GalleryDlArguments("ffmpeg", File("/cache")),
                connections,
                isOnline = { isOnline },
            ),
            library,
            logs,
            { _, _, isSignedIn -> known[isSignedIn] },
            remember,
        )

    private fun runner(ytDlp: FakeYtDlp) =
        runner(ytDlp) { _, info, files, _ -> history += info to files }

    private fun runner(play: suspend Run.() -> ProcessOutput) =
        runner(FakeYtDlp { arguments, onLine -> Run(arguments, onLine).play() })

    private fun task(
        preferences: DownloadPreferences = DownloadPreferences(),
        item: PlaylistItem? = null,
        info: MediaInfo = MediaInfo(),
        images: List<PostPart>? = null,
    ) =
        Task(
            "https://odd.test/x1",
            Task.Job.Media(preferences, item, images),
            info = info,
            id = "1",
        )

    /** The second and the third file of a post that begins with a video. */
    private val images =
        listOf(2, 3).map { number ->
            PostPart(
                type = MediaType.Image,
                page = "https://odd.test/x1",
                number = number,
                position = number - 1,
                siblings = 2,
            )
        }

    private suspend fun MediaRunner.run(task: Task = task()) = run(task, updates)

    private fun TaskRunner.Result.error() = (this as TaskRunner.Result.Failed).error

    private fun TaskRunner.Result.names() =
        (this as TaskRunner.Result.Completed).files.map { File(it).name }

    private fun video(title: String = "One", post: String = "", duration: Double? = null) =
        """{"info":{"id": "x1", "title": "$title", "extractor_key": "Odd", "format_id": "0", """ +
            """"ext": "mp4", "duration": $duration},"post":{$post},"formats":[]}"""

    private fun part(number: Int) =
        video(
            title = "Post ($number)",
            post = """"playlist_title": "Post", "playlist_autonumber": $number, "n_entries": 2""",
        )

    private fun stagingFolder() = library.staging("1", hidden = false).root

    @Test
    fun `saves a video and puts it into the history`() = runTest {
        val runner = runner {
            announce(video())
            finish("One.mp4")
            ProcessOutput(0)
        }

        val result = runner.run()

        assertEquals(listOf("One.mp4"), result.names())
        assertEquals("One", updates.found.single().title)
        val (info, files) = history.single()
        assertEquals("One", info.title)
        assertEquals((result as TaskRunner.Result.Completed).files, files)
        assertFalse(stagingFolder().exists())
        assertEquals(0, connections.borrowed)
    }

    @Test
    fun `a part of a video has its own length`() = runTest {
        val runner = runner {
            announce(video(duration = 60.0))
            finish("One [19-31].mp4")
            ProcessOutput(0)
        }

        runner.run(task(DownloadPreferences(clips = listOf(VideoClip(19, 31)))))

        assertEquals("In the list", 12, updates.found.single().duration)
        assertEquals("In the history", 12, history.single().first.duration)
    }

    // For example the first part of a live stream that has broken off.
    @Test
    fun `whoever has more files adds them before they are saved`() = runTest {
        val runner = runner {
            announce(video())
            finish("One.mp4")
            ProcessOutput(0)
        }
        val withMore =
            object : TaskRunner.Updates by updates {
                override suspend fun beforeSaving(log: TaskLogs.Log) {
                    val folder = library.staging("1", hidden = false).nextRecording()
                    folder.mkdirs()
                    File(folder, "Zero.mp4").writeText("Zero.mp4")
                    log.add("one more")
                }
            }

        val result = runner.run(task(), withMore)

        assertEquals(listOf("Zero.mp4", "One.mp4"), result.names())
        assertEquals("one more", logs.read("1").last())
    }

    @Test
    fun `incognito leaves no trace in the history`() = runTest {
        val runner = runner {
            announce(video())
            finish("One.mp4")
            ProcessOutput(0)
        }

        val result = runner.run(task(DownloadPreferences(incognito = true)))

        assertEquals(listOf("One.mp4"), result.names())
        assertTrue(history.isEmpty())
    }

    @Test
    fun `a post with several videos is one task with several files`() = runTest {
        val runner = runner {
            announce(part(1))
            finish("Post (1).mp4")
            announce(part(2))
            finish("Post (2).mp4")
            ProcessOutput(0)
        }

        val result = runner.run()

        assertEquals(listOf("Post (1).mp4", "Post (2).mp4"), result.names())
        assertEquals("Post", updates.found.single().title)
        assertEquals("Post", history.single().first.title)
        assertEquals(listOf(0.5f, 0.5f, 1f, null), updates.progress.map { it.fraction })
    }

    private fun oneVideo() = runner {
        announce(video())
        finish("One [x1].mp4")
        ProcessOutput(0)
    }

    @Test
    fun `brings the pictures next to a video`() = runTest {
        val result = oneVideo().run(task(images = images))

        assertEquals("2,3", galleryDl.calls.single().let { it[it.indexOf("--range") + 1] })
        // "Open" takes the first one.
        assertEquals(
            listOf("One [x1].mp4", "One [x1] 1.jpg", "One [x1] 2.jpg"),
            result.names(),
        )
        val (info, files) = history.single()
        assertEquals(listOf(MediaType.Video, MediaType.Image, MediaType.Image), info.parts)
        assertEquals(info.parts, files.map(MediaType::ofFile))
        assertEquals("The list says it from the beginning", listOf(info), updates.found)
        assertEquals("It does not have to find them again", images, updates.images)
        // Once the video is there, nobody can tell how much is left.
        assertEquals(listOf(1f, null, null, null), updates.progress.map { it.fraction })
        // Copying to an SD card takes a while, and that needs no network.
        assertEquals(Progress.Stage.Processing, updates.progress.last().stage)
    }

    private val tweet = "https://x.com/mira/status/20"

    /** The arguments for a post with pictures. */
    private suspend fun argumentsFor(info: MediaInfo, images: List<PostPart>?): List<String> {
        val message = "ERROR: Unsupported URL: https://odd.test/linked"
        val ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1, stderr = message) }
        val known = File(temporary.root, "known.json").apply { writeText("{}") }
        this.known[false] = known
        val task = task(info = info, images = images).copy(url = tweet)
        val error = runner(ytDlp).run(task).error()
        assertEquals(ErrorCategory.UnsupportedSite, error.category)
        return ytDlp.calls.single()
    }

    @Test
    fun `does not download what a post with pictures only links to`() = runTest {
        val arguments = argumentsFor(MediaInfo(), images)

        assertEquals("twitter,end", arguments[arguments.indexOf("--use-extractors") + 1])
        assertEquals("display_id=20", arguments[arguments.indexOf("--match-filters") + 1])
        // It can be the answer about the page behind that link.
        assertFalse("--load-info-json" in arguments)
    }

    @Test
    fun `downloads the video that somebody has seen, wherever it is`() = runTest {
        for (arguments in
            listOf(
                argumentsFor(MediaInfo(id = "x1", title = "One"), images),
                argumentsFor(MediaInfo(), images = emptyList()),
                argumentsFor(MediaInfo(), images = null),
            )) {
            assertFalse("--use-extractors" in arguments)
            assertFalse("--match-filters" in arguments)
            assertTrue("--load-info-json" in arguments)
        }
    }

    @Test
    fun `asks for no pictures if there is no video`() = runTest {
        val runner = runner { fail("ERROR: [Odd] x1: No video formats found!") }

        val error = runner.run(task(images = images)).error()

        assertEquals(TaskError.Step.LookUp, error.step)
        assertTrue(galleryDl.calls.isEmpty())
    }

    @Test
    fun `a video is worth saving without its pictures`() = runTest {
        val refused = FakeGalleryDl {
            print("[twitter][error] AuthRequired: 'authenticated cookies' required")
            end(16)
        }
        val removed = FakeGalleryDl { end() }.apply { version.value = null }

        for (program in listOf(refused, removed)) {
            galleryDl = program
            val result = oneVideo().run(task(images = images))
            assertEquals(listOf("One [x1].mp4"), result.names())
            assertEquals(2, (result as TaskRunner.Result.Completed).missing)
        }
    }

    @Test
    fun `waits with the video if the connection breaks before the pictures`() = runTest {
        val works = galleryDl
        galleryDl = FakeGalleryDl {
            print("[downloader.http][warning] Connection aborted. (1/1)")
            print("[download][error] Failed to download 2.jpg")
            print("@selkie@ failed")
            end(4)
        }
        isOnline = false

        val error = oneVideo().run(task(images = images)).error()

        assertEquals(ErrorCategory.Network, error.category)
        assertTrue(File(library.staging("1", hidden = false).media, "One [x1].mp4").exists())
        assertTrue(history.isEmpty())

        galleryDl = works
        assertEquals(3, oneVideo().run(task(images = images)).names().size)
    }

    private val inArchive = "[download] x1: One has already been recorded in the archive"

    @Test
    fun `brings the pictures even if the archive hides the video from the first attempt`() =
        runTest {
            val staging = library.staging("1", hidden = false).apply { create() }
            File(staging.media, "One [x1].mp4").writeText("from the first attempt")
            val info = MediaInfo(id = "x1", title = "One").withImages(images)

            val result = runner {
                ProcessOutput(0, inArchive)
            }
                .run(task(info = info, images = images))

            assertEquals(
                listOf("One [x1].mp4", "One [x1] 1.jpg", "One [x1] 2.jpg"),
                result.names(),
            )
            assertEquals(info, history.single().first)
        }

    @Test
    fun `the pictures do not replace a video from the archive`() = runTest {
        val result = runner { ProcessOutput(0, inArchive) }.run(task(images = images))

        assertEquals(ErrorCategory.AlreadyInArchive, result.error().category)
        assertTrue(galleryDl.calls.isEmpty())
    }

    @Test
    fun `a song next to pictures is still a song`() = runTest {
        val runner = runner {
            announce(video().replace(""""ext": "mp4"""", """"ext": "webm", "vcodec": "none""""))
            finish("One.webm")
            ProcessOutput(0)
        }

        runner.run(task(images = images))

        assertEquals(true, library.saysAudioOnly)
        val types = listOf(MediaType.Audio, MediaType.Image, MediaType.Image)
        assertEquals(types, updates.found.single().parts)
    }

    @Test
    fun `says that a song has no picture`() = runTest {
        val runner = runner {
            announce(video().replace(""""ext": "mp4"""", """"ext": "webm", "vcodec": "none""""))
            finish("One.webm")
            ProcessOutput(0)
        }

        runner.run()

        assertEquals(true, library.saysAudioOnly)
    }

    @Test
    fun `tries again once without SponsorBlock if that is down`() = runTest {
        val ytDlp = FakeYtDlp { arguments, onLine ->
            with(Run(arguments, onLine)) {
                if ("--sponsorblock-remove" in arguments) {
                    fail(
                        "ERROR: Preprocessing: Unable to communicate with SponsorBlock API: <urlopen>",
                    )
                } else {
                    announce(video())
                    finish("One.mp4")
                    ProcessOutput(0)
                }
            }
        }

        val result = runner(ytDlp).run(task(DownloadPreferences(sponsorBlock = "sponsor")))

        assertEquals(2, ytDlp.calls.size)
        assertEquals(listOf("One.mp4"), result.names())
        assertEquals("One", history.single().first.title)
        assertTrue(logs.read("1").any { "SponsorBlock API" in it })
    }

    /** A step that begins and never ends. Only the last line of ffmpeg gets this far. */
    private fun Run.failAt(step: String, stage: String): ProcessOutput {
        print("selkie-processing|$step|started|mp4")
        return fail("ERROR: $stage: Conversion failed!")
    }

    private val song = task(DownloadPreferences(type = MediaType.Audio))

    @Test
    fun `a song is worth saving without its cover`() = runTest {
        val ytDlp = FakeYtDlp { arguments, onLine ->
            with(Run(arguments, onLine)) {
                announce(video())
                when {
                    "--convert-thumbnails" in arguments ->
                        failAt("ThumbnailsConvertor", "Preprocessing")

                    "--embed-thumbnail" in arguments -> failAt("EmbedThumbnail", "Postprocessing")
                    else -> {
                        finish("One.mp3")
                        ProcessOutput(0)
                    }
                }
            }
        }

        val result = runner(ytDlp).run(song)

        assertEquals(listOf("One.mp3"), result.names())
        assertTrue("It still has its tags", "--embed-metadata" in ytDlp.calls.last())
        assertEquals(
            listOf(
                "[selkie] Converting the cover has failed, trying again without it",
                "[selkie] Embedding the cover has failed, trying again without it",
            ),
            logs.read("1").filter { it.startsWith("[selkie]") },
        )
    }

    // Without an earlier answer, yt-dlp finishes the file in spite of such an error.
    @Test
    fun `the archive does not hide what the first attempt has said about a song`() = runTest {
        val ytDlp = FakeYtDlp { arguments, onLine ->
            with(Run(arguments, onLine)) {
                if ("--convert-thumbnails" in arguments) {
                    announce(video())
                    val output = failAt("ThumbnailsConvertor", "Preprocessing")
                    finish("One.mp3")
                    output
                } else {
                    ProcessOutput(0, inArchive)
                }
            }
        }

        val result = runner(ytDlp).run(song)

        assertEquals(listOf("One.mp3"), result.names())
        assertEquals("One", history.single().first.title)
    }

    @Test
    fun `a cover that is there has no part in what fails later`() = runTest {
        val runner = runner {
            attempts++
            announce(video())
            print("selkie-processing|ThumbnailsConvertor|started|mp4")
            print("selkie-processing|ThumbnailsConvertor|finished|mp4")
            failAt("Metadata", "Postprocessing")
        }

        assertEquals(ErrorCategory.Unknown, runner.run(song).error().category)
        assertEquals(1, attempts)
    }

    // yt-dlp takes what is there, so Retry would end in the same way for ever.
    @Test
    fun `parts that ffmpeg cannot use are not kept`() = runTest {
        suspend fun keepsPartAfter(reason: String): Boolean {
            val part = File(library.staging("1", hidden = false).parts, "One.f1.mp4")
            val runner = runner {
                announce(video())
                part.writeText("a part")
                print("selkie-processing|Merger|started|mp4")
                fail("ERROR: Postprocessing: $reason")
            }
            runner.run(task()).error()
            return part.exists()
        }

        assertFalse(keepsPartAfter("Invalid data found when processing input"))
        // Nothing is wrong with them, and nobody wants to download gigabytes twice.
        assertTrue(keepsPartAfter("No space left on device"))
        assertTrue(keepsPartAfter("ffprobe and ffmpeg not found. Please install"))
        assertTrue(keepsPartAfter("frame=  240 fps=0.0 q=-1.0 size=    1024kB time=00:00:08.00"))
    }

    @Test
    fun `does not try again if something else is wrong`() = runTest {
        val ytDlp = FakeYtDlp { arguments, onLine ->
            Run(arguments, onLine).fail("ERROR: [odd] x1: Video unavailable")
        }

        val result = runner(ytDlp).run(task(DownloadPreferences(sponsorBlock = "sponsor")))

        assertEquals(1, ytDlp.calls.size)
        assertEquals(ErrorCategory.Unavailable, result.error().category)
    }

    /** yt-dlp has downloaded everything, but ffmpeg cannot work with the file. */
    private fun Run.failWithUnknownFile(content: String): ProcessOutput {
        val name = "One.unknown_video"
        print("[download] Destination: ${library.staging("1", hidden = false).parts}/$name")
        File(library.staging("1", hidden = false).parts, name).writeText(content)
        return fail("ERROR: Postprocessing: Error opening output files: Invalid argument")
    }

    @Test
    fun `a file has the ending of its content if nobody says what it is`() = runTest {
        val result = runner {
            announce(video())
            failWithUnknownFile("GIF89a")
        }
            .run()

        assertEquals(listOf("One.gif"), result.names())
        assertEquals(listOf(MediaType.Image), history.single().second.map(MediaType::ofFile))
        assertFalse(stagingFolder().exists())
    }

    @Test
    fun `a file that is neither a picture nor a video nor sound stays an error`() = runTest {
        val result = runner {
            announce(video())
            failWithUnknownFile("%PDF-1.7")
        }
            .run()

        assertEquals(ErrorCategory.Unknown, result.error().category)
        assertTrue(history.isEmpty())
    }

    @Test
    fun `the first file of several is not all of them`() = runTest {
        val result = runner {
            announce(part(1))
            failWithUnknownFile("GIF89a")
        }
            .run()

        assertEquals(ErrorCategory.Unknown, result.error().category)
    }

    @Test
    fun `whoever wants music does not get a picture`() = runTest {
        val result = runner {
            announce(video())
            failWithUnknownFile("GIF89a")
        }
            .run(task(DownloadPreferences(type = MediaType.Audio)))

        assertEquals(ErrorCategory.Unknown, result.error().category)
    }

    /** yt-dlp has one part of a video or both, and cannot join them. */
    private fun Run.failAtJoining(parts: Int, reason: String): ProcessOutput {
        (1..parts).forEach {
            announce(part(it))
            finish("Part $it.mp4")
            print("selkie-processing|MoveFiles|finished|mp4")
        }
        print("selkie-processing|Concat|started|mp4")
        return fail("ERROR: $reason")
    }

    @Test
    fun `parts that do not fit together are saved one by one`() = runTest {
        val runner = runner {
            attempts++
            failAtJoining(
                parts = 2,
                "The files have different streams/codecs and cannot be concatenated. Either " +
                    "select different formats or --recode-video them to a common format",
            )
        }

        assertEquals(listOf("Part 1.mp4", "Part 2.mp4"), runner.run().names())
        assertEquals("Post", history.single().first.title)
        assertEquals("Everything is there already", 1, attempts)
    }

    @Test
    fun `a video of which a part is missing is not saved`() = runTest {
        val runner = runner {
            failAtJoining(parts = 1, "Aborting concatenation because some downloads failed")
        }

        assertEquals(ErrorCategory.Unknown, runner.run().error().category)
        assertTrue(history.isEmpty())
    }

    // One file of them needs as much space as all of them together.
    @Test
    fun `the parts wait for more space to be joined`() = runTest {
        var error = "[Errno 28] No space left on device"
        val media = library.staging("1", hidden = false).media
        val runner = runner {
            File(media, "One.mp4").writeText("half of it")
            File(media, "One.mp4.concat").writeText("file 'Part 1.mp4'")
            failAtJoining(parts = 2, error)
        }

        assertEquals(ErrorCategory.StorageFull, runner.run().error().category)
        assertTrue(media.list()!!.toList().containsAll(listOf("Part 1.mp4", "Part 2.mp4")))

        error = "Error opening output files: Invalid argument"
        assertEquals(listOf("Part 1.mp4", "Part 2.mp4"), runner.run().names())
    }

    /** An unfinished file, as yt-dlp leaves it behind. */
    private fun leaveParts() {
        File(library.staging("1", hidden = false).parts, "One.mp4.part").writeText("On")
    }

    private fun parts() = library.staging("1", hidden = false).parts.list().orEmpty().toList()

    /** yt-dlp is stopped before it can say more. */
    private fun Run.lacksFragment(): ProcessOutput {
        repeat(10) {
            print(
                "[download] Got error: HTTP Error 404: Not Found. Retrying fragment 8 ($it/10)...",
            )
        }
        return fail("ERROR: fragment 8 not found, unable to continue")
    }

    @Test
    fun `goes on without a fragment that the website does not have`() = runTest {
        known[false] = temporary.newFile("known.json")
        val left = mutableListOf<List<String>>()
        val ytDlp = FakeYtDlp { arguments, onLine ->
            with(Run(arguments, onLine)) {
                announce(video())
                if ("--abort-on-unavailable-fragments" in arguments) {
                    leaveParts()
                    lacksFragment()
                } else {
                    left += parts()
                    finish("One.mp4")
                    ProcessOutput(0)
                }
            }
        }

        val result = runner(ytDlp).run()

        assertEquals(listOf("One.mp4"), result.names())
        assertEquals("It goes on from there", listOf(listOf("One.mp4.part")), left)
        assertEquals(
            "The old links may be the reason",
            listOf(true, false),
            ytDlp.calls.map { "--load-info-json" in it },
        )
    }

    @Test
    fun `goes without everything that has failed, and only once`() = runTest {
        connections.settings = ConnectionSettings(useAria2c = true)
        val ytDlp = FakeYtDlp { arguments, onLine ->
            with(Run(arguments, onLine)) {
                announce(video())
                when {
                    "--sponsorblock-remove" in arguments ->
                        fail("ERROR: Preprocessing: Unable to communicate with SponsorBlock API: x")

                    "--downloader" in arguments -> fail("ERROR: aria2c exited with code 22")
                    else -> lacksFragment()
                }
            }
        }

        val result = runner(ytDlp).run(task(DownloadPreferences(sponsorBlock = "sponsor")))

        assertEquals(ErrorCategory.Unknown, result.error().category)
        assertEquals(
            listOf(true, false, false, false),
            ytDlp.calls.map { "--sponsorblock-remove" in it },
        )
        assertEquals(listOf(true, true, false, false), ytDlp.calls.map { "--downloader" in it })
        assertEquals(
            listOf(true, true, true, false),
            ytDlp.calls.map { "--abort-on-unavailable-fragments" in it },
        )
    }

    @Test
    fun `yt-dlp may be too old for a website that refuses the video`() = runTest {
        val whole = runner {
            announce(video())
            fail("ERROR: unable to download video data: HTTP Error 403: Forbidden")
        }
        val inFragments = runner {
            announce(video())
            for (number in 1..2) {
                print(
                    "[download] Got error: HTTP Error 403: Forbidden. Retrying fragment $number " +
                        "(10/10)...",
                    "[download] fragment not found; Skipping fragment $number ...",
                )
            }
            finish("One.mp4")
            ProcessOutput(0)
        }
        val byAria2c = runner {
            announce(video())
            fail("ERROR: aria2c exited with code 22")
                .copy(
                    stdout =
                        "Exception: [HttpSkipResponseCommand.cc:239] errorCode=22 The response " +
                            "status is not successful. status=403",
                )
        }

        for (runner in listOf(whole, inFragments, byAria2c)) {
            val error = runner.run().error()
            assertEquals(ErrorCategory.Unknown, error.category)
            assertTrue(error.message, error.mayBeOutdated)
        }
    }

    @Test
    fun `a website can ask for fewer requests`() = runTest {
        val refusal = "HTTP Error 429: Too Many Requests"
        val page = runner { fail("ERROR: [odd] 1: Unable to download webpage: $refusal") }
        val file = runner {
            announce(video())
            // aria2c has less to say about it, so yt-dlp asks for the file itself.
            if ("--downloader" in arguments) fail("ERROR: aria2c exited with code 22")
            else fail("ERROR: unable to download video data: $refusal")
        }
        val down = runner { fail("ERROR: [odd] 1: Unable to download webpage: HTTP Error 502") }

        assertEquals(
            listOf(true, true, false),
            listOf(page, file, down).map { it.run().error().asksForBreak },
        )
    }

    @Test
    fun `stops the program as soon as a part of the video is missing`() = runTest {
        val gap = "[hls @ 0x561601f7b740] Segment 7 of playlist 0 failed too many times, skipping"
        val runner = runner {
            announce(video())
            leaveParts()
            print(gap)
            finish("One.mp4")
            ProcessOutput(0)
        }

        val error = runner.run().error()

        assertEquals(ErrorCategory.Network, error.category)
        assertEquals(TaskError.Step.Download, error.step)
        assertEquals(gap, error.message)
        assertEquals(emptyList<String>(), parts())
        assertTrue(library.staging("1", hidden = false).media.list().orEmpty().isEmpty())
        assertTrue(history.isEmpty())
    }

    // ffmpeg can be done before anybody has read what it said.
    @Test
    fun `a file that was finished with a gap does not count`() = runTest {
        val left = mutableListOf<List<String>>()
        val runner = runner {
            left += library.staging("1", hidden = false).media.list()!!.toList()
            announce(video())
            finish("One.mp4")
            print("[https @ 0x557fdcfd0540] HTTP error 404 Not Found")
            print("[hls @ 0x561601f7b740] Segment 7 of playlist 0 failed too many times, skipping")
            ProcessOutput(0)
        }

        assertEquals(listOf("One.mp4"), runner.run().names())
        assertEquals(listOf(emptyList<String>(), emptyList()), left)
    }

    // Nobody uses the connection after the last piece, so ffmpeg does not say any more about it.
    @Test
    fun `does not save a clip that has lost its end`() = runTest {
        val broken = "[tls @ 0x7f7837e27a00] IO error: Connection reset by peer"
        val runner = runner {
            announce(video())
            print(broken)
            finish("One.mp4")
            ProcessOutput(0)
        }

        val error = runner.run().error()

        assertEquals(ErrorCategory.Network, error.category)
        assertEquals(broken, error.message)
        assertTrue(library.staging("1", hidden = false).media.list().orEmpty().isEmpty())
        assertTrue(history.isEmpty())
    }

    private val stream = video().replace("\"ext\"", "\"is_live\": true, \"ext\"")

    @Test
    fun `a live stream may have gaps`() = runTest {
        val runner = runner {
            announce(stream)
            print("[hls @ 0x561601f7b740] Segment 7 of playlist 0 failed too many times, skipping")
            finish("One.mp4")
            ProcessOutput(0)
        }

        assertEquals(listOf("One.mp4"), runner.run().names())
    }

    // ffmpeg would say that all went well.
    @Test
    fun `the end of a connection is not the end of a live stream`() = runTest {
        val runner = runner {
            announce(stream)
            leaveParts()
            print("[hls @ 0x561601f7b740] Failed to reload playlist 0")
            finish("One.mp4")
            ProcessOutput(0)
        }

        assertEquals(ErrorCategory.Network, runner.run().error().category)
        assertEquals(listOf("One.mp4.part"), parts())
        assertTrue(history.isEmpty())
    }

    // LiveRunner keeps what there is. Another attempt would find it, and then the task is done.
    @Test
    fun `a live stream goes on although its cover has failed`() = runTest {
        val runner = runner {
            attempts++
            announce(stream)
            failAt("ThumbnailsConvertor", "Preprocessing")
            leaveParts()
            print("[hls @ 0x561601f7b740] Failed to reload playlist 0")
            ProcessOutput(0)
        }

        assertEquals(ErrorCategory.Network, runner.run(song).error().category)
        assertEquals(listOf("One.mp4.part"), parts())
        assertEquals(1, attempts)
    }

    private val asksAgain =
        "WARNING: The info failed to download: ERROR: Postprocessing: Conversion failed!; " +
            "trying with URL https://odd.test/x1"

    // By then, the website often has only the last seconds of the stream.
    @Test
    fun `a recording does not make way for what the website has left`() = runTest {
        val runner = runner {
            attempts++
            announce(stream)
            leaveParts()
            print("size=    1024kB time=00:20:26.10 bitrate= 128.0kbits/s speed=   1x")
            failAt("EmbedThumbnail", "Postprocessing")
            print(asksAgain)
            announce(video())
            finish("Its end.mp4")
            ProcessOutput(0)
        }

        val error = runner.run(song).error()

        assertEquals("ERROR: Postprocessing: Conversion failed!", error.message)
        assertEquals(listOf("One.mp4.part"), parts())
        assertEquals(1, attempts)
    }

    @Test
    fun `yt-dlp may ask again if there is nothing of a live stream yet`() = runTest {
        val runner = runner {
            announce(stream)
            print("ERROR: ffmpeg exited with code 8", asksAgain)
            announce(stream)
            finish("One.mp4")
            ProcessOutput(0)
        }

        assertEquals(listOf("One.mp4"), runner.run().names())
    }

    /** Internet radio. yt-dlp says the same about a file until the server has answered. */
    private val radio =
        """{"info":{"id": "radio", "title": "One", "extractor_key": "Generic", """ +
            """"format_id": "mpeg", "ext": "mp3", "vcodec": "none", "acodec": "mp3"},""" +
            """"post":{},"formats":[]}"""

    // yt-dlp would begin anew in the same file.
    @Test
    fun `what has no end is live even if nobody says so`() = runTest {
        val runner = runner {
            announce(radio)
            leaveParts()
            print(
                "selkie-transfer|mpeg|downloading|1024|NA|NA|NA|NA|NA|NA",
                "selkie-transfer|mpeg|downloading|3072|NA|NA|NA|NA|16283.03|NA",
                "[download] Got error: The read operation timed out. Retrying (1/10)...",
            )
            finish("One.mp3")
            ProcessOutput(0)
        }

        assertEquals(ErrorCategory.Network, runner.run().error().category)
        assertEquals(listOf("One.mp4.part"), parts())
        assertEquals(listOf(false, true), updates.found.map { it.isLive })
        assertEquals("One", updates.found.last().title)
    }

    @Test
    fun `a file has an end if the server knows its size`() = runTest {
        val runner = runner {
            announce(radio)
            print(
                "selkie-transfer|mpeg|downloading|1024|73732|NA|NA|NA|NA|NA",
                "[download] Got error: The read operation timed out. Retrying (1/10)...",
            )
            finish("One.mp3")
            ProcessOutput(0)
        }

        assertEquals(listOf("One.mp3"), runner.run().names())
        assertFalse(updates.found.single().isLive)
        assertFalse(history.single().first.isLive)
    }

    @Test
    fun `what was only a file of unknown size is no recording in the history`() = runTest {
        val runner = runner {
            announce(radio)
            print("selkie-transfer|mpeg|downloading|1024|NA|NA|NA|NA|NA|NA")
            finish("One.mp3")
            ProcessOutput(0)
        }

        runner.run()
        val folder = library.staging("1", hidden = false).nextRecording().apply { mkdirs() }
        File(folder, "One.mp3").writeText("before the connection broke")
        runner.run()

        assertTrue(updates.found.last().isLive)
        assertEquals("The second time", listOf(false, true), history.map { it.first.isLive })
    }

    @Test
    fun `whoever goes on with internet radio does not ask whether it is live`() = runTest {
        val calls = mutableListOf<List<String>>()
        val runner = runner {
            calls += arguments
            announce(radio)
            fail("ERROR: unable to download video data: HTTP Error 503: Service Unavailable")
        }
        val info = MediaInfo(id = "radio", title = "One", isLive = true, isEndless = true)
        library.staging("1", hidden = false).nextRecording().mkdirs()

        runner.run(task(info = info).copy(recording = Task.Recording.Running))

        assertFalse("is_live" in calls.single())
        assertTrue("It is one even if there is nothing of it yet", updates.found.single().isLive)
    }

    @Test
    fun `whoever goes on with a live stream asks whether it still is one`() = runTest {
        val calls = mutableListOf<List<String>>()
        val runner = runner {
            calls += arguments
            fail("ERROR: [Odd] x1: This video is not available")
        }
        known[false] = File(temporary.root, "known.json").apply { writeText("{}") }
        val task = task(info = MediaInfo(id = "x1", title = "One", isLive = true))

        // The first time, every second counts.
        runner.run(task)
        library.staging("1", hidden = false).nextRecording().mkdirs()
        runner.run(task.copy(recording = Task.Recording.Running))

        assertEquals(listOf(true, false), calls.map { "--load-info-json" in it })
        assertEquals(listOf(false, true), calls.map { "is_live" in it })
        assertTrue(calls.all { command -> command.any { it.startsWith("ffmpeg_o:") } })
    }

    // They can be about anything, such as advertisements, and nobody has asked for all of them.
    @Test
    fun `stops at several videos on a page that yt-dlp does not know`() = runTest {
        var isOver = false
        val runner = runner {
            leaveParts()
            print(
                "[download] Downloading playlist: Holiday",
                "[generic] Playlist Holiday: Downloading 2 items of 2",
            )
            isOver = true
            announce(video())
            finish("One.mp4")
            ProcessOutput(0)
        }

        val error = runner.run().error()

        assertEquals(ErrorCategory.Playlist, error.category)
        assertFalse(isOver)
        assertEquals(emptyList<String>(), parts())
        assertEquals("Nobody has to know its name", 0, updates.found.size)

        val picked = PlaylistItem("Holiday", index = 1, isPicked = true)
        assertEquals(listOf("One.mp4"), runner.run(task(item = picked)).names())
    }

    @Test
    fun `a page may be called like the line about its videos`() = runTest {
        val runner = runner {
            print("[generic] Playlist of the week: Downloading webpage")
            announce(video())
            finish("One.mp4")
            ProcessOutput(0)
        }

        assertEquals(listOf("One.mp4"), runner.run().names())
    }

    @Test
    fun `keeps what there is of a video if the connection breaks`() = runTest {
        val runner = runner {
            announce(video())
            leaveParts()
            fail("ERROR: unable to download video data: The read operation timed out")
        }

        assertEquals(ErrorCategory.Network, runner.run().error().category)
        assertEquals(listOf("One.mp4.part"), parts())
    }

    // yt-dlp passes on what aria2c says on the same stream, and that is not the one for errors.
    @Test
    fun `hears from aria2c that the connection has broken`() = runTest {
        connections.settings = ConnectionSettings(useAria2c = true)
        val runner = runner {
            attempts++
            announce(video())
            leaveParts()
            fail("ERROR: aria2c exited with code 1")
                .copy(
                    stdout =
                        "Exception: [/aria2/src/SocketCore.cc:875] errorCode=1 Failed to receive " +
                            "data, cause: Connection reset by peer",
                )
        }

        assertEquals(ErrorCategory.Network, runner.run().error().category)
        assertEquals(listOf("One.mp4.part"), parts())
        assertEquals("Without aria2c, there is no connection either", 1, attempts)
    }

    // This is what aria2c says to HTTP 403 and to whatever else it does not like.
    @Test
    fun `tries again without aria2c if that has failed at something else`() = runTest {
        connections.settings = ConnectionSettings(useAria2c = true)
        val left = mutableListOf<List<String>>()
        val ytDlp = FakeYtDlp { arguments, onLine ->
            with(Run(arguments, onLine)) {
                left += parts()
                announce(video())
                if ("--downloader" in arguments) {
                    leaveParts()
                    File(library.staging("1", hidden = false).parts, "One.mp4.part.aria2")
                        .writeText("state")
                    fail("ERROR: aria2c exited with code 22")
                } else {
                    finish("One.mp4")
                    ProcessOutput(0)
                }
            }
        }

        val result = runner(ytDlp).run()

        assertEquals(listOf("One.mp4"), result.names())
        assertEquals(listOf(true, false), ytDlp.calls.map { "--downloader" in it })
        assertEquals("Nobody else can go on with its file", listOf<String>(), left.last())
        assertTrue("[selkie] aria2c has failed, trying again without it" in logs.read("1"))
    }

    @Test
    fun `only aria2c goes on with its unfinished files`() = runTest {
        val left = mutableListOf<Set<String>>()
        val runner = runner {
            announce(video())
            left += parts().toSet()
            fail("ERROR: unable to download video data: The read operation timed out")
        }
        val files = setOf("One.f1.mp4.part", "One.f1.mp4.part.aria2", "One.f2.m4a.part")
        val folder = library.staging("1", hidden = false).apply { create() }.parts
        files.forEach { File(folder, it).writeText(it) }

        connections.settings = ConnectionSettings(useAria2c = true)
        runner.run()
        connections.settings = ConnectionSettings()
        runner.run()

        assertEquals(listOf(files, setOf("One.f2.m4a.part")), left)
    }

    @Test
    fun `asks again if the connection breaks before the download has begun`() = runTest {
        val broken =
            "ERROR: [odd] x1: Unable to download webpage: [Errno 104] Connection reset by peer " +
                "(caused by TransportError('[Errno 104] Connection reset by peer'))"
        val ytDlp = FakeYtDlp { arguments, onLine ->
            with(Run(arguments, onLine)) {
                if (attempts++ < 2) return@with fail(broken)
                announce(video())
                finish("One.mp4")
                ProcessOutput(0)
            }
        }

        val result = runner(ytDlp).run()

        assertEquals(listOf("One.mp4"), result.names())
        assertEquals(3, ytDlp.calls.size)
    }

    @Test
    fun `yt-dlp itself goes on if the connection breaks during the download`() = runTest {
        val ytDlp = FakeYtDlp { arguments, onLine ->
            with(Run(arguments, onLine)) {
                announce(video())
                fail("ERROR: unable to download video data: The read operation timed out")
            }
        }

        val error = runner(ytDlp).run().error()

        assertEquals(ErrorCategory.Network, error.category)
        assertEquals(1, ytDlp.calls.size)
    }

    @Test
    fun `an error says which step has failed`() = runTest {
        val lookup = runner { fail("ERROR: [odd] x1: Video unavailable") }.run()
        val download = runner {
            announce(video())
            print("WARNING: something else")
            fail("ERROR: unable to download video data: HTTP Error 404: Not Found")
        }
            .run()

        assertEquals(TaskError.Step.LookUp, lookup.error().step)
        assertEquals("ERROR: [odd] x1: Video unavailable", lookup.error().message)
        assertEquals(TaskError.Step.Download, download.error().step)
        assertEquals(
            "ERROR: unable to download video data: HTTP Error 404: Not Found",
            download.error().message,
        )
        assertTrue(history.isEmpty())
    }

    @Test
    fun `an error that overtakes the announcement still belongs to the download`() = runTest {
        // yt-dlp prints them one after the other, but to two streams with a thread for each.
        val runner = runner {
            val output = fail("ERROR: unable to download video data: HTTP Error 404: Not Found")
            announce(video())
            output
        }

        assertEquals(TaskError.Step.Download, runner.run().error().step)
    }

    @Test
    fun `the message contains the reason and not only its consequence`() = runTest {
        // The first error begins with \r, which counts as the end of a line.
        val runner = runner {
            announce(video())
            fail(
                "ERROR: ",
                "[download] Got error: 5000 bytes read, 995000 more expected. Giving up",
                "ERROR: fragment 1 not found, unable to continue",
            )
        }

        val message = runner.run().error().message

        assertTrue(message, "Got error: 5000 bytes read" in message)
    }

    @Test
    fun `the message does not contain the password of the proxy`() = runTest {
        val runner = runner {
            fail("ERROR: Failed to parse: http://user:secret@127.0.0.1:99999")
        }

        val message = runner.run().error().message

        assertFalse(message, "secret" in message)
    }

    @Test
    fun `a full phone is recognized while downloading`() = runTest {
        val runner = runner {
            announce(video())
            fail("ERROR: unable to write data: [Errno 28] No space left on device")
        }

        val error = runner.run().error()

        assertEquals(ErrorCategory.StorageFull, error.category)
        assertEquals(TaskError.Step.Download, error.step)
    }

    @Test
    fun `half a file makes room for others`() = runTest {
        val runner = runner {
            announce(video())
            val parts = library.staging("1", hidden = false).parts
            for (name in listOf("One.f137.mp4", "One.f140.m4a", "One.temp.mp4")) {
                File(parts, name).writeText(name)
            }
            fail("ERROR: Postprocessing: Error writing trailer: No space left on device")
        }

        assertEquals(ErrorCategory.StorageFull, runner.run().error().category)
        assertEquals(
            "The rest is for later",
            setOf("One.f137.mp4", "One.f140.m4a"),
            parts().toSet(),
        )
    }

    @Test
    fun `a missing folder is not a full one`() = runTest {
        // An SD card that is taken out has 0 bytes left as well.
        val runner = runner {
            announce(video())
            stagingFolder().deleteRecursively()
            fail("ERROR: Postprocessing: Conversion failed!")
        }

        assertNotEquals(ErrorCategory.StorageFull, runner.run().error().category)
    }

    @Test
    fun `a folder that cannot be created is a problem of the folder`() = runTest {
        // The user picked a folder that Selkie may not write to any more.
        unfinished = File("/proc/selkie")

        val result = runCatching { runner { ProcessOutput(0) }.run() }

        assertEquals(ErrorCategory.FolderProblem, result.getOrNull()?.error()?.category)
    }

    @Test
    fun `files that cannot be moved are kept for the next attempt`() = runTest {
        library.problem = IOException("write failed: ENOSPC (No space left on device)")
        val first = runner {
            announce(video())
            finish("One.mp4")
            ProcessOutput(0)
        }
            .run()

        assertEquals(ErrorCategory.StorageFull, first.error().category)
        assertEquals(TaskError.Step.Download, first.error().step)
        assertTrue(history.isEmpty())

        // The archive knows the video already, so yt-dlp has nothing to do.
        val second = runner {
            print("[download] x1: One has already been recorded in the archive")
            ProcessOutput(0)
        }
            .run(task(info = updates.found.single()))

        assertEquals(listOf("One.mp4"), second.names())
        assertEquals("One", history.single().first.title)
    }

    @Test
    fun `failing to move the files is never a failed lookup`() = runTest {
        library.problem = IOException("Permission denied: /storage/1234")
        val staging = library.staging("1", hidden = false).apply { create() }
        File(staging.media, "One.mp4").writeText("from the first attempt")

        val result = runner { ProcessOutput(0) }.run()

        assertEquals(TaskError.Step.Download, result.error().step)
    }

    @Test
    fun `a lost permission for the SD card is a problem of the folder`() = runTest {
        library.problem = SecurityException("Permission Denial: writing DocumentProvider")
        val runner = runner {
            announce(video())
            finish("One.mp4")
            ProcessOutput(0)
        }

        val result = runCatching { runner.run() }

        assertEquals(ErrorCategory.FolderProblem, result.getOrNull()?.error()?.category)
    }

    @Test
    fun `says that a video is in the archive`() = runTest {
        val stdout = "[download] x1: One has already been recorded in the archive"

        val result = runner { ProcessOutput(0, stdout) }.run()

        assertEquals(ErrorCategory.AlreadyInArchive, result.error().category)
    }

    @Test
    fun `does not download a playlist but says that it is one`() = runTest {
        val stdout =
            "[download] Downloading playlist: P\n" +
                "[odd] Playlist P: Downloading 2 items of 2\n" +
                "[download] Downloading item 1 of 2\n" +
                "[download] Downloading item 2 of 2\n" +
                "[download] Finished downloading playlist: P"

        val result = runner { ProcessOutput(0, stdout) }.run()

        assertEquals(ErrorCategory.Playlist, result.error().category)
        assertTrue(history.isEmpty())
    }

    // Both answers are real ones for stories on Instagram that are pictures.
    @Test
    fun `says that there is no video at all`() = runTest {
        val story =
            ProcessOutput(
                0,
                "[instagram:story] Extracting URL: https://www.instagram.com/stories/mira/1922949/",
                "WARNING: Extractor instagram:story returned nothing; please report this issue on " +
                    " https://github.com/yt-dlp/yt-dlp/issues?q= , filling out the appropriate " +
                    "issue template. Confirm you are on the latest version using  yt-dlp -U",
            )
        val stories =
            ProcessOutput(
                0,
                "[instagram:story] Extracting URL: https://www.instagram.com/stories/mira/\n" +
                    "[download] Downloading playlist: Story by mira\n" +
                    "[instagram:story] Playlist Story by mira: Downloading 0 items\n" +
                    "[download] Finished downloading playlist: Story by mira",
            )

        for (output in listOf(story, stories)) {
            val result = runner { output }.run()

            assertEquals(ErrorCategory.NoVideoInPost, result.error().category)
        }
    }

    @Test
    fun `a stream is not there any more if it is not live`() = runTest {
        val stdout =
            "[youtube] x1: Downloading webpage\n" +
                "[download] Otters does not pass filter (is_live), skipping .."

        val result = runner { ProcessOutput(0, stdout) }.run()

        assertEquals(ErrorCategory.Unavailable, result.error().category)
    }

    @Test
    fun `a playlist with one known video is still a playlist`() = runTest {
        val stdout =
            "[download] Downloading playlist: P\n" +
                "[odd] Playlist P: Downloading 2 items of 2\n" +
                "[download] x1: One has already been recorded in the archive\n" +
                "[download] Downloading item 2 of 2\n" +
                "[download] Finished downloading playlist: P"

        val result = runner { ProcessOutput(0, stdout) }.run()

        assertEquals(ErrorCategory.Playlist, result.error().category)
    }

    @Test
    fun `canceling keeps what is there and gives everything back`() = runTest {
        val runner = runner {
            announce(video())
            print("[download] Destination: One.mp4")
            File(library.staging("1", false).parts, "One.mp4.part").writeText("half")
            awaitCancellation()
        }
        var problem: Throwable? = null
        val job = launch { problem = runCatching { runner.run() }.exceptionOrNull() }
        runCurrent()

        job.cancelAndJoin()

        assertTrue(problem is CancellationException)
        assertTrue(File(library.staging("1", false).parts, "One.mp4.part").exists())
        assertEquals(listOf("[download] Destination: One.mp4"), logs.read("1"))
        assertEquals(0, connections.borrowed)
    }

    @Test
    fun `a saved file gets into the history although the task is canceled right then`() = runTest {
        val isRemembering = CompletableDeferred<Unit>()
        val database = CompletableDeferred<Unit>()
        val ytDlp = FakeYtDlp { arguments, onLine ->
            with(Run(arguments, onLine)) {
                announce(video())
                finish("One.mp4")
                ProcessOutput(0)
            }
        }
        val runner =
            runner(ytDlp) { _, info, files, _ ->
                isRemembering.complete(Unit)
                database.await()
                history += info to files
            }
        val job = launch { runner.run() }
        isRemembering.await()

        job.cancel()
        database.complete(Unit)
        job.join()

        // The file is in the folder of the user. Without an entry the app does not know it, and a
        // restart of the task downloads it a second time.
        assertTrue(File(library.target, "One.mp4").exists())
        assertEquals(1, history.size)
    }

    /** Downloads a video, but the first [failures] attempts to write the history go wrong. */
    private suspend fun runWithBrokenHistory(failures: Int): TaskRunner.Result {
        val ytDlp = FakeYtDlp { arguments, onLine ->
            with(Run(arguments, onLine)) {
                announce(video())
                finish("One.mp4")
                ProcessOutput(0)
            }
        }
        var tries = 0
        val runner =
            runner(ytDlp) { _, info, files, _ ->
                if (++tries <= failures) throw IllegalStateException("database or disk is full")
                history += info to files
            }
        return runner.run().also { assertEquals(2, tries) }
    }

    @Test
    fun `a history that cannot be written gets another chance`() = runTest {
        val result = runWithBrokenHistory(failures = 1)

        assertEquals(listOf("One.mp4"), result.names())
        assertEquals("One", history.single().first.title)
        assertTrue(logs.read("1").none { "[selkie]" in it })
    }

    @Test
    fun `a saved file without an entry in the history is named in the log`() = runTest {
        val result = runWithBrokenHistory(failures = 2)

        assertEquals("The file is there", listOf("One.mp4"), result.names())
        assertTrue(history.isEmpty())
        val line = logs.read("1").last()
        assertTrue(line, line.startsWith("[selkie] ") && "database or disk is full" in line)
    }

    @Test
    fun `a second attempt does not mix up its media with those of the first`() = runTest {
        runner {
            announce(part(1))
            finish("Post (1).mp4")
            announce(part(2))
            fail("ERROR: unable to download video data: HTTP Error 503: Busy")
        }
            .run()

        val result = runner {
            announce(part(1))
            print("[download] Post (1).mp4 has already been downloaded")
            announce(part(2))
            finish("Post (2).mp4")
            ProcessOutput(0)
        }
            .run()

        assertEquals(listOf("Post (1).mp4", "Post (2).mp4"), result.names())
        assertEquals("Post", history.single().first.title)
        assertEquals(1f, updates.progress.mapNotNull(Progress::fraction).last())
    }

    @Test
    fun `the log has the output without the progress and without secrets`() = runTest {
        val runner = runner {
            print("[debug] Proxy map: {'all': 'http://user:secret@127.0.0.1:1'}")
            announce(video())
            finish("One.mp4")
            ProcessOutput(0)
        }

        runner.run()

        val log = logs.read("1")
        assertEquals(2, log.size)
        assertEquals("[debug] Proxy map: {'all': 'http://***@127.0.0.1:1'}", log.first())
        assertTrue(log.last().startsWith("[download] Destination: "))
    }

    @Test
    fun `uses the earlier lookup but not for an entry of a playlist`() = runTest {
        known[false] = temporary.newFile("known.json")
        val ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1) }

        runner(ytDlp).run(task())
        runner(ytDlp).run(task(item = PlaylistItem("P", 2, isPicked = true)))

        assertTrue("--load-info-json" in ytDlp.calls[0])
        assertFalse("--load-info-json" in ytDlp.calls[1])
    }

    // The cookies are in the answer, and yt-dlp would send them again.
    @Test
    fun `an answer for somebody who was signed in is not used without cookies`() = runTest {
        known[true] = temporary.newFile("known.json")
        val ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1) }

        runner(ytDlp).run(task())
        connections.settings = ConnectionSettings(cookies = File("/cookies.txt"))
        runner(ytDlp).run(task())

        assertEquals(listOf(false, true), ytDlp.calls.map { "--load-info-json" in it })
    }

    // Somebody has signed out while yt-dlp was starting.
    @Test
    fun `asks the website if the earlier answer has vanished`() = runTest {
        val answer = temporary.newFile("known.json")
        known[false] = answer
        val ytDlp = FakeYtDlp { arguments, onLine ->
            if ("--load-info-json" in arguments) {
                answer.delete()
                ProcessOutput(1, stderr = "FileNotFoundError: [Errno 2] No such file: '$answer'")
            } else {
                Run(arguments, onLine).run {
                    announce(video())
                    finish("One [x1].mp4")
                    ProcessOutput(0)
                }
            }
        }

        val result = runner(ytDlp).run()

        assertEquals(listOf("One [x1].mp4"), result.names())
        assertEquals(listOf(true, false), ytDlp.calls.map { "--load-info-json" in it })
    }

    @Test
    fun `an error of the website is no reason to ask again`() = runTest {
        known[false] = temporary.newFile("known.json")
        val ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1, stderr = "ERROR: Private video") }

        runner(ytDlp).run()

        assertEquals(1, ytDlp.calls.size)
    }

    // The old answer comes from a yt-dlp that did not understand the website.
    @Test
    fun `asks the website again after yt-dlp was updated`() = runTest {
        known[false] = temporary.newFile("known.json")
        val ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1) }

        runner(ytDlp).run(task().copy(wasRepaired = true))

        assertFalse("--load-info-json" in ytDlp.calls.single())
    }

    @Test
    fun `nothing is left of a task that is taken out of the list`() = runTest {
        val runner = runner { fail("ERROR: broken") }
        val task = task(DownloadPreferences(type = MediaType.Audio))
        runner.run(task)

        runner.cleanUp(task)

        assertFalse(stagingFolder().exists())
        assertTrue(logs.read("1").isEmpty())
    }
}
