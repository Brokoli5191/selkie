package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.history.hasIds
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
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
 * it. For yt-dlp that is an empty line, which means nothing. New ones come at the end.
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

    suspend fun remove(entries: Collection<ArchiveEntry>) {
        val unwanted = entries.mapTo(hashSetOf()) { it.line }
        removeAll { it.text in unwanted }
    }

    /** @return how many of the [entries] were not there yet, and are now */
    suspend fun add(entries: List<ArchiveEntry>): Int {
        val new = entries.distinct() - entries().toSet()
        append(new)
        return new.size
    }

    /** From now on there are only these [entries]. If the phone is full, nothing changes. */
    suspend fun replaceWith(entries: List<ArchiveEntry>) {
        val end = append(entries)
        removeAll { it.end <= end }
    }

    /** @return how long the file was before */
    private suspend fun append(entries: List<ArchiveEntry>): Long = alone {
        val length = file.length()
        if (entries.isEmpty()) return@alone length
        val lines = entries.asReversed().joinToString("") { "${it.line}\n" }
        // Nothing says that the last line has an end.
        val start = if (length > 0) "\n" else ""
        try {
            FileOutputStream(file, true).use { it.write((start + lines).toByteArray()) }
        } catch (e: IOException) {
            // The next line would stick to one that did not fit any more.
            if (file.length() > length) RandomAccessFile(file, "rw").use { it.setLength(length) }
            throw e
        }
        length
    }

    private suspend fun removeAll(isUnwanted: (Line) -> Boolean) = alone {
        if (!file.exists()) return@alone
        RandomAccessFile(file, "rw").use { archive ->
            val content = ByteArray(archive.length().toInt()).also(archive::readFully)
            val (gone, left) = linesOf(content).partition(isUnwanted)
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

/**
 * What there is in a [text] that comes from such a file, no matter which program has written it.
 * The latest first, like everywhere else.
 */
internal fun archiveEntriesIn(text: String): List<ArchiveEntry> =
    text.lines().mapNotNull { entryIn(it.trim()) }.asReversed()

private fun entryIn(line: String): ArchiveEntry? {
    val website = line.substringBefore(' ').lowercase()
    val mediaId = line.substringAfter(' ', missingDelimiterValue = "").trim()
    val isWebsite = website.all { it in 'a'..'z' || it in '0'..'9' || it == '_' }
    // There can be spaces in an ID that is the name of a file. In all others there are none, but in
    // sentences there are. Seal wrote "unknown" where yt-dlp did not say the name of a website, and
    // yt-dlp has none that is called like this.
    val mayHaveSpaces = !hasIds(website) && website != "unknown" || website == "archiveorg"
    val isId = mediaId.isNotEmpty() && (mayHaveSpaces || ' ' !in mediaId)
    return if (isWebsite && isId) ArchiveEntry("$website $mediaId") else null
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
