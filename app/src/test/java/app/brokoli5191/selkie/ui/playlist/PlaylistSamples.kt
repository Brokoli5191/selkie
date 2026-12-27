package app.brokoli5191.selkie.ui.playlist

import app.brokoli5191.selkie.download.PlaylistEntry
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.download.Thumbnail

/** Playlists as yt-dlp describes them. */
internal object PlaylistSamples {
    private val titles =
        listOf(
            "How sea caves are made",
            "The longest night train in Europe, all 32 hours of it from the first whistle to the last",
            "Otters holding hands",
            "First snow on the Danube",
            "Sourdough without a scale",
            "Rain on a tin roof, ten hours",
            "Lanterns",
            "Walking around an island in one day",
        )
    private val lengths = listOf(754, 5132, 48, 1264, 933, 36_000, 215, 2711)

    fun video(title: String?, seconds: Int? = 100, picture: Int = 1, uploader: String? = null) =
        PlaylistEntry(
            type = "url",
            url = "https://example.com/watch",
            title = title,
            duration = seconds?.toDouble(),
            uploader = uploader,
            thumbnails = listOf(Thumbnail("https://example.com/wide $picture")),
        )

    private fun video(index: Int) =
        video(
            title = titles[index % titles.size],
            seconds = lengths[index % lengths.size],
            picture = index % titles.size,
        )

    fun playlist(vararg entries: PlaylistEntry?) =
        PlaylistResult(
            title = "Quiet places, near and far",
            uploader = "Coast and Tide",
            webpageUrl = "https://example.com/list",
            entries = entries.asList(),
        )

    fun playlist(count: Int) = playlist(*Array(count) { video(it) })

    /** Its videos are complete and have no page of their own. */
    val post = PlaylistResult(title = "Low tide", entries = List(2) { video(it).copy(type = null) })

    /** Three of them are gone, and some were made by others. */
    val withLosses =
        playlist(
            video(0).copy(uploader = "Coast and Tide"),
            PlaylistEntry(type = "url", url = "https://example.com/1", title = "[Private video]"),
            video(2).copy(uploader = "Slow Windows"),
            PlaylistEntry(type = "url", url = "https://example.com/2", title = "[Deleted video]"),
            null,
            video(5).copy(uploader = "Night Shift"),
            video(6),
        )
}
