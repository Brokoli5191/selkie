package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.service.title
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

    private fun playlist(vararg entries: PlaylistEntry?) =
        PlaylistResult(
            title = "Mix",
            uploader = "Somebody",
            originalUrl = "https://odd.test/list",
            entries = entries.asList(),
        )

    @Test
    fun `downloads exactly the chosen formats`() {
        val task = info.toTask(DownloadPreferences(), FormatChoice(listOf(video, german, english)))

        assertEquals(
            listOf(video, german, english).toSelector(),
            task.media.preferences.formatId,
        )
        assertTrue(task.media.preferences.keepAllAudioTracks)
        assertEquals(MediaType.Video, task.media.preferences.type)
        assertEquals(listOf("137", "140-de", "140-en"), task.info.streams.map { it.formatId })
    }

    @Test
    fun `a part of a video has its own length and its share of the size`() {
        val long = info.copy(duration = 60.4)
        val formats = listOf(video.copy(fileSize = 3_000_000.0), german)

        val task =
            long.toTask(
                DownloadPreferences(),
                FormatChoice(formats, clips = listOf(VideoClip(19, 31))),
            )

        assertEquals(12, task.info.duration)
        assertEquals(listOf(600_000L, null), task.info.streams.map { it.size })
    }

    @Test
    fun `whoever keeps the suggestion gets what the settings make of it`() {
        // With a format that is picked by hand, yt-dlp would not convert the song.
        val song = info.copy(requestedFormats = listOf(german))
        val settings = DownloadPreferences(audioConversion = AudioConversion.Mp3)

        val task = song.toTask(settings, FormatChoice(song.suggestedFormats))

        assertEquals("", task.media.preferences.formatId)
        assertEquals(AudioConversion.Mp3, task.media.preferences.audioConversion)
        assertEquals(listOf("140-de"), task.info.streams.map { it.formatId })
    }

    @Test
    fun `a suggestion is only good for settings that choose the same`() {
        val video = DownloadPreferences()
        val song = DownloadPreferences(type = MediaType.Audio)

        val differences =
            listOf(
                song,
                video.copy(resolution = Resolution.P720),
                video.copy(videoFormat = VideoFormat.Compatible),
                video.copy(audioFormat = AudioFormat.M4a),
                video.copy(audioQuality = AudioQuality.Kbps128),
                video.copy(preferOriginalAudio = false),
                video.copy(customSorting = "+size"),
                video.copy(formatId = "137+140-de"),
            )
        assertEquals(emptyList<Any>(), differences.filter { it.choosesLike(video) })

        // These say what happens to the file and not which one it is.
        val same = video.copy(subtitles = SubtitlePreferences("de"), title = "Otters")
        assertTrue(same.choosesLike(video))
        assertTrue(song.copy(resolution = Resolution.P720).choosesLike(song))
    }

    @Test
    fun `sound alone is saved as a song`() {
        val task = info.toTask(DownloadPreferences(), FormatChoice(listOf(german)))

        assertEquals(MediaType.Audio, task.media.preferences.type)
        assertFalse(task.media.preferences.keepAllAudioTracks)
    }

    @Test
    fun `keeps what is known about a song that was looked up as a video`() {
        val song = info.copy(formats = listOf(german), formatId = "140-de", vcodec = "none")

        val task =
            song.toTask(
                link = "https://odd.test/short",
                preferences = DownloadPreferences(type = MediaType.Audio),
                lookedUpFor = DownloadPreferences(type = MediaType.Video),
                images = null,
            )

        assertEquals(listOf("140-de"), task.info.streams.map { it.formatId })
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
    fun `subtitles of the settings can be taken away for one video`() {
        val settings = DownloadPreferences(subtitles = SubtitlePreferences("fr"))

        val task = info.toTask(settings, FormatChoice(listOf(video)))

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
    fun `an entry gets its title from the playlist only if the playlist knows better`() {
        fun titleOf(entry: PlaylistEntry) =
            playlist(entry.copy(url = "https://odd.test/3.mp3"))
                .toTasks(listOf(1), DownloadPreferences())
                .single()
                .media
                .preferences
                .title

        assertEquals("Fog", titleOf(PlaylistEntry(type = "url_transparent", title = "Fog")))
        assertEquals("", titleOf(PlaylistEntry(type = "url_transparent")))
        assertEquals("", titleOf(PlaylistEntry(type = "url", title = "Fog")))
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
    fun `an entry of a playlist without a name goes by its address`() {
        val entry = PlaylistEntry(type = "url", url = "https://odd.test/1")
        val nameless = playlist(entry).copy(title = null)

        val task = nameless.toTasks(listOf(1), DownloadPreferences()).single()

        assertEquals("", task.info.title)
        assertEquals("odd.test/1", task.title)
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
    fun `the videos of a playlist have pages of their own, the parts of a post do not`() {
        val page = PlaylistEntry(type = "url", url = "https://odd.test/1")
        val part = PlaylistEntry(url = "https://cdn.test/1.mp4")

        assertFalse(playlist(page, page).isPost)
        assertFalse(playlist(page.copy(type = "url_transparent")).isPost)
        assertTrue(playlist(part, part).isPost)
        // Nobody knows what they have to do with each other there.
        assertFalse(playlist(part, part).copy(extractorKey = "Generic").isPost)
    }

    private fun parts(type: MediaType, count: Int) =
        (1..count).map { PostPart(type, page = "https://odd.test/7", it, it, siblings = count) }

    @Test
    fun `the link of a video leads to more than some of the pictures next to it`() {
        val pictures = parts(MediaType.Image, 3)
        fun linkWith(images: List<PostPart>?) =
            Task("https://odd.test/7", Task.Job.Media(DownloadPreferences(), images = images))
                .ownUrl

        for (images in listOf(null, emptyList(), pictures)) {
            assertEquals("https://odd.test/7", linkWith(images))
        }
        assertEquals("", linkWith(pictures.drop(1)))
    }

    @Test
    fun `nobody knows the size of the pictures next to a video`() {
        val video = MediaInfo(streams = listOf(MediaStream(videoCodec = "h264", size = 7_000)))

        assertEquals(7_000L, video.size)
        val pictures = parts(MediaType.Image, 1)
        assertNull(video.withImages(pictures).size)
        assertEquals(listOf(MediaType.Video, MediaType.Image), video.withImages(pictures).parts)
        assertEquals("There is nothing to add", video, video.withImages(emptyList()))
        val videos = MediaInfo(count = 2).withImages(pictures)
        assertEquals(2, videos.parts.count { it == MediaType.Video })
    }

    @Test
    fun `a video with pictures is on the page that has the pictures`() {
        val quoted = MediaInfo(id = "v1", webpageUrl = "https://odd.test/quoted")
        val pictures = parts(MediaType.Image, 2)

        val post = quoted.withImages(pictures)

        assertEquals("https://odd.test/7", post.webpageUrl)
        assertEquals("The video is still the same", "v1", post.id)
        assertEquals(quoted, quoted.withImages(emptyList()))
        // The pictures of an album can have a page each.
        val elsewhere = pictures.mapIndexed { i, part -> part.copy(page = "https://odd.test/$i") }
        assertEquals("https://odd.test/quoted", quoted.withImages(elsewhere).webpageUrl)
    }

    @Test
    fun `the link of a post leads to more than what somebody has chosen from it`() {
        val images = parts(MediaType.Image, 3)
        val sounds = parts(MediaType.Audio, 1)
        val post = Post("Odd", "7", "T", "", "https://odd.test/7", images + sounds)
        fun linkOf(chosen: List<PostPart>) =
            post.toTask("https://odd.test/short", DownloadPreferences(), chosen).ownUrl

        assertEquals("https://odd.test/short", linkOf(post.parts))
        // Whoever wants the images does not miss the music.
        assertEquals("https://odd.test/short", linkOf(images))
        assertEquals("", linkOf(images.take(2) + sounds))
    }

    @Test
    fun `a post is one task with the first picture that it has`() {
        val pictures =
            listOf(Thumbnail("http://cdn.test/small"), Thumbnail("http://cdn.test/large"))
        val post = playlist(PlaylistEntry(title = "A"), PlaylistEntry(thumbnails = pictures))

        val task = post.toTask("https://odd.test/shared", DownloadPreferences(), images = null)

        assertEquals("https://odd.test/shared", task.url)
        assertNull(task.media.item)
        assertEquals("Mix", task.info.title)
        assertEquals("https://cdn.test/large", task.info.thumbnailUrl)
    }

    @Test
    fun `a post knows from the start how many videos and pictures it has`() {
        val post = playlist(PlaylistEntry(title = "A"), null, PlaylistEntry(title = "B"))

        val task =
            post.toTask("https://odd.test/7", DownloadPreferences(), parts(MediaType.Image, 2))

        assertEquals(2, task.info.count)
        val types = task.info.parts.groupingBy { it }.eachCount()
        assertEquals(mapOf(MediaType.Video to 2, MediaType.Image to 2), types)
    }

    @Test
    fun `a video whose sound was looked up is still a video next to the pictures`() {
        val video = info.copy(formats = listOf(video, german), requestedFormats = listOf(german))

        val task =
            video.toTask(
                link = "https://odd.test/short",
                preferences = DownloadPreferences(type = MediaType.Video),
                lookedUpFor = DownloadPreferences(type = MediaType.Audio),
                images = parts(MediaType.Image, 1),
            )

        assertEquals(listOf(MediaType.Video, MediaType.Image), task.info.parts)
        assertEquals(listOf(MediaType.Video), video.toParts().map { it.type })
    }

    @Test
    fun `counts videos without what yt-dlp cannot show, but still finds them`() {
        val post = playlist(PlaylistEntry(title = "A"), null, PlaylistEntry(title = "B"))

        val parts = post.toParts()

        assertEquals(listOf(1, 2), parts.map { it.position })
        assertEquals(listOf(2, 2), parts.map { it.siblings })
        val tasks = post.toTasks(parts.map { it.number }, DownloadPreferences())
        assertEquals(listOf("A", "B"), tasks.map { it.info.title })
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
