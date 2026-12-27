package app.brokoli5191.selkie.ui.sheet

import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.download.pageUrl
import app.brokoli5191.selkie.history.SavedCopy
import app.brokoli5191.selkie.history.Wanted
import app.brokoli5191.selkie.media.MediaType

/** What the sheet is about, for comparing it with the history. */
internal val SheetState.wanted: List<Wanted>
    get() = links.map(::Wanted) + listOfNotNull(found)

/** What is behind the only link, or null if nobody knows that yet. */
private val SheetState.found: Wanted?
    get() {
        val link = links.singleOrNull() ?: return null
        return when (answer) {
            is Answer.Media -> {
                val info = answer.info
                val links = setOfNotNull(link, info.webpageUrl, info.originalUrl)
                Wanted(links, info.extractorKey, info.id)
            }

            is Answer.Playlist -> {
                val post = answer.playlist.takeIf(PlaylistResult::isPost) ?: return null
                val links = setOfNotNull(link, post.webpageUrl, post.originalUrl)
                Wanted(links, post.extractorKey.orEmpty())
            }

            is Answer.Images -> {
                val post = answer.post
                Wanted(setOf(link, post.url), post.website, post.id)
            }

            else -> null
        }
    }

/** Its earlier downloads in all formats. Until the website has answered, the link has to do. */
private val SheetState.saved: List<SavedCopy>
    get() {
        val link = links.singleOrNull() ?: return emptyList()
        // Whoever records a live stream gets another part of it each time.
        val isLive = (answer as? Answer.Media)?.info?.isLive == true
        return if (isLive) emptyList()
        else (found?.let(copies::get) ?: copies[Wanted(link)]).orEmpty()
    }

/** Whether there is a copy of what the only link leads to, as a video or as music. */
internal val SheetState.hasCopy: Boolean
    get() = saved.isNotEmpty()

/** How many files of which types belong to what is chosen. Null if there is no end to it. */
private val SheetState.needed: Map<MediaType, Int>?
    get() {
        val type = kind.type ?: return null
        return when (answer) {
            is Answer.Images -> {
                // Nobody knows which images of the post are there if they are not all there.
                val chosen = answer.chosenParts.ifEmpty { answer.post.parts }
                chosen.map { it.type }.distinct().associateWith(answer.post::count)
            }

            is Answer.Playlist ->
                if (answer.playlist.isPost) mapOf(type to answer.playlist.entries.orEmpty().size)
                else null

            else -> mapOf(type to 1)
        }
    }

/**
 * A file from an earlier download that has the same in it as what is chosen now, or null if there
 * is none on the phone.
 */
internal val SheetState.savedFile: String?
    get() {
        val needed = needed ?: return null
        val copy = saved.find { copy -> needed.all { (type, count) -> copy.has(type, count) } }
        return copy?.files?.find { it.type in needed }?.path
    }

/** Whether [link] is one of several of which nobody needs another copy in this format. */
internal fun SheetState.isSaved(link: String): Boolean {
    val type = kind.type ?: return false
    return copies[Wanted(link)].orEmpty().any { it.has(type) }
}

/** Every video of a playlist, or null for those that are gone. */
internal val PlaylistResult.videos: List<Wanted?>
    get() =
        entries.orEmpty().map { video ->
            video?.let {
                Wanted(
                    setOfNotNull(it.pageUrl),
                    it.ieKey ?: extractorKey.orEmpty(),
                    it.id.orEmpty(),
                )
            }
        }

/** The videos of [playlist] that are on the phone in this format, counted from 1. */
internal fun SheetState.savedVideosOf(playlist: PlaylistResult): Set<Int> {
    val type = kind.type ?: return emptySet()
    val isWholePostSaved = savedFile != null && answer == Answer.Playlist(playlist)
    return buildSet {
        playlist.videos.forEachIndexed { i, video ->
            if (isWholePostSaved || copies[video].orEmpty().any { it.has(type) }) add(i + 1)
        }
    }
}
