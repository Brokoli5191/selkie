package app.brokoli5191.selkie.storage

import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChosenFoldersTest {
    private val phone = Volume(File("/storage/emulated/0"), "Internal storage", isPhone = true)
    private val card = Volume(File("/storage/1A2B-3C4D"), "SD card", isPhone = false)
    private val volumes = listOf(phone, card)

    // From a link of the file picker to a path

    private fun pathOf(id: String, authority: String = STORAGE): String? =
        folderOf(DocumentsContract.buildTreeDocumentUri(authority, id), volumes)?.path

    @Test
    fun `a folder of the phone has a path`() {
        assertEquals("/storage/emulated/0/Download/My songs", pathOf("primary:Download/My songs"))
        assertEquals("/storage/emulated/0", pathOf("primary:"))
        assertEquals("/storage/emulated/0/Documents/Clips", pathOf("home:Clips"))
    }

    @Test
    fun `a folder of a card has a path`() {
        assertEquals("/storage/1A2B-3C4D/Music/New", pathOf("1A2B-3C4D:Music/New"))
        assertEquals("/storage/1A2B-3C4D", pathOf("1A2B-3C4D:"))
        assertEquals("/storage/1A2B-3C4D/Music", pathOf("1a2b-3c4d:Music"))
    }

    @Test
    fun `a card that is gone keeps its path`() {
        assertEquals("/storage/FFFF-0000/Music", pathOf("FFFF-0000:Music"))
    }

    // The picker has two ways to the same folder.
    @Test
    fun `the list of downloads leads to the phone as well`() {
        assertEquals("/storage/emulated/0/Download", pathOf("downloads", DOWNLOADS))
        assertEquals(
            "/storage/emulated/0/Download/Songs",
            pathOf("raw:/storage/emulated/0/Download/Songs", DOWNLOADS),
        )
        assertNull(pathOf("msd:1000000033", DOWNLOADS))
    }

    @Test
    fun `everything else has no path`() {
        assertNull(pathOf("acc=1;doc=2", "com.google.android.apps.docs.storage"))
        assertNull(folderOf(Uri.parse("content://$STORAGE/document/primary%3ASongs"), volumes))
        assertNull(folderOf(Uri.EMPTY, volumes))
    }

    @Test
    fun `the file picker opens where files go now`() {
        for (path in listOf("/storage/emulated/0/Download/Selkie", "/storage/1A2B-3C4D/My songs")) {
            val link = pickerLinkOf(File(path), volumes)!!
            val id = DocumentsContract.getDocumentId(link)
            assertEquals(File(path), pathOf(link.authority, id, volumes))
        }
        assertNull(pickerLinkOf(File("/storage/FFFF-0000/Music"), volumes))
    }

    // Names

    private fun nameOf(path: String): String = nameOf(File(path), volumes)

    @Test
    fun `folders have the names that people know`() {
        assertEquals("Download/Selkie", nameOf("/storage/emulated/0/Download/Selkie"))
        assertEquals("Internal storage", nameOf("/storage/emulated/0"))
        assertEquals("SD card/Music/New", nameOf("/storage/1A2B-3C4D/Music/New"))
        assertEquals("SD card", nameOf("/storage/1A2B-3C4D"))
    }

    @Test
    fun `a card that is gone has only its number`() {
        assertEquals("FFFF-0000/Music", nameOf("/storage/FFFF-0000/Music"))
        assertEquals("1A2B-3C4D5/Music", nameOf("/storage/1A2B-3C4D5/Music"))
    }

    @Test
    fun `a link has the name of its folder`() {
        val tree = DocumentsContract.buildTreeDocumentUri(STORAGE, "1A2B-3C4D:Selkie")
        assertEquals("SD card/Selkie", nameOf(tree, volumes))
        val cloud = DocumentsContract.buildTreeDocumentUri("com.example.cloud", "7:Holiday")
        assertEquals("Holiday", nameOf(cloud, volumes))
        // Its row says already that it is on the card, and nobody knows the number of that.
        val gone = DocumentsContract.buildTreeDocumentUri(STORAGE, "FFFF-0000:Music")
        assertEquals("Music", nameOf(gone, volumes))
        val whole = DocumentsContract.buildTreeDocumentUri(STORAGE, "FFFF-0000:")
        assertEquals("FFFF-0000", nameOf(whole, volumes))
    }

    // What Android lets apps save where

    private fun openFolders(
        use: FolderUse,
        volume: Volume = phone,
        sdk: Int = Build.VERSION_CODES.BAKLAVA,
        hasFullAccess: Boolean = false,
    ): Set<String> =
        ALL_FOLDERS.filterNot {
                isClosed(File(volume.folder, "$it/New"), use, volumes, sdk, hasFullAccess)
            }
            .toSet()

    @Test
    fun `since version 11 the first folder decides what may be saved in it`() {
        val forAll = setOf("Download", "Documents")
        val forSongs =
            setOf("Music", "Podcasts", "Audiobooks", "Recordings") +
                setOf("Ringtones", "Alarms", "Notifications")
        for (volume in volumes) {
            assertEquals(
                forAll + setOf("Movies", "DCIM", "Pictures"),
                openFolders(FolderUse.Videos, volume),
            )
            assertEquals(forAll + forSongs, openFolders(FolderUse.Audio, volume))
            assertEquals(forAll + setOf("DCIM", "Pictures"), openFolders(FolderUse.Images, volume))
            assertEquals(forAll, openFolders(FolderUse.Commands, volume))
        }
    }

    @Test
    fun `the storage itself is no place for files`() {
        assertTrue(isClosed(phone.folder, FolderUse.Videos, volumes, 36, hasFullAccess = false))
    }

    @Test
    fun `capital letters do not matter`() {
        val folder = File(phone.folder, "movies/new")
        assertFalse(isClosed(folder, FolderUse.Videos, volumes, 36, hasFullAccess = false))
    }

    @Test
    fun `version 11 has no folder for recordings`() {
        assertFalse("Recordings" in openFolders(FolderUse.Audio, sdk = Build.VERSION_CODES.R))
        assertTrue("Recordings" in openFolders(FolderUse.Audio, sdk = Build.VERSION_CODES.S))
    }

    @Test
    fun `access to all files opens every folder`() {
        for (volume in volumes) {
            assertEquals(
                ALL_FOLDERS,
                openFolders(FolderUse.Commands, volume, hasFullAccess = true),
            )
        }
    }

    @Test
    fun `before version 11 only cards are closed`() {
        val sdk = Build.VERSION_CODES.Q
        assertEquals(ALL_FOLDERS, openFolders(FolderUse.Images, phone, sdk))
        assertEquals(emptySet<String>(), openFolders(FolderUse.Images, card, sdk))
    }

    // Only a try tells more about the folders of other apps and about a card that is gone.
    @Test
    fun `what the path does not tell stays open`() {
        val ofAnotherApp = File(phone.folder, "Android/data/com.example/files")
        val gone = File("/storage/FFFF-0000/Videos")
        for (folder in listOf(ofAnotherApp, gone)) {
            assertFalse(isClosed(folder, FolderUse.Videos, volumes, 36, hasFullAccess = false))
        }
    }

    private companion object {
        const val STORAGE = "com.android.externalstorage.documents"
        const val DOWNLOADS = "com.android.providers.downloads.documents"

        val ALL_FOLDERS =
            setOf("Download", "Documents", "Movies", "DCIM", "Pictures", "Music", "Podcasts") +
                setOf("Audiobooks", "Recordings", "Ringtones", "Alarms", "Notifications") +
                setOf("Videos of mine")
    }
}
