package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.gallery.postJson
import app.brokoli5191.selkie.history.SavedMedia
import app.brokoli5191.selkie.media.MediaType
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class JobRunnerTest {
    @get:Rule val temporary = TemporaryFolder()

    private val calls = mutableListOf<String>()
    private val updates = RecordedUpdates()
    private val logs by lazy { TaskLogs(File(temporary.root, "logs")) }
    private val library by lazy {
        FakeMediaLibrary(File(temporary.root, "staging"), File(temporary.root, "saved"))
    }

    /** The last one that did not go to gallery-dl. */
    private var task: Task? = null

    /** What yt-dlp would do. */
    private var media: suspend (TaskRunner.Updates) -> TaskRunner.Result = { DONE }
    private var galleryDl = FakeGalleryDl { end(64) }

    private inner class NamedRunner(
        private val name: String,
        private val work: suspend (TaskRunner.Updates) -> TaskRunner.Result,
    ) : TaskRunner {
        override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
            calls += "$name runs"
            this@JobRunnerTest.task = task
            logs.open(task.id).use { it.add("from $name") }
            return work(updates)
        }

        override suspend fun cleanUp(task: Task) {
            calls += "$name cleans up"
        }
    }

    private val runner by lazy {
        val connections = FakeConnections()
        val arguments = GalleryDlArguments("ffmpeg", File("/cache"))
        JobRunner(
            media = NamedRunner("media") { media(it) },
            posts =
                PostRunner(
                    PostLookup(galleryDl, arguments, connections),
                    PartDownloader(galleryDl, arguments, connections, isOnline = { true }),
                    library,
                    logs,
                    remember = { _, _, _, _ -> },
                ),
            commands = NamedRunner("command") { media(it) },
            logs = logs,
            savedMedia = { SavedMedia { link, info, type -> saved(link, info, type) } },
            sizeOf = { sizeOf(it) },
            isBlocked = { it == blocked },
            isProxyOut = { isProxyOut },
        )
    }

    private var blocked = ""
    private var isProxyOut = false
    private var sizeOf: (String) -> Long = { File(it).length() }

    /** What the history says. */
    private var saved: (link: String, info: MediaInfo, type: MediaType) -> Boolean = { _, _, _ ->
        false
    }

    private val tikTok = "https://vm.tiktok.com/ZGdhVtER2/"
    private val photo = "https://www.tiktok.com/@mira.garten/photo/7240000000000000630"
    private val tweet = "https://x.com/mira/status/20"
    private val thread = "https://www.reddit.com/r/garden/comments/2a00np/"

    private fun task(
        url: String = "https://odd.test/x1",
        preferences: DownloadPreferences = DownloadPreferences(),
        item: PlaylistItem? = null,
        info: MediaInfo = MediaInfo(),
        images: List<PostPart>? = null,
    ) = Task(url, Task.Job.Media(preferences, item, images), info = info, id = "1")

    /** How many pictures yt-dlp's runner shall bring as well. Null if nobody has told it. */
    private fun imagesNextToVideo() = (task?.job as Task.Job.Media).images?.size

    private fun run(task: Task) = runBlocking { runner.run(task, updates) }

    private fun fails(category: ErrorCategory): TaskRunner.Result =
        TaskRunner.Result.Failed(TaskError(category, "yt-dlp", TaskError.Step.LookUp))

    private fun galleryDlHas(vararg extensions: String) {
        galleryDl = FakeGalleryDl {
            if ("--resolve-json" in arguments) {
                answer(postJson(*extensions))
            } else {
                for (number in valueOf("--range").split(',')) {
                    val extension = extensions[number.toInt() - 1]
                    val file = File(valueOf("--directory"), "$number.$extension")
                    file.writeText(number)
                    print("@selkie@ begins")
                    print("@selkie@ finished ${file.path}")
                }
            }
            end()
        }
    }

    private fun TaskRunner.Result.names() =
        (this as TaskRunner.Result.Completed).files.map { File(it).name }

    private fun TaskRunner.Result.error() = (this as TaskRunner.Result.Failed).error

    private fun TaskRunner.Result.size() = (this as TaskRunner.Result.Completed).size

    private val music = MediaInfo(title = "Song", streams = listOf(MediaStream(audioCodec = "mp3")))

    @Test
    fun `every task gets to the runner for its job`() = runBlocking {
        val command = task().copy(job = Task.Job.Command(CommandTemplate(1, "Audio", "-x")))
        val post = task().copy(job = Task.Job.Post(DownloadPreferences(), emptyList()))

        for (task in listOf(task(), command)) runner.run(task, updates)
        for (task in listOf(task(), command, post)) runner.cleanUp(task)

        assertEquals(
            listOf(
                "media runs",
                "command runs",
                "media cleans up",
                "command cleans up",
                "media cleans up",
            ),
            calls,
        )
        assertTrue(galleryDl.calls.isEmpty())
    }

    @Test
    fun `says how large the files are, whoever has brought them`() {
        val command = task().copy(job = Task.Job.Command(CommandTemplate(1, "Audio", "-x")))
        val files =
            listOf("song.mp3" to 5, "cover.jpg" to 7).map { (name, size) ->
                temporary.newFile(name).apply { writeBytes(ByteArray(size)) }.path
            }
        media = { TaskRunner.Result.Completed(files) }
        galleryDlHas("jpg", "jpg", "jpg")

        val sizes = listOf(task(), command, task(photo)).map { run(it).size() }

        assertEquals(listOf(12L, 12L, 3L), sizes)
    }

    @Test
    fun `says nothing about the size if nobody can tell`() {
        assertNull(run(task()).size())
    }

    // Otherwise it would count as canceled, and nothing would lead to its files.
    @Test
    fun `a task is done even if somebody cancels it while its files are measured`() = runBlocking {
        lateinit var job: Job
        sizeOf = {
            job.cancel()
            5
        }
        var result: TaskRunner.Result? = null

        job = launch(start = CoroutineStart.LAZY) { result = runner.run(task(), updates) }
        job.join()

        assertTrue(job.isCancelled)
        assertEquals(5L, result?.size())
    }

    @Test
    fun `nothing starts that Android does not allow`() {
        blocked = "http://192.168.1.20/b.mp4"
        val command = Task.Job.Command(CommandTemplate(1, "Audio", "-x"))
        val links = "https://odd.test/a\n$blocked"

        for (task in listOf(task(blocked), task(links).copy(job = command))) {
            assertEquals(ErrorCategory.LocalNetwork, run(task).error().category)
        }

        assertTrue(calls.isEmpty())
    }

    @Test
    fun `the proxy is to blame if nobody answers there`() {
        val reasons =
            listOf(ErrorCategory.Network, ErrorCategory.Unknown, ErrorCategory.Unavailable)
        fun errors() = reasons.map { category ->
            val error = TaskError(category, "yt-dlp", TaskError.Step.LookUp)
            media = { TaskRunner.Result.Failed(error) }
            run(task("https://odd.test/a")).error()
        }

        assertEquals(reasons, errors().map { it.category })

        isProxyOut = true
        val unreachable = ErrorCategory.ProxyUnreachable
        assertEquals(
            listOf(unreachable, unreachable, ErrorCategory.Unavailable),
            errors().map { it.category },
        )
        assertEquals("What yt-dlp has said stays", "yt-dlp", errors()[0].message)
    }

    private val video = MediaInfo(id = "7", title = "Clip", streams = listOf(MediaStream("22")))

    /** Finds a video and downloads it. */
    private fun mediaHasVideo() {
        media = {
            it.found(video)
            calls += "media downloads"
            DONE
        }
    }

    @Test
    fun `stops as soon as it shows that the same is there already`() {
        mediaHasVideo()
        saved = { link, info, type ->
            link == "https://odd.test/x1" && info == video && type == MediaType.Video
        }

        assertEquals(ErrorCategory.AlreadySaved, run(task()).error().category)
        assertEquals(listOf("media runs"), calls)
        assertEquals("The list says what it is", listOf(video), updates.found)

        // The music of the same video is something else.
        val music = DownloadPreferences(type = MediaType.Audio)
        assertEquals(DONE, run(task(preferences = music)))
    }

    @Test
    fun `whoever has seen that something is there gets it again`() {
        mediaHasVideo()
        saved = { _, _, _ -> true }

        val item = PlaylistItem("Mix", index = 2, isPicked = false)
        val tasks =
            listOf(
                task(preferences = DownloadPreferences(again = true)),
                // These were chosen from a list or after a look at the video.
                task(item = item),
                task(info = video),
            )

        for (task in tasks) assertEquals(DONE, run(task))
    }

    @Test
    fun `a post is not saved twice either`() {
        galleryDlHas("jpg", "jpg")
        saved = { _, info, _ -> info.parts == listOf(MediaType.Image, MediaType.Image) }

        assertEquals(ErrorCategory.AlreadySaved, run(task(photo)).error().category)
        assertEquals("Only the question what is there", 1, galleryDl.calls.size)
    }

    @Test
    fun `an obvious photo link does not need yt-dlp`() {
        galleryDlHas("jpg", "jpg")

        assertEquals(2, run(task(photo)).names().size)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `yt-dlp stops when it has found only the music of a post`() {
        media = {
            it.found(music)
            error("It should have been stopped")
        }
        galleryDlHas("jpg", "mp3")

        val names = run(task(tikTok)).names()

        assertEquals(listOf("Garden [7].jpg", "Garden [7].mp3"), names)
        // Nobody sees the song in between.
        assertEquals(listOf("Garden"), updates.found.map { it.title })
    }

    @Test
    fun `yt-dlp goes on if the music is all that somebody wants`() {
        media = {
            it.found(music)
            DONE
        }

        assertEquals(DONE, run(task(tikTok, DownloadPreferences(type = MediaType.Audio))))
        assertEquals(DONE, run(task("https://soundcloud.com/mira/song")))
        assertTrue(galleryDl.calls.isEmpty())
    }

    @Test
    fun `a post without a video goes to gallery-dl`() {
        media = { fails(ErrorCategory.NoVideoInPost) }
        galleryDlHas("jpg")

        assertEquals(listOf("Garden [7].jpg"), run(task(thread)).names())
        assertEquals(listOf("from media"), logs.read("1"))
    }

    @Test
    fun `gallery-dl gets a chance where TikTok turns yt-dlp away`() {
        galleryDlHas("mp4")

        for (category in listOf(ErrorCategory.BrowserOnly, ErrorCategory.ExtractorBroken)) {
            media = { fails(category) }
            assertEquals("$category", listOf("Garden [7].mp4"), run(task(tikTok)).names())
        }
    }

    @Test
    fun `nobody gets a whole profile on TikTok by accident`() {
        galleryDlHas("mp4", "mp4")

        for (category in listOf(ErrorCategory.BrowserOnly, ErrorCategory.ExtractorBroken)) {
            media = { fails(category) }
            val result = run(task("https://www.tiktok.com/@mira.garten?lang=de"))
            assertEquals(category, result.error().category)
        }
        assertTrue(galleryDl.calls.isEmpty())
    }

    @Test
    fun `a link that nobody has looked at brings the pictures next to its video`() {
        mediaHasVideo()
        galleryDlHas("mp4", "jpg", "jpg")

        assertEquals(3, run(task(tweet)).names().size)
        assertTrue("yt-dlp would not mention them", calls.isEmpty())
    }

    @Test
    fun `a video that gallery-dl does not mention comes from yt-dlp`() {
        mediaHasVideo()
        galleryDlHas("jpg", "jpg")

        assertEquals(DONE, run(task(tweet)))
        assertEquals(2, imagesNextToVideo())
        assertEquals("Only the question what is there", 1, galleryDl.calls.size)
    }

    @Test
    fun `there are only pictures if yt-dlp finds no video next to them`() {
        val errors =
            listOf(
                ErrorCategory.NoVideoInPost,
                ErrorCategory.FormatUnavailable,
                ErrorCategory.LoginRequired,
                ErrorCategory.ExtractorBroken,
                ErrorCategory.BrowserOnly,
                ErrorCategory.Unknown,
                // Something from another website is in the post.
                ErrorCategory.UnsupportedSite,
                ErrorCategory.Drm,
                ErrorCategory.GeoBlocked,
                ErrorCategory.Playlist,
            )
        galleryDlHas("jpg", "jpg")

        for (category in errors) {
            media = { fails(category) }
            assertEquals("$category", 2, run(task(tweet)).names().size)
        }

        assertEquals("One question and one download each", errors.size * 2, galleryDl.calls.size)
    }

    // Many posts can quote the same video, and each of them has pictures of its own.
    @Test
    fun `pictures are new even if the video next to them is in the archive`() {
        galleryDlHas("jpg", "jpg")
        media = { fails(ErrorCategory.AlreadyInArchive) }

        assertEquals(2, run(task(tweet)).names().size)

        val seen = run(task(tweet, info = video)).error()
        assertEquals("Somebody wants this video", ErrorCategory.AlreadyInArchive, seen.category)
    }

    @Test
    fun `whoever has seen a video hears why it is missing`() {
        val errors =
            listOf(
                ErrorCategory.LoginRequired,
                ErrorCategory.Unavailable,
                ErrorCategory.FormatUnavailable,
                ErrorCategory.Unknown,
            )
        galleryDlHas("jpg", "jpg")

        for (category in errors) {
            media = { fails(category) }
            // Nobody has looked for pictures yet, or nobody wants them.
            for (images in listOf<List<PostPart>?>(null, emptyList())) {
                val error = run(task(tweet, info = video, images = images)).error()
                assertEquals(category, error.category)
            }
            assertTrue(run(task(tweet)) is TaskRunner.Result.Completed)
        }

        // This one leaves no doubt.
        media = { fails(ErrorCategory.NoVideoInPost) }
        assertEquals(2, run(task(tweet, info = video)).names().size)
    }

    @Test
    fun `another post with the same video has pictures of its own`() {
        galleryDlHas("jpg", "jpg")
        media = {
            it.found(video, listOf(PostPart(MediaType.Image, tweet, 1, position = 1, siblings = 1)))
            DONE
        }
        // Another post has shown the video. Nobody has shared this one before.
        saved = { _, info, _ -> info.id == video.id }

        assertEquals(DONE, run(task(tweet)))
        assertEquals("The list has the video", video.id, updates.found.last().id)

        saved = { link, _, _ -> link == tweet }
        assertEquals(ErrorCategory.AlreadySaved, run(task(tweet)).error().category)
    }

    // gallery-dl would throw away what there is of the video. The first message begins as if it
    // came
    // from an extractor, and the second one is everything that yt-dlp has said about a mirror.
    @Test
    fun `gallery-dl does not take over once yt-dlp has found the video`() {
        val errors =
            listOf(
                TaskError(
                    ErrorCategory.Network,
                    "[download] Got error: The read operation timed out. Giving up after 10 retries",
                    TaskError.Step.Download,
                ),
                TaskError(
                    ErrorCategory.AlreadyInArchive,
                    "[generic] Extracting URL: http://fxtwitter.com/mira/status/20",
                    TaskError.Step.LookUp,
                ),
            )
        galleryDlHas("mp4")

        for (error in errors) {
            media = { TaskRunner.Result.Failed(error) }
            assertEquals(error, run(task(tweet)).error())
        }
        assertTrue(galleryDl.calls.all { "--resolve-json" in it })
    }

    @Test
    fun `an error that says nothing about the post stays`() {
        galleryDlHas("jpg", "jpg")

        for (category in listOf(ErrorCategory.Network, ErrorCategory.StorageFull)) {
            media = { fails(category) }
            assertEquals(category, run(task(tweet)).error().category)
        }

        // There is a video, only something went wrong with it.
        val error = TaskError(ErrorCategory.Unknown, "yt-dlp", TaskError.Step.Download)
        media = { TaskRunner.Result.Failed(error) }
        assertEquals(error, run(task(tweet)).error())
    }

    @Test
    fun `nobody asks yt-dlp where gallery-dl sees every video`() {
        galleryDlHas("jpg", "jpg")

        assertEquals(2, run(task("https://www.instagram.com/p/BoHk1haB5tM/")).names().size)
        assertTrue(calls.isEmpty())
    }

    private val pin = "https://pin.it/Hvt8hgT"

    @Test
    fun `the still of a video is not a picture next to it`() {
        mediaHasVideo()
        galleryDlHas("jpg")

        assertEquals(DONE, run(task(pin)))
        assertEquals(0, imagesNextToVideo())

        media = { fails(ErrorCategory.NoVideoInPost) }
        assertEquals(1, run(task(pin)).names().size)

        // There may be a video, and then the still of it is not what somebody wants.
        media = { fails(ErrorCategory.ExtractorBroken) }
        assertEquals(ErrorCategory.ExtractorBroken, run(task(pin)).error().category)
    }

    @Test
    fun `several pictures of a pin are more than a still`() {
        mediaHasVideo()
        galleryDlHas("jpg", "jpg", "jpg")

        assertEquals(DONE, run(task(pin)))
        assertEquals(3, imagesNextToVideo())
    }

    @Test
    fun `whoever has seen the video gets that one and the pictures`() {
        mediaHasVideo()
        // The sheet was still looking for them.
        galleryDlHas("mp4", "jpg", "jpg")

        assertEquals(DONE, run(task(tweet, info = video)))
        assertEquals(2, imagesNextToVideo())
    }

    @Test
    fun `goes on with both after a restart`() {
        mediaHasVideo()
        val pictures = listOf(PostPart(MediaType.Image, tweet, 1, position = 1, siblings = 1))

        assertEquals(
            DONE,
            run(task(tweet, info = video.withImages(pictures), images = pictures)),
        )
        assertTrue("It is known what is there", galleryDl.calls.isEmpty())
        assertEquals(1, imagesNextToVideo())
    }

    @Test
    fun `yt-dlp gets every video without pictures`() {
        mediaHasVideo()
        galleryDlHas("mp4")

        assertEquals(DONE, run(task(tweet)))
        assertEquals("Only the question what is there", 1, galleryDl.calls.size)
        assertEquals("Nobody has to ask again", 0, imagesNextToVideo())
    }

    @Test
    fun `yt-dlp gets the video as well if nobody can tell about pictures`() {
        mediaHasVideo()
        galleryDl = FakeGalleryDl {
            print("[twitter][error] AuthRequired: 'authenticated cookies' required")
            end(16)
        }

        assertEquals(DONE, run(task(tweet)))

        galleryDl.version.value = null
        assertEquals(DONE, run(task(tweet)))
        assertEquals(1, galleryDl.calls.size)
    }

    @Test
    fun `nobody asks for pictures that nobody misses`() {
        mediaHasVideo()
        galleryDlHas("mp4", "jpg")

        val tasks =
            listOf(
                task("https://www.instagram.com/reel/CDg_6Y1pxWu/"),
                task(tweet, DownloadPreferences(type = MediaType.Audio)),
                // The sheet has shown that there are pictures, and nobody has asked for them.
                task(tweet, info = MediaInfo(title = "Two videos"), images = emptyList()),
            )

        for (task in tasks) assertEquals(DONE, run(task))
        assertTrue(galleryDl.calls.isEmpty())
    }

    @Test
    fun `an entry of a playlist can be a post as well`() {
        media = { fails(ErrorCategory.NoVideoInPost) }
        galleryDlHas("jpg")
        val entry = PlaylistItem("Mira", index = 3, isPicked = false)

        assertEquals(1, run(task(tweet, item = entry)).names().size)
        assertEquals("yt-dlp", run(task(tweet, item = entry.copy(isPicked = true))).error().message)
    }

    @Test
    fun `stays with yt-dlp if somebody has chosen one of its formats`() {
        media = { fails(ErrorCategory.FormatUnavailable) }
        galleryDlHas("jpg")

        val result = run(task(tweet, DownloadPreferences(formatId = "137")))

        assertEquals(ErrorCategory.FormatUnavailable, result.error().category)
        assertTrue(galleryDl.calls.isEmpty())
    }

    @Test
    fun `the error of yt-dlp stays if gallery-dl does not know more`() {
        media = { fails(ErrorCategory.UnsupportedSite) }

        assertEquals("yt-dlp", run(task()).error().message)
        assertEquals(1, galleryDl.calls.size)
    }

    @Test
    fun `asks for the component if that is all that is missing`() {
        media = { fails(ErrorCategory.NoVideoInPost) }
        galleryDl.version.value = null

        assertEquals(ErrorCategory.ComponentMissing, run(task(tweet)).error().category)
        assertEquals(ErrorCategory.NoVideoInPost, run(task()).error().category)
        assertEquals(ErrorCategory.ComponentMissing, run(task(photo)).error().category)
    }

    @Test
    fun `yt-dlp is the second choice for a photo link`() {
        assertEquals(DONE, run(task(photo)))
        assertEquals(listOf("media runs"), calls)
    }

    @Test
    fun `a post stays with gallery-dl after a restart`() {
        galleryDlHas("jpg")

        run(task(tikTok, info = MediaInfo(parts = listOf(MediaType.Image))))

        assertTrue(calls.isEmpty())
    }

    @Test
    fun `each attempt has a log of its own`() {
        run(task())
        run(task())

        assertEquals(listOf("from media"), logs.read("1"))
    }

    private companion object {
        val DONE = TaskRunner.Result.Completed(listOf("done.mp4"))
    }
}
