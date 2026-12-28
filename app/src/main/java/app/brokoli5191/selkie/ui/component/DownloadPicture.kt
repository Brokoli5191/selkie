package app.brokoli5191.selkie.ui.component

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.core.graphics.scale
import androidx.core.net.toUri
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.media.MediaType
import coil3.ComponentRegistry
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.decode.DecodeUtils
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.request.maxBitmapSize
import coil3.size.pxOrElse
import java.io.File
import java.io.FileInputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okio.Buffer

/**
 * What stands for a finished video or song. Many websites forget the address of their picture after
 * some hours, and some links have none. Then the picture comes out of the file.
 *
 * @property address of the picture on the website, or empty
 * @property file a path or a `content:` link
 */
data class DownloadPicture(val address: String, val file: String)

/** Null if there is nothing that could have a picture. */
val HistoryEntry.picture: Any?
    get() = pictureOf(thumbnailUrl, files)

/** The same as in the history as soon as it is done. */
val Task.picture: Any?
    get() {
        val files = (state as? TaskState.Completed)?.files.orEmpty()
        return pictureOf(
            address = info.thumbnailUrl,
            files =
                files.mapNotNull { path -> MediaType.ofFile(path)?.let { HistoryFile(path, it) } },
        )
    }

private fun pictureOf(address: String, files: List<HistoryFile>): Any? {
    // It can speak for itself.
    val image = files.firstOrNull { it.type == MediaType.Image }?.path
    val file = files.firstOrNull()?.path
    return when {
        // Coil would take a text with a "#" in it for a link.
        image != null -> if (image.startsWith("content:")) image else File(image)
        file != null -> DownloadPicture(address, file)
        else -> address.ifEmpty { null }
    }
}

/** Lets Coil load every [DownloadPicture]. */
fun ComponentRegistry.Builder.addDownloadPictures(
    newRetriever: () -> MediaMetadataRetriever = ::MediaMetadataRetriever,
): ComponentRegistry.Builder =
    add(
            Fetcher.Factory<DownloadPicture> { picture, options, loader ->
                DownloadPictureFetcher(picture, options, loader, newRetriever)
            },
        )
        // While it runs, a download only has the address. Nothing flickers when it is done, and
        // nobody asks again for an address that does not work.
        .add(Keyer<DownloadPicture> { picture, _ -> picture.address.ifEmpty { picture.file } })

private class DownloadPictureFetcher(
    private val picture: DownloadPicture,
    private val options: Options,
    private val loader: ImageLoader,
    private val newRetriever: () -> MediaMetadataRetriever,
) : Fetcher {

    override suspend fun fetch(): FetchResult? = fromWebsite() ?: Turns.withPermit { fromFile() }

    private suspend fun fromWebsite(): FetchResult? {
        if (picture.address.isEmpty()) return null
        val request =
            ImageRequest.Builder(options.context)
                .data(picture.address)
                .size(options.size)
                .scale(options.scale)
                .precision(options.precision)
                .build()
        val result = loader.execute(request) as? SuccessResult ?: return null
        return ImageFetchResult(result.image, result.isSampled, result.dataSource)
    }

    private fun fromFile(): FetchResult? {
        val retriever = newRetriever()
        try {
            retriever.open(picture.file)
            return retriever.embeddedPicture?.let(::cover) ?: retriever.frame()
        } finally {
            // Before Android 10, it is not closeable.
            retriever.release()
        }
    }

    private fun MediaMetadataRetriever.open(file: String) {
        if (file.startsWith("content:")) setDataSource(options.context, file.toUri())
        // Android would take a path with a ":" in it for a link.
        else FileInputStream(file).use { setDataSource(it.fd) }
    }

    private fun cover(content: ByteArray): FetchResult {
        val source = ImageSource(Buffer().write(content), options.fileSystem)
        return SourceFetchResult(source, mimeType = null, DataSource.DISK)
    }

    private fun MediaMetadataRetriever.frame(): FetchResult? {
        val (width, height) = size() ?: return null
        val scale =
            DecodeUtils.computeSizeMultiplier(
                    srcWidth = width,
                    srcHeight = height,
                    dstWidth = options.size.width.pxOrElse { width },
                    dstHeight = options.size.height.pxOrElse { height },
                    scale = options.scale,
                    maxSize = options.maxBitmapSize,
                )
                .coerceAtMost(1.0)
        // Many videos begin with black, and some are too short for anything else.
        val frame =
            listOf(LATER, 0L).firstNotNullOfOrNull { time ->
                frameAt(time, (width * scale).roundToInt(), (height * scale).roundToInt())
            } ?: return null
        return ImageFetchResult(frame.asImage(), isSampled = scale < 1, DataSource.DISK)
    }

    /** The way the video is shown. A phone may have been held upright. */
    private fun MediaMetadataRetriever.size(): Pair<Int, Int>? {
        val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH) ?: return null
        val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT) ?: return null
        val rotation = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) ?: 0
        return if (rotation % 180 == 0) width to height else height to width
    }

    private fun MediaMetadataRetriever.number(key: Int): Int? = extractMetadata(key)?.toIntOrNull()

    /** The next frame from [time] on that does not need the ones before it. */
    private fun MediaMetadataRetriever.frameAt(time: Long, width: Int, height: Int): Bitmap? {
        val option = MediaMetadataRetriever.OPTION_NEXT_SYNC
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            getScaledFrameAtTime(time, option, width, height)
        } else {
            getFrameAtTime(time, option)?.scale(width, height)
        }
    }

    private companion object {
        /** In microseconds. */
        const val LATER = 3_000_000L
        /** A whole page of videos at once would be too much for a phone. */
        val Turns = Semaphore(2)
    }
}
