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
import org.junit.Assert.assertFalse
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

    private val logs by lazy { TaskLogs(File(temporary.root, "logs")) }

    /** Puts everything aside and makes videos of it. */
    private fun keep(
        type: MediaType = MediaType.Video,
        preferences: DownloadPreferences = DownloadPreferences(type),
        recordings: Recordings = realRecordings { isPrepared = true },
    ) = runBlocking {
        recordings.keep(staging)
        logs.open("1").use { recordings.finish(staging, preferences, it) }
    }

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
    private fun File.sound(samples: Int = 1024): Double {
        val sound = arrayOf("-count_packets", "-select_streams", "a")
        val (rate, pieces) = probe(this, "stream=sample_rate,nb_read_packets", *sound)
        return pieces.toDouble() * samples / rate.toInt()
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

    // yt-dlp does the same with a stream that is over.
    @Test
    fun `it becomes what somebody has chosen`() {
        leave("Otters.mp4.part", "stream.ts", share = 0.6)
        keep(preferences = DownloadPreferences(mergeToMkv = true))
        leave("Otters.mp4.part", "sounds.ts", share = 1.0)
        leave("Radio.mp3.part", "sound.mp3", share = 0.6)
        keep(
            preferences =
                DownloadPreferences(MediaType.Audio, audioConversion = AudioConversion.Mp3),
        )
        leave("Otters.mp4.part", "stream.ts", share = 0.6)
        val byHand = AudioQuality.Kbps128
        keep(
            preferences =
                DownloadPreferences(
                    MediaType.Audio,
                    audioConversion = AudioConversion.Mp3,
                    audioQuality = byHand,
                    formatId = "1080p",
                ),
        )

        val names = listOf("1/Otters.mkv", "2/Otters.mp3", "2/Radio.mp3", "3/Otters.m4a")
        assertEquals(names, kept().keys.sorted())
        assertTrue("matroska" in kept().getValue("1/Otters.mkv").container())
        assertEquals(listOf("video", "audio"), kept().getValue("1/Otters.mkv").streams())
        for (name in names.drop(1).take(2)) {
            assertEquals(listOf("mp3"), probe(kept().getValue(name), "stream=codec_name"))
        }
        // The sound changes in the middle, and MP3 has more samples in one piece than AAC.
        assertEquals(20.0, kept().getValue("2/Otters.mp3").sound(samples = 1152), 0.2)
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

    // Nobody knows the size of such a file, so it looks like a stream.
    @Test
    fun `a file that begins anew is kept only once`() {
        val recordings = Recordings(FakeProcessRunner { _, _ -> error("too early") }, NO_RUNTIME) {}
        fun keep(share: Double, name: String = "whole.mp4") = runBlocking {
            leave("Otters.mp4.part", name, share)
            recordings.keep(staging)
        }
        fun parts() = kept().mapValues { it.value.length() }

        assertTrue(keep(0.5))
        assertFalse("There is less of it than before", keep(0.4))
        assertEquals(setOf("1/Otters.mp4.part"), parts().keys)
        assertTrue(keep(0.6))
        assertEquals(setOf("2/Otters.mp4.part"), parts().keys)
        assertTrue("This one is another", keep(0.1, name = "stream.ts"))
        assertEquals(setOf("2/Otters.mp4.part", "3/Otters.mp4.part"), parts().keys)
    }

    // The stream goes on, and copying hours of it would take minutes.
    @Test
    fun `putting something aside takes no time`() {
        val recordings = Recordings(FakeProcessRunner { _, _ -> error("too early") }, NO_RUNTIME) {}
        leave("Web/Otters.mp4.part", "stream.ts", share = 0.5)
        File(staging.media, "Seals.mp4").writeText("finished by yt-dlp")

        assertTrue(runBlocking { recordings.keep(staging) })
        assertFalse(runBlocking { recordings.keep(staging) })

        assertEquals(setOf("1/Web/Otters.mp4.part", "1/Seals.mp4"), kept().keys)
        assertEquals(emptyList<String>(), unfinished())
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

    // A copy needs as much space as the stream itself.
    @Test
    fun `a full phone keeps every stream as it is`() {
        leave("Otters.mp4.part", "stream.ts", share = 0.6)
        leave("Puffins.mp4.part", "fragments.mp4", share = 0.6)
        leave("Seals.mp4.part", "stream.flv", share = 0.6)
        val sizes = staging.parts.files().map(File::length)
        val ffmpeg = FakeProcessRunner { command, _ ->
            File(command.last()).writeText("half")
            ProcessOutput(1, stderr = "Error writing trailer\nNo space left on device\n")
        }

        keep(recordings = Recordings(ffmpeg, NO_RUNTIME) {})

        assertEquals(setOf("1/Otters.ts", "1/Puffins.mp4", "1/Seals.flv"), kept().keys)
        assertEquals(sizes, kept().values.map(File::length))
        assertTrue("${logs.read("1")}", "No space left on device" in logs.read("1"))
    }

    @Test
    fun `nobody can play an mp4 without its end`() {
        leave("Otters.mp4.part", "whole.mp4", share = 0.8)

        keep()

        assertEquals(emptyMap<String, File>(), kept())
        assertTrue("${logs.read("1")}", logs.read("1").any { "moov atom not found" in it })
    }

    companion object {
        @ClassRule @JvmField val videos = TemporaryFolder()

        val NO_RUNTIME = PythonRuntime(File("/lib"), File("/pkg"), File("/yt-dlp"), File("/tmp"))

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
            // The same as in start_yt_dlp.py.
            val fragments = arrayOf("-movflags", "+frag_keyframe+empty_moov+delay_moov")
            create("fragments.mp4", *fragments)
            create("exact.mp4", *fragments, "-bf", "2", "-video_track_timescale", "10000000")
            create("stream.flv", "-c:v", "flv")
            create("sound.mp3", "-vn", "-c:a", "libmp3lame")
        }
    }
}
