package app.brokoli5191.selkie.history

import app.brokoli5191.selkie.database.HistoryDao
import app.brokoli5191.selkie.database.StoredEntry
import app.brokoli5191.selkie.database.objects.DownloadedFile
import app.brokoli5191.selkie.database.objects.DownloadedVideoInfo
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.links.websiteName
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.SavedFiles
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Something that was downloaded, and the files that came of it. */
data class HistoryEntry(
    val id: Int,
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
data class HistoryFile(val path: String, val type: MediaType, val size: Long = 0)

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
                        ),
                    files =
                        files.map {
                            DownloadedFile(
                                entryId = 0,
                                path = it,
                                type = savedFiles.typeOf(it) ?: MediaType.Video,
                                size = savedFiles.size(it),
                            )
                        },
                ),
            )
        }

    /**
     * Forgets some entries.
     *
     * @param withFiles deletes what was downloaded as well
     */
    suspend fun remove(entries: Collection<HistoryEntry>, withFiles: Boolean) =
        withContext(dispatcher) {
            if (withFiles) savedFiles.delete(entries.flatMap { it.files }.map { it.path })
            dao.deleteAll(entries.map { it.id })
        }

    /** Takes back what [remove] did, as long as the files are still there. */
    suspend fun restore(entries: Collection<HistoryEntry>) =
        withContext(dispatcher) { dao.restore(entries.map { it.toStored() }) }

    /** The files of some entries, without those that somebody has deleted. */
    suspend fun filesOf(entries: Collection<HistoryEntry>): List<String> =
        withContext(dispatcher) {
            entries.flatMap { it.files }.map { it.path }.filter(savedFiles::exists)
        }

    /** The IDs of those entries of which no file is left. */
    suspend fun withoutFiles(entries: List<HistoryEntry>): Set<Int> =
        withContext(dispatcher) {
            entries
                .filter { entry -> entry.files.none { savedFiles.exists(it.path) } }
                .mapTo(mutableSetOf(), HistoryEntry::id)
        }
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
            ),
        files =
            files.map {
                DownloadedFile(entryId = id, path = it.path, type = it.type, size = it.size)
            },
    )
