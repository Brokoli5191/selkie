package app.brokoli5191.selkie.storage

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.media.MediaType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.StorageVolumeBuilder
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [FakeGallery::class, ShadowDocumentsProvider::class])
class SavedFilesTest {
    @get:Rule val folder = TemporaryFolder()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val files = SavedFiles(app)
    private lateinit var card: FakeSdCard

    @Before
    fun setUp() {
        card = FakeSdCard.insert(folder.root)
        // Every test has a storage of its own, but this remembers the first one.
        ReflectionHelpers.getStaticField<MutableMap<*, *>>(FileProvider::class.java, "sCache")
            .clear()
        val types = shadowOf(MimeTypeMap.getSingleton())
        types.addExtensionMimeTypeMapping("mp4", "video/mp4")
        types.addExtensionMimeTypeMapping("webm", "video/webm")
        types.addExtensionMimeTypeMapping("mp3", "audio/mpeg")
    }

    private fun onPhone(name: String): String {
        val file = File(Environment.getExternalStorageDirectory(), "Download/Selkie/$name")
        file.parentFile?.mkdirs()
        file.writeText(name)
        return file.path
    }

    private fun onCard(name: String): String {
        File(card.folder, name).writeText(name)
        return DocumentsContract.buildDocumentUriUsingTree(card.tree, "root/$name").toString()
    }

    private fun onBoth(test: (path: String, name: String) -> Unit) {
        test(onPhone("clip.mp4"), "clip.mp4")
        test(onCard("clip.mp4"), "clip.mp4")
    }

    @Test
    fun `knows a file that is there but closed to this app`() {
        val path = onPhone("old.mp4")
        assertFalse(files.isClosed(path))

        val file = File(path)
        file.setReadable(false)
        // Whoever runs the tests as root may read everything.
        assumeFalse(file.canRead())
        assertTrue(files.isClosed(path))
    }

    @Test
    fun `a file that is gone is not closed`() {
        assertFalse(files.isClosed("/storage/emulated/0/Movies/gone.mp4"))
        assertFalse(files.isClosed(onCard("clip.mp4")))
    }

    /** What the other app gets if it opens the link. */
    private fun contentOf(uri: Uri): String =
        app.contentResolver.openInputStream(uri)!!.use { it.reader().readText() }

    private val Intent.streams: List<Uri>
        get() =
            IntentCompat.getParcelableArrayListExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
                .orEmpty()

    private val Intent.mayRead: Boolean
        get() = flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0

    @Test
    fun `knows whether a file is there and how large it is`() = onBoth { path, name ->
        assertTrue(files.exists(path))
        assertEquals(name.length.toLong(), files.size(path))

        files.delete(listOf(path))

        assertFalse(files.exists(path))
        assertEquals(0L, files.size(path))
    }

    @Test
    fun `finds out the name and the type of a link`() {
        val song = "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3A/document/"

        assertEquals("My song.m4a", files.nameOf(song + "1A2B-3C4D%3AMusic%2FMy%20song.m4a"))
        assertEquals("My song.m4a", files.nameOf(song + "1A2B-3C4D%3AMy%20song.m4a"))
        assertEquals("Part 1: Tide.m4a", files.nameOf(song + "1A2B-3C4D%3APart%201%3A%20Tide.m4a"))
        assertEquals(MediaType.Audio, files.typeOf(song + "1A2B-3C4D%3AMy%20song.m4a"))
        assertEquals("100% me.mp4", files.nameOf("/storage/emulated/0/Movies/100% me.mp4"))
    }

    @Test
    fun `says where a file is the way people know it`() {
        val volume =
            StorageVolumeBuilder(
                    "1",
                    folder.newFolder("1A2B-3C4D"),
                    "SanDisk card",
                    Process.myUserHandle(),
                    Environment.MEDIA_MOUNTED,
                )
                .setFsUuid("1A2B-3C4D")
                .setIsPrimary(false)
                .build()
        shadowOf(app.getSystemService<StorageManager>()).addStorageVolume(volume)
        val provider = "content://com.android.externalstorage.documents/tree/"

        val places =
            files.placesOf(
                listOf(
                    onPhone("clip.mp4"),
                    provider + "1A2B-3C4D%3AMusic/document/1A2B-3C4D%3AMusic%2FMy%20song.m4a",
                    // Nobody knows what a card is called that is not in the phone.
                    provider + "9F9F-9F9F%3AMusic/document/9F9F-9F9F%3AMusic%2FMy%20song.m4a",
                    onCard("other.mp4"),
                    "/data/elsewhere.mp4",
                ),
            )

        assertEquals(
            listOf(
                "Download/Selkie/clip.mp4",
                "SanDisk card/Music/My song.m4a",
                "9F9F-9F9F/Music/My song.m4a",
                "other.mp4",
                "/data/elsewhere.mp4",
            ),
            places,
        )
    }

