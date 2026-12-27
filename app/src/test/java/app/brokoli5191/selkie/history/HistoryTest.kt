package app.brokoli5191.selkie.history

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.database.AppDatabase
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.MediaStream
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.SavedFiles
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** With a real database, but in memory. */
@RunWith(RobolectricTestRunner::class)
class HistoryTest {
    @get:Rule val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private var time = 1_000L
    private val history = History(database.history(), SavedFiles(context), now = { time })

    @After fun tearDown() = database.close()

    private fun file(name: String, bytes: Int = 3): File =
        folder.root.resolve(name).apply { writeBytes(ByteArray(bytes)) }

    /** Every download is a second younger than the one before. */
    private suspend fun add(
        title: String,
        vararg files: File,
        info: MediaInfo = MediaInfo(title = title),
    ): HistoryEntry {
        time += 1_000
        history.add(info, files.map { it.path }, sharedUrl = "https://t.co/$title", taskId = title)
        return entries().first()
    }

    private suspend fun entries() = history.entries.first()

    private fun foreign(title: String, taskId: String? = null, vararg paths: String) =
        HistoryEntry(
            title = title,
            url = "https://example.com/$title",
            taskId = taskId,
            files = paths.map { HistoryFile(it, MediaType.Video) },
        )

    @Test
    fun `entries of another phone get their own IDs here`() = runTest {
        add("Lanterns", file("Lanterns.mp4"))
        val other =
            listOf(
                foreign("Kestrel", "2", "/storage/emulated/0/a.mp4", "/storage/emulated/0/b.mp4"),
                foreign("Otters", "1"),
            )

        history.addAll(other)

        // Nobody knows when they were downloaded, but which one came first.
        assertEquals(listOf("Lanterns", "Kestrel", "Otters"), titles())
        assertEquals(other, entries().drop(1).map { it.copy(id = 0) })
        assertEquals(3, entries().map { it.id }.toSet().size)
    }

    @Test
    fun `other entries can take the place of everything`() = runTest {
        add("Lanterns", file("Lanterns.mp4"))
        val other = listOf(foreign("Kestrel", "2"), foreign("Otters", "1"))

        history.replaceWith(other + other)

        assertEquals(other, entries().map { it.copy(id = 0) })
        history.replaceWith(emptyList())
        assertEquals(emptyList<String>(), titles())
    }

    @Test
    fun `knows a download from another phone by its task or its file`() {
        val existing =
            listOf(foreign("a", "1", "/a.mp4"), foreign("b", null, "/b.mp4"), foreign("c"))
        fun isNew(entry: HistoryEntry) = listOf(entry).newTo(existing).isNotEmpty()

        assertFalse(isNew(foreign("another name", "1", "/another.mp4")))
        assertFalse(isNew(foreign("another name", "2", "/b.mp4")))
        assertFalse(isNew(foreign("c")))
        // Somebody has downloaded it again.
        assertTrue(isNew(foreign("a", "2", "/another.mp4")))
        assertTrue(isNew(foreign("d")))
        assertEquals(
            listOf("d"),
            listOf(foreign("d"), foreign("d")).newTo(existing).map { it.title },
        )
    }

    private suspend fun titles() = entries().map { it.title }

    @Test
    fun `remembers everything there is to know about a download`() = runTest {
        val song = file("Lanterns.m4a", bytes = 5)
        val cover = file("Lanterns.jpg", bytes = 2)

        add(
            title = "Lanterns",
            song,
            cover,
            info =
                MediaInfo(
                    id = "abc",
                    extractor = "Youtube",
                    title = "Lanterns",
                    uploader = "Marta Holub",
                    webpageUrl = "https://example.com/abc",
                    thumbnailUrl = "https://example.com/abc.jpg",
                    duration = 180,
                ),
        )

        val entry = entries().single()
        assertEquals(
            HistoryEntry(
                id = entry.id,
                title = "Lanterns",
                uploader = "Marta Holub",
                url = "https://example.com/abc",
                thumbnailUrl = "https://example.com/abc.jpg",
                website = "Youtube",
                mediaId = "abc",
                sharedUrl = "https://t.co/Lanterns",
                duration = 180,
                finishedAt = 2_000,
                taskId = "Lanterns",
                files =
                    listOf(
                        HistoryFile(song.path, MediaType.Audio, size = 5),
                        HistoryFile(cover.path, MediaType.Image, size = 2),
                    ),
            ),
            entry,
        )
        assertEquals(setOf(MediaType.Audio, MediaType.Image), entry.types)
        assertEquals(7L, entry.size)
    }

