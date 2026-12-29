package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.storage.writeAtomically
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * The output of yt-dlp and its helpers for every task, for whoever wants to know more than the
 * short explanation of an error. While a task runs it is in memory, afterwards in a file.
 */
class TaskLogs(private val folder: File) {
    private val open = MutableStateFlow(emptyMap<String, Log>())

    /**
     * Opens the log of a task, which several programs can write one after the other. Whoever begins
     * a new attempt should [delete] the old one first.
     */
    fun open(taskId: String): Log {
        val log = Log(taskId, read(taskId))
        open.update { it + (taskId to log) }
        return log
    }

    /** All lines of the log, again whenever some are added or a new attempt begins. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun lines(taskId: String): Flow<List<String>> =
        open
            .map { it[taskId] }
            .distinctUntilChanged()
            .flatMapLatest { it?.updates ?: flowOf(read(taskId)) }

    fun read(taskId: String): List<String> =
        open.value[taskId]?.lines
            ?: runCatching { file(taskId).readLines() }.getOrDefault(emptyList())

    fun delete(taskId: String) {
        open.update { it - taskId }
        file(taskId).delete()
    }

    /**
     * Deletes the logs of tasks that do not exist any more.
     *
     * @param taskIds is asked after the files are known, otherwise a task that is added right now
     *   could lose its log
     */
    fun deleteAllBut(taskIds: () -> Set<String>) {
        val files = folder.listFiles().orEmpty()
        val existing = taskIds()
        files.filter { it.nameWithoutExtension !in existing }.forEach(File::delete)
    }

    private fun file(taskId: String) = File(folder, "$taskId.log")

    inner class Log internal constructor(private val taskId: String, before: List<String>) :
        AutoCloseable {
        private val content = ArrayDeque(before)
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
            // It can be megabytes long, and whoever reads the log should not have to wait for it.
            // What Selkie adds itself can be more than one line, as it is in the file.
            val safeLines = line.withoutSecrets().lines()
            synchronized(content) {
                content.addAll(safeLines)
                while (content.size > MAX_LINES) content.removeFirst()
            }
            version.update { it + 1 }
        }

        /** Moves the log into its file. */
        override fun close() {
            // On a full phone it stays in memory, because that is when somebody wants to read it.
            runCatching { file(taskId).writeAtomically(lines.joinToString("\n")) }
                .onSuccess { open.update { if (it[taskId] === this) it - taskId else it } }
        }
    }

    private companion object {
        const val MAX_LINES = 2000
        val UPDATE_INTERVAL = 100.milliseconds
    }
}

/**
 * Everything that can repeat has a limit. The answer of a website can be one line of megabytes, and
 * Android gives up on an expression that has to remember too much.
 */
private val SECRETS =
    listOf(
        // What yt-dlp knows about a format, as JSON or the way Python writes it.
        Regex(
            """(["']cookies["']: )(?:"[^"\\]*+(?:\\.[^"\\]*+){0,9999}+"|""" +
                """'[^'\\]*+(?:\\.[^'\\]*+){0,9999}+')""",
        ) to "$1\"***\"",
        // socks5://user:password@host, where the password can contain an @
        Regex("""\b(\w{1,32}+://)[^/\s'"]{1,4096}@""") to "$1***@",
        // The same without the beginning, which yt-dlp accepts for a proxy.
        Regex(
            """(?<![^\s'"=,(\[{<])[^\s/:@'"]{1,256}+:[^\s/'"]{1,1024}@(?=[\w.\[-]{1,256}+:\d)""",
        ) to "***@",
        // yt-dlp prints whole requests with --print-traffic. The line breaks in there are written
        // as \r\n, so there is an n right before the name of a header.
        Regex(
            """(?:(?<=\\n)|\b)((?:set-)?cookie|(?:proxy-)?authorization)(['"]?\s{0,9}+[:=]\s{0,9}+)""" +
                """(?:(?!(?<!\\)\\[rn]).){1,16384}+""",
            RegexOption.IGNORE_CASE,
        ) to "$1$2***",
        // What else can stand for a login, as a header or in JSON, and as a part of a link. In
        // "Failed to fetch the token: HTTP Error 429", yt-dlp only says why there is none.
        Regex(
            """((?:(?<=\\n)|(?<![\w-]))(?!(?<=[a-z] )token: )""" +
                """[\w-]{0,64}(?:token|api[-_]?key|secret)""" +
                """['"]?\s{0,9}+:\s{0,9}+['"]?)(?:(?!['"]|\\[rn]).){1,16384}+""",
            RegexOption.IGNORE_CASE,
        ) to "$1***",
        Regex(
            """((?:(?<=\\n)|(?<![\w-]))[\w-]{0,64}(?:token|api[-_]?key|secret|password)=)""" +
                """[^\s'",;&\\]{1,16384}+""",
            RegexOption.IGNORE_CASE,
        ) to "$1***",
        // yt-dlp hides its passwords itself when it says how it was started, but not this one.
        Regex(
            """(--client-certificate-password(?:['"],\s|[\s=]))""" +
                """(?:(?!['"][,\]]|\s-).){1,4096}+""",
        ) to "$1***",
        // The cookies in a command for ffmpeg, one in each line, and those of a format as a text.
        Regex(
            """(?<![^\s;'"])[^\s;'"=]{1,256}+=[^;\n]{0,4096}+""" +
                """(?=(?:; path=[^;\n]{0,1024}+)?; domain=)""",
            RegexOption.IGNORE_CASE,
        ) to "***",
        // Both show a line of cookies.txt that Python cannot read.
        Regex("""(skipping cookie file entry|invalid Netscape format cookies file).*""") to
            "$1 ***",
    )

/** Takes out what would let somebody else use an account of the user. */
fun String.withoutSecrets(): String =
    SECRETS.fold(this) { text, (secret, replacement) -> text.replace(secret, replacement) }

/** What a program has said, for a dialog. If it was a lot, the last lines say the most. */
fun String.asLog(): String {
    val text = trim()
    // Without the beginning of its line, nobody could tell that something is a password.
    val end =
        if (text.length <= LONGEST_LOG) text
        else text.takeLast(LONGEST_LOG).substringAfter('\n', missingDelimiterValue = "")
    return end.withoutSecrets()
}

private const val LONGEST_LOG = 20_000
