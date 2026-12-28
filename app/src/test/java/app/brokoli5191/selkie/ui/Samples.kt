package app.brokoli5191.selkie.ui

import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.MediaStream
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.media.MediaType
import java.lang.reflect.Proxy

/** Downloads for the pictures. Nobody has ever made any of these videos. */
object Samples {
    private const val MB = 1_000_000L
    private const val DAY = 24 * 60 * 60 * 1000L

    /** Today at noon, because at midnight every picture would depend on the moment. */
    private val noon = System.currentTimeMillis().let { it - it % DAY + DAY / 2 }

    fun task(
        title: String,
        uploader: String,
        state: TaskState = TaskState.Queued,
        type: MediaType = MediaType.Video,
        picture: String = if (type == MediaType.Audio) "cover $title" else "wide $title",
        size: Long? = null,
        website: String = "Example",
    ) =
        Task(
            url = "https://example.com/watch?v=$title",
            job = Task.Job.Media(DownloadPreferences(type = type)),
            state = state,
            info =
                MediaInfo(
                    id = title,
                    extractor = website,
                    title = title,
                    uploader = uploader,
                    webpageUrl = "https://example.com/watch?v=$title",
                    thumbnailUrl = picture,
                    duration = 754,
                    streams =
                        listOf(
                            if (type == MediaType.Audio) {
                                MediaStream("251", "webm", audioCodec = "opus", size = size)
                            } else {
                                MediaStream(
                                    formatId = "248",
                                    extension = "webm",
                                    videoCodec = "vp09.00.40.08",
                                    width = 1920,
                                    height = 1080,
                                    size = size,
                                )
                            },
                        ),
                ),
            id = title,
            createdAt = title.length.toLong(),
        )

    fun entry(
        id: Int,
        title: String,
        uploader: String,
        type: MediaType = MediaType.Video,
        megabytes: Int = 84,
        finishedAt: Long? = noon - id,
        picture: String = if (type == MediaType.Audio) "cover $title" else "wide $title",
        files: Int = 1,
    ) =
        HistoryEntry(
            id = id,
            title = title,
            uploader = uploader,
            url = "https://example.com/watch?v=$id",
            thumbnailUrl = picture,
            website = "Example",
            mediaId = "$id",
            sharedUrl = "https://example.com/$id",
            duration = 754,
            finishedAt = finishedAt,
            files =
                (1..files).map {
                    HistoryFile(
                        "/storage/emulated/0/Download/Selkie/$title.mp4",
                        type,
                        megabytes * MB,
                    )
                },
        )

    fun error(category: ErrorCategory) =
        TaskError(
            category,
            "[example] 1: This video is not available",
            TaskError.Step.Download,
        )

    val failure = TaskState.Failed(error(ErrorCategory.Unavailable))

    val running =
        task(
            title = "How sea caves are made",
            uploader = "Coast and Tide",
            state = TaskState.Downloading,
            size = 184 * MB,
        )
    val recording =
        task("Puffins, live from the cliff", "Harbour Cam", TaskState.Downloading).run {
            copy(
                info = info.copy(duration = null, isLive = true),
                recording = Task.Recording.Running,
            )
        }
    val waiting =
        listOf(
            task("Night train to Trieste, part two", "Slow Windows"),
            task("Rain on a tin roof", "Quiet Hours", type = MediaType.Audio),
        )
    val failed = task("Knitting a fisherman's sweater in ten evenings", "Wool & Co", failure)
    val done =
        listOf(
            entry(1, "Otters holding hands", "Harbour Cam", megabytes = 42),
            entry(2, "Lanterns", "Marta Holub", MediaType.Audio, megabytes = 9),
            entry(3, "First snow on the Danube", "Pictures of Linz", MediaType.Image, 3, files = 4),
            entry(
                id = 4,
                title = "Sourdough without a scale",
                uploader = "Kitchen Table",
                megabytes = 131,
                finishedAt = noon - DAY,
            ),
        )
}

/** Somebody who can be told everything and does nothing about it. */
inline fun <reified T : Any> nobody(): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { self, method, args
        ->
        when (method.name) {
            "equals" -> self === args[0]
            "hashCode" -> 0
            "toString" -> "nobody"
            else -> if (method.returnType == List::class.java) emptyList<Any>() else null
        }
    } as T
