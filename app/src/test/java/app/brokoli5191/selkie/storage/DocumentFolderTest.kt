package app.brokoli5191.selkie.storage

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.FileErrors
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Saves to a folder of the file picker, as it is needed for SD cards. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [FakeGallery::class, ShadowDocumentsProvider::class])
class DocumentFolderTest {
    @get:Rule val temporary = TemporaryFolder()

    private lateinit var card: FakeSdCard
    private lateinit var library: DeviceMediaLibrary
    private lateinit var staging: Staging

    @Before
    fun insertCard() {
        FakeGallery.reset()
        card = FakeSdCard.insert(temporary.newFolder("card"))
        val unused = File(temporary.root, "unused")
        val folders =
            Folders(
                video = unused,
                audio = unused,
                images = unused,
                hidden = File(temporary.root, "hidden"),
                temporary = File(temporary.root, "tmp"),
                sdCard = card.tree,
            )
        library =
            DeviceMediaLibrary(ApplicationProvider.getApplicationContext<Application>()) { folders }
        staging = library.staging("1", hidden = false).apply(Staging::create)
    }

    private fun stage(vararg paths: String) = paths.forEach {
        File(staging.media, it).run {
            parentFile!!.mkdirs()
            writeText(it)
        }
    }

    private suspend fun publish(hidden: Boolean = false) =
        library.publish(staging, audioOnly = false, hidden = hidden)

    private suspend fun failure(): Exception? =
        try {
            publish()
            null
        } catch (e: Exception) {
            e
        }

    @Test
    fun `all types go to the card with their content`() = runTest {
        stage("Clip.mp4", "Clip.en.vtt", "Song.mp3")

        val files = publish()

        assertEquals(setOf("Clip.mp4", "Clip.en.vtt", "Song.mp3"), card.paths())
        assertEquals("Clip.mp4", File(card.folder, "Clip.mp4").readText())
        assertEquals(2, files.size)
        assertTrue("$files", files.all { it.startsWith("${card.tree}/document/") })
    }

    @Test
    fun `subfolders are created once`() = runTest {
        stage("Youtube/Mix/1.mp4", "Youtube/Mix/2.mp4", "Youtube/3.mp4")

        publish()

        assertEquals(setOf("Youtube/Mix/1.mp4", "Youtube/Mix/2.mp4", "Youtube/3.mp4"), card.paths())
    }

    @Test
    fun `a folder from an earlier download is used again`() = runTest {
        File(card.folder, "Youtube").mkdir()
        File(card.folder, "Youtube/old.mp4").writeText("old")
        stage("Youtube/new.mp4")

        publish()

        assertEquals(setOf("Youtube/old.mp4", "Youtube/new.mp4"), card.paths())
    }

    @Test
    fun `a file with the name of the folder is no folder`() = runTest {
        File(card.folder, "Youtube").writeText("a file")
        stage("Youtube/new.mp4")

        publish()

        assertEquals("a file", File(card.folder, "Youtube").readText())
        assertEquals(2, card.paths().size)
    }

    @Test
    fun `after a failure in the middle nothing is on the card and everything still here`() =
        runTest {
            stage("1.mp4", "2.mp4", "3.mp4", "4.mp4")
            var created = 0
            card.beforeCreate = {
                if (++created == 3) throw IllegalArgumentException("no card")
            }

            val failure = failure()

            assertTrue("$failure", failure is IOException)
            assertEquals(ErrorCategory.FolderProblem, FileErrors.categoryOf(failure!!))
            assertEquals(emptySet<String>(), card.paths())
            assertEquals(4, staging.media.list()!!.size)
        }

    @Test
    fun `half a file does not stay on a full card`() = runTest {
        for (canRename in listOf(true, false)) {
            card.canRename = canRename
            stage("1.mp4", "2.mp4")
            var written = 0
            card.redirect = { if (++written == 2) File("/dev/full") else it }

            val failure = failure()

            assertEquals(ErrorCategory.StorageFull, failure?.let(FileErrors::categoryOf))
            assertEquals(emptySet<String>(), card.paths())
        }
    }