    /** As with files of an earlier installation, which belong to nobody. */
    @Test
    fun `says which files are still there after deleting them`() {
        val gone = onPhone("gone.mp4")
        // Nobody can delete a folder with something in it that way.
        val closed = File(onPhone("closed/clip.mp4")).parent!!

        assertEquals(listOf(closed), files.delete(listOf(gone, closed, onCard("other.mp4"))))
        assertEquals(emptyList<String>(), files.delete(listOf(gone)))
    }

    @Test
    fun `tells the gallery what is deleted`() {
        val path = onPhone("clip.mp4")

        files.delete(listOf(onCard("other.mp4"), path))

        assertEquals(listOf(path), FakeGallery.files.toList())
        assertEquals(emptySet<String>(), card.paths())
    }

    @Test
    fun `deletes the rest if something is gone already`() {
        val gone = onCard("gone.mp4").also { files.delete(listOf(it)) }
        val other = onCard("other.mp4")

        files.delete(listOf(gone, "/storage/emulated/0/gone.mp4", other))

        assertFalse(files.exists(other))
    }

    @Test
    fun `another app can open a file`() = onBoth { path, name ->
        val intent = files.viewIntent(path)!!

        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("video/mp4", intent.type)
        assertTrue(intent.mayRead)
        assertEquals("content", intent.data?.scheme)
        assertEquals(name, contentOf(intent.data!!))
    }

    @Test
    fun `another app can get a single file`() = onBoth { path, name ->
        val intent = files.shareIntent(listOf(path))!!

        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("video/mp4", intent.type)
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        assertEquals(name, contentOf(uri!!))
        assertTrue(intent.mayRead)
        assertEquals(
            "Android gives the permission only for these",
            uri,
            intent.clipData?.getItemAt(0)?.uri,
        )
    }

    @Test
    fun `another app can get several files at once`() {
        val names = listOf("a.mp4", "b.webm", "c.mp4")

        val intent = files.shareIntent(names.map(::onPhone))!!

        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertEquals("video/*", intent.type)
        assertEquals(names, intent.streams.map(::contentOf))
        val clip = intent.clipData!!
        assertEquals(intent.streams, (0 until clip.itemCount).map { clip.getItemAt(it).uri })
    }

    @Test
    fun `files of different kinds have no common type`() {
        val intent = files.shareIntent(listOf(onPhone("a.mp4"), onPhone("b.mp3"), onCard("c.mp4")))

        assertEquals("*/*", intent?.type)
        assertEquals(3, intent?.streams?.size)
    }

    @Test
    fun `files that are gone are left out`() = onBoth { path, _ ->
        val other = onPhone("other.mp4")
        files.delete(listOf(path))

        assertNull(files.viewIntent(path))
        assertNull(files.shareIntent(listOf(path)))
        assertNull(files.shareIntent(emptyList()))
        assertEquals(Intent.ACTION_SEND, files.shareIntent(listOf(path, other))?.action)
    }

    @Test
    fun `a file in a place that no other app can open crashes nobody`() {
        val hidden = File(app.noBackupFilesDir, "hidden.mp4").apply { writeText("a") }

        assertTrue(files.exists(hidden.path))
        assertNull(files.viewIntent(hidden.path))
        assertNull(files.shareIntent(listOf(hidden.path)))
    }

    /** Since Android 11 the folder for downloads can be there without a detour. */
    @Test
    fun `another app can open files on an SD card that have a path`() {
        val file = File("/storage/1A2B-3C4D/Download/Selkie/clip.mp4")

        val uri = FileProvider.getUriForFile(app, SavedFiles.authority(app), file)

        assertEquals("clip.mp4", uri.lastPathSegment)
        assertNotEquals(file.toUri(), uri)
    }
}
