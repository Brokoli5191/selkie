package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.Staging
import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewTasksTest {
    private val video = Format("137", ext = "mp4", vcodec = "avc1", acodec = "none")
    private val german = Format("140-de", ext = "m4a", vcodec = "none", acodec = "mp4a")
    private val english = Format("140-en", ext = "m4a", vcodec = "none", acodec = "mp4a")
    private val info =
        VideoInfo(
            id = "x1",
            title = "T",
            originalUrl = "https://odd.test/short",
            webpageUrl = "https://odd.test/x1",
        )

    private val Task.media: Task.Job.Media
        get() = job as Task.Job.Media

    private fun playlist(vararg entries: PlaylistEntry) =
        PlaylistResult(
            title = "Mix",
            uploader = "Somebody",
            originalUrl = "https://odd.test/list",
            entries = entries.asList(),
        )

    @Test
    fun `downloads exactly the chosen formats`() {
        val task = info.toTask(DownloadPreferences(), FormatChoice(listOf(video, german, english)))

        assertEquals("137+140-de+140-en", task.media.preferences.formatId)
        assertTrue(task.media.preferences.keepAllAudioTracks)
        assertEquals(MediaType.Video, task.media.preferences.type)
        assertEquals(listOf("137", "140-de", "140-en"), task.info.streams.map { it.formatId })
    }

    @Test
    fun `sound alone is saved as a song`() {
        val task = info.toTask(DownloadPreferences(), FormatChoice(listOf(german)))

        assertEquals(MediaType.Audio, task.media.preferences.type)
        assertFalse(task.media.preferences.keepAllAudioTracks)
    }

    @Test
    fun `uses the link that was looked up`() {
        val task = info.toTask(DownloadPreferences(), FormatChoice(listOf(video)))

        // The answer of the lookup is found under this link only.
        assertEquals("https://odd.test/short", task.url)
    }

    @Test
    fun `chosen subtitles replace the languages of the settings but nothing else`() {
        val settings =
            DownloadPreferences(
                subtitles = SubtitlePreferences("fr", embed = true, translated = true),
            )
        val choice =
            FormatChoice(listOf(video), subtitles = listOf("de"), automaticSubtitles = listOf("en"))

        val subtitles = info.toTask(settings, choice).media.preferences.subtitles

        assertEquals(
            SubtitlePreferences("de,en", automatic = true, embed = true, translated = true),
            subtitles,
        )
    }

    @Test
    fun `no subtitles are downloaded if nobody wants them`() {
        val task = info.toTask(DownloadPreferences(), FormatChoice(listOf(video)))

        assertNull(task.media.preferences.subtitles)
    }

    @Test
    fun `makes a task for every chosen entry and for no other`() {
        val entries =
            Array(5) { PlaylistEntry(type = "url", url = "https://odd.test/$it", title = "T$it") }

        val tasks = playlist(*entries).toTasks(listOf(2, 5, 6), DownloadPreferences())

        assertEquals(listOf("https://odd.test/1", "https://odd.test/4"), tasks.map(Task::url))
        assertEquals(
            listOf(PlaylistItem("Mix", 2, isPicked = false), PlaylistItem("Mix", 5, false)),
            tasks.map { it.media.item },
        )
    }

    @Test
    fun `an entry without a title is named after its place`() {
        val entry = PlaylistEntry(type = "url", url = "https://odd.test/1", duration = null)

        val info = playlist(entry).toTasks(listOf(1), DownloadPreferences()).single().info

        assertEquals("Mix – 1", info.title)
        assertEquals("Somebody", info.uploader)
        assertNull(info.duration)
    }

    @Test
    fun `an entry with only an ID is picked from the playlist`() {
        val entry = PlaylistEntry(type = "url", ieKey = "Youtube", url = "dQw4w9WgXcQ")

        val task = playlist(entry).toTasks(listOf(1), DownloadPreferences()).single()

        assertEquals("https://odd.test/list", task.url)
        assertEquals(PlaylistItem("Mix", 1, isPicked = true), task.media.item)
    }

    @Test
    fun `yt-dlp does not skip an entry that is picked from the playlist`() {
        val entry = PlaylistEntry(type = "url", ieKey = "Youtube", url = "dQw4w9WgXcQ")
        val task = playlist(entry).toTasks(listOf(1), DownloadPreferences()).single()

        val command =
            YtDlpArguments("") { false }
                .download(
                    task.url,
                    task.media.item,
                    task.media.preferences,
                    ConnectionSettings(),
                    Staging(File("staging")),
                )

        // With this option yt-dlp only lists links inside a playlist, it does not follow them. In a
        // real run it says "Downloading item 1 of 1" and ends without a file.
        assertFalse("--flat-playlist" in command)
    }

    @Test
    fun `the videos of a post are not downloaded from links that expire`() {
        // A real answer for a page with two videos, shortened. The lookup has already gone through
        // the entries, so their "url" is the file and not a page. It works only with the headers
        // and for a short time, and the name of the video is lost.
        val post = Json {
            ignoreUnknownKeys = true
        }
            .decodeFromString<PlaylistResult>(
                """{"id": "two", "title": "Post with two videos", "_type": "playlist",
                    "webpage_url": "https://odd.test/two", "original_url": "https://odd.test/two",
                    "entries": [{"id": "two-1", "title": "Post with two videos (1)",
                    "webpage_url": "https://odd.test/two", "extractor_key": "HTML5MediaEmbed",
                    "url": "https://cdn.test/v.mp4?expires=1", "ext": "mp4", "format_id": "0"}]}""",
            )

        val task = post.toTasks(listOf(1), DownloadPreferences()).single()

        assertEquals("https://odd.test/two", task.url)
        assertEquals(true, task.media.item?.isPicked)
    }
}
