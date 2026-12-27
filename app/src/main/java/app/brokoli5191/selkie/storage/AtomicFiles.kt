package app.brokoli5191.selkie.storage

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.SyncFailedException

/**
 * Replaces the content of this file in one step. If the phone is full or loses its power while this
 * runs, the old content is still there. Only one thread may do this to a file at a time.
 */
fun File.writeAtomically(text: String) {
    val folder = parentFile
    if (folder != null && !folder.isDirectory) folder.mkdirs()
    val new = File("$path.new")
    try {
        FileOutputStream(new).use {
            it.write(text.encodeToByteArray())
            it.sync()
        }
        if (!new.renameTo(this)) throw IOException("Could not write $this")
    } finally {
        new.delete()
    }
}

/**
 * Waits until the content has left the memory of the system. Without this, a file that is renamed
 * right afterwards can be empty after a loss of power.
 */
fun FileOutputStream.sync() {
    try {
        fd.sync()
    } catch (e: SyncFailedException) {
        // Not every file system can do this.
    }
}
