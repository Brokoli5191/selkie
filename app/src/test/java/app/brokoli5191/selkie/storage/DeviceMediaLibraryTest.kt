package app.brokoli5191.selkie.storage

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.FileErrors
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [FakeGallery::class])
class DeviceMediaLibraryTest {
    @get:Rule val phone = TemporaryFolder()

    private lateinit var folders: Folders
    private val library =
        DeviceMediaLibrary(ApplicationProvider.getApplicationContext<Application>()) { folders }

    @Before
    fun chooseFolders() {
        FakeGallery.reset()
        folders =
            Folders(
                video = File(phone.root, "Download/Selkie"),
                audio = File(phone.root, "Download/Selkie/Audio"),
                images = File(phone.root, "Pictures/Selkie"),
                hidden = File(phone.root, "Download/.Selkie"),
                temporary = File(phone.root, "Download/Selkie/.tmp"),
            )
    }

    private fun File.add(path: String, content: String = path) =
        File(this, path).apply {
            parentFile!!.mkdirs()
            writeText(content)
        }

    private fun staging(vararg media: String, id: String = "1", hidden: Boolean = false): Staging =
        library.staging(id, hidden).apply {
            create()
            media.forEach { this.media.add(it) }
        }

    /** All files of the user, without those of unfinished tasks. */
    private fun savedFiles(): Set<String> =
        phone.root
            .walk()
            .onEnter { it.name != ".tmp" }
            .filter(File::isFile)
            .map { it.relativeTo(phone.root).path }
            .toSet()

    private suspend fun publish(
        staging: Staging,
        audioOnly: Boolean = false,
        hidden: Boolean = false,
    ): List<String> =
        library.publish(staging, audioOnly, hidden).map { File(it).relativeTo(phone.root).path }

    private suspend fun failureOf(staging: Staging): Exception? =
        try {
            publish(staging)
            null
        } catch (e: IOException) {
            e
        }

    @Test
    fun `every type has its own folder`() = runTest {
        val staging = staging("Clip.mp4", "Clip.en.vtt", "Song.mp3", "Photo.jpg")

        publish(staging)

        assertEquals(
            setOf(
                "Download/Selkie/Clip.mp4",
                "Download/Selkie/Clip.en.vtt",
                "Download/Selkie/Audio/Song.mp3",
                "Pictures/Selkie/Photo.jpg",
            ),
            savedFiles(),
        )
    }

    @Test
    fun `only the media are reported, but all files are announced`() = runTest {
        val staging = staging("Clip.mp4", "Clip.en.vtt")
        staging.images.add("Clip.png")

        val files = publish(staging)

        assertEquals(listOf("Download/Selkie/Clip.mp4"), files)
        assertEquals(
            savedFiles(),
            FakeGallery.files.map { File(it).relativeTo(phone.root).path }.toSet(),
        )
        assertEquals(3, savedFiles().size)
    }

    @Test
    fun `music in a video file is still music`() = runTest {
        assertEquals(
            listOf("Download/Selkie/Audio/Song.mp4"),
            publish(staging("Song.mp4"), audioOnly = true),
        )
    }

    @Test
    fun `folders per website and playlist are created`() = runTest {
        assertEquals(
            listOf("Download/Selkie/Youtube/Mr. X/Clip.mp4"),
            publish(staging("Youtube/Mr. X/Clip.mp4")),
        )
    }

    @Test
    fun `hidden files stay together and the gallery hears nothing`() = runTest {
        val staging = staging("Clip.mp4", "Song.mp3", hidden = true)
        staging.images.add("Clip.png")

        val files = publish(staging, hidden = true)

        assertEquals(listOf("Download/.Selkie/Clip.mp4", "Download/.Selkie/Song.mp3"), files)
        assertEquals(files.toSet() + "Download/.Selkie/Clip.png", savedFiles())
        assertEquals(emptyList<String>(), FakeGallery.files)
    }

    @Test
    fun `an older file is never replaced`() = runTest {
        folders.video.add("Clip.mp4", "old")

        val files = publish(staging("Clip.mp4", "Clip.en.vtt"))

        assertEquals(listOf("Download/Selkie/Clip (1).mp4"), files)
        assertEquals("old", File(folders.video, "Clip.mp4").readText())
        assertTrue(File(folders.video, "Clip (1).en.vtt").exists())
    }

    @Test
    fun `a picture and a thumbnail with the same name are both saved`() = runTest {
        val staging = staging()
        staging.media.add("Post.png", "picture")
        staging.images.add("Post.png", "thumbnail")

        publish(staging)

        val contents = folders.images.listFiles()!!.map { it.readText() }.toSet()
        assertEquals(setOf("picture", "thumbnail"), contents)
    }

    @Test
    fun `a long name can be saved twice`() = runTest {
        val name = "ä".repeat(123) + ".mp4"

        publish(staging(name, id = "1"))
        publish(staging(name, id = "2"))

        assertEquals(2, savedFiles().size)
    }

    /** Uses a folder for videos to which a file cannot simply be renamed. */
    private fun withOtherVolume(test: suspend (target: File) -> Unit) = runTest {
        val other = File("/dev/shm")
        assumeTrue(other.canWrite() && Files.getFileStore(other.toPath()) != phone.store())
        val target = Files.createTempDirectory(other.toPath(), "selkie").toFile()
        try {
            folders = folders.copy(video = target)
            test(target)
        } finally {
            target.deleteRecursively()
        }
    }

