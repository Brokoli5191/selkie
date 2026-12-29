package app.brokoli5191.selkie.download

import android.content.Context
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

    /**
     * Whether [load] could not read what was there. Its unfinished files are not left over then.
     */
    val hasLostTasks: Boolean
        get() = false
}

class FileTaskStore(private val file: File) : TaskStore {
    /** The queue as it was when it could not be read. */
    private val damaged = File("${file.path}.damaged")

    override var hasLostTasks = false
        private set

    /** Another version may have written the file, with settings that this one does not know. */
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    override fun load(): List<Task> {
        val tasks = read(file)
        // Otherwise the next change of the queue would write over it.
        if (tasks == null) file.renameTo(damaged)
        // It may have been only that one time, or the app has been updated since then.
        val found = read(damaged)
        hasLostTasks = tasks == null || found == null
        if (found.isNullOrEmpty()) return tasks.orEmpty()
        val all = (tasks.orEmpty() + found).distinctBy(Task::id)
        if (runCatching { save(all) }.isSuccess) damaged.delete()
        return all
    }

    /** Null if there is a file, but nothing in it makes sense. */
    private fun read(file: File): List<Task>? {
        if (!file.exists()) return emptyList()
        val stored =
            try {
                json.parseToJsonElement(file.readText()) as? JsonArray
            } catch (e: IOException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            } ?: return null
        // One by one, so that a task which makes no sense does not take the others with it.
        val tasks = stored.mapNotNull {
            runCatching { json.decodeFromJsonElement<Task>(it) }.getOrNull()
        }
        return tasks.takeIf { it.isNotEmpty() || stored.isEmpty() }
    }

    override fun save(tasks: List<Task>) = file.writeAtomically(json.encodeToString(tasks))

    /** Only looks. The file belongs to the process of the app, and this is for another one. */
    fun peek(): List<Task> = read(file).orEmpty()

    companion object {
        /** Where the queue of this phone is. */
        fun fileIn(context: Context) = File(context.filesDir, "tasks.json")
    }
}
