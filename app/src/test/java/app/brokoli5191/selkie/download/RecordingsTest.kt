package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.FakeProcessRunner
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.PythonRuntime
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.Staging
import app.brokoli5191.selkie.storage.files
import app.brokoli5191.selkie.storage.pathIn
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.ClassRule
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Makes videos out of files that end somewhere in the middle, like those of a program that was
 * stopped. Skipped on computers without ffmpeg.
 */
class RecordingsTest {
    @get:Rule val temporary = TemporaryFolder()

    private val staging by lazy { Staging(File(temporary.root, "1")).apply { create() } }

    private var isPrepared = false

    private fun keep(
        type: MediaType = MediaType.Video,
        recordings: Recordings = realRecordings { isPrepared = true },
    ) = runBlocking { recordings.keep(staging, type) }

    @Before fun create() = staging.create()

    /** Puts the first [share] of a finished file into the folder for unfinished ones. */
    private fun leave(name: String, original: String, share: Double) {
        val content = File(videos.root, original).readBytes()
        File(staging.parts, name).run {
            parentFile!!.mkdirs()
            writeBytes(content.copyOf((content.size * share).toInt()))
        }
    }

    /** All files that are kept, with the number of the recording in front. */
    private fun kept(): Map<String, File> {
        val root = File(staging.root, "recordings")
        return root.files().associateBy { it.pathIn(root) }
    }

    private fun unfinished() = staging.parts.files().map { it.pathIn(staging.parts) }

    private fun File.streams() = probe(this, "stream=codec_type")

    private fun File.pictures() =
        probe(this, "stream=nb_read_packets", "-count_packets", "-select_streams", "v").first()

    /** When each picture is shown, in the order in which they are stored. */
    private fun File.order(): List<Int> {
        val times = probe(this, "packet=pts", "-select_streams", "v").map(String::toLong)
        return times.map(times.sorted()::indexOf)
    }

    private fun File.container() = probe(this, "format=format_name").single()

    /** How many seconds the sound takes if somebody listens to it. */
    private fun File.sound(): Double {
        val sound = arrayOf("-count_packets", "-select_streams", "a")
        val (samples, pieces) = probe(this, "stream=sample_rate,nb_read_packets", *sound)
        return pieces.toDouble() * 1024 / samples.toInt()
    }

    @Test
    fun `a stream can end in the middle of a picture`() {
        leave("Web/Otters [x1].mp4.part", "stream.ts", share = 0.6)
        val pictures = File(staging.parts, "Web/Otters [x1].mp4.part").pictures()

        keep()

        val video = kept().getValue("1/Web/Otters [x1].mp4")
        assertTrue(isPrepared)
        assertEquals(listOf("video", "audio"), video.streams())
        assertTrue(video.container(), "mp4" in video.container())
        assertEquals(pictures, video.pictures())
        assertEquals(emptyList<String>(), unfinished())
    }

    @Test
    fun `so can an mp4 with an index for each fragment`() {
        leave("Otters.mp4.part", "fragments.mp4", share = 0.6)

        keep()

        assertEquals(60.0, kept().getValue("1/Otters.mp4").pictures().toDouble(), 12.0)
    }

    @Test
    fun `whoever wants the sound does not get a picture`() {
        leave("Otters.mp4.part", "stream.ts", share = 0.6)
        leave("Radio.mp3.part", "sound.mp3", share = 0.6)

        keep(MediaType.Audio)

        assertEquals(setOf("1/Otters.m4a", "1/Radio.mp3"), kept().keys)
        for (sound in kept().values) assertEquals(listOf("audio"), sound.streams())
    }

    // Both happen on Twitch after an advertisement.
    @Test
    fun `the time of a stream can begin anew`() {
        leave("Otters.mp4.part", "jump.ts", share = 1.0)

        keep()

        assertEquals("100", kept().getValue("1/Otters.mp4").pictures())
    }

    // Some websites count the time in units of 100 nanoseconds.
    @Test
    fun `the pictures stay in their order`() {
        leave("Otters.mp4.part", "exact.mp4", share = 1.0)
        val order = File(staging.parts, "Otters.mp4.part").order()

        keep()

        assertNotEquals("They all follow each other", order.sorted(), order)
        assertEquals(order, kept().getValue("1/Otters.mp4").order())
    }

    @Test
    fun `the sound can become another one in the middle`() {
        leave("Otters.mp4.part", "sounds.ts", share = 1.0)
        leave("Seals.mp4.part", "stream.ts", share = 1.0)

        keep()

        assertEquals(20.0, kept().getValue("1/Otters.mp4").sound(), 0.2)
        assertEquals("200", kept().getValue("1/Otters.mp4").pictures())
        assertEquals(10.0, kept().getValue("1/Seals.mp4").sound(), 0.2)
    }

