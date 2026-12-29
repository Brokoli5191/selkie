package app.brokoli5191.selkie.history

import app.brokoli5191.selkie.database.HistoryDao
import app.brokoli5191.selkie.database.StoredEntry
import app.brokoli5191.selkie.database.objects.DownloadedFile
import app.brokoli5191.selkie.database.objects.DownloadedVideoInfo
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.OutputTemplate
import app.brokoli5191.selkie.links.websiteName
import app.brokoli5191.selkie.links.withoutLogin
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.SavedFiles
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** Something that was downloaded, and the files that came of it. A backup holds it as well. */
@Serializable
data class HistoryEntry(
    /** Every phone has its own. */
    @Transient val id: Int = 0,
    val title: String,
    val uploader: String = "",
    /** The page of the video or post. */
    val url: String = "",
    val thumbnailUrl: String = "",
    /** The name that yt-dlp has for the website. */
    val website: String = "",
    /** The ID that the website uses. */
    val mediaId: String = "",
    /** The link as it was shared. */
    val sharedUrl: String = "",
    /** In seconds. */
    val duration: Int? = null,
    /** In milliseconds since 1970, or null if nobody knows. */
    val finishedAt: Long? = null,
    val taskId: String? = null,
    val files: List<HistoryFile> = emptyList(),
    /** How many files of a post could not be downloaded. */
    val missing: Int = 0,
    /** Whether it was recorded while it was live. */
    val isLive: Boolean = false,
) {
    /** Where to get it again, or nothing if nobody knows. */
    val link: String
        get() = url.ifEmpty { sharedUrl }

    /** What to call the website. */
    val websiteName: String
        get() = websiteName(website, link)

    val types: Set<MediaType>
        get() = files.mapTo(mutableSetOf(), HistoryFile::type)

    /** In bytes, or null if nobody knows. */
    val size: Long?
        get() = files.sumOf(HistoryFile::size).takeIf { it > 0 }
}

/** @param path a path, or a `content:` link if the file is on an SD card */
@Serializable data class HistoryFile(val path: String, val type: MediaType, val size: Long = 0)

/** Remembers what was downloaded. */
class History(
    private val dao: HistoryDao,
    private val savedFiles: SavedFiles,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** Everything, the latest first. */
    val entries: Flow<List<HistoryEntry>> = dao.all().toEntries()

    fun latest(count: Int): Flow<List<HistoryEntry>> = dao.latest(count).toEntries()

    private fun Flow<List<StoredEntry>>.toEntries() = map { entries ->
        entries.map { it.toEntry() }
    }
        .flowOn(dispatcher)

    /**
     * @param sharedUrl the link that led to the download
     * @param missing how many files could not be downloaded
     */
    suspend fun add(
        info: MediaInfo,
        files: List<String>,
        sharedUrl: String,
        taskId: String,
        missing: Int = 0,
    ) =
        withContext(dispatcher) {
            dao.add(
                StoredEntry(
                    info =
                        DownloadedVideoInfo(
                            videoTitle = info.title,
                            videoAuthor = info.uploader,
                            videoUrl = info.webpageUrl.ifEmpty { sharedUrl },
                            thumbnailUrl = info.thumbnailUrl,
                            extractor = info.extractor,
                            mediaId = info.id,
                            sharedUrl = sharedUrl,
                            duration = info.duration,
                            finishedAt = now(),
                            taskId = taskId,
                            missing = missing,
                            isLive = info.isLive,
                        ),
                    files =
                        files.map {
                            DownloadedFile(
                                entryId = 0,
                                path = it,
                                type = typeOf(it, info),
                                size = savedFiles.size(it),
                            )
                        },
                ),
            )
        }

    /** A song can be in a file that has the name of a video, such as "Lanterns.webm". */
    private fun typeOf(path: String, info: MediaInfo): MediaType {
        val type = savedFiles.typeOf(path) ?: MediaType.Video
        val isSound = info.isAudioOnly || info.isSound
        return if (type == MediaType.Video && isSound) MediaType.Audio else type
    }

    /**
     * Forgets some entries.
     *
     * @param withFiles deletes what was downloaded as well. If Android does not let go of a file,
     *   its entry stays, because it is the only thing that leads to it.
     * @return whether all of them are gone
     */
    suspend fun remove(entries: Collection<HistoryEntry>, withFiles: Boolean): Boolean =
        withContext(dispatcher) {
            val files = if (withFiles) entries.flatMap { it.files }.map { it.path } else emptyList()
            val left = savedFiles.delete(files).toSet()
            val (kept, removed) =
                entries.partition { entry ->
                    entry.files.any { it.path in left }
                }
            dao.deleteAll(removed.map { it.id })
            kept.isEmpty()
        }

    /** Takes back what [remove] did, as long as the files are still there. */
    suspend fun restore(entries: Collection<HistoryEntry>) =
        withContext(dispatcher) { dao.restore(entries.map { it.toStored() }) }

    /** Adds [entries] from somewhere else, the latest first. They get IDs of their own. */
    suspend fun addAll(entries: List<HistoryEntry>) =
        withContext(dispatcher) { dao.addAll(entries.asReversed().map { it.toStored() }) }

    /** Forgets everything and takes these [entries] instead, the latest first. */
    suspend fun replaceWith(entries: List<HistoryEntry>) =
        withContext(dispatcher) {
            dao.clear()
            addAll(entries.newTo(emptyList()))
        }

    /** The files of some entries, without those that somebody has deleted. */
    suspend fun filesOf(entries: Collection<HistoryEntry>): List<String> =
        withContext(dispatcher) {
            entries.flatMap { it.files }.map { it.path }.filter(savedFiles::exists)
        }

    /**
     * What there is already of the things that somebody wants, the latest first. Looks only for the
     * files of downloads that had the same in them, because that takes a while on an SD card.
     */
    fun copiesOf(things: List<Wanted>): Flow<Map<Wanted, List<SavedCopy>>> =
        entries.map { things.associateWith(copiesIn(it)) }.flowOn(dispatcher)

    private fun copiesIn(entries: List<HistoryEntry>): (Wanted) -> List<SavedCopy> {
        val earlier = EarlierDownloads(entries)
        return { wanted -> earlier.of(wanted).mapNotNull(::copyOf) }
    }

    /**
     * Whether what is behind a link is on the phone already. This reads the history first, and what
     * it returns can answer at once.
     */
    suspend fun savedMedia(): SavedMedia =
        withContext(dispatcher) {
            val copies = copiesIn(entries.first())
            SavedMedia { link, info, type ->
                val needed = info.needed(type)
                val wanted = Wanted(setOf(link, info.webpageUrl), info.extractor, info.id)
                needed != null && copies(wanted).any { it.has(needed) }
            }
        }

    /** How many files of which types belong to it, or null if nobody can tell. */
    private fun MediaInfo.needed(type: MediaType): Map<MediaType, Int>? =
        when {
            parts.isNotEmpty() -> parts.groupingBy { it }.eachCount()
            count > 1 -> mapOf(type to count)
            // Whoever records a live stream gets another part of it each time.
            isLive || streams.isEmpty() -> null
            else -> mapOf((if (isAudioOnly) MediaType.Audio else type) to 1)
        }

    private fun copyOf(entry: HistoryEntry): SavedCopy? {
        val files =
            entry.files
                .groupBy(HistoryFile::type)
                .values
                .filter { files ->
                    files.all {
                        // A part of a video is not the video.
                        !OutputTemplate.isClip(savedFiles.nameOf(it.path)) &&
                            savedFiles.exists(it.path)
                    }
                }
                .flatten()
        return if (files.isEmpty()) null else SavedCopy(files)
    }

    /** The IDs of those entries of which no file is left. */
    suspend fun withoutFiles(entries: List<HistoryEntry>): Set<Int> =
        withContext(dispatcher) {
            entries
                .filter { entry -> entry.files.none { savedFiles.exists(it.path) } }
                .mapTo(mutableSetOf(), HistoryEntry::id)
        }
}

