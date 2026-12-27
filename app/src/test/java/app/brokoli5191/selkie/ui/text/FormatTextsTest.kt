package app.brokoli5191.selkie.ui.text

import app.brokoli5191.selkie.download.AudioQuality
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.MediaStream
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.settings.AudioChoice
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.ui.fakeSettings
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FormatTextsTest {
    private val settings = fakeSettings()
    private val picture =
        MediaStream(
            "136",
            "mp4",
            videoCodec = "avc1",
            width = 720,
            height = 1280,
            size = 80_000_000,
        )

    /** The best sound on YouTube. */
    private val opus = MediaStream("251", "webm", audioCodec = "opus", size = 3_400_000)

    /** @param suggestion what yt-dlp is going to take, nothing if nobody has asked it */
    private fun assertVideo(english: String, german: String, vararg suggestion: MediaStream) =
        assertSays(english, german) {
            videoFormatText(settings, MediaInfo(streams = suggestion.asList()))
        }

    private fun assertAudio(english: String, german: String, vararg suggestion: MediaStream) =
        assertSays(english, german) {
            audioFormatText(settings, MediaInfo(streams = suggestion.asList()))
        }

    @Test
    fun `without a wish it is the best there is`() {
        assertVideo("Best quality", "Beste Qualität")
        assertAudio("Best quality", "Beste Qualität")
    }

    @Test
    fun `the limit for videos and what plays everywhere are one sentence`() {
        settings[Formats.MaxResolution] = Resolution.P720
        assertVideo("Up to 720p", "Bis 720p")

        settings[Formats.Video] = VideoFormat.Compatible
        assertVideo("Up to 720p, plays everywhere", "Bis 720p, läuft überall")

        settings[Formats.MaxResolution] = Resolution.Lowest
        assertVideo("Lowest resolution, plays everywhere", "Niedrigste Auflösung, läuft überall")

        settings[Formats.MaxResolution] = Resolution.Highest
        assertVideo("Plays everywhere", "Läuft überall")
    }

    @Test
    fun `the quality of songs is a limit unless they are converted`() {
        settings[Formats.Quality] = AudioQuality.Kbps128
        assertAudio("Up to 128 kbps", "Bis 128 kbit/s")

        settings[Formats.Audio] = AudioChoice.Opus
        assertAudio("Opus, up to 128 kbps", "Opus, bis 128 kbit/s")

        settings[Formats.Audio] = AudioChoice.ToMp3
        assertAudio("MP3, 128 kbps", "MP3, 128 kbit/s")

        settings[Formats.Quality] = AudioQuality.Highest
        assertAudio("MP3", "MP3")
    }

    @Test
    fun `an own sorting decides about everything but the conversion`() {
        settings[Formats.HasOwnSorting] = true
        settings[Formats.Sorting] = "+size"
        settings[Formats.MaxResolution] = Resolution.P720
        settings[Formats.Quality] = AudioQuality.Kbps192
        assertVideo("Your own sorting", "Deine eigene Sortierung")
        assertAudio("Your own sorting", "Deine eigene Sortierung")

        settings[Formats.Audio] = AudioChoice.ToMp3
        assertAudio("MP3, 192 kbps", "MP3, 192 kbit/s")
    }

    @Test
    fun `an own sorting that is empty does nothing`() {
        settings[Formats.HasOwnSorting] = true
        settings[Formats.MaxResolution] = Resolution.P720

        assertVideo("Up to 720p", "Bis 720p")
        assertAudio("Best quality", "Beste Qualität")
    }

    @Test
    fun `what yt-dlp takes says more than the settings`() {
        settings[Formats.MaxResolution] = Resolution.P1080

        assertVideo("720p, about 83 MB", "720p, etwa 83 MB", picture, opus)
        assertVideo("720p", "720p", picture.copy(size = null), opus)
        // Some websites know nothing but the kind of file.
        assertVideo("MP4", "MP4", MediaStream("0", "mp4", videoCodec = "", audioCodec = ""))
    }

    @Test
    fun `a song is named after the file that it becomes`() {
        assertAudio("Opus, about 3.4 MB", "Opus, etwa 3,4 MB", opus)
        assertAudio("M4A", "M4A", MediaStream("140", "m4a", audioCodec = "mp4a.40.2"))
        assertAudio("M4A", "M4A", MediaStream("hls", "mp4", audioCodec = "mp4a.40.2"))
        assertAudio("MP3", "MP3", MediaStream("0", "mp3", audioCodec = ""))
    }

    @Test
    fun `a song is smaller than the video that it is taken from`() {
        assertAudio("M4A", "M4A", picture.copy(audioCodec = "mp4a.40.2"))
    }

    @Test
    fun `a converted song is not the file of the website any more`() {
        settings[Formats.Audio] = AudioChoice.ToMp3

        assertAudio("MP3", "MP3", opus)
    }
}
