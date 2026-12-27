package app.brokoli5191.selkie.ui.history

import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.Samples

/** A history of some days for the pictures. The last day is so old that its year is written out. */
internal object HistorySamples {
    private const val DAY = 24 * 60 * 60 * 1000L
    private val today = System.currentTimeMillis()
    private val yesterday = today - DAY
    private const val LONG_AGO = 1_700_000_000_000

    val entries: List<HistoryEntry> =
        listOf(
            Samples.entry(12, "Otters holding hands", "Harbour Cam", megabytes = 42)
                .from("PeerTube", today),
            Samples.entry(11, "Lanterns", "Marta Holub", MediaType.Audio, 9)
                .from("Bandcamp", today),
            Samples.entry(10, "First snow on the Danube", "Pictures of Linz", MediaType.Image, 3)
                .from("PeerTube", yesterday),
            Samples.entry(9, "Night train to Trieste, part one", "Slow Windows", megabytes = 212)
                .from("PeerTube", yesterday),
            Samples.entry(8, "Sourdough without a scale", "Kitchen Table", megabytes = 131)
                .from("ArchiveOrg", yesterday),
            Samples.entry(7, "Rain on a tin roof", "Quiet Hours", MediaType.Audio, 58)
                .from("Bandcamp", LONG_AGO),
            Samples.entry(6, "The last train of the evening", "Night Shift", megabytes = 74)
                .from("PeerTube", LONG_AGO),
            Samples.entry(5, "How sea caves are made", "Coast and Tide", megabytes = 184)
                .from("PeerTube", LONG_AGO),
            Samples.entry(4, "Knitting a fisherman's sweater in ten evenings", "Wool & Co")
                .from("ArchiveOrg", LONG_AGO),
        )

    private fun HistoryEntry.from(website: String, finishedAt: Long) =
        copy(website = website, finishedAt = finishedAt)

    fun state(
        entries: List<HistoryEntry> = this.entries,
        filter: HistoryFilter = HistoryFilter(),
        chosen: Set<Int> = emptySet(),
        withoutFiles: Set<Int> = emptySet(),
    ) =
        HistoryState(
            list = HistoryIndex(entries, nameOf = { it.substringAfterLast('/') }).find(filter),
            chosen = chosen,
            withoutFiles = withoutFiles,
        )
}
