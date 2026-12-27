package app.brokoli5191.selkie.download

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

/**
 * The output of yt-dlp and its helpers for every task, for whoever wants to know more than the
 * short explanation of an error. While a task runs it is in memory, afterwards in a file.
 */
class TaskLogs(private val folder: File) {
    private val open = ConcurrentHashMap<String, Log>()

    /** Starts a new log. The one from an earlier attempt is replaced. */
    fun open(taskId: String): Log = Log(taskId).also { open[taskId] = it }

    /** All lines of the log, again whenever some are added. */
    fun lines(taskId: String): Flow<List<String>> = open[taskId]?.updates ?: flowOf(read(taskId))

    fun read(taskId: String): List<String> =
        open[taskId]?.lines ?: runCatching { file(taskId).readLines() }.getOrDefault(emptyList())

    fun delete(taskId: String) {
        open -= taskId
        file(taskId).delete()
    }

    /** Deletes the logs of tasks that do not exist any more. */
    fun deleteAllBut(taskIds: Set<String>) {
        folder
            .listFiles()
            .orEmpty()
            .filter { it.nameWithoutExtension !in taskIds }
            .forEach(File::delete)
    }

    private fun file(taskId: String) = File(folder, "$taskId.log")

    inner class Log internal constructor(private val taskId: String) : AutoCloseable {
        private val content = ArrayDeque<String>()
        private val version = MutableStateFlow(0)

        val lines: List<String>
            get() = synchronized(content) { content.toList() }

        internal val updates: Flow<List<String>> = flow {
            // Some commands print hundreds of lines a second, and nobody reads that fast.
            version.collect {
                emit(lines)
                delay(UPDATE_INTERVAL)
            }
        }

        fun add(line: String) {
            synchronized(content) {
                if (content.size == MAX_LINES) content.removeFirst()
                content.addLast(line.withoutSecrets())
            }
            version.value++
        }

        /** Moves the log into its file. */
        override fun close() {
            folder.mkdirs()
            runCatching { file(taskId).writeText(lines.joinToString("\n")) }
            open.remove(taskId, this)
        }
    }

    private companion object {
        const val MAX_LINES = 2000
        val UPDATE_INTERVAL = 100.milliseconds
    }
}

// socks5://user:password@host
private val URL_LOGIN = Regex("""(\w+://)[^/\s@'"]+@""")

// yt-dlp prints whole requests with --print-traffic, with line breaks as \r\n in the text.
private val SECRET_HEADER =
    Regex(
        """\b((?:set-)?cookie|(?:proxy-)?authorization)(['"]?\s*[:=]\s*)(?:(?!\\r|\\n).)+""",
        RegexOption.IGNORE_CASE,
    )

/** Takes out what would let somebody else use an account of the user. */
fun String.withoutSecrets(): String = replace(URL_LOGIN, "$1***@").replace(SECRET_HEADER, "$1$2***")