    @Test
    fun `a file can move to another volume`() = withOtherVolume { target ->
        val staging = staging("Clip.mp4")

        library.publish(staging, audioOnly = false, hidden = false)

        assertEquals(listOf("Clip.mp4"), target.list()?.asList())
        assertEquals("Clip.mp4", File(target, "Clip.mp4").readText())
        assertFalse(File(staging.media, "Clip.mp4").exists())
    }

    @Test
    fun `half a file from the last time does not stay on another volume`() =
        withOtherVolume { target ->
            File(target, ".selkie-copy.webm").writeText("half")
            File(target, ".mine.mp4").writeText("mine")

            library.publish(staging("Clip.mp4"), audioOnly = false, hidden = false)

            assertEquals(setOf("Clip.mp4", ".mine.mp4"), target.list()?.toSet())
        }

    private fun TemporaryFolder.store() = Files.getFileStore(root.toPath())

    @Test
    fun `a target that cannot be written to is a problem of the folder`() = runTest {
        phone.root.add("file", "content")
        folders = folders.copy(video = File(phone.root, "file"))
        val staging = staging("Clip.mp4")

        val failure = failureOf(staging)

        assertEquals(ErrorCategory.FolderProblem, failure?.let(FileErrors::categoryOf))
        assertTrue(File(staging.media, "Clip.mp4").exists())
        assertEquals("content", File(phone.root, "file").readText())
    }

    // Otherwise the next attempt downloads the others again and saves them a second time.
    @Test
    fun `if one file cannot be saved all of them stay for the next attempt`() = runTest {
        phone.root.add("file", "content")
        folders = folders.copy(images = File(phone.root, "file"))
        val staging = staging("1.mp4", "2.mp4", "3.mp4", "4.jpg", "5.mp4")

        assertTrue(failureOf(staging) != null)

        assertEquals(5, staging.media.listFiles()!!.size)
        assertEquals(setOf("file"), savedFiles())
    }

    @Test
    fun `two downloads with the same title do not overwrite each other`() = runTest {
        repeat(300) { round ->
            File(folders.video, "$round").mkdirs()
            val tasks = listOf("a", "b").map { staging("$round/Clip.mp4", id = "$round$it") }

            tasks.map { async(Dispatchers.IO) { publish(it) } }.awaitAll()

            assertEquals("round $round", 2, File(folders.video, "$round").list()!!.size)
        }
    }

    // The first videos of a playlist often end at the same time.
    @Test
    fun `two downloads can create the same folder`() = runTest {
        repeat(300) { round ->
            val tasks = listOf("a", "b").map { staging("Mix $round/$it.mp4", id = "$round$it") }

            val failures = tasks.map { async(Dispatchers.IO) { failureOf(it) } }.awaitAll()

            assertEquals("round $round", listOf(null, null), failures)
        }
    }

    @Test
    fun `unfinished files of tasks that are gone get deleted`() {
        staging("a.mp4", id = "kept")
        staging("b.mp4", id = "gone")
        staging("c.mp4", id = "hidden and kept", hidden = true)
        staging("d.mp4", id = "hidden and gone", hidden = true)
        folders.video.add("mine.mp4")

        val measured = library.sizeOfStagingAllBut { setOf("kept", "hidden and kept") }
        val size = library.deleteStagingAllBut { setOf("kept", "hidden and kept") }

        assertEquals("b.mp4d.mp4".length.toLong(), size)
        assertEquals(size, measured)
        assertEquals(listOf("kept"), folders.temporary.list()!!.asList())
        assertEquals(listOf("hidden and kept"), File(folders.hidden, ".tmp").list()!!.asList())
        assertTrue(File(folders.video, "mine.mp4").exists())
    }

    // Both can be on the same phone, and each of them only knows its own downloads.
    @Test
    fun `a preview leaves the unfinished files of Selkie alone`() {
        val own = folders.copy(temporary = File(phone.root, "Download/Selkie/.tmp-preview"))
        val app = ApplicationProvider.getApplicationContext<Application>()
        val preview = DeviceMediaLibrary(app) { own }
        for (hidden in listOf(false, true)) staging("a.mp4", id = "$hidden", hidden = hidden)

        assertEquals(0L, preview.deleteStagingAllBut { emptySet() })

        assertEquals("a.mp4a.mp4".length.toLong(), library.sizeOfStagingAllBut { emptySet() })
    }

    @Test
    fun `the last task takes the empty folders along`() {
        for (hidden in listOf(false, true)) {
            val (first, second) =
                listOf("1", "2").map { staging("a.mp4", id = it, hidden = hidden) }

            first.delete()
            assertTrue("The other one still needs its files", second.media.exists())

            second.delete()
            assertEquals(emptyList<String>(), File(phone.root, "Download").list()!!.asList())
        }
    }

    @Test
    fun `a folder with files of the user stays`() {
        val saved = folders.video.add("mine.mp4")

        staging("a.mp4").delete()

        assertEquals(listOf(saved.name), folders.video.list()!!.asList())
    }

    @Test
    fun `empty folders of tasks that are gone go as well`() {
        staging("a.mp4", id = "gone")

        library.deleteStagingAllBut { emptySet() }

        assertFalse(folders.video.exists())
    }

    @Test
    fun `there may be nothing to delete`() =
        assertEquals(0L, library.deleteStagingAllBut { emptySet() })
}