/**
 * What is not among the [existing] entries, and each of them only once. It is the same download if
 * the same task did it or if it is the same file. Without both, only the link and the title are
 * left to compare, and a backup without a password has the link without its login.
 */
internal fun List<HistoryEntry>.newTo(existing: List<HistoryEntry>): List<HistoryEntry> {
    val tasks = hashSetOf<String>()
    val paths = hashSetOf<String>()
    val others = hashSetOf<Pair<String, String>>()
    fun isNew(entry: HistoryEntry): Boolean {
        val linkAndTitle = entry.link.withoutLogin() to entry.title
        val isKnown =
            if (entry.taskId == null && entry.files.isEmpty()) linkAndTitle in others
            else entry.taskId in tasks || entry.files.any { it.path in paths }
        entry.taskId?.let(tasks::add)
        entry.files.mapTo(paths, HistoryFile::path)
        others += linkAndTitle
        return !isKnown
    }
    existing.forEach(::isNew)
    return filter(::isNew)
}

private fun StoredEntry.toEntry() =
    HistoryEntry(
        id = info.id,
        title = info.videoTitle,
        uploader = info.videoAuthor,
        url = info.videoUrl,
        thumbnailUrl = info.thumbnailUrl,
        website = info.extractor,
        mediaId = info.mediaId,
        sharedUrl = info.sharedUrl,
        duration = info.duration,
        finishedAt = info.finishedAt.takeIf { it > 0 },
        taskId = info.taskId,
        files = files.sortedBy { it.id }.map { HistoryFile(it.path, it.type, it.size) },
        missing = info.missing,
        isLive = info.isLive,
    )

private fun HistoryEntry.toStored() =
    StoredEntry(
        info =
            DownloadedVideoInfo(
                id = id,
                videoTitle = title,
                videoAuthor = uploader,
                videoUrl = url,
                thumbnailUrl = thumbnailUrl,
                extractor = website,
                mediaId = mediaId,
                sharedUrl = sharedUrl,
                duration = duration,
                finishedAt = finishedAt ?: 0,
                taskId = taskId,
                missing = missing,
                isLive = isLive,
            ),
        files =
            files.map {
                DownloadedFile(entryId = id, path = it.path, type = it.type, size = it.size)
            },
    )
