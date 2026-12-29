package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.GalleryDlErrors
import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.gallery.postJson
import app.brokoli5191.selkie.media.MediaType
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The lines of gallery-dl are from real runs of version 1.32.23. */
class PostRunnerTest {
    @get:Rule val temporary = TemporaryFolder()

    private lateinit var library: FakeMediaLibrary
    private lateinit var logs: TaskLogs
    private val connections = FakeConnections()
    private val history = mutableListOf<Pair<MediaInfo, List<String>>>()
    /** How many parts of the last post the history knows to be missing. */
    private var missing: Int? = null
    private var beforeRemembering = {}
    private val updates = RecordedUpdates()
    private var isOnline = true

    private val page = "https://site.test/post/7"

    @Before
    fun setUp() {
        library = FakeMediaLibrary(File(temporary.root, "staging"), File(temporary.root, "saved"))
        logs = TaskLogs(File(temporary.root, "logs"))
    }

    private fun runner(galleryDl: FakeGalleryDl): PostRunner {
        val arguments = GalleryDlArguments("ffmpeg", File("/cache"))
        return PostRunner(
            PostLookup(galleryDl, arguments, connections),
            PartDownloader(galleryDl, arguments, connections, isOnline = { isOnline }),
            library,
            logs,
            remember = { _, info, files, missing ->
                beforeRemembering()
                history += info to files
                this.missing = missing
            },
        )
    }

    private fun parts(vararg types: MediaType, page: String = this.page): List<PostPart> =
        types.mapIndexed { i, type ->
            PostPart(
                type = type,
                page = page,
                number = i + 1,
                position = types.take(i + 1).count { it == type },
                siblings = types.count { it == type },
            )
        }

    private fun task(
        parts: List<PostPart> = parts(MediaType.Image, MediaType.Image, MediaType.Audio),
        preferences: DownloadPreferences = DownloadPreferences(),
    ) =
        Task(
            url = page,
            job = Task.Job.Post(preferences, parts),
            info = MediaInfo(id = "7", extractor = "TikTok", title = "Garden"),
            id = "1",
        )

    private fun unknownTask(preferences: DownloadPreferences = DownloadPreferences()) =
        Task(url = page, job = Task.Job.Media(preferences), id = "1")

    private fun run(
        task: Task = task(),
        takesOver: Boolean = false,
        play: suspend FakeGalleryDl.Run.() -> ProcessOutput,
    ) = runBlocking { runner(FakeGalleryDl(play)).run(task, updates, takesOver) }

    private fun FakeGalleryDl.Run.begin() = print("@selkie@ begins")

    private fun FakeGalleryDl.Run.finish(extension: String, name: String = "001_x") {
        val file = File(valueOf("--directory"), "$name.$extension")
        file.writeText(name)
        print("@selkie@ finished ${file.path}")
    }

    private fun FakeGalleryDl.Run.succeed(extension: String) {
        begin()
        finish(extension)
    }

    /** For the two images and the song of [task]. */
    private fun FakeGalleryDl.Run.succeedWithAll() =
        listOf("jpg", "jpg", "mp3").forEach { succeed(it) }

    private fun FakeGalleryDl.Run.fail(reason: String) {
        begin()
        print("[downloader.http][warning] $reason")
        print("[download][error] Failed to download 002_x.jpg")
        print("@selkie@ failed")
    }

    /** For a video in fragments, which gallery-dl leaves to yt-dlp. */
    private fun FakeGalleryDl.Run.failWithoutFragment() {
        begin()
        val parts = File(valueOf("--directory"))
        for (ending in listOf("part", "ytdl", "part-Frag4.part")) {
            File(parts, "002_x.mp4.$ending").writeText(ending)
        }
        print("[downloader.ytdl][error] fragment 4 not found, unable to continue (2/1)")
        print("[download][error] Failed to download 002_x.mp4")
        print("@selkie@ failed")
    }

    private fun TaskRunner.Result.error() = (this as TaskRunner.Result.Failed).error

