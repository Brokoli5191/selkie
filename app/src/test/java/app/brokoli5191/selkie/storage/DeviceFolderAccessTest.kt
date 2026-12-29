package app.brokoli5191.selkie.storage

import android.app.AppOpsManager
import android.app.Application
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.StorageVolumeBuilder

@RunWith(RobolectricTestRunner::class)
class DeviceFolderAccessTest {
    @get:Rule val temporary = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var access: DeviceFolderAccess
    private lateinit var songs: File

    @Before
    fun createFolder() {
        // Robolectric has none, and Android looks there for the access to all files.
        ShadowEnvironment.addExternalDir("phone")
        letAllFiles(AppOpsManager.MODE_ERRORED)
        access = DeviceFolderAccess(context)
        songs = File(access.phone.folder, "Music/Songs").apply { check(mkdirs()) }
    }

    /** Whether Selkie has access to all files. */
    private fun letAllFiles(mode: Int) =
        shadowOf(context.getSystemService<AppOpsManager>())
            .setMode(ACCESS_TO_ALL_FILES, Process.myUid(), context.packageName, mode)

    private fun problemOf(
        folder: File,
        use: FolderUse = FolderUse.Audio,
        subtitles: String? = null,
    ) = access.problemOf(folder, use, subtitles)

    private fun insertCard(state: String = Environment.MEDIA_MOUNTED): File {
        val folder = temporary.newFolder("card")
        val volume =
            StorageVolumeBuilder("1", folder, "SanDisk card", Process.myUserHandle(), state)
                .setFsUuid("1A2B-3C4D")
                .setIsPrimary(false)
                .build()
        shadowOf(context.getSystemService<StorageManager>()).addStorageVolume(volume)
        return folder
    }

    @Test
    fun `a try leaves nothing behind`() {
        assertNull(problemOf(songs, subtitles = "vtt"))

        assertEquals(emptyList<String>(), songs.list().orEmpty().asList())
    }

    @Test
    fun `a folder that is not there yet can still be created`() {
        assertNull(problemOf(File(songs, "New")))
    }

    @Test
    fun `a folder for something else is refused without a try`() {
        assertEquals(FolderProblem.NotAllowed, problemOf(songs, FolderUse.Videos))

        letAllFiles(AppOpsManager.MODE_ALLOWED)
        assertNull(problemOf(songs, FolderUse.Videos))
    }

    @Test
    fun `a try finds out what the path does not tell`() {
        val noFolder = File(songs, "Song.m4a").apply { check(createNewFile()) }
        assertEquals(FolderProblem.NotAllowed, problemOf(noFolder))

        // Then it is not up to the access.
        letAllFiles(AppOpsManager.MODE_ALLOWED)
        assertEquals(FolderProblem.Unwritable, problemOf(noFolder))
    }

    @Test
    fun `where everything may be saved it is not up to the type`() {
        val noFolder = File(access.phone.folder, "Download").apply { check(createNewFile()) }

        assertEquals(FolderProblem.Unwritable, problemOf(noFolder))
    }

    @Test
    fun `subtitles have to work as well`() {
        val impossible = "a/b"

        assertEquals(FolderProblem.NoSubtitles, problemOf(songs, subtitles = impossible))
    }

    @Test
    fun `a card has the name that Android gives it`() {
        val folder = insertCard()

        assertEquals(listOf(access.phone, Volume(folder, "SanDisk card", false)), access.volumes())
        assertNull(problemOf(File(folder, "Music")))
        assertEquals(FolderProblem.NotAllowed, problemOf(File(folder, "Clips"), FolderUse.Videos))
    }

    @Test
    fun `a card that is not ready is missing`() {
        val folder = insertCard(Environment.MEDIA_UNMOUNTED)

        assertEquals(listOf(access.phone), access.volumes())
        assertEquals(FolderProblem.Missing, problemOf(File(folder, "Music")))
    }

    // The folder on the card that everything goes to

    @Test
    fun `the permission for a folder lasts until it is given back`() {
        val tree = DocumentsContract.buildTreeDocumentUri("com.example.cards", "1A2B-3C4D:Selkie")
        assertEquals(SdCardProblem.NotAllowed, access.problemOf(tree))

        access.keep(tree)
        assertTrue(context.contentResolver.persistedUriPermissions.single().isWritePermission)
        assertEquals(SdCardProblem.Missing, access.problemOf(tree))

        access.giveBack(tree)
        assertEquals(SdCardProblem.NotAllowed, access.problemOf(tree))
    }

    // After moving to a new phone, both are true, and choosing the folder again would not help.
    @Test
    fun `the card has to be there before Selkie asks for permission`() {
        val authority = "com.android.externalstorage.documents"
        val tree = DocumentsContract.buildTreeDocumentUri(authority, "card:Selkie")
        assertEquals(SdCardProblem.Missing, access.problemOf(tree))

        assertEquals("card", insertCard().name)
        assertEquals(SdCardProblem.NotAllowed, access.problemOf(tree))
    }

    private companion object {
        const val ACCESS_TO_ALL_FILES = "android:manage_external_storage"
    }
}
