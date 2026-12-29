package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.FreeSpace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpaceNeedTest {
    private val picture = MediaStream("137", "mp4", videoCodec = "avc1.640028", size = 900 * MB)
    private val sound = MediaStream("140", "m4a", audioCodec = "mp4a.40.2", size = 100 * MB)
    private val video = listOf(picture, sound)

    private fun task(
        streams: List<MediaStream>,
        preferences: DownloadPreferences = DownloadPreferences(),
        duration: Int? = null,
    ) =
        Task(
            url = "https://example.org",
            job = Task.Job.Media(preferences),
            info = MediaInfo(streams = streams, duration = duration),
        )

    private fun song(
        extension: String = "m4a",
        codec: String = "mp4a.40.2",
        hasTags: Boolean = false,
        conversion: AudioConversion = AudioConversion.None,
        quality: AudioQuality = AudioQuality.Highest,
    ) =
        task(
            listOf(MediaStream("1", extension, audioCodec = codec, size = 3 * MB)),
            DownloadPreferences(
                type = MediaType.Audio,
                embedMetadata = hasTags,
                audioConversion = conversion,
                audioQuality = quality,
            ),
            duration = 200,
        )

    // What one download needs

    @Test
    fun `video and sound are put together while both of them are still there`() {
        val need = task(video).spaceNeed!!

        assertEquals(SpaceNeed(1_000 * MB, copy = 1_000 * MB, result = 1_000 * MB), need)
        assertEquals(2_000 * MB, need.atWork)
    }

    @Test
    fun `a video in one piece still gets a copy with its title`() {
        val single = picture.copy(audioCodec = "mp4a.40.2")

        assertEquals(1_800 * MB, task(listOf(single)).spaceNeed!!.atWork)
    }

    @Test
    fun `only a song that stays as it is needs no copy`() {
        assertEquals(SpaceNeed(3 * MB, copy = 0, result = 3 * MB), song().spaceNeed)
        assertEquals(3 * MB, song(hasTags = true).spaceNeed!!.copy)
        // It comes in the file for a video, and nobody wants to have that among the music.
        assertEquals(3 * MB, song("webm", "opus").spaceNeed!!.copy)
    }

    @Test
    fun `an MP3 is as large as its quality`() {
        val need = song(conversion = AudioConversion.Mp3, quality = AudioQuality.Kbps192).spaceNeed

        assertEquals(SpaceNeed(3 * MB, copy = 4_800_000, result = 4_800_000), need)
    }

    @Test
    fun `what is an MP3 already is not converted`() {
        val mp3 = song("mp3", "mp3", conversion = AudioConversion.Mp3)
        val m4a = song(conversion = AudioConversion.M4a)

        assertEquals(3 * MB, mp3.spaceNeed!!.result)
        assertEquals(3 * MB, m4a.spaceNeed!!.result)
    }

    @Test
    fun `nobody says how much of a video is its sound`() {
        val sound = DownloadPreferences(type = MediaType.Audio)

        assertEquals(
            SpaceNeed(1_000 * MB, copy = 0, result = 0),
            task(video, sound, duration = 600).spaceNeed,
        )
        assertEquals(
            SpaceNeed(1_000 * MB, copy = 14_400_000, result = 14_400_000),
            task(video, sound.copy(audioConversion = AudioConversion.Mp3), duration = 600)
                .spaceNeed,
        )
    }

    @Test
    fun `clips are made one after the other`() {
        val clips = listOf(VideoClip(0, 60), VideoClip(120, 180))
        val whole = task(video, DownloadPreferences(clips = clips), duration = 1_200)

        val need = whole.copy(info = whole.info.cutTo(clips)).spaceNeed

        val expected = SpaceNeed(100 * MB, copy = 50 * MB, result = 100 * MB, isEstimate = true)
        assertEquals(expected, need)
    }

    @Test
    fun `the whole file stays next to its chapters`() {
        val need = task(video, DownloadPreferences(splitByChapter = true)).spaceNeed!!

        assertEquals(2_000 * MB, need.atWork)
        assertEquals(2_000 * MB, need.result)
    }

    @Test
    fun `it says nothing if nobody can tell`() {
        val template = CommandTemplate(id = 1, name = "Songs", template = "-x")
        val known = task(video)
        val unknown =
            listOf(
                task(emptyList()),
                task(listOf(picture, sound.copy(size = null))),
                known.copy(info = known.info.copy(isLive = true)),
                known.copy(job = Task.Job.Post(DownloadPreferences(), emptyList())),
                known.copy(job = Task.Job.Command(template)),
            )

        unknown.forEach { assertNull(it.toString(), it.spaceNeed) }
    }

    // Whether there is room for it

    private fun shortage(free: Long, vararg tasks: Task) = tasks.asList().shortage(FreeSpace(free))

    @Test
    fun `a file needs twice its size before it is done`() {
        assertEquals(
            Shortage(needed = 2_000 * MB, free = 1_100 * MB),
            shortage(1_100 * MB, task(video)),
        )
        assertNull(shortage(2_000 * MB, task(video)))
    }

    @Test
    fun `what may still fit is no reason to say anything`() {
        assertNull(shortage(1_800 * MB, task(video)))
        assertEquals(1_799 * MB, shortage(1_799 * MB, task(video))?.free)
    }

    @Test
    fun `an estimate has to be off by far more`() {
        val rough = task(listOf(picture.copy(isEstimate = true), sound))

        assertNull(shortage(1_200 * MB, rough))
        assertEquals(2_000 * MB, shortage(1_199 * MB, rough)?.needed)
    }

    @Test
    fun `what is done takes room while the next one is at work`() {
        assertNull(shortage(3_000 * MB, task(video), task(video)))
        assertEquals(
            Shortage(needed = 3_000 * MB, free = 2_500 * MB),
            shortage(2_500 * MB, task(video), task(video)),
        )
    }

    @Test
    fun `it counts only what it knows`() {
        assertNull(shortage(0, task(emptyList())))
        assertEquals(2_000 * MB, shortage(0, task(emptyList()), task(video))?.needed)
    }

    @Test
    fun `nobody is warned if nobody knows how much is free`() {
        assertNull(listOf(task(video)).shortage(FreeSpace.Unknown))
        assertNull(listOf(task(video)).shortage(FreeSpace(5_000 * MB, card = FreeSpace.UNKNOWN)))
    }

    // With an SD card

    @Test
    fun `a file for the card is made on the phone`() {
        val free = FreeSpace(phone = 1_000 * MB, card = 50_000 * MB)

        assertEquals(Shortage(2_000 * MB, 1_000 * MB), listOf(task(video)).shortage(free))
    }

    @Test
    fun `what is on the card does not take room on the phone any more`() {
        val videos = List(5) { task(video) }

        assertNull(videos.shortage(FreeSpace(phone = 2_000 * MB, card = 5_000 * MB)))
        assertEquals(
            Shortage(needed = 5_000 * MB, free = 4_000 * MB, isOnCard = true),
            videos.shortage(FreeSpace(phone = 2_000 * MB, card = 4_000 * MB)),
        )
    }

    @Test
    fun `hidden files stay on the phone`() {
        val hidden = task(video, DownloadPreferences(hiddenFolder = true))

        assertNull(listOf(hidden).shortage(FreeSpace(phone = 2_000 * MB, card = 0)))
        assertEquals(
            3_000 * MB,
            List(2) { hidden }.shortage(FreeSpace(phone = 2_000 * MB, card = 0))?.needed,
        )
    }

    private companion object {
        const val MB = 1_000_000L
    }
}