    private fun TaskRunner.Result.completed() = this as TaskRunner.Result.Completed

    private fun saved() = library.target.list().orEmpty().sorted()

    private fun stagingFolder() = library.staging("1", hidden = false).root

    @Test
    fun `saves the chosen parts under good names`() {
        val result = run {
            assertEquals("1,2,3", valueOf("--range"))
            assertEquals(page, arguments.last())
            succeed("jpg")
            succeed("webp")
            succeed("mp3")
            end()
        }

        val names = listOf("Garden [7] 1.jpg", "Garden [7] 2.webp", "Garden [7].mp3")
        assertEquals(names, saved())
        assertEquals(names.map { File(library.target, it).path }, result.completed().files)
        assertEquals(0, result.completed().missing)
        assertEquals("Garden", history.single().first.title)
        assertEquals(result.completed().files, history.single().second)
        assertFalse(stagingFolder().exists())
        assertEquals(0, connections.borrowed)
        assertEquals(false, library.saysAudioOnly)
    }

    @Test
    fun `leaves out what nobody has chosen`() {
        val parts = parts(MediaType.Image, MediaType.Image, MediaType.Image)

        run(task(listOf(parts[0], parts[2]))) {
            assertEquals("1,3", valueOf("--range"))
            succeed("jpg")
            succeed("jpg")
            end()
        }

        assertEquals(listOf("Garden [7] 1.jpg", "Garden [7] 3.jpg"), saved())
    }

    @Test
    fun `the progress is that of all parts together`() {
        run {
            succeed("jpg")
            begin()
            print("@selkie@ progress 50 1.5M")
            finish("jpg")
            begin()
            print("@selkie@ progress 100 1.04M")
            finish("mp3")
            end()
        }

        val downloads = updates.progress.filter { it.stage == Progress.Stage.Downloading }
        assertEquals(
            listOf(1f / 3, 0.5f, 2f / 3, 1f, 1f),
            downloads.map { it.fraction },
        )
        assertEquals(1_500_000L, downloads[1].bytesPerSecond)
        assertEquals(Progress.Stage.Processing, updates.progress.last().stage)
        assertEquals(1, updates.found.size)
    }

    @Test
    fun `only real messages get into the log`() {
        run {
            print("[tiktok][info] Solving JavaScript challenge")
            succeedWithAll()
            end()
        }

        assertEquals(listOf("[tiktok][info] Solving JavaScript challenge"), logs.read("1"))
    }

    @Test
    fun `asks for each page of its own`() {
        val other = "https://site.test/post/8"
        val parts = parts(MediaType.Image, MediaType.Image) + parts(MediaType.Video, page = other)
        val pages = mutableListOf<String>()

        run(task(parts)) {
            pages += arguments.last() + " " + valueOf("--range")
            repeat(valueOf("--range").split(',').size) {
                succeed(if (arguments.last() == other) "mp4" else "jpg")
            }
            end()
        }

        assertEquals(listOf("$page 1,2", "$other 1"), pages)
        assertEquals(3, saved().size)
    }

    // Links that nobody has looked at before

    @Test
    fun `looks at the post first if nobody has done that`() {
        val result =
            run(unknownTask()) {
                if ("--resolve-json" in arguments) {
                    answer(postJson("jpg", "mp3"))
                } else {
                    succeed("jpg")
                    succeed("mp3")
                }
                end()
            }

        assertEquals(listOf("Garden [7].jpg", "Garden [7].mp3"), saved())
        assertEquals(0, result.completed().missing)
        assertEquals(listOf(MediaType.Image, MediaType.Audio), updates.found.single().parts)
        assertEquals("TikTok", history.single().first.extractor)
    }

    @Test
    fun `takes only the music if somebody wants only that`() {
        run(unknownTask(DownloadPreferences(type = MediaType.Audio))) {
            if ("--resolve-json" in arguments) {
                answer(postJson("jpg", "mp3"))
            } else {
                assertEquals("2", valueOf("--range"))
                succeed("mp3")
            }
            end()
        }

        assertEquals(listOf("Garden [7].mp3"), saved())
    }