    @Test
    fun `a song stays a song in a file that could be a video`() = runTest {
        fun info(videoCodec: String?) =
            MediaInfo(streams = listOf(MediaStream("251", "webm", videoCodec, audioCodec = "opus")))

        val song = add("a", file("a.webm"), file("a.jpg"), info = info(videoCodec = null))
        val video = add("b", file("b.webm"), info = info(videoCodec = "vp9"))

        assertEquals(setOf(MediaType.Audio, MediaType.Image), song.types)
        assertEquals(setOf(MediaType.Video), video.types)
    }

    @Test
    fun `a song stays a song next to pictures`() = runTest {
        val song = MediaInfo(title = "Tide", streams = listOf(MediaStream(audioCodec = "opus")))
        val cover = PostPart(MediaType.Image, "https://example.com", 2, position = 1, siblings = 1)

        val entry =
            add(
                "Tide",
                file("Tide.webm"),
                file("Tide 1.jpg"),
                info = song.withImages(listOf(cover)),
            )

        assertEquals(listOf(MediaType.Audio, MediaType.Image), entry.files.map { it.type })
    }

    @Test
    fun `without a page the shared link takes its place`() = runTest {
        val entry = add("a", file("a.mp4"))

        assertEquals("https://t.co/a", entry.url)
        assertEquals("https://t.co/a", entry.link)
        assertEquals("https://t.co/b", HistoryEntry(1, "b", sharedUrl = "https://t.co/b").link)
        assertEquals("", HistoryEntry(1, "c").link)
    }

    @Test
    fun `a website without a name is called by its address`() {
        val link = "https://www.example.com/clips/7"
        fun nameOf(website: String, url: String = link) =
            HistoryEntry(1, "a", website = website, url = url).websiteName

        assertEquals("Vimeo", nameOf("Vimeo"))
        assertEquals("example.com", nameOf("Generic"))
        assertEquals("example.com", nameOf("Unknown"))
        assertEquals("example.com", nameOf(""))
        assertEquals("", nameOf("Generic", url = ""))
    }

    @Test
    fun `the latest one comes first`() = runTest {
        listOf("a", "b", "c").forEach { add(it, file("$it.mp4")) }

        assertEquals(listOf("c", "b", "a"), titles())
        assertEquals(listOf("c", "b"), history.latest(2).first().map { it.title })
    }

    @Test
    fun `a file belongs to the last download that wrote it`() = runTest {
        val shared = file("shared.mp4")
        add("alone", shared)
        add("with another", shared, file("another.mp4"))
        add("last", shared)

        val files =
            entries().associate { entry ->
                entry.title to entry.files.map { File(it.path).name }
            }
        assertEquals(
            mapOf("last" to listOf("shared.mp4"), "with another" to listOf("another.mp4")),
            files,
        )
    }

    // The app can end between the two, and then the task starts again and is saved once more.
    @Test
    fun `a task belongs to the last entry that it has made`() = runTest {
        val first = file("a.mp4")
        val second = file("a (1).mp4")
        for (file in listOf(first, second)) {
            time += 1_000
            history.add(MediaInfo(title = file.name), listOf(file.path), "https://t.co/a", "7")
        }

        assertEquals(listOf("a (1).mp4", "a.mp4"), titles())
        assertEquals(listOf("7", null), entries().map { it.taskId })
    }

    @Test
    fun `forgets a download and leaves its files alone`() = runTest {
        val files = listOf(file("a1.jpg"), file("a2.jpg"))
        val entry = add("a", *files.toTypedArray())
        add("b", file("b.mp4"))

        history.remove(listOf(entry), withFiles = false)

        assertEquals(listOf("b"), titles())
        assertTrue(files.all { it.exists() })
    }

    @Test
    fun `deletes the files as well if the user wants that`() = runTest {
        val files = listOf(file("a1.jpg"), file("a2.jpg"))
        val entry = add("a", *files.toTypedArray())
        val other = file("b.mp4")
        add("b", other)

        assertTrue(history.remove(listOf(entry), withFiles = true))

        assertEquals(listOf("b"), titles())
        assertFalse(files.any { it.exists() })
        assertTrue(other.exists())
    }

