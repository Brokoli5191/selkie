package app.brokoli5191.selkie.ui.playlist

import androidx.compose.runtime.Immutable
import app.brokoli5191.selkie.download.PlaylistEntry
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.net.toHttpsUrl
import java.text.Normalizer
import kotlin.math.roundToInt

/** One place in a playlist. */
@Immutable
data class ListedVideo(
    /** Counted from 1. Videos that are gone count as well. */
    val position: Int,
    val title: String? = null,
    /** Who made it, if that is not the same for the whole playlist. */
    val uploader: String? = null,
    /** In seconds. */
    val length: Int? = null,
    val picture: String? = null,
    /** Why it cannot be downloaded, or null if it can. */
    val loss: Loss? = null,
)

/** What happened to a video that still has its place in the playlist. */
enum class Loss {
    Private,
    Deleted,
    Unknown,
}

/**
 * Everything in a playlist, in its order.
 *
 * @param pictureWidth in pixels. Large pictures of hundreds of videos would cost a lot of data.
 */
class PlaylistVideos(playlist: PlaylistResult, pictureWidth: Int) {
    /** Who made the playlist, or all videos in it. */
    val uploader: String? =
        playlist.uploader
            ?: playlist.channel
            ?: playlist.entries.orEmpty().mapNotNull { it?.maker }.distinct().singleOrNull()

    val all: List<ListedVideo> =
        playlist.entries.orEmpty().mapIndexedNotNull { index, entry ->
            val loss = lossOf(entry)
            when {
                // Nothing is missing here. These are the pictures of the post.
                entry == null && playlist.isPost -> null
                entry == null || loss != null -> ListedVideo(position = index + 1, loss = loss)
                else ->
                    ListedVideo(
                        position = index + 1,
                        title = entry.title?.inOneLine(),
                        uploader = entry.maker?.takeIf { it != uploader && it != playlist.channel },
                        length = entry.duration?.roundToInt()?.takeIf { it > 0 },
                        picture = entry.pictureFor(pictureWidth),
                    )
            }
        }

    /** In a post, the pictures between the videos count as well. */
    val lastPosition: Int
        get() = all.lastOrNull()?.position ?: 0

    /** The positions of everything that can be downloaded. */
    val available: Set<Int> = positionsOf(all)

    /**
     * What is chosen when the page opens. Somebody who comes from a short playlist most likely
     * wants all of it. Nobody should get hundreds of videos because of one tap.
     */
    val firstChoice: Set<Int>
        get() = if (available.size <= LARGEST_FIRST_CHOICE) available else emptySet()

    private val searchTexts: List<String> by lazy {
        all.map { "${it.position} ${it.title.orEmpty()} ${it.uploader.orEmpty()}".simplified() }
    }

    /** Those that have every word of [query] in their title or in the name of the uploader. */
    fun search(query: String): List<ListedVideo> {
        val words = query.simplified().split(' ').filter(String::isNotEmpty)
        if (words.isEmpty()) return all
        return all.filterIndexed { index, _ -> words.all { it in searchTexts[index] } }
    }

    companion object {
        const val LARGEST_FIRST_CHOICE = 50

        fun positionsOf(videos: List<ListedVideo>): Set<Int> =
            videos.filter { it.loss == null }.mapTo(LinkedHashSet()) { it.position }
    }
}

private val PlaylistEntry.maker: String?
    get() = channel ?: uploader

// These titles come from YouTube. Of other websites yt-dlp only says that there is nothing.
private fun lossOf(entry: PlaylistEntry?): Loss? =
    when {
        entry == null -> Loss.Unknown
        entry.title == "[Private video]" -> Loss.Private
        entry.title == "[Deleted video]" -> Loss.Deleted
        else -> null
    }

/** The smallest picture that is wide enough, or the largest one, which is the last. */
private fun PlaylistEntry.pictureFor(width: Int): String? {
    val pictures = thumbnails.orEmpty().filter { it.url.isNotEmpty() }
    val picture =
        pictures.filter { it.width >= width }.minByOrNull { it.width } ?: pictures.lastOrNull()
    return picture?.url?.toHttpsUrl()
}

/** Some websites use everything that belongs to a post as its title. */
private fun String.inOneLine(): String? = replace(Spaces, " ").trim().ifEmpty { null }

/** Without everything that people leave out when they search. */
private fun String.simplified(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(Accents, "").lowercase()

private val Spaces = Regex("""\s+""")
private val Accents = Regex("""\p{Mn}+""")