    @Test
    fun `says so if there is nothing or no music`() {
        val nothing =
            run(unknownTask()) {
                answer("[]")
                end()
            }
        val noMusic =
            run(unknownTask(DownloadPreferences(type = MediaType.Audio))) {
                answer(postJson("jpg"))
                end()
            }

        for (result in listOf(nothing, noMusic)) {
            assertEquals(ErrorCategory.NoVideoInPost, result.error().category)
            assertEquals(TaskError.Step.LookUp, result.error().step)
        }
    }

    @Test
    fun `the error of the lookup is the error of the task`() {
        val result =
            run(unknownTask()) {
                print("[instagram][warning] No session")
                // It tells the reason here and nowhere else.
                answer("""[[-1, {"error": "AuthRequired", "message": "cookies needed"}]]""")
                end()
            }

        assertEquals(ErrorCategory.LoginRequired, result.error().category)
        assertEquals(
            listOf(
                "[instagram][warning] No session",
                "[gallery-dl][error] AuthRequired: cookies needed",
            ),
            logs.read("1"),
        )
    }

    @Test
    fun `needs the component`() {
        val galleryDl = FakeGalleryDl { end() }
        galleryDl.version.value = null

        for (task in listOf(task(), unknownTask())) {
            val result = runBlocking { runner(galleryDl).run(task, updates) }
            assertEquals(ErrorCategory.ComponentMissing, result.error().category)
        }
    }

    @Test
    fun `goes on where yt-dlp has stopped but not with its files`() {
        library.staging("1", hidden = false).apply {
            create()
            File(media, "Garden [7].m4a").writeText("from yt-dlp")
        }
        logs.open("1").use { it.add("[TikTok] 7: Downloading webpage") }

        run(takesOver = true) {
            print("[tiktok][info] Hello")
            succeedWithAll()
            end()
        }

        assertEquals(3, saved().size)
        assertTrue(saved().none { it.endsWith("m4a") })
        assertEquals(
            listOf("[TikTok] 7: Downloading webpage", "[tiktok][info] Hello"),
            logs.read("1"),
        )
    }

    // What goes wrong

    @Test
    fun `saves the rest if one part is gone`() {
        val result = run {
            succeed("jpg")
            fail("'404 Not Found' for 'https://cdn.test/2.jpg'")
            succeed("mp3")
            end(4)
        }

        assertEquals(listOf("Garden [7] 1.jpg", "Garden [7].mp3"), saved())
        assertEquals(1, result.completed().missing)
        assertEquals(1, missing)
    }

    @Test
    fun `fails if all parts are gone`() {
        val result = run {
            repeat(3) { fail("'404 Not Found' for 'https://cdn.test/$it.jpg'") }
            end(4)
        }

        assertEquals(ErrorCategory.Unavailable, result.error().category)
        assertEquals(TaskError.Step.Download, result.error().step)
        assertTrue(history.isEmpty())
        assertTrue(stagingFolder().exists())
    }

    @Test
    fun `goes on where the connection was lost`() {
        val reason = "ConnectionError: ('Connection aborted.', ConnectionResetError(104))"
        val first = run {
            succeed("jpg")
            fail(reason)
            fail(reason)
            end(4)
        }
        assertEquals(ErrorCategory.Network, first.error().category)
        assertTrue(saved().isEmpty())

        val second = run {
            assertEquals("2,3", valueOf("--range"))
            succeed("jpg")
            succeed("mp3")
            end()
        }
        assertEquals(3, second.completed().files.size)
        assertEquals(1f / 3 * 2, updates.progress.first { it.fraction!! > 0.5f }.fraction!!, 0.01f)
    }

