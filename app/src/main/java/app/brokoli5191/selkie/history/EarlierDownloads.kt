package app.brokoli5191.selkie.history

import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.links.UrlNormalizer
import app.brokoli5191.selkie.media.MediaType

/**
 * Something that somebody wants to download, as far as anybody knows what it is.
 *
 * @param links everything that leads to it
 * @param website the name that yt-dlp has for it. Empty if nobody has asked the website yet.
 * @param id the ID that the website uses
 */
data class Wanted(val links: Set<String>, val website: String = "", val id: String = "") {
    constructor(link: String) : this(setOf(link))
}

/**
 * What an earlier download has left on the phone.
 *
 * @param files either all files of a type or none, because somebody may miss the one that is gone
 */
data class SavedCopy(val files: List<HistoryFile>) {
    /** @param count how many files of this type there should be */
    fun has(type: MediaType, count: Int = 1): Boolean = files.count { it.type == type } >= count

    /** @param needed how many files of which types there should be */
    fun has(needed: Map<MediaType, Int>): Boolean = needed.all { (type, count) -> has(type, count) }
}

/** Says at once whether somebody has something already. */
fun interface SavedMedia {
    /**
     * @param link what somebody has shared
     * @param info what is behind it
     * @param type what shall come of it
     */
    fun has(link: String, info: MediaInfo, type: MediaType): Boolean
}

/** Finds the downloads that had the same in them as what somebody wants now. */
class EarlierDownloads(entries: List<HistoryEntry>) {
    // A post is not there if some of its files are missing, and what somebody has recorded from a
    // live stream is only a part of it.
    private val complete = entries.filter { it.missing == 0 && !it.isLive }

    private val byId = complete.groupBy { idOf(it.website, it.mediaId) }

    private val byPage: Map<String, List<HistoryEntry>> =
        complete
            .flatMap { entry -> pagesOf(setOf(entry.url, entry.sharedUrl)).map { it to entry } }
            .groupBy({ it.first }, { it.second })

    /** The latest first. Nobody has looked yet whether their files are still there. */
    fun of(wanted: Wanted): List<HistoryEntry> {
        val withSameId = idOf(wanted.website, wanted.id)?.let(byId::get).orEmpty()
        val onSamePage =
            pagesOf(wanted.links).flatMap { page ->
                byPage[page].orEmpty().filter { it.isStillOn(page, wanted) }
            }
        return (withSameId + onSamePage).distinct()
    }

    /** Whether the page still shows the same, and whether this is all there is on it. */
    private fun HistoryEntry.isStillOn(page: String, wanted: Wanted): Boolean {
        if (wanted.website.isEmpty()) {
            // What was picked out of a post has no link of its own. Old entries have nothing but
            // the address.
            return mediaId.isEmpty() || sharedUrl.isNotEmpty()
        }
        val ids = setOf(idOf(website, mediaId), idOf(wanted.website, wanted.id))
        val isOtherId = website.equals(wanted.website, ignoreCase = true) && ids.size > 1
        // yt-dlp can take the ID of the video in a post and gallery-dl the one of the post itself.
        // That is still the same, and one of them stands in the address.
        return !isOtherId || null in ids || mediaId in page || wanted.id in page
    }

    private companion object {
        fun pagesOf(links: Set<String>): Set<String> =
            links
                .filter(String::isNotEmpty)
                .map(UrlNormalizer::normalize)
                .filterNot(ALL_STORIES::containsMatchIn)
                .toSet()

        /** Null if there is none, or if something else can have the same. */
        fun idOf(website: String, id: String): String? =
            if (hasIds(website) && id.isNotEmpty()) "${website.lowercase()} $id" else null

        /** Everything that somebody shows on Instagram at the moment, which is new every day. */
        val ALL_STORIES =
            Regex("""^https://instagram\.com/stories/(?!highlights/)[^/?#]+(?:[?#]|$)""")
    }
}

/**
 * Whether the videos of a [website] have IDs of its own. For all others, and for videos embedded in
 * any website, yt-dlp takes the name of the file.
 */
internal fun hasIds(website: String): Boolean {
    val name = website.lowercase()
    return name !in WITHOUT_IDS && !name.endsWith("embed")
}

private val WITHOUT_IDS = setOf("", "generic", "unknown", "rtmp", "mms")