    /** What the card holds while something is copied to it. */
    private fun watchCopies(): List<Set<String>> {
        val seen = mutableListOf<Set<String>>()
        card.redirect = { file -> file.also { seen += card.paths() } }
        return seen
    }

    @Test
    fun `a file has its name only when all of it is there`() = runTest {
        stage("Youtube/1.mp4", "Youtube/2.mp4")
        val seen = watchCopies()

        val files = publish()

        assertEquals(2, seen.size)
        assertEquals(setOf("Youtube/.selkie-copy.mp4"), seen[0])
        assertEquals(2, seen[1].size)
        assertTrue("$seen", "Youtube/.selkie-copy.mp4" in seen[1])
        assertEquals(setOf("Youtube/1.mp4", "Youtube/2.mp4"), card.paths())
        val names = files.map { Uri.decode(it).substringAfterLast('/') }.toSet()
        assertEquals("The links lead to the files with their names", setOf("1.mp4", "2.mp4"), names)
    }

    @Test
    fun `what is left of a copy is deleted with the next one`() = runTest {
        File(card.folder, ".selkie-copy.mp4").writeText("half")
        File(card.folder, ".selkie-copy (1).webm").writeText("half")
        File(card.folder, ".hidden.mp4").writeText("mine")
        stage("Clip.mp4")

        publish()

        assertEquals(setOf("Clip.mp4", ".hidden.mp4"), card.paths())
        assertEquals("Clip.mp4", File(card.folder, "Clip.mp4").readText())
    }

    @Test
    fun `a folder whose files cannot be renamed works as well`() = runTest {
        card.canRename = false
        stage("Clip.mp4")
        val seen = watchCopies()

        publish()

        assertEquals(listOf(setOf("Clip.mp4")), seen)
        assertEquals(setOf("Clip.mp4"), card.paths())
        assertEquals("Clip.mp4", File(card.folder, "Clip.mp4").readText())
    }

    @Test
    fun `a name that the card refuses is a problem of the folder`() = runTest {
        stage("1.mp4", "2.mp4")
        card.beforeRename = { check(it != "2.mp4") { "Failed to rename" } }

        val failure = failure()

        assertEquals(ErrorCategory.FolderProblem, failure?.let(FileErrors::categoryOf))
        assertEquals(emptySet<String>(), card.paths())
        assertEquals(2, staging.media.list()!!.size)
    }

    // They call it an invalid argument, and nobody says that it is because of the name.
    @Test
    fun `a card that refuses emojis gets names without them`() = runTest {
        val refuse = { name: String -> check(name.none(Char::isSurrogate)) { "Failed to touch" } }
        card.beforeCreate = refuse
        card.beforeRename = refuse
        stage("🎉 Party/Clip 🦭.mp4", "🎉 Party/Clip 🦭.en.vtt", "Plain.mp4")

        publish()

        assertEquals(
            setOf("Party/Clip.mp4", "Party/Clip.en.vtt", "Plain.mp4"),
            card.paths(),
        )
    }

    @Test
    fun `every other card keeps the emojis`() = runTest {
        stage("🎉 Party/Clip 🦭.mp4")

        publish()

        assertEquals(setOf("🎉 Party/Clip 🦭.mp4"), card.paths())
    }

    @Test
    fun `what is left of a name without emojis is still a name`() {
        val names =
            mapOf(
                "🎉.mp4" to "_.mp4",
                "🎉/🎊.en.vtt" to "_/_.en.vtt",
                "🦭 One 🎉🎊 two.mp4" to "One two.mp4",
                "I ❤ you 👩‍👩‍👧.mp4" to "I ❤ you.mp4",
                "👍🏽 ok.mp4" to "ok.mp4",
                ".hidden/日本語.mp4" to ".hidden/日本語.mp4",
            )

        for ((name, plain) in names) assertEquals(plain, name.withoutEmojis())
    }

    @Test
    fun `hidden files do not go to the card`() = runTest {
        stage("Clip.mp4")

        publish(hidden = true)

        assertEquals(emptySet<String>(), card.paths())
        assertTrue(File(temporary.root, "hidden/Clip.mp4").exists())
    }
}