    @Test
    fun `a video in fragments begins anew because yt-dlp would leave one out`() {
        val left = mutableListOf<List<String>>()
        val result =
            run(task(parts(MediaType.Image, MediaType.Video))) {
                left += File(valueOf("--directory")).list().orEmpty().toList()
                if (left.size == 1) succeed("jpg")
                if (left.size < 3) {
                    failWithoutFragment()
                    end(4)
                } else {
                    assertEquals("2", valueOf("--range"))
                    succeed("mp4")
                    end()
                }
            }

        assertEquals(List(3) { emptyList<String>() }, left)
        assertEquals(0, result.completed().missing)
        assertEquals(listOf("Garden [7].jpg", "Garden [7].mp4"), saved())
    }

    @Test
    fun `gives up on a video in fragments after three attempts`() {
        var attempts = 0
        val result =
            run(task(parts(MediaType.Video))) {
                attempts++
                failWithoutFragment()
                end(4)
            }

        assertEquals(3, attempts)
        assertEquals(ErrorCategory.Network, result.error().category)
    }

    @Test
    fun `a picture is no video`() {
        val result =
            run(task(parts(MediaType.Image, MediaType.Video))) {
                succeed("jpg")
                begin()
                print(
                    "[downloader.ytdl][error] [generic] x: Unable to download webpage: " +
                        "HTTP Error 404: Not Found (caused by <HTTPError 404: Not Found>) (1/1)",
                )
                // On Pinterest, these are addresses of the picture before.
                print("[pinterest][info] Trying fallback URL #1")
                finish("jpg", "002_x")
                end()
            }

        assertEquals(1, result.completed().missing)
        assertEquals(listOf("Garden [7].jpg"), saved())
    }

    @Test
    fun `one dead server does not keep the other files back`() {
        val result = run {
            succeed("jpg")
            fail("ConnectTimeout: timed out")
            succeed("mp3")
            end(4)
        }

        assertEquals(1, result.completed().missing)
    }

    @Test
    fun `gives up on a part that fails twice while everything else works`() {
        val reason = "ConnectTimeout: timed out"
        val first = run {
            succeed("jpg")
            succeed("jpg")
            fail(reason)
            end(4)
        }
        assertEquals(ErrorCategory.Network, first.error().category)

        isOnline = false
        val offline = run {
            fail(reason)
            end(4)
        }
        assertEquals(ErrorCategory.Network, offline.error().category)

        isOnline = true
        val last = run {
            assertEquals("3", valueOf("--range"))
            fail(reason)
            end(4)
        }
        assertEquals(1, last.completed().missing)
        assertEquals(2, saved().size)
    }

    private val refusal = "'429 Too Many Requests' for 'https://cdn.test/3.mp3'"

    // Saving without it would also tell the queue that the website hands out something again.
    @Test
    fun `waits for the rest if the website asks for fewer requests`() {
        val first = run {
            succeed("jpg")
            succeed("jpg")
            fail(refusal)
            end(4)
        }
        val second = run {
            fail(refusal)
            end(4)
        }
        assertTrue(first.error().asksForBreak)
        assertTrue(second.error().asksForBreak)
        assertTrue(saved().isEmpty())

        val third = run {
            assertEquals("3", valueOf("--range"))
            succeed("mp3")
            end()
        }
        assertEquals(3, third.completed().files.size)
    }

    @Test
    fun `does not ask again at once if the website asks for fewer requests`() {
        var attempts = 0
        val result =
            run(task(parts(MediaType.Video))) {
                attempts++
                begin()
                print(
                    "[downloader.ytdl][error] [generic] x: Unable to download webpage: " +
                        "HTTP Error 429: Too Many Requests (caused by <HTTPError 429: Too Many " +
                        "Requests>) (1/1)",
                )
                print("[download][error] Failed to download 001_x.mp4")
                print("@selkie@ failed")
                end(4)
            }

        assertEquals(1, attempts)
        assertTrue(result.error().asksForBreak)
    }

