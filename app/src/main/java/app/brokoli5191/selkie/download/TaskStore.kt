package app.brokoli5191.selkie.download

import java.io.File
import java.io.IOException
import kotlinx.serialization.json.Json

/** Keeps the queue for the next start of the app. */
interface TaskStore {
    fun load(): List<Task>

    fun save(tasks: List<Task>)
}

class FileTaskStore(private val file: File) : TaskStore {
    private val json = Json { ignoreUnknownKeys = true }

    override fun load(): List<Task> =
        try {
            json.decodeFromString(file.readText())
        } catch (e: IOException) {
            emptyList()
        } catch (e: IllegalArgumentException) {
            // Written by another version. Losing the queue is better than not starting at all.
            emptyList()
        }

    /** Replaces the file in one step, so that a crash leaves either the old or the new list. */
    override fun save(tasks: List<Task>) {
        val new = File(file.path + ".new")
        new.writeText(json.encodeToString(tasks))
        if (!new.renameTo(file)) throw IOException("Could not write $file")
    }
}
