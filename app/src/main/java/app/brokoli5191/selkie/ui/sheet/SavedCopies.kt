package app.brokoli5191.selkie.ui.sheet

import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.pageUrl
import app.brokoli5191.selkie.history.SavedCopy
import app.brokoli5191.selkie.history.Wanted
import app.brokoli5191.selkie.links.UrlNormalizer
import app.brokoli5191.selkie.media.MediaType

/** What the sheet is about, for comparing it with the history. */
internal val SheetState.wanted: List<Wanted>
    get() = links.map(::Wanted) + listOfNotNull(found, videoBeside)

/** What is behind the only link, or null if nobody knows that yet. */
private val SheetState.found: Wanted?
    get() {
        val link = links.singleOrNull() ?: return null
        return when (answer) {
            is Answer.Media -> answer.wanted(link)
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

private fun Answer.Media.wanted(link: String) =
    Wanted(setOfNotNull(link, info.webpageUrl, info.originalUrl), info.extractorKey, info.id)

/** The video next to the images. It can also be there because of another post that shows it. */
private val SheetState.videoBeside: Wanted?
    get() = ((answer as? Answer.Images)?.fromYtDlp as? Answer.Media)?.wanted(links.first())

/** Its earlier downloads in all formats. Until the website has answered, the link has to do. */
private val SheetState.saved: List<SavedCopy>
    get() {
        val link = links.singleOrNull() ?: return emptyList()
        // Whoever records a live stream gets another part of it each time.
        val isLive = (answer as? Answer.Media)?.info?.isLive == true
        if (isLive) return emptyList()
        return (found?.let(copies::get) ?: copies[Wanted(link)]).orEmpty()
    }

/** Those with the video next to the images. Another post that shows it has images of its own. */
private val SheetState.savedBeside: List<SavedCopy>
    get() = videoBeside?.let(copies::get).orEmpty()

/** Whether there is a copy of what the only link leads to, as a video or as music. */
internal val SheetState.hasCopy: Boolean
    get() = saved.isNotEmpty() || savedBeside.isNotEmpty()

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
                if (answer.playlist.isPost) mapOf(type to answer.playlist.count) else null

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
        val copies = if (MediaType.Image in needed) saved else saved + savedBeside
        return copies.find { it.has(needed) }?.files?.find { it.type in needed }?.path
    }

/** Whether there is a file from [link] already, in the format that is chosen. */
internal fun SheetState.isSaved(link: String): Boolean {
    val type = kind.type ?: return false
    return copies[Wanted(link)].orEmpty().any { it.has(type) }
}

/** The same in any format, see [hasCopy]. */
internal fun SheetState.hasCopyOf(link: String): Boolean = !copies[Wanted(link)].isNullOrEmpty()

/**
 * What comes of those [tasks] that have not ended yet, by the [links] that they came with. A part
 * of a video is not the video, and of a live stream there is another part each time.
 */
internal fun typesUnderWay(links: List<String>, tasks: List<Task>): Map<String, Set<MediaType>> {
    val types =
        tasks
            .filter {
                it.state.isActive && !it.info.isLive && it.preferences?.clips?.isEmpty() == true
            }
            .groupBy({ UrlNormalizer.normalize(it.ownUrl) }, Task::types)
    return links.associateWith { types[UrlNormalizer.normalize(it)].orEmpty().flatten().toSet() }
}

/** Whether Selkie is downloading what is chosen now already. */
internal val SheetState.isUnderWay: Boolean
    get() {
        val types = needed?.keys.orEmpty()
        val link = links.singleOrNull()
        return types.isNotEmpty() && underWay[link].orEmpty().containsAll(types)
    }

/** The same for one of several links, see [isSaved]. */
internal fun SheetState.isUnderWay(link: String): Boolean = kind.type in underWay[link].orEmpty()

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
    val isWholePost = (answer as? Answer.Playlist)?.playlist == playlist
    val isWholePostSaved = isWholePost && savedFile != null
    return buildSet {
        playlist.videos.forEachIndexed { i, video ->
            if (isWholePostSaved || copies[video].orEmpty().any { it.has(type) }) add(i + 1)
        }
    }
}
