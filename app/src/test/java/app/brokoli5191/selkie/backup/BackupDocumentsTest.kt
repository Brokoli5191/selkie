package app.brokoli5191.selkie.backup

import android.app.Application
import android.net.Uri
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.storage.FakeSdCard
import app.brokoli5191.selkie.storage.ShadowDocumentsProvider
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowDocumentsProvider::class])
class BackupDocumentsTest {
    @get:Rule val folder = TemporaryFolder()

    private val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
    private val documents = BackupDocuments(resolver, BackupFile(iterations = 10))
    private lateinit var place: FakeSdCard

    @Before
    fun setUp() {
        place = FakeSdCard.insert(folder.root)
    }

    private suspend fun readBackup(document: Uri, password: String): Backup {
        val locked = documents.read(document) as BackupContent.Locked
        return (locked.open(password) as BackupContent.Open).backup
    }

    @Test
    fun `what was written can be read again`() = runTest {
        val document = place.newDocument("a.selkie")

        assertTrue(documents.write(document, BackupSamples.backup, "password"))

        assertEquals(BackupSamples.backup, readBackup(document, "password"))
    }

    @Test
    fun `nothing of an older file stays behind the backup`() = runTest {
        val document = place.newDocument("a.selkie", ByteArray(100_000))

        documents.write(document, BackupSamples.backup, "password")

        assertEquals(BackupSamples.backup, readBackup(document, "password"))
    }

    // Otherwise somebody could take the empty file for a backup.
    @Test
    fun `nothing is left if it cannot be written`() = runTest {
        val document = place.newDocument("a.selkie")
        place.redirect = { File(folder.root, "missing/${it.name}") }

        assertFalse(documents.write(document, BackupSamples.backup, "password"))

        assertEquals(emptySet<String>(), place.paths())
    }

    @Test
    fun `a file that is gone says so`() = runTest {
        val document = place.newDocument("a.selkie")
        documents.delete(document)

        assertEquals(BackupContent.Problem.Closed, documents.read(document))
        assertEquals(
            BackupContent.Problem.Closed,
            documents.read("content://nobody/1".toUri()),
        )
    }

    @Test
    fun `other files are no backup`() = runTest {
        val short = place.newDocument("a.mp4", "ftyp".toByteArray())
        assertEquals(BackupContent.Problem.NoBackup, documents.read(short))
        val movie = place.newDocument("movie.mp4")
        File(folder.root, "movie.mp4").outputStream().use { stream ->
            repeat(51) { stream.write(ByteArray(1_000_000)) }
        }
        assertEquals(BackupContent.Problem.NoBackup, documents.read(movie))
    }
}
