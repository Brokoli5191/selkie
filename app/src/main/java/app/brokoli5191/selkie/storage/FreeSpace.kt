package app.brokoli5191.selkie.storage

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.content.getSystemService
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * How much room there is, in bytes.
 *
 * @param card on the SD card, or null if no files go there
 */
data class FreeSpace(val phone: Long, val card: Long? = null) {
    companion object {
        /** For what nobody can find out. Everything fits then, so nobody is warned for nothing. */
        const val UNKNOWN = Long.MAX_VALUE

        val Unknown = FreeSpace(UNKNOWN)
    }
}

/** Android's page that shows what takes up the space on the phone. */
fun storageSettings(): Intent = Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)

/** Asks Android how much room there is where [folders] are. Every answer takes a moment. */
class StorageSpace(private val context: Context, private val folders: () -> Folders) {
    private val storage = context.getSystemService<StorageManager>()!!

    @Volatile private var askedAt: Duration? = null

    /**
     * The number that Android's own page about the storage shows. It counts what other apps only
     * keep to be faster, because Android deletes that when there is little room.
     */
    suspend fun free(): FreeSpace = measure { phone ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) phone.usableSpace
        else {
            val volume = storage.getUuidForPath(phone)
            context.getSystemService<StorageStatsManager>()!!.getFreeBytes(volume)
        }
    }

    /**
     * What files can use this very moment.
     *
     * @param wanted if there is less than that, Android is asked to make room
     */
    suspend fun usable(wanted: Long = 0): FreeSpace = measure { phone ->
        val isTight = phone.usableSpace < wanted
        if (isTight && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) makeRoom(phone, wanted)
        phone.usableSpace
    }

    private suspend fun measure(spaceOf: (phone: File) -> Long): FreeSpace =
        withContext(Dispatchers.IO) {
            val access = DeviceFolderAccess(context)
            FreeSpace(phone = spaceIn(access.phone.folder, spaceOf), card = cardSpace(access))
        }

    private fun cardSpace(access: FolderAccess): Long? {
        val folder = folders().sdCard ?: return null
        val volumes = access.volumes()
        val volume = folderOf(folder, volumes)?.let(volumes::of) ?: return FreeSpace.UNKNOWN
        // The file picker shows the folders of the phone as well.
        return if (volume.isPhone) null else spaceIn(volume.folder, File::getUsableSpace)
    }

    private fun spaceIn(volume: File, spaceOf: (File) -> Long): Long =
        // Something without any size is not full, it is not there.
        if (volume.totalSpace == 0L) FreeSpace.UNKNOWN
        else runCatching { spaceOf(volume) }.getOrElse { volume.usableSpace }

    /**
     * Android only deletes what other apps have in their caches if somebody asks for room. It wants
     * to keep a part of the storage for itself then, so its answer is not what is free.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun makeRoom(phone: File, wanted: Long) {
        val now = SystemClock.elapsedRealtime().milliseconds
        if (askedAt?.let { now - it < PATIENCE } == true) return
        askedAt = now
        runCatching {
            val volume = storage.getUuidForPath(phone)
            // If that is not enough, all other apps would become slower for nothing.
            if (storage.getAllocatableBytes(volume) >= wanted) storage.allocateBytes(volume, wanted)
        }
    }

    private companion object {
        /** Android asks not to call this more often. */
        val PATIENCE = 60.seconds
    }
}
