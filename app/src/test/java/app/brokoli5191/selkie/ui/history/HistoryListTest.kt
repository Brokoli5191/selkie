package app.brokoli5191.selkie.ui.history

import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.media.MediaType
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryListTest {
    private val vienna = TimeZone.getTimeZone("Europe/Vienna")

    // The night of 27 December 2026 in Vienna: a quarter to midnight and a quarter past.
    private val lateEvening = 1_798_411_500_000
    private val afterMidnight = lateEvening + 30 * 60_000

    private fun entry(
        id: Int,
        title: String = "$id",
        uploader: String = "",
        website: String = "",
        url: String = "",
        sharedUrl: String = "",
        finishedAt: Long? = lateEvening,
        types: List<MediaType> = listOf(MediaType.Video),
        path: String = "/$id",
    ) =
        HistoryEntry(
            id = id,
            title = title,
            uploader = uploader,
            website = website,
            url = url,
            sharedUrl = sharedUrl,
            finishedAt = finishedAt,
            files = types.map { HistoryFile(path, it) },
        )

    private fun find(entries: List<HistoryEntry>, filter: HistoryFilter = HistoryFilter()) =
        HistoryIndex(entries, nameOf = { it.substringAfterLast('/') }).find(filter, vienna)

    private fun List<HistoryEntry>.search(words: String): List<Int> =
        find(this, HistoryFilter(words)).entries.keys.toList()

    private fun isFound(entry: HistoryEntry, words: String) =
        listOf(entry).search(words) == listOf(1)

    @Test
    fun `there is nothing without downloads`() {
        val list = find(emptyList())

        assertTrue(list.isHistoryEmpty)
        assertTrue(list.rows.isEmpty())
        assertTrue(list.types.isEmpty())
        assertTrue(list.websites.isEmpty())
    }

    @Test
    fun `every day has a heading and knows where its downloads begin and end`() {
        val first = entry(4, finishedAt = afterMidnight)
        val second = entry(3)
        val third = entry(2, finishedAt = lateEvening - 1)
        val old = entry(1, finishedAt = null)

        val list = find(listOf(first, second, third, old))

        assertEquals(
            listOf(
                HistoryRow.Day(20815),
                HistoryRow.Download(first, index = 0, count = 1),
                HistoryRow.Day(20814),
                HistoryRow.Download(second, index = 0, count = 2),
                HistoryRow.Download(third, index = 1, count = 2),
                HistoryRow.Day(null),
                HistoryRow.Download(old, index = 0, count = 1),
            ),
            list.rows,
        )
        assertEquals(listOf(4, 3, 2, 1), list.entries.keys.toList())
        assertFalse(list.isHistoryEmpty)
    }

    @Test
    fun `a day without anything that fits has no heading`() {
        val entries =
            listOf(entry(2, title = "Otters", finishedAt = afterMidnight), entry(1, "Rain"))

        val rows = find(entries, HistoryFilter("rain")).rows

        assertEquals(
            listOf(HistoryRow.Day(20814), HistoryRow.Download(entries[1], index = 0, count = 1)),
            rows,
        )
    }

    @Test
    fun `searches everything that somebody could remember`() {
        val entry =
            entry(
                id = 1,
                title = "Night train to Trieste",
                uploader = "Slow Windows",
                website = "Vimeo",
                url = "https://vimeo.com/4711",
                sharedUrl = "https://t.co/xyz",
                path = "/storage/emulated/0/Download/Selkie/holiday.mp4",
            )

        for (words in listOf("train", "windows", "vimeo", "4711", "xyz", "holiday", ".mp4")) {
            assertTrue(words, isFound(entry, words))
        }
        assertFalse(isFound(entry, "bus"))
        // The folder is the same for everything.
        assertFalse(isFound(entry, "emulated"))
    }

    @Test
    fun `all words have to be there in any order`() {
        val entry = entry(1, title = "Night train to Trieste", uploader = "Slow Windows")

        assertTrue(isFound(entry, "trieste night"))
        assertTrue(isFound(entry, "  windows   tri "))
        assertTrue(isFound(entry, "night\ttrain\nslow"))
        assertFalse(isFound(entry, "night bus"))
        // Neither of these is written in one piece anywhere.
        assertFalse(isFound(entry, "triesteslow"))
    }

    @Test
    fun `without words everything is found`() {
        val entries = listOf(entry(2), entry(1))

        assertEquals(listOf(2, 1), entries.search(""))
        assertEquals(listOf(2, 1), entries.search("  \n"))
    }

    @Test
    fun `neither capital letters nor accents matter`() {
        val pairs =
            listOf(
                "Zwölf Bärchen" to "zwolf barchen",
                "Zwolf" to "ZWÖLF",
                "Straße" to "STRASSE",
                "Strasse" to "straße",
                "Crème brûlée" to "creme brulee",
                // The same letter as one sign and as two.
                "Mo\u0308we" to "m\u00f6we",
                "Łódź" to "lodz",
                "Smørrebrød" to "smorrebrod",
                "İstanbul" to "istanbul",
                "Đà Nẵng" to "da nang",
                "Ελλάδα" to "ελλαδα",
                "Ёлка" to "елка",
                "أحمد" to "احمد",
            )
        for ((title, words) in pairs) assertTrue(
            "$words in $title",
            isFound(entry(1, title), words),
        )
    }

    @Test
    fun `decorated titles are found with plain letters`() {
        assertTrue(isFound(entry(1, "𝗟𝗢𝗙𝗜 𝓫𝓮𝓪𝓽𝓼"), "lofi beats"))
        assertTrue(isFound(entry(1, "ＡＢＣ"), "abc"))
    }

    // In Arabic, Persian, Hindi and Japanese, many keyboards have digits of their own.
    @Test
    fun `a number is found no matter how it is written`() {
        for (year in listOf("2024", "٢٠٢٤", "۲۰۲۴", "२०२४", "２０２４")) {
            assertTrue(year, isFound(entry(1, "Festival 2024"), year))
            assertTrue(year, isFound(entry(1, "Festival $year"), "2024"))
        }
    }

    @Test
    fun `other scripts and emojis can be searched as well`() {
        assertTrue(isFound(entry(1, "東京の夜"), "東京"))
        assertTrue(isFound(entry(1, "カギ"), "カギ"))
        assertTrue(isFound(entry(1, "Seals 🦭"), "🦭"))
    }

    @Test
    fun `offers only types that occur`() {
        val video = entry(1)
        val post = entry(2, types = listOf(MediaType.Image, MediaType.Video))
        val song = entry(3, types = listOf(MediaType.Audio))

        assertEquals(listOf(MediaType.Video, MediaType.Image), find(listOf(video, post)).types)
        assertEquals(MediaType.entries, find(listOf(song, post)).types)
        // Between one type and itself there is nothing to choose.
        assertTrue(find(listOf(video, entry(4))).types.isEmpty())
    }

    @Test
    fun `offers the websites that occur, the most used one first`() {
        val entries =
            listOf("Vimeo", "Youtube", "", "Instagram", "Youtube").mapIndexed { index, website ->
                entry(index, website = website)
            }

        assertEquals(listOf("Youtube", "Instagram", "Vimeo"), find(entries).websites)
        assertTrue(find(entries.filter { it.website != "Youtube" }.drop(1)).websites.isEmpty())
    }

    @Test
    fun `websites without a name are not thrown together`() {
        val entries =
            listOf(
                entry(3, website = "Generic", url = "https://www.example.com/a"),
                entry(2, website = "Generic", url = "https://example.org/b"),
                entry(1, website = "Generic", url = "https://example.com/c"),
            )

        assertEquals(listOf("example.com", "example.org"), find(entries).websites)
        val found = find(entries, HistoryFilter(website = "example.com")).entries
        assertEquals(listOf(3, 1), found.keys.toList())
        assertFalse(isFound(entries.last(), "generic"))
    }

    @Test
    fun `everything that was chosen has to fit`() {
        val entries =
            listOf(
                entry(4, "Otters", website = "Vimeo", types = listOf(MediaType.Audio)),
                entry(3, "Otters", website = "Vimeo"),
                entry(2, "Otters", website = "Youtube"),
                entry(1, "Rain", website = "Vimeo"),
            )
        fun ids(filter: HistoryFilter) = find(entries, filter).entries.keys.toList()

        assertEquals(listOf(4), ids(HistoryFilter(type = MediaType.Audio)))
        assertEquals(listOf(4, 3, 1), ids(HistoryFilter(website = "Vimeo")))
        assertEquals(listOf(3), ids(HistoryFilter("otters", MediaType.Video, "Vimeo")))
        val none = find(entries, HistoryFilter("rain", MediaType.Audio))
        assertTrue(none.rows.isEmpty())
        assertFalse(none.isHistoryEmpty)
        assertEquals(listOf(MediaType.Video, MediaType.Audio), none.types)
    }

    @Test
    fun `a filter goes away together with the last thing that it fits`() {
        val filter = HistoryFilter(type = MediaType.Audio, website = "Vimeo")

        val list =
            find(listOf(entry(2, website = "Youtube"), entry(1, website = "Twitter")), filter)

        assertEquals(HistoryFilter(), list.filter)
        assertEquals(listOf(2, 1), list.entries.keys.toList())
    }

    @Test
    fun `a second tap on a filter takes it away`() {
        val once = HistoryFilter("a").toggled(MediaType.Audio).toggled("Vimeo")
        assertEquals(HistoryFilter("a", MediaType.Audio, "Vimeo"), once)

        assertEquals(HistoryFilter("a", MediaType.Video, "Vimeo"), once.toggled(MediaType.Video))
        assertEquals(HistoryFilter("a"), once.toggled(MediaType.Audio).toggled("Vimeo"))
    }

    @Test
    fun `thousands of downloads have keys of their own`() {
        val entries = List(5_000) { entry(it, finishedAt = lateEvening - it * 3_600_000L) }

        val rows = find(entries).rows

        assertEquals(5_000 + rows.count { it is HistoryRow.Day }, rows.size)
        assertEquals(rows.size, rows.distinctBy { it.key }.size)
        assertEquals(listOf(4_999), entries.search("4999"))
    }
}
