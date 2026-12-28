package app.brokoli5191.selkie.storage

import app.brokoli5191.selkie.media.MediaType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StagedFileTest {
    @get:Rule val folder = TemporaryFolder()

    private lateinit var staging: Staging

    @Before
    fun createStaging() {
        staging = Staging(File(folder.root, "task")).apply(Staging::create)
    }

    private fun File.add(vararg paths: String) = paths.forEach {
        File(this, it).run {
            parentFile!!.mkdirs()
            writeText(it)
        }
    }

    private fun typesOf(audioOnly: Boolean = false): Map<String, MediaType> =
        StagedFile.listOf(staging, audioOnly).associate { it.path to it.type }

    @Test
    fun `an empty folder has nothing to save`() {
        staging.parts.add("Clip.mp4.part")

        assertEquals(emptyMap<String, MediaType>(), typesOf())
    }

    @Test
    fun `subfolders belong to the name`() {
        staging.media.add("Youtube/Mix/Clip.mp4")

        assertEquals(mapOf("Youtube/Mix/Clip.mp4" to MediaType.Video), typesOf())
    }

    @Test
    fun `the parts of a live stream come in their order`() {
        repeat(11) { File(staging.nextRecording(), "Odd").add("Clip.mp4") }
        staging.nextRecording().add("Last.mp4")
        staging.media.add("Another.mp4")

        val files = StagedFile.listOf(staging, audioOnly = false)

        assertEquals(
            List(11) { "Odd/Clip.mp4" } + "Last.mp4" + "Another.mp4",
            files.map { it.path },
        )
        assertEquals("12", files[11].file.parentFile!!.name)
    }

    @Test
    fun `subtitles go where their video goes`() {
        staging.media.add("Clip.mp4", "Clip.en.vtt", "Song.mp3", "Song.lrc")

        assertEquals(MediaType.Video, typesOf()["Clip.en.vtt"])
        assertEquals(MediaType.Audio, typesOf()["Song.lrc"])
    }

    @Test
    fun `subtitles belong to the video with the most similar name`() {
        staging.media.add("Clip.mp3", "Clip.tour.mp4", "Clip.tour.en.vtt")

        assertEquals(MediaType.Video, typesOf()["Clip.tour.en.vtt"])
    }

    // Android does not take them into the folder for pictures, and then nothing is saved at all.
    @Test
    fun `subtitles do not belong to the picture next to the video`() {
        staging.media.add("Clip.jpg", "Clip.mp4", "Clip.en.vtt", "Notes.txt")

        assertEquals(MediaType.Video, typesOf()["Clip.en.vtt"])
        assertEquals(MediaType.Video, typesOf()["Notes.txt"])
        assertEquals(MediaType.Image, typesOf()["Clip.jpg"])
    }

    @Test
    fun `lyrics of a song in a video file go to the music`() {
        staging.media.add("Song.mp4", "Song.en.vtt")

        assertEquals(
            mapOf("Song.mp4" to MediaType.Audio, "Song.en.vtt" to MediaType.Audio),
            typesOf(audioOnly = true),
        )
    }

    @Test
    fun `a file without a relative goes where the others go`() {
        staging.media.add("Song.opus", "Notes.txt")

        assertEquals(MediaType.Audio, typesOf()["Notes.txt"])
    }

    @Test
    fun `only the medium itself counts as one`() {
        staging.media.add("Clip.mp4", "Clip.en.vtt")
        staging.images.add("Clip.png")

        val media = StagedFile.listOf(staging, audioOnly = false).filter { it.isMedium }

        assertEquals(listOf("Clip.mp4"), media.map { it.path })
        assertEquals(MediaType.Image, typesOf()["Clip.png"])
    }
}
