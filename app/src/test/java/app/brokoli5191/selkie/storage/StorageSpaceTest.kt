package app.brokoli5191.selkie.storage

import android.app.Application
import android.app.usage.StorageStatsManager
import android.net.Uri
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.Duration
import kotlinx.coroutines.test.runTest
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
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.StorageVolumeBuilder

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [FakeStorage::class])
class StorageSpaceTest {
    @get:Rule val temporary = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private var chosen: String? = null
    private val space =
        StorageSpace(context) {
            val folder = File("Selkie")
            val card = chosen?.let {
                Uri.parse("content://com.android.externalstorage.documents/tree/$it")
            }
            Folders(folder, folder, folder, folder, folder, card)
        }

    @Before
    fun createPhone() {
        FakeStorage.forget()
        ShadowEnvironment.setExternalStorageDirectory(temporary.newFolder("phone").toPath())
    }

    private fun insertCard() {
        val volume =
            StorageVolumeBuilder(
                    "1",
                    temporary.newFolder("1A2B-3C4D"),
                    "SanDisk card",
                    Process.myUserHandle(),
                    Environment.MEDIA_MOUNTED,
                )
                .setFsUuid("1A2B-3C4D")
                .setIsPrimary(false)
                .build()
        shadowOf(context.getSystemService<StorageManager>()).addStorageVolume(volume)
    }

    @Test
    fun `it says the same as the page of Android`() = runTest {
        shadowOf(context.getSystemService<StorageStatsManager>())
            .setStorageDeviceFreeAndTotalBytes(StorageManager.UUID_DEFAULT, 5_000, 10_000)

        assertEquals(FreeSpace(phone = 5_000), space.free())
    }

    @Test
    fun `without an answer it counts what files can use`() = runTest {
        shadowOf(context.getSystemService<StorageStatsManager>())
            .removeStorageDevice(StorageManager.UUID_DEFAULT)

        assertTrue(space.free().phone in 1..<FreeSpace.UNKNOWN)
    }

    @Test
    fun `a storage that is not there is not full`() = runTest {
        temporary.root.resolve("phone").delete()

        assertEquals(FreeSpace.Unknown, space.free())
        assertEquals(FreeSpace.Unknown, space.usable())
    }

    @Test
    fun `Android only deletes something if that helps`() = runTest {
        FakeStorage.allocatable = A_LOT - 1
        space.usable()
        space.usable(wanted = 1)
        space.usable(wanted = A_LOT)
        assertEquals(emptyList<Long>(), FakeStorage.requests)

        ShadowSystemClock.advanceBy(Duration.ofMinutes(1))
        FakeStorage.allocatable = A_LOT
        space.usable(wanted = A_LOT)
        assertEquals(listOf(A_LOT), FakeStorage.requests)
    }

    @Test
    fun `nobody asks Android all the time`() = runTest {
        FakeStorage.allocatable = A_LOT

        repeat(3) { space.usable(wanted = A_LOT) }
        assertEquals(1, FakeStorage.requests.size)

        ShadowSystemClock.advanceBy(Duration.ofMinutes(1))
        repeat(3) { space.usable(wanted = A_LOT) }
        assertEquals(2, FakeStorage.requests.size)
    }

    @Test
    fun `the card counts only if files go there`() = runTest {
        insertCard()
        assertNull(space.free().card)

        chosen = "1A2B-3C4D%3ASelkie"
        assertTrue(space.free().card!! in 1..<FreeSpace.UNKNOWN)
        assertTrue(space.usable().card!! in 1..<FreeSpace.UNKNOWN)

        // The file picker shows the folders of the phone as well.
        chosen = "primary%3ASongs"
        assertNull(space.free().card)
    }

    @Test
    fun `a card that is not in the phone is not full`() = runTest {
        chosen = "1A2B-3C4D%3ASelkie"

        assertEquals(FreeSpace.UNKNOWN, space.free().card)
    }

    private companion object {
        /** More than any computer has. */
        const val A_LOT = Long.MAX_VALUE / 2
    }
}
