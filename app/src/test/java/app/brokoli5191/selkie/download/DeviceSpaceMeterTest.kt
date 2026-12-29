package app.brokoli5191.selkie.download

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.storage.Folders
import app.brokoli5191.selkie.storage.StorageSpace
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeviceSpaceMeterTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun `it knows what there is already of every download`() = runTest {
        val library = FakeMediaLibrary(temporary.root, File("nowhere"))
        fun File.add(name: String, size: Int) {
            mkdirs()
            File(this, name).writeBytes(ByteArray(size))
        }
        library.staging("1", hidden = false).apply {
            parts.add("Otters.f137.mp4.part", size = 100)
            parts.add("Otters.f140.m4a", size = 10)
            images.add("Otters.webp", size = 1)
        }
        library.staging("2", hidden = false).apply {
            nextRecording().add("Live.mp4", size = 3_000)
            media.add("Live.mp4", size = 200)
        }
        val space =
            StorageSpace(ApplicationProvider.getApplicationContext<Application>()) {
                val folder = File("nowhere")
                Folders(folder, folder, folder, folder, folder)
            }

        val tasks = listOf(task(1), task(2), task(3))
        val measured = DeviceSpaceMeter(space, library).measure(tasks, wanted = 0)

        assertEquals(
            listOf(Kept(unfinished = 110), Kept(finished = 3_200), Kept()),
            tasks.map(measured::keptOf),
        )
    }
}