    @Test
    fun `it can do so without a picture as well`() {
        leave("Otters.mp4.part", "sounds.ts", share = 1.0)

        keep(MediaType.Audio)

        assertEquals(20.0, kept().getValue("1/Otters.m4a").sound(), 0.2)
    }

    @Test
    fun `every part gets a folder of its own`() {
        File(staging.media, "Web").mkdirs()
        File(staging.media, "Web/Otters.mp4").writeText("finished by yt-dlp")
        keep()
        leave("Web/Otters.mp4.part", "stream.ts", share = 0.5)
        keep()

        assertEquals(setOf("1/Web/Otters.mp4", "2/Web/Otters.mp4"), kept().keys)
        assertEquals("finished by yt-dlp", kept().getValue("1/Web/Otters.mp4").readText())
        assertEquals(emptyList<File>(), staging.media.files())
    }

    @Test
    fun `there is nothing to keep of a stream that has not begun`() {
        leave("Otters.mp4.part", "stream.ts", share = 0.001)
        leave("Seals.mp4.part", "whole.mp4", share = 0.5)
        File(staging.parts, "Puffins.mp4.part").createNewFile()

        keep()

        assertEquals(emptyMap<String, File>(), kept())
        assertTrue(staging.recordings.isEmpty())
    }

    @Test
    fun `only media are kept`() {
        leave("Otters.jpg", "stream.ts", share = 0.1)
        leave("Otters.en.vtt", "stream.ts", share = 0.1)
        // Halves of copies, one of yt-dlp and one from an earlier attempt to do this.
        leave("Otters.temp.mp4", "whole.mp4", share = 1.0)
        leave("Room temp. 20 °C.mp4.part", "stream.ts", share = 0.5)

        keep()

        assertEquals(setOf("1/Room temp. 20 °C.mp4"), kept().keys)
    }

    // For example if the phone is full. A copy needs as much space as the stream itself.
    @Test
    fun `a stream that cannot be copied stays as it is`() {
        leave("Otters.mp4.part", "stream.ts", share = 0.6)
        leave("Seals.mp4.part", "fragments.mp4", share = 0.6)
        val size = File(staging.parts, "Otters.mp4.part").length()

        val ffmpeg = FakeProcessRunner { command, _ ->
            File(command.last()).writeText("half")
            ProcessOutput(1, stderr = "No space left on device")
        }

        val runtime = PythonRuntime(File("/lib"), File("/packages"), File("/yt-dlp"), File("/tmp"))
        keep(recordings = Recordings(ffmpeg, runtime, prepare = {}))

        assertEquals(size, kept().getValue("1/Otters.ts").length())
        assertEquals("nobody could play that", listOf("Seals.mp4.part"), unfinished())
    }

    companion object {
        @ClassRule @JvmField val videos = TemporaryFolder()

        /** Ten seconds with ten pictures each. */
        @BeforeClass
        @JvmStatic
        fun createVideos() {
            need("ffmpeg", FFMPEG + "-version")
            fun create(name: String, vararg options: String) =
                start(
                    FFMPEG +
                        listOf("-f", "lavfi", "-i", "testsrc2=size=320x180:rate=10:duration=10") +
                        listOf("-f", "lavfi", "-i", "sine=duration=10") +
                        listOf("-c:v", "mpeg4", "-g", "10", "-c:a", "aac") +
                        options +
                        File(videos.root, name).path,
                )
            val stream = arrayOf("-c:v", "mpeg2video", "-bf", "2", "-f", "mpegts")
            create("stream.ts", *stream, "-ar", "48000")
            create("other.ts", *stream, "-ar", "44100")
            File(videos.root, "sounds.ts").run {
                writeBytes(File(videos.root, "stream.ts").readBytes())
                appendBytes(File(videos.root, "other.ts").readBytes())
            }
            val jump = "setts=pts=if(gte(N\\,20)*lt(N\\,22)\\,PTS+3000000000\\,PTS)"
            start(
                FFMPEG +
                    listOf("-i", File(videos.root, "stream.ts").path, "-c", "copy") +
                    listOf("-bsf:v", jump, File(videos.root, "jump.ts").path),
            )
            create("whole.mp4")
            val fragments = arrayOf("-movflags", "+frag_keyframe+empty_moov")
            create("fragments.mp4", *fragments)
            create("exact.mp4", *fragments, "-bf", "2", "-video_track_timescale", "10000000")
            create("sound.mp3", "-vn", "-c:a", "libmp3lame")
        }
    }
}