    // Android does not let go of the files of an earlier installation.
    @Test
    fun `an entry stays if its file cannot be deleted`() = runTest {
        // Nobody can delete a folder with something in it as if it were a file.
        val closed = folder.newFolder("closed").apply { resolve("inside").writeText("x") }
        val stuck = add("stuck", closed, file("other.jpg"))
        val entry = add("a", file("a.mp4"))

        assertFalse(history.remove(listOf(stuck, entry), withFiles = true))

        assertEquals(listOf("stuck"), titles())
        assertTrue("Without the files it can go", history.remove(listOf(stuck), withFiles = false))
        assertEquals(emptyList<String>(), titles())
    }

    @Test
    fun `brings back what was removed a moment ago`() = runTest {
        add("a", file("a1.jpg"), file("a2.jpg"))
        add("b", file("b.mp4"))
        add("c", file("c.mp4"))
        val before = entries()

        history.remove(before.drop(1), withFiles = false)
        assertEquals(listOf("c"), titles())
        history.restore(before.drop(1))

        assertEquals(before, entries())
    }

    @Test
    fun `remembers how much of a post is missing`() = runTest {
        val files = listOf(file("1.jpg").path, file("3.jpg").path)
        history.add(MediaInfo(title = "a"), files, "https://t.co/a", taskId = "a", missing = 2)
        val post = entries().single()
        assertEquals(2, post.missing)

        history.remove(listOf(post), withFiles = false)
        history.restore(listOf(post))

        assertEquals(post, entries().single())
    }

    @Test
    fun `a download without a date is still without one after it came back`() = runTest {
        val old =
            HistoryEntry(id = 7, title = "old", files = listOf(HistoryFile("/a", MediaType.Video)))

        history.restore(listOf(old))

        assertNull(entries().single().finishedAt)
        assertEquals(old, entries().single())
    }

    @Test
    fun `thousands can be removed and brought back at once`() = runTest {
        val many =
            (1..2_500).map {
                HistoryEntry(
                    id = it,
                    title = "$it",
                    finishedAt = 10_000L - it,
                    files = listOf(HistoryFile("/$it.mp4", MediaType.Video)),
                )
            }
        history.restore(many)
        assertEquals(many, entries())

        history.remove(many.drop(1), withFiles = false)

        assertEquals(many.take(1), entries())
    }

    @Test
    fun `an entry is without files once all of them are gone`() = runTest {
        val first = file("a1.jpg")
        val second = file("a2.jpg")
        add("a", first, second)
        add("b", file("b.mp4"))
        val entries = entries()
        val pictures = entries.single { it.title == "a" }

        assertEquals(emptySet<Int>(), history.withoutFiles(entries))
        assertTrue(first.delete())
        assertEquals(emptySet<Int>(), history.withoutFiles(entries))
        assertEquals(listOf(second.path), history.filesOf(listOf(pictures)))

        assertTrue(second.delete())
        assertEquals(setOf(pictures.id), history.withoutFiles(entries))
        assertEquals(emptyList<String>(), history.filesOf(listOf(pictures)))
    }

    private suspend fun isSaved(info: MediaInfo, type: MediaType = MediaType.Video) =
        history.savedMedia().has("https://other.link/x", info, type)

    @Test
    fun `knows what is there by the answer of the website`() = runTest {
        val video = MediaInfo(id = "7", extractor = "Vimeo", duration = 60, streams = streams())
        assertFalse(isSaved(video))

        val file = file("Lanterns.mp4")
        addLanterns(file)

        assertTrue(isSaved(video))
        assertFalse("The music is something else", isSaved(video, MediaType.Audio))
        assertFalse(isSaved(video.copy(id = "8")))
        assertFalse(isSaved(video.copy(extractor = "Youtube")))
        assertTrue(file.delete())
        assertFalse("Whoever has deleted it wants it again", isSaved(video))
    }

    @Test
    fun `a post is there if all of its parts are`() = runTest {
        val parts = listOf(MediaType.Image, MediaType.Image, MediaType.Audio)
        val post = MediaInfo(id = "7", extractor = "Vimeo", parts = parts)
        addLanterns(file("1.jpg"), file("2.jpg"))
        assertFalse(isSaved(post))

        addLanterns(file("3.jpg"), file("4.jpg"), file("5.mp3"))
        assertTrue(isSaved(post))
    }

