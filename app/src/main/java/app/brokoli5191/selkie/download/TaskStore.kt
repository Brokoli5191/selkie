package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.storage.writeAtomically
import java.io.File
import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeFromJsonElement

/** Keeps the queue for the next start of the app. */
interface TaskStore {
    fun load(): List<Task>

    fun save(tasks: List<Task>)
}

class FileTaskStore(private val file: File) : TaskStore {
    /** Another version may have written the file, with settings that this one does not know. */
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    override fun load(): List<Task> {
        val tasks =
            try {
                json.parseToJsonElement(file.readText()) as? JsonArray
            } catch (e: IOException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
        // One by one, so that a task which makes no sense does not take the others with it.
        return tasks.orEmpty().mapNotNull {
            runCatching { json.decodeFromJsonElement<Task>(it) }.getOrNull()
        }
    }

    override fun save(tasks: List<Task>) = file.writeAtomically(json.encodeToString(tasks))
}
