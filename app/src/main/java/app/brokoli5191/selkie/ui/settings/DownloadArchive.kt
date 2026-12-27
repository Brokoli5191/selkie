package app.brokoli5191.selkie.ui.settings

import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Something that was downloaded.
 *
 * @param line the way yt-dlp notes it, for example `youtube dQw4w9WgXcQ`
 */
@JvmInline
value class ArchiveEntry(val line: String) {
    /** The name that yt-dlp has for the website, in small letters. */
    val website: String
        get() = line.substringBefore(' ')

    val mediaId: String
        get() = line.substringAfter(' ')
}

/**
 * The file in which yt-dlp notes what it has downloaded, one line for each video.
 *
 * yt-dlp can add a line at any moment. A new file in place of the old one could lack this line, so
 * nothing here ever replaces the file or moves a line: an entry is removed by writing spaces over
 * it. For yt-dlp that is an empty line, which means nothing.
 */
class DownloadArchive(
    private val file: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val access = Mutex()

    /** The latest first. */
    suspend fun entries(): List<ArchiveEntry> = alone {
        val lines = if (file.exists()) file.readLines() else emptyList()
        lines.map(String::trim).filter(String::isNotEmpty).asReversed().distinct().map {
            ArchiveEntry(it)
        }
    }

    suspend fun remove(entries: Collection<ArchiveEntry>) = alone {
        if (!file.exists()) return@alone
        val unwanted = entries.mapTo(hashSetOf()) { it.line }
        RandomAccessFile(file, "rw").use { archive ->
            val content = ByteArray(archive.length().toInt()).also(archive::readFully)
            val (gone, left) = linesOf(content).partition { it.text in unwanted }
            val isUnchanged = archive.length() == content.size.toLong()
            if (isUnchanged && left.all { it.text.isEmpty() }) {
                archive.setLength(0)
            } else {
                gone.forEach {
                    archive.seek(it.start.toLong())
                    archive.write(ByteArray(it.end - it.start) { SPACE })
                }
            }
        }
    }

    private suspend fun <T> alone(block: () -> T): T =
        withContext(dispatcher) { access.withLock { block() } }
}

/** A line and its place in the file. */
private class Line(val start: Int, val end: Int, val text: String)

private fun linesOf(content: ByteArray): List<Line> = buildList {
    var start = 0
    while (start < content.size) {
        var end = start
        while (end < content.size && content[end] != NEW_LINE) end++
        add(Line(start, end, content.decodeToString(start, end).trim()))
        start = end + 1
    }
}

private const val NEW_LINE = '\n'.code.toByte()
private const val SPACE = ' '.code.toByte()