    @Test
    fun `a video is there although nobody knows its length`() = runTest {
        addLanterns(file("Lanterns.mp4"))
        val video = MediaInfo(id = "7", extractor = "Vimeo", streams = streams())

        assertTrue(isSaved(video))
        assertFalse("What it is has not been said", isSaved(video.copy(streams = emptyList())))
    }

    @Test
    fun `a live stream is never there, because it goes on`() = runTest {
        val stream = MediaInfo(id = "7", extractor = "Vimeo", streams = streams(), isLive = true)
        add("Lanterns", file("yesterday.mp4"), info = stream)

        assertTrue(entries().single().isLive)
        assertFalse(isSaved(stream))
        assertFalse("The recording is a part of the video", isSaved(stream.copy(isLive = false)))
        assertEquals(emptyList<List<String>>(), copies())
    }

    @Test
    fun `a post with several videos is there if all of them are`() = runTest {
        val post = MediaInfo(id = "7", extractor = "Vimeo", count = 2)
        addLanterns(file("1.mp4"))
        assertFalse(isSaved(post))

        addLanterns(file("2.mp4"), file("3.mp4"))
        assertTrue(isSaved(post))
        assertFalse(isSaved(post, MediaType.Audio))
    }

    private fun streams() = listOf(MediaStream("22", videoCodec = "avc1", audioCodec = "mp4a"))

    private val lanterns = Wanted(setOf("https://example.com/7"), website = "Vimeo", id = "7")

    /** The names of the files that are there for [lanterns], one list for each download. */
    private suspend fun copies(): List<List<String>> =
        history.copiesOf(listOf(lanterns)).first().getValue(lanterns).map { copy ->
            copy.files.map { File(it.path).name }
        }

    private suspend fun addLanterns(vararg files: File) =
        add("Lanterns", *files, info = MediaInfo(id = "7", extractor = "Vimeo", title = "Lanterns"))

    @Test
    fun `finds what is there already as long as nobody has deleted it`() = runTest {
        val video = file("a.mp4")
        addLanterns(video)
        add("something else", file("b.mp4"))
        assertEquals(listOf(listOf("a.mp4")), copies())

        assertTrue(video.delete())
        assertEquals(emptyList<List<String>>(), copies())
    }

    @Test
    fun `a type of which a file is gone is not there any more`() = runTest {
        val first = file("1.jpg")
        addLanterns(first, file("2.jpg"), file("sound.mp3"))
        assertEquals(listOf(listOf("1.jpg", "2.jpg", "sound.mp3")), copies())

        assertTrue(first.delete())
        assertEquals(listOf(listOf("sound.mp3")), copies())
    }

    @Test
    fun `a part of a video is not the video`() = runTest {
        addLanterns(file("Lanterns [10-20].mp4"))
        addLanterns(file("Lanterns [10-20] (1).mp4"))
        assertEquals(emptyList<List<String>>(), copies())

        addLanterns(file("Lanterns [7].mp4"))
        assertEquals(listOf(listOf("Lanterns [7].mp4")), copies())
    }

    @Test
    fun `whoever downloads something again has it twice`() = runTest {
        addLanterns(file("a.mp4"))
        addLanterns(file("a (1).mp4"))

        assertEquals(listOf(listOf("a (1).mp4"), listOf("a.mp4")), copies())
        assertEquals(2, entries().size)
    }

    @Test
    fun `a new download takes the place of a deleted one`() = runTest {
        val video = file("a.mp4")
        addLanterns(video)
        assertTrue(video.delete())
        addLanterns(file("a.mp4"))

        assertEquals(listOf(listOf("a.mp4")), copies())
        assertEquals(1, entries().size)
    }

    @Test
    fun `answers for each thing by itself`() = runTest {
        addLanterns(file("a.mp4"))
        val other = Wanted("https://example.com/8")

        val copies = history.copiesOf(listOf(other, lanterns)).first()

        assertEquals(setOf(other, lanterns), copies.keys)
        assertEquals(emptyList<SavedCopy>(), copies[other])
        assertEquals(1, copies.getValue(lanterns).size)
    }
}
