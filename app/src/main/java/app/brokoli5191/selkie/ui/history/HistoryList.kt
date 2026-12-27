package app.brokoli5191.selkie.ui.history

import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.home.toDay
import java.text.Normalizer
import java.util.TimeZone

/**
 * What somebody wants to see of the history. Null and an empty text stand for everything.
 *
 * @param website see [HistoryEntry.websiteName]
 */
data class HistoryFilter(
    val words: String = "",
    val type: MediaType? = null,
    val website: String? = null,
) {
    fun toggled(type: MediaType) = copy(type = type.takeIf { it != this.type })

    fun toggled(website: String) = copy(website = website.takeIf { it != this.website })
}

/** One line of the list. */
sealed interface HistoryRow {
    val key: Any

    /** @param day see [toDay], null if nobody knows when it was */
    data class Day(val day: Long?) : HistoryRow {
        override val key = "day $day"
    }

    /** One of the [count] downloads of a day. */
    data class Download(val entry: HistoryEntry, val index: Int, val count: Int) : HistoryRow {
        override val key = entry.id
    }
}

/** The part of the history that fits a filter. */
data class HistoryList(
    val filter: HistoryFilter = HistoryFilter(),
    /** By their ID, the latest first. */
    val entries: Map<Int, HistoryEntry> = emptyMap(),
    /** The same as [entries], with a heading above each day. */
    val rows: List<HistoryRow> = emptyList(),
    /** What the history can be filtered by. Empty if that would make no difference. */
    val types: List<MediaType> = emptyList(),
    val websites: List<String> = emptyList(),
    /** Whether there is nothing at all, whatever the [filter] says. */
    val isHistoryEmpty: Boolean = false,
)

/**
 * The whole history, ready to be searched. All of this takes too long for the main thread if the
 * history does.
 *
 * @param entries the latest first
 * @param nameOf the name of the file at a path
 */
class HistoryIndex(
    val entries: List<HistoryEntry>,
    private val nameOf: (path: String) -> String,
) {
    private val types =
        MediaType.entries.filter { type -> entries.any { type in it.types } }.orNothing()

    /** The one with the most downloads comes first. */
    private val websites =
        entries
            .groupingBy(HistoryEntry::websiteName)
            .eachCount()
            .toList()
            .filter { (website, _) -> website.isNotBlank() }
            .sortedWith(compareBy({ (_, count) -> -count }, { (website, _) -> website }))
            .map { (website, _) -> website }
            .orNothing()

    /** Only needed once somebody searches. */
    private val texts by lazy { entries.map(::searchText) }

    /** Between one thing and itself there is nothing to choose. */
    private fun <T> List<T>.orNothing(): List<T> = if (size > 1) this else emptyList()

    private fun searchText(entry: HistoryEntry): String =
        with(entry) {
            (listOf(title, uploader, websiteName, url, sharedUrl) + files.map { nameOf(it.path) })
                .joinToString("\n")
                .simplified()
        }

    fun find(filter: HistoryFilter, timeZone: TimeZone = TimeZone.getDefault()): HistoryList {
        // The last song can be gone while somebody looks at songs only.
        val possible =
            filter.copy(
                type = filter.type.takeIf { it in types },
                website = filter.website.takeIf { it in websites },
            )
        val words = filter.words.simplified().split(' ', '\n', '\t').filter { it.isNotEmpty() }
        val found = entries.filterIndexed { index, entry ->
            (possible.type == null || possible.type in entry.types) &&
                (possible.website == null || possible.website == entry.websiteName) &&
                words.all { it in texts[index] }
        }
        return HistoryList(
            filter = possible,
            entries = found.associateBy { it.id },
            rows = found.toRows(timeZone),
            types = types,
            websites = websites,
            isHistoryEmpty = entries.isEmpty(),
        )
    }
}

private fun List<HistoryEntry>.toRows(timeZone: TimeZone): List<HistoryRow> = buildList {
    for ((day, entries) in this@toRows.groupBy { it.finishedAt?.toDay(timeZone) }) {
        add(HistoryRow.Day(day))
        entries.mapIndexedTo(this) { index, entry ->
            HistoryRow.Download(entry, index, entries.size)
        }
    }
}

/**
 * Small letters without accents, because hardly anybody types those into a search. It also turns
 * the bold and curly letters that some people decorate their titles with into plain ones.
 */
internal fun String.simplified(): String =
    buildString(length) {
        for (letter in Normalizer.normalize(this@simplified, Normalizer.Form.NFKD)) {
            if (letter.category == CharCategory.NON_SPACING_MARK) continue
            when (val small = letter.lowercaseChar()) {
                // Unicode does not take these apart.
                'ß' -> append("ss")
                'æ' -> append("ae")
                'œ' -> append("oe")
                'ø' -> append('o')
                'ł' -> append('l')
                'đ' -> append('d')
                'ı' -> append('i')
                else -> append(small)
            }
        }
    }
