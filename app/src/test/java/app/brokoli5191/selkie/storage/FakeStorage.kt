package app.brokoli5191.selkie.storage

import android.os.storage.StorageManager
import java.io.File
import java.util.UUID
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowStorageManager

/** Knows the volume of the phone and what Android could delete there, unlike Robolectric's own. */
@Implements(StorageManager::class)
class FakeStorage : ShadowStorageManager() {
    @Implementation fun getUuidForPath(path: File): UUID = StorageManager.UUID_DEFAULT

    @Implementation fun getAllocatableBytes(volume: UUID): Long = allocatable

    @Implementation
    fun allocateBytes(volume: UUID, bytes: Long) {
        requests += bytes
    }

    companion object {
        /** So much would be free if Android deleted all that it can. */
        var allocatable = 0L

        /** For how much somebody has asked. */
        val requests = mutableListOf<Long>()

        fun forget() {
            allocatable = 0
            requests.clear()
        }
    }
}