    @Test
    fun `a full phone stops everything and nothing is lost`() {
        val pages = mutableListOf<String>()
        val parts =
            parts(MediaType.Image, MediaType.Image) +
                parts(MediaType.Image, page = "https://site.test/post/8")
        val result =
            run(task(parts)) {
                pages += arguments.last()
                succeed("jpg")
                fail("OSError: [Errno 28] No space left on device")
                end(4)
            }

        assertEquals(ErrorCategory.StorageFull, result.error().category)
        assertEquals(listOf(page), pages)
        assertTrue(File(stagingFolder(), "media/Garden [7] 1.jpg").exists())
    }

    @Test
    fun `a gallery-dl that no longer reacts can go on later`() {
        val result = run {
            succeed("jpg")
            begin()
            end(GalleryDlErrors.STALLED)
        }

        assertEquals(ErrorCategory.Network, result.error().category)
    }

    @Test
    fun `waits for the user if the website wants a login in the middle`() {
        run {
            succeed("jpg")
            fail("ConnectTimeout: timed out")
            end(4)
        }

        val result = run {
            print("[instagram][error] AuthRequired: 'authenticated cookies' required")
            end(16)
        }

        assertEquals(ErrorCategory.LoginRequired, result.error().category)
        assertTrue(File(stagingFolder(), "media/Garden [7] 1.jpg").exists())
    }

    @Test
    fun `saves what is there if the post is deleted in the middle`() {
        run {
            succeed("jpg")
            fail("ConnectTimeout: timed out")
            end(4)
        }

        val result = run {
            print("[tiktok][error] NotFoundError: Requested post could not be found")
            end(4)
        }

        assertEquals(2, result.completed().missing)
    }

    @Test
    fun `an error on one page does not stop the others`() {
        val other = "https://site.test/post/8"
        val parts = parts(MediaType.Image, MediaType.Image) + parts(MediaType.Video, page = other)

        val result =
            run(task(parts)) {
                if (arguments.last() == other) {
                    succeed("mp4")
                    end()
                } else {
                    fail("ConnectTimeout: timed out")
                    succeed("jpg")
                    end(4)
                }
            }

        assertEquals(1, result.completed().missing)
        assertEquals(2, saved().size)
    }

    @Test
    fun `the title can be changed`() {
        run(task(preferences = DownloadPreferences(title = "Mine"))) {
            succeedWithAll()
            end()
        }

        assertEquals("Mine [7] 1.jpg", saved().first())
        assertEquals("Mine", history.single().first.title)
    }

    @Test
    fun `keeps everything if the folder is gone`() {
        library.problem = IOException("/storage/x: Permission denied")

        val result = run {
            succeedWithAll()
            end()
        }

        assertEquals(ErrorCategory.FolderProblem, result.error().category)
        assertEquals(3, File(stagingFolder(), "media").list()?.size)
    }

    @Test
    fun `saved files without an entry in the history are named in the log`() {
        beforeRemembering = { throw IllegalStateException("database or disk is full") }

        val result = run {
            succeedWithAll()
            end()
        }

        assertEquals(3, result.completed().files.size)
        assertTrue("database or disk is full" in logs.read("1").joinToString())
    }

    @Test
    fun `leaves no trace in incognito mode`() {
        run(task(preferences = DownloadPreferences(incognito = true))) {
            succeedWithAll()
            end()
        }

        assertEquals(3, saved().size)
        assertTrue(history.isEmpty())
    }

    @Test
    fun `canceling keeps what is there`() = runBlocking {
        val isUnderWay = CompletableDeferred<Unit>()
        val runner =
            runner(
                FakeGalleryDl {
                    succeed("jpg")
                    isUnderWay.complete(Unit)
                    awaitCancellation()
                },
            )
        val job = launch { runner.run(task(), updates) }
        isUnderWay.await()

        job.cancelAndJoin()

        assertTrue(File(stagingFolder(), "media/Garden [7] 1.jpg").exists())
        assertEquals(0, connections.borrowed)
        assertTrue(saved().isEmpty())
    }
}
