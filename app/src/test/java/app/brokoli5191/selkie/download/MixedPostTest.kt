package app.brokoli5191.selkie.download

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.gallery.postJson
import app.brokoli5191.selkie.history.FakeHistoryDao
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.DeviceMediaLibrary
import app.brokoli5191.selkie.storage.FakeGallery
import app.brokoli5191.selkie.storage.Folders
import app.brokoli5191.selkie.storage.SavedFiles
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A post with pictures and something that only yt-dlp knows, from the link to the history. Only the
 * two programs are not real.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [FakeGallery::class])
class MixedPostTest {
    @get:Rule val phone = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val logs by lazy { TaskLogs(File(phone.root, "logs")) }
    private val history = History(FakeHistoryDao(), SavedFiles(context))
    private val updates = RecordedUpdates()
    private val connections = FakeConnections()
    private val library =
        DeviceMediaLibrary(context) {
            Folders(
                video = File(phone.root, "Download/Selkie"),
                audio = File(phone.root, "Download/Selkie/Audio"),
                images = File(phone.root, "Pictures/Selkie"),
                hidden = File(phone.root, "Download/.Selkie"),
                temporary = File(phone.root, "Download/Selkie/.tmp"),
            )
        }

    private val post = "https://x.com/mira/status/20"

    /** One run of yt-dlp, which writes files and says so. */
    private class Run(arguments: List<String>, private val onLine: (String) -> Boolean) {
        val media = File(arguments.first { it.startsWith("home:") }.removePrefix("home:"))
        private val info = File(media.parentFile, "info.jsonl")
        private val lines = mutableListOf<String>()

        fun print(vararg all: String) = all.forEach { if (onLine(it)) lines += it }

        fun announce(json: String) {
            print("""[info] Writing '{"info":%(.{id,title})j}' to: $info""")
            info.appendText(json + "\n")
        }

        fun finish(name: String) {
            print(
                "selkie-transfer|18|finished|1|1|NA|NA|NA|NA|NA",
                "selkie-processing|MoveFiles|started|mp4",
            )
            File(media, name).writeText(name)
        }

        fun end() = ProcessOutput(0, stdout = lines.joinToString("\n"))
    }

    /** What yt-dlp does with a post on X that quotes a video: it has the page of the post. */
    private val quotedVideo: Run.(page: String) -> ProcessOutput = { page ->
        announce(
            """{"info":{"id":"1577","title":"Seals","extractor_key":"Twitter",""" +
                """"webpage_url":"$page","format_id":"18","ext":"mp4","vcodec":"avc1",""" +
                """"acodec":"mp4a"},"post":{},"formats":[]}""",
        )
        finish("Seals [1577].mp4")
        end()
    }

    private fun galleryDl(page: String) = FakeGalleryDl {
        if ("--resolve-json" in arguments) answer(postJson("jpg", page = page))
        else {
            val file = File(valueOf("--directory"), "1.jpg").apply { writeText("picture") }
            print("@selkie@ begins")
            print("@selkie@ finished ${file.path}")
        }
        end()
    }

    private suspend fun run(
        task: Task,
        ytDlp: Run.(page: String) -> ProcessOutput = quotedVideo,
    ): TaskRunner.Result {
        val galleryDl = galleryDl(task.url)
        val arguments = GalleryDlArguments("ffmpeg", File("/cache"))
        val parts = PartDownloader(galleryDl, arguments, connections, isOnline = { true })
        val remember: Remember = { done, info, files, missing ->
            history.add(info, files, sharedUrl = done.ownUrl, taskId = done.id, missing)
        }
        val media =
            MediaRunner(
                FakeYtDlp { line, onLine -> Run(line, onLine).ytDlp(task.url) },
                YtDlpArguments("") { false },
                connections,
                LookupRetries({ true }),
                parts,
                library,
                logs,
                { _, _, _ -> null },
                remember,
            )
        val lookup = PostLookup(galleryDl, arguments, connections)
        val runner =
            JobRunner(
                media = media,
                posts = PostRunner(lookup, parts, library, logs, remember),
                commands = media,
                logs = logs,
                savedMedia = history::savedMedia,
                sizeOf = { File(it).length() },
            )
        return runner.run(task, updates)
    }

    private fun task(url: String = post, info: MediaInfo = MediaInfo()) =
        Task(url, Task.Job.Media(DownloadPreferences()), info = info, id = url)

    private fun TaskRunner.Result.files(): List<String> {
        assertTrue("$this", this is TaskRunner.Result.Completed)
        val files = (this as TaskRunner.Result.Completed).files
        return files.map { File(it).relativeTo(phone.root).path }
    }

    @Test
    fun `everything of a post is one download that begins with the video`() = runTest {
        val files =
            run(task()) {
                File(media, "Seals [1577].en.srt").writeText("1")
                quotedVideo(it)
            }

        assertEquals(
            listOf("Download/Selkie/Seals [1577].mp4", "Pictures/Selkie/Seals [1577].jpg"),
            files.files(),
        )
        // Next to the picture, Android would refuse to save them.
        assertTrue(File(phone.root, "Download/Selkie/Seals [1577].en.srt").isFile)
        val entry = history.entries.first().single()
        assertEquals("\"Open page\" shows all of it", post, entry.link)
        assertEquals(setOf(MediaType.Video, MediaType.Image), entry.types)
        assertEquals("\"Open\" shows the video", MediaType.Video, entry.types.first())
    }

    @Test
    fun `another post that quotes the same video is another download`() = runTest {
        run(task()).files()

        val other = run(task("https://x.com/mira/status/21"))
        assertEquals(2, other.files().size)

        val again = run(task(post)) as TaskRunner.Result.Failed
        assertEquals(ErrorCategory.AlreadySaved, again.error.category)
        assertEquals(2, history.entries.first().size)
    }

    @Test
    fun `a post does not bring the video of another one that it links to`() = runTest {
        val result =
            run(task()) {
                print(
                    "[twitter] Extracting URL: $post",
                    "[twitter] Extracting URL: https://twitter.com/other/status/19",
                    "[download] Other - Something else does not pass filter (display_id=20), " +
                        "skipping ..",
                )
                end()
            }

        assertEquals(listOf("Pictures/Selkie"), result.files().map { File(it).parent })
        val entry = history.entries.first().single()
        assertEquals(setOf(MediaType.Image), entry.types)
        assertEquals(post, entry.link)
    }

    // VK does it this way. yt-dlp only has links to the videos then, and it ends without an error.
    @Test
    fun `the pictures do not get lost if yt-dlp takes the post for a playlist`() = runTest {
        val url = "https://vk.com/wall-1_2"

        val result =
            run(task(url)) {
                print(
                    "[vk:wallpost] Extracting URL: $url",
                    "[download] Downloading playlist: Wall post -1_2",
                    "[vk:wallpost] Playlist Wall post -1_2: Downloading 1 items of 1",
                    "[download] Downloading item 1 of 1",
                    "[download] Finished downloading playlist: Wall post -1_2",
                )
                end()
            }

        assertEquals(listOf("Pictures/Selkie"), result.files().map { File(it).parent })
        assertEquals(setOf(MediaType.Image), history.entries.first().single().types)
    }
}
