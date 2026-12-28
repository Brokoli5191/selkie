package app.brokoli5191.selkie.ui.component

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.App
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.Samples
import coil3.EventListener
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DownloadPictureTest {
    @get:Rule val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()

    /** The addresses that work, with the color of their pictures. */
    private val website = mutableMapOf<String, Int>()

    /** What is in a file with this name or behind this link. */
    private val media = mutableMapOf<String, Media>()

    /** Every address, file and link that was opened. */
    private val opened = CopyOnWriteArrayList<String>()
    private val unreleased = CopyOnWriteArrayList<MediaMetadataRetriever>()

    /** Counts what was not in the memory. Only what is there can be shown at once. */
    private val fetches = AtomicInteger()

    private val loader =
        ImageLoader.Builder(context)
            .components {
                add(
                    Fetcher.Factory<coil3.Uri> { address, _, _ ->
                        Fetcher {
                            opened += "$address"
                            val color = website["$address"] ?: throw IOException("Not found")
                            val image = picture(color).asImage()
                            ImageFetchResult(image, isSampled = false, DataSource.NETWORK)
                        }
                    },
                )
                addDownloadPictures { FakeRetriever() }
            }
            .eventListener(
                object : EventListener() {
                    override fun fetchStart(
                        request: ImageRequest,
                        fetcher: Fetcher,
                        options: Options,
                    ) {
                        fetches.incrementAndGet()
                    }
                },
            )
            .build()

    /**
     * @param frames the colors of those that do not need the ones before them, by their time
     * @param rotation how the phone was held
     */
    private class Media(
        val frames: Map<Long, Int> = emptyMap(),
        val cover: ByteArray? = null,
        val width: Int = 1920,
        val height: Int = 1080,
        val rotation: Int = 0,
    )

    private val green = Media(mapOf(0L to Color.GREEN))

    private inner class FakeRetriever : MediaMetadataRetriever() {
        private lateinit var media: Media

        init {
            unreleased += this
        }

        override fun setDataSource(fd: FileDescriptor) =
            open(FileInputStream(fd).readBytes().decodeToString())

        override fun setDataSource(context: Context, uri: Uri) = open("$uri")

        private fun open(name: String) {
            opened += name
            media =
                this@DownloadPictureTest.media[name]
                    ?: throw IllegalArgumentException("setDataSource failed")
        }

        override fun getEmbeddedPicture() = media.cover

        override fun extractMetadata(keyCode: Int): String? =
            when {
                media.frames.isEmpty() -> null
                keyCode == METADATA_KEY_VIDEO_WIDTH -> "${media.width}"
                keyCode == METADATA_KEY_VIDEO_HEIGHT -> "${media.height}"
                keyCode == METADATA_KEY_VIDEO_ROTATION -> "${media.rotation}"
                else -> null
            }

        override fun getScaledFrameAtTime(
            timeUs: Long,
            option: Int,
            dstWidth: Int,
            dstHeight: Int,
        ): Bitmap? {
            check(option == OPTION_NEXT_SYNC)
            val time = media.frames.keys.filter { it >= timeUs }.minOrNull() ?: return null
            return picture(media.frames.getValue(time), dstWidth, dstHeight)
        }

        override fun release() {
            unreleased -= this
        }
    }

    private fun picture(color: Int, width: Int = 160, height: Int = 90): Bitmap =
        createBitmap(width, height).apply { eraseColor(color) }

    /** Its text is its name, so the retriever knows it again. */
    private fun save(name: String, media: Media): String {
        this.media[name] = media
        return folder.newFile(name).apply { writeText(name) }.path
    }

    /** Returns null if there is only the icon. */
    private fun load(picture: Any, width: Int = 160, height: Int = 90): Bitmap? {
        val request =
            ImageRequest.Builder(context)
                .data(picture)
                .size(width, height)
                .scale(Scale.FILL)
                .precision(Precision.INEXACT)
                .build()
        val result = runBlocking { loader.execute(request) }
        assertEquals(emptyList<MediaMetadataRetriever>(), unreleased)
        return (result as? SuccessResult)?.image?.toBitmap()
    }

    private val Bitmap?.color: Int?
        get() = this?.let { it[it.width / 2, it.height / 2] }

    // Which picture it is

    private fun entry(address: String, vararg files: HistoryFile) =
        HistoryEntry(title = "Otters", thumbnailUrl = address, files = files.toList())

    @Test
    fun `an image stands for itself`() {
        val image = HistoryFile("/Otters #1.jpg", MediaType.Image)
        val onCard = HistoryFile("content://sd/Otters.jpg", MediaType.Image)
        val video = HistoryFile("/Otters.mp4", MediaType.Video)

        assertEquals(File("/Otters #1.jpg"), entry(ADDRESS, image).picture)
        assertEquals("content://sd/Otters.jpg", entry(ADDRESS, onCard).picture)
        assertEquals(File("/Otters #1.jpg"), entry(ADDRESS, video, image).picture)
    }

    @Test
    fun `videos and songs have an address and their file`() {
        val song = HistoryFile("/Lanterns.mp3", MediaType.Audio)

        assertEquals(DownloadPicture(ADDRESS, "/Lanterns.mp3"), entry(ADDRESS, song).picture)
        assertEquals(DownloadPicture("", "/Lanterns.mp3"), entry("", song).picture)
        assertEquals(ADDRESS, entry(ADDRESS).picture)
        assertNull(entry("").picture)
    }

    @Test
    fun `the queue has the same as soon as a download is done`() {
        val running = Samples.running.copy(info = Samples.running.info.copy(thumbnailUrl = ADDRESS))
        fun done(vararg files: String): Task =
            running.copy(state = TaskState.Completed(files.toList()))

        assertEquals(ADDRESS, running.picture)
        assertEquals(DownloadPicture(ADDRESS, "/1.mp4"), done("/1.en.srt", "/1.mp4").picture)
        assertEquals(File("/1.jpg"), done("/1.jpg").picture)
        assertEquals(ADDRESS, done("/chat.json").picture)
    }

    // Where it comes from

    @Test
    fun `the website comes first`() {
        website[ADDRESS] = Color.RED
        val file = save("Otters.mp4", green)

        assertEquals(Color.RED, load(DownloadPicture(ADDRESS, file)).color)
        assertEquals(listOf(ADDRESS), opened)
    }

    @Test
    fun `the file has a picture if the website has none any more`() {
        val file = save("Otters.mp4", green)

        assertEquals(Color.GREEN, load(DownloadPicture(ADDRESS, file)).color)
        assertEquals(listOf(ADDRESS, "Otters.mp4"), opened)
    }

    @Test
    fun `it also has one if there was never an address`() {
        val file = save("Otters.mp4", green)

        assertEquals(Color.GREEN, load(DownloadPicture("", file)).color)
        assertEquals(listOf("Otters.mp4"), opened)
    }

    @Test
    fun `there is none if the file is gone as well`() {
        val file = File(folder.root, "Otters.mp4").path

        assertNull(load(DownloadPicture(ADDRESS, file)))
        assertNull(load(DownloadPicture("", file)))
    }

    @Test
    fun `nothing is opened twice while a list scrolls`() {
        val file = save("Otters.mp4", green)
        val pictures = listOf(DownloadPicture(ADDRESS, file), DownloadPicture("", file))
        pictures.forEach(::load)
        fetches.set(0)

        for (picture in pictures) assertEquals(Color.GREEN, load(picture).color)
        assertEquals(0, fetches.get())
    }

    @Test
    fun `a picture does not flicker when its download is done`() {
        website[ADDRESS] = Color.RED
        load(ADDRESS)
        fetches.set(0)

        assertEquals(Color.RED, load(DownloadPicture(ADDRESS, "/Otters.mp4")).color)
        assertEquals(0, fetches.get())
    }

    // What a file has

    @Test
    fun `a cover comes before a frame`() {
        val cover = ByteArrayOutputStream()
        picture(Color.BLUE).compress(Bitmap.CompressFormat.PNG, 100, cover)
        val file = save("Lanterns.mp4", Media(mapOf(0L to Color.GREEN), cover.toByteArray()))

        assertEquals(Color.BLUE, load(DownloadPicture("", file)).color)
    }

    @Test
    fun `a frame only comes from the beginning if there is no other`() {
        val black = mapOf(0L to Color.BLACK, 1_000_000L to Color.BLACK)
        val long = save("Long.mp4", Media(black + (5_000_000L to Color.GREEN)))
        val short = save("Short.mp4", green)

        assertEquals(Color.GREEN, load(DownloadPicture("", long)).color)
        assertEquals(Color.GREEN, load(DownloadPicture("", short)).color)
    }

    @Test
    fun `a frame is only as large as its place`() {
        val wide = save("Wide.mp4", green)
        val tall = save("Tall.mp4", Media(green.frames, rotation = 90))
        val small = save("Small.mp4", Media(green.frames, width = 64, height = 36))
        fun size(file: String, width: Int = 160, height: Int = 90) =
            load(DownloadPicture("", file), width, height)?.let { it.width to it.height }

        assertEquals(160 to 90, size(wide))
        assertEquals(160 to 284, size(tall))
        assertEquals(64 to 36, size(small))
        // The details have more space than a list.
        assertEquals(800 to 450, size(wide, 800, 450))
    }

    @Test
    fun `a file can have any name and lie on an SD card`() {
        val file = save("Otters: 100 % cute #1?.mp4", green)
        val link = "content://sd/tree/Videos/document/Otters.mp4"
        media[link] = green

        assertEquals(Color.GREEN, load(DownloadPicture("", file)).color)
        assertEquals(Color.GREEN, load(DownloadPicture("", link)).color)
    }

    @Test
    fun `a file without a picture has none`() {
        val silent = save("Silent.mp3", Media())
        val damaged = save("Damaged.mp3", Media(cover = "no picture".toByteArray()))
        val chat = folder.newFile("chat.json").path

        for (file in listOf(silent, damaged, chat)) assertNull(load(DownloadPicture("", file)))
    }

    @Test
    fun `the app can load them`() {
        val factories = App().newImageLoader(context).components.fetcherFactories

        assertTrue(factories.any { (_, type) -> type == DownloadPicture::class })
    }

    private companion object {
        const val ADDRESS = "https://example.com/two%20otters.jpg?size=large"
    }
}
