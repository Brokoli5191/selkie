package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.Staging
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What yt-dlp makes of the arguments is checked in [RealYtDlpTest]. */
class YtDlpArgumentsTest {
    private val arguments = YtDlpArguments("/etc/cert.pem") { true }
    private val staging = Staging(File("/tasks/1"))
    private val url = "https://example.com/watch"

    private fun download(
        preferences: DownloadPreferences = DownloadPreferences(),
        item: PlaylistItem? = null,
        connection: ConnectionSettings = ConnectionSettings(),
        known: File? = null,
        extractor: String? = null,
        postNumber: String? = null,
        allowsGaps: Boolean = false,
        isLive: Boolean = false,
        onlyLive: Boolean = false,
        without: Set<OptionalStep> = emptySet(),
        url: String = this.url,
    ) =
        arguments.download(
            url,
            item,
            preferences,
            connection,
            staging,
            known,
            extractor,
            postNumber,
            allowsGaps,
            isLive,
            onlyLive,
            without,
        )

    private fun lookUp(
        preferences: DownloadPreferences = DownloadPreferences(),
        connection: ConnectionSettings = ConnectionSettings(),
        wholePlaylist: Boolean = false,
        url: String = this.url,
    ) = arguments.lookUp(url, preferences, connection, wholePlaylist)

    private fun commandConfig(
        template: String = "",
        connection: ConnectionSettings = ConnectionSettings(),
        urls: List<String> = listOf(url),
    ) =
        arguments.commandConfig(
            urls,
            template,
            connection,
            folder = null,
            restrictFilenames = false,
        )

    /** What stands behind each occurrence of [option]. */
    private fun List<String>.valuesOf(option: String): List<String> =
        zipWithNext().filter { it.first == option }.map { it.second }

    private fun List<String>.valueOf(option: String): String? = valuesOf(option).singleOrNull()

    // Looking up

    @Test
    fun `a lookup gives up after 15 seconds of silence`() =
        // LookupRetries tries it again. "--retries" would only count for the files themselves.
        assertEquals("15", lookUp().valueOf("--socket-timeout"))

    @Test
    fun `a lookup asks for the playlist only if that is wanted`() {
        assertTrue("--yes-playlist" in lookUp(wholePlaylist = true))
        assertTrue("--no-playlist" in lookUp(wholePlaylist = false))
        assertFalse("--yes-playlist" in lookUp(wholePlaylist = false))
    }

    @Test
    fun `a lookup suggests the formats that the download would take`() {
        val video = DownloadPreferences(resolution = Resolution.P720)
        val audio = video.copy(type = MediaType.Audio, audioFormat = AudioFormat.Opus)

        for (preferences in listOf(video, audio)) {
            val lookUp = lookUp(preferences)
            val download = download(preferences)
            assertEquals(download.valueOf("--format-sort"), lookUp.valueOf("--format-sort"))
            assertEquals("--extract-audio" in download, "--extract-audio" in lookUp)
        }
    }

    @Test
    fun `a link is never taken for an option`() {
        val command =
            arguments.lookUp("--exec=x", DownloadPreferences(), ConnectionSettings(), false)

        assertEquals(listOf("--", "--exec=x"), command.takeLast(2))
        assertEquals(listOf("--", url), download().takeLast(2))
    }

    // The connection

    @Test
    fun `the connection settings reach lookups and downloads`() {
        val connection =
            ConnectionSettings(
                cookies = File("/private/cookies.txt"),
                userAgent = "Mozilla/5.0 (X11; rv:1)",
                proxy = "socks5://127.0.0.1:9050",
                forceIpv4 = true,
                verbose = true,
            )

        for (command in
            listOf(lookUp(connection = connection), download(connection = connection))) {
            assertEquals("/private/cookies.txt", command.valueOf("--cookies"))
            assertEquals("User-Agent:Mozilla/5.0 (X11; rv:1)", command.valueOf("--add-headers"))
            assertEquals("socks5://127.0.0.1:9050", command.valueOf("--proxy"))
            assertTrue("--force-ipv4" in command)
            assertTrue("--verbose" in command)
        }
    }

    // It is the one of a phone, and yt-dlp cannot read the playlists that YouTube has for phones.
    // From Bilibili it would only get one poor format.
    @Test
    fun `YouTube and Bilibili do not get the user agent`() {
        val connection = ConnectionSettings(userAgent = "Mozilla/5.0 (Linux; Android 15; wv)")
        val youTube = listOf("https://www.youtube.com/playlist?list=PL1", "https://youtu.be/x1")
        val video = "bilibili.com/video/BV1xx411c7mD"
        val bilibili = listOf("https://www.$video/", "https://m.$video", "https://b23.tv/x1")
        for (url in youTube + bilibili) {
            assertFalse(url, "--add-headers" in lookUp(connection = connection, url = url))
            assertFalse(url, "--add-headers" in download(connection = connection, url = url))
            assertFalse(url, "'--add-headers'" in commandConfig("", connection, listOf(url)))
            // The rest of the links may need it.
            assertTrue("'--add-headers'" in commandConfig("", connection, listOf(url, this.url)))
        }
        assertTrue("'--add-headers'" in commandConfig("ytsearch:x", connection, emptyList()))
    }

    @Test
    fun `nothing is said about the connection if nothing is set`() {
        val options =
            listOf("--cookies", "--add-headers", "--proxy", "--force-ipv4", "--verbose") +
                listOf("--downloader", "--limit-rate", "--download-archive") +
                "--concurrent-fragments"

        assertEquals(emptyList<String>(), download().filter { it in options })
        assertEquals(emptyList<String>(), lookUp().filter { it in options })
    }

    @Test
    fun `speed limit and archive are passed on`() {
        val command =
            download(connection = ConnectionSettings(maxRate = 500, archive = File("/a.txt")))

        assertEquals("500000", command.valueOf("--limit-rate"))
        assertEquals("/a.txt", command.valueOf("--download-archive"))
    }

    @Test
    fun `the archive is left out for whoever wants the same once more`() {
        val connection = ConnectionSettings(archive = File("/a.txt"))

        val again = download(DownloadPreferences(again = true), connection = connection)

        assertFalse("--download-archive" in again)
    }

    // Otherwise the whole video would count as downloaded, and so would all other parts of it.
    @Test
    fun `the archive knows nothing of parts`() {
        val connection = ConnectionSettings(archive = File("/a.txt"))
        val part = DownloadPreferences(clips = listOf(VideoClip(5, 10)))
        assertFalse("--download-archive" in download(part, connection = connection))

        // There, the whole video is saved as well.
        val chapters = DownloadPreferences(splitByChapter = true)
        assertTrue("--download-archive" in download(chapters, connection = connection))
        // And this one has an ID of its own.
        val clip = "https://www.youtube.com/clip/UgkxZ1"
        assertTrue("--download-archive" in download(connection = connection, url = clip))
    }

    // An archive must not hide a video from somebody who only wants to look at it.
    @Test
    fun `a lookup ignores the archive`() {
        val connection = ConnectionSettings(archive = File("/a.txt"))

        assertFalse("--download-archive" in lookUp(connection = connection))
    }

    // Without an end of the attempts, a video would be over where the connection has broken.
    @Test
    fun `yt-dlp gives up if a part of a video is missing`() {
        val command = download(connection = ConnectionSettings(concurrentFragments = 8))

        assertTrue("--abort-on-unavailable-fragments" in command)
        assertEquals(
            setOf("http:linear=1:5", "fragment:linear=1:5"),
            command.valuesOf("--retry-sleep").toSet(),
        )
        assertEquals("8", command.valueOf("--concurrent-fragments"))
    }

    @Test
    fun `yt-dlp does not wait long for a part that the website does not have`() {
        val command = download(allowsGaps = true)

        assertFalse("--abort-on-unavailable-fragments" in command)
        assertEquals("5", command.valueOf("--fragment-retries"))
        assertFalse("--fragment-retries" in download())
    }

    @Test
    fun `ffmpeg does not wait for ever either`() {
        fun limit(command: List<String>) =
            command.valuesOf("--downloader-args").single { it.startsWith("ffmpeg_i:") }

        assertEquals("ffmpeg_i:-rw_timeout 60000000", limit(download()))
        // It goes on without us.
        assertEquals("ffmpeg_i:-rw_timeout 15000000", limit(download(isLive = true)))
    }

    @Test
    fun `a live stream can end at any time`() {
        val live = download(isLive = true)

        // Nobody may have seen yet that it is one.
        for (command in listOf(live, download())) {
            assertEquals("ffmpeg_o:-flush_packets 1", command.valuesOf("--downloader-args").last())
        }
        assertEquals(
            "ffmpeg_o:-flush_packets 1 -max_interleave_delta 1000000",
            download(DownloadPreferences(MediaType.Audio)).valuesOf("--downloader-args").last(),
        )
        assertFalse("--match-filters" in live)
        assertEquals("is_live", download(onlyLive = true).valueOf("--match-filters"))
        assertEquals(
            "display_id=7 & is_live",
            download(postNumber = "7", onlyLive = true).valueOf("--match-filters"),
        )
    }

    @Test
    fun `aria2c trusts the given authorities and leaves fragments to yt-dlp`() {
        val connection = ConnectionSettings(concurrentFragments = 8)

        val without = download(connection = connection)
        val with = download(connection = connection.copy(useAria2c = true))

        assertFalse("--downloader" in without)
        assertEquals("libaria2c.so", with.valueOf("--downloader"))
        assertTrue("aria2c:--ca-certificate=/etc/cert.pem" in with.valuesOf("--downloader-args"))
        for (command in listOf(without, with)) {
            assertEquals("8", command.valueOf("--concurrent-fragments"))
        }
    }

    // Formats

    @Test
    fun `a typed order replaces the one that Selkie builds`() {
        val command = download(DownloadPreferences(customSorting = "+size"))

        assertEquals("+size", command.valueOf("--format-sort"))
    }

    @Test
    fun `picked formats are taken without sorting`() {
        val command = download(DownloadPreferences(formatId = "137+140", customSorting = "+size"))

        assertEquals("137+140", command.valueOf("--format"))
        assertFalse("--format-sort" in command)
        assertFalse("--audio-multistreams" in command)
    }

    // The user looked at the list and chose Opus.
    @Test
    fun `a picked format is not converted`() {
        val command =
            download(
                DownloadPreferences(
                    type = MediaType.Audio,
                    formatId = "251",
                    audioConversion = AudioConversion.Mp3,
                ),
            )

        assertFalse("--audio-format" in command)
    }

    @Test
    fun `music is converted in the wanted quality`() {
        val command =
            download(
                DownloadPreferences(
                    type = MediaType.Audio,
                    audioConversion = AudioConversion.Mp3,
                    audioQuality = AudioQuality.Kbps128,
                ),
            )

        assertEquals("mp3", command.valueOf("--audio-format"))
        assertEquals("128K", command.valueOf("--audio-quality"))
    }

    // Without what has failed

    private val withoutCover = setOf(OptionalStep.ConvertCover, OptionalStep.EmbedCover)

    @Test
    fun `a song keeps its tags and its picture as a file if the cover has failed`() {
        val song =
            DownloadPreferences(type = MediaType.Audio, cropArtwork = true, saveThumbnail = true)

        val asItIs = download(song, without = setOf(OptionalStep.ConvertCover))
        val none = download(song, without = withoutCover)

        assertTrue("--embed-thumbnail" in asItIs)
        assertFalse("--embed-thumbnail" in none)
        for (command in listOf(asItIs, none)) {
            assertFalse("--convert-thumbnails" in command)
            assertFalse("Only a conversion can crop", command.any { "crop=" in it })
            assertTrue("--embed-metadata" in command)
            assertTrue("--write-thumbnail" in command)
        }
    }

    @Test
    fun `a video gets no cover if that has failed`() {
        val video = DownloadPreferences(embedThumbnail = true, saveThumbnail = true)

        val command = download(video, without = withoutCover)

        assertTrue("--embed-thumbnail" in download(video))
        assertFalse("--embed-thumbnail" in command)
        assertFalse("--convert-thumbnails" in command)
        assertTrue("--write-thumbnail" in command)
    }

    @Test
    fun `subtitles stay as they are if something with them has failed`() {
        val subtitles = SubtitlePreferences("en", embed = true, conversion = SubtitleConversion.Srt)
        val video = DownloadPreferences(subtitles = subtitles)

        val asTheyAre = download(video, without = setOf(OptionalStep.ConvertSubtitles))
        val nextToIt = download(video, without = setOf(OptionalStep.EmbedSubtitles))

        assertFalse("--convert-subs" in asTheyAre)
        assertTrue("--embed-subs" in asTheyAre)
        assertTrue("--convert-subs" in nextToIt)
        assertFalse("--embed-subs" in nextToIt)
        assertFalse("They have to stay", "no-keep-subs" in nextToIt)
        assertTrue("--write-subs" in nextToIt)
    }

    @Test
    fun `sound that does not fit on an iPod goes into an ordinary MP4`() {
        val song = DownloadPreferences(type = MediaType.Audio)
        val asMp4 = "-f mp4"

        val command = download(song, without = setOf(OptionalStep.WriteForIpod))

        assertFalse("Nobody knows it before", download(song).any { asMp4 in it })
        assertTrue("Metadata+ffmpeg_o:$asMp4" in command.valuesOf("--postprocessor-args"))
        val forFfmpeg = command.valuesOf("--downloader-args").single { it.startsWith("ffmpeg_o:") }
        assertTrue("A clip needs it as well", asMp4 in forFfmpeg)
    }

    // Ten songs of their own would become ten albums.
    @Test
    fun `no album is made up for a song of its own`() {
        val command = download(DownloadPreferences(type = MediaType.Audio))

        assertFalse(command.any { "meta_album" in it })
    }

    @Test
    fun `the songs of a playlist that become an album have one album artist`() {
        val command =
            download(
                DownloadPreferences(type = MediaType.Audio),
                PlaylistItem("Mix", 1, isPicked = false),
            )

        val parsed = command.valuesOf("--parse-metadata")
        assertTrue("%(album,playlist|)s:%(meta_album)s" in parsed)
        assertTrue("%(album&|Various Artists)s:%(meta_album_artist)s" in parsed)
    }

    // Folders and names

    @Test
    fun `everything stays in the folders of the task`() {
        val command = download()

        assertEquals(
            setOf(
                "home:${staging.media.path}",
                "temp:${staging.parts.path}",
                "thumbnail:${staging.images.path}",
            ),
            command.valuesOf("--paths").toSet(),
        )
    }

    @Test
    fun `a playlist without a title gets no folder`() {
        val preferences = DownloadPreferences(folderPerPlaylist = true)

        assertEquals(
            OutputTemplate.TITLE_AND_ID,
            download(preferences, PlaylistItem("", 1, isPicked = false)).valueOf("--output"),
        )
        assertEquals(OutputTemplate.TITLE_AND_ID, download(preferences).valueOf("--output"))
    }

    @Test
    fun `the folder of the website contains the one of the playlist`() {
        val preferences = DownloadPreferences(folderPerPlaylist = true, folderPerWebsite = true)

        val command = download(preferences, PlaylistItem("Mix", 1, isPicked = false))

        assertEquals(
            "%(extractor_key)s/%(playlist).200B/${OutputTemplate.TITLE_AND_ID}",
            command.valueOf("--output"),
        )
    }

    @Test
    fun `restricted names are asked for only if the user wants them`() {
        assertTrue(
            "--restrict-filenames" in download(DownloadPreferences(restrictFilenames = true)),
        )
        assertFalse("--restrict-filenames" in download())
    }

    // Parts and playlists

    @Test
    fun `clips get a range each and no chapters`() {
        val command =
            download(DownloadPreferences(clips = listOf(VideoClip(0, 5), VideoClip(60, 90))))

        assertEquals(listOf("*0-5", "*60-90"), command.valuesOf("--download-sections"))
        assertFalse("--embed-chapters" in command)
    }

    @Test
    fun `a clip that was made on YouTube gets no chapters either`() {
        for (type in listOf(MediaType.Video, MediaType.Audio)) {
            val preferences = DownloadPreferences(type = type)
            val clip = download(preferences, url = "https://www.youtube.com/clip/UgkxZ1")
            val video = download(preferences, url = "https://www.youtube.com/watch?v=x1")

            assertTrue("$type", "--no-embed-chapters" in clip)
            assertFalse("$type", "--no-embed-chapters" in video)
        }
    }

    @Test
    fun `only the wanted item of a playlist is downloaded`() {
        val picked = download(item = PlaylistItem("Mix", 7, isPicked = true))
        val own = download(item = PlaylistItem("Mix", 7, isPicked = false))

        assertEquals("7", picked.valueOf("--playlist-items"))
        assertFalse("--no-playlist" in picked)
        assertFalse("--playlist-items" in own)
        assertTrue("--no-playlist" in own)
    }

    @Test
    fun `an earlier answer is used instead of the link`() {
        val command = download(known = File("/cache/answer.json"))

        assertEquals("/cache/answer.json", command.valueOf("--load-info-json"))
        assertFalse(url in command)
    }

    // Extras

    @Test
    fun `only the wanted extractor works on a link`() {
        assertEquals("odd,end", download(extractor = "odd").valueOf("--use-extractors"))
        assertFalse("--use-extractors" in download())
        assertEquals("display_id=20", download(postNumber = "20").valueOf("--match-filters"))
        assertFalse("--match-filters" in download())
    }

    @Test
    fun `a post is asked for where it is and not at a mirror`() {
        val mirror = "http://fxtwitter.com/mira/status/20?s=46"

        assertEquals("https://x.com/mira/status/20?s=46", lookUp(url = mirror).last())
        assertEquals("https://x.com/mira/status/20?s=46", download(url = mirror).last())
        assertEquals(url, lookUp().last())
    }

    @Test
    fun `a mix without its video is looked up next to it and as a playlist`() {
        val mix = "https://www.youtube.com/playlist?list=RDdQw4w9WgXcQ"

        for (command in listOf(lookUp(url = mix), download(url = mix))) {
            assertEquals(
                "https://www.youtube.com/watch?list=RDdQw4w9WgXcQ&v=dQw4w9WgXcQ",
                command.last(),
            )
            assertTrue("--yes-playlist" in command)
            assertFalse("--no-playlist" in command)
            // Nobody has chosen yet, so this only finds out what there is.
            assertTrue("--flat-playlist" in command)
        }
    }

    // yt-dlp sends the link of a video on BiliBili along in a header, and that failed.
    @Test
    fun `a link has nothing outside of ASCII in it`() {
        val link = "https://www.bilibili.com/video/BV1J8hQzkE6k?t=汉字"
        val expected = "https://www.bilibili.com/video/BV1J8hQzkE6k?t=%E6%B1%89%E5%AD%97"

        assertEquals(expected, lookUp(url = link).last())
        assertEquals(expected, download(url = link).last())
        val command = arguments.command(listOf(link), File("/t/config.txt"), File("/t/results.txt"))
        assertEquals(expected, command.last())
    }

    @Test
    fun `SponsorBlock is only asked if there is something to cut out`() {
        val command = download(DownloadPreferences(sponsorBlock = "sponsor,intro"))

        assertEquals("sponsor,intro", command.valueOf("--sponsorblock-remove"))
        assertFalse("--sponsorblock-remove" in download())
    }

    @Test
    fun `subtitles are chosen by language and kind`() {
        val subtitles = SubtitlePreferences(languages = "en.*,de", automatic = true)

        val command = download(DownloadPreferences(subtitles = subtitles))

        assertEquals("en.*,de", command.valueOf("--sub-langs"))
        assertTrue(command.containsAll(listOf("--write-subs", "--write-auto-subs")))
        assertEquals("youtube:skip=translated_subs", command.valueOf("--extractor-args"))
    }

    // yt-dlp writes it down before it begins with the video, and a stream can go on for hours.
    @Test
    fun `the chat of a stream does not get in the way of the stream`() {
        fun chosen(languages: String) =
            DownloadPreferences(subtitles = SubtitlePreferences(languages = languages))

        assertFalse("--write-subs" in download(chosen("live_chat"), isLive = true))
        val chat = download(chosen("live_chat"))
        assertEquals("live_chat", chat.valueOf("--sub-langs"))
        assertFalse("--compat-options" in chat)
        for (languages in listOf("", "all", "en.*")) {
            assertEquals("no-live-chat", download(chosen(languages)).valueOf("--compat-options"))
        }
    }

    @Test
    fun `translated subtitles are not skipped if the user wants them`() {
        val preferences =
            DownloadPreferences(
                subtitles = SubtitlePreferences(automatic = true, translated = true),
            )

        assertFalse("--extractor-args" in download(preferences))
        assertFalse("--extractor-args" in lookUp(preferences))
    }

    @Test
    fun `music gets its subtitles as files because it cannot hold them`() {
        val preferences =
            DownloadPreferences(
                type = MediaType.Audio,
                subtitles = SubtitlePreferences(embed = true),
            )

        val command = download(preferences)

        assertTrue("--write-subs" in command)
        assertFalse("--embed-subs" in command)
    }

    // Commands

    @Test
    fun `a command gets all links, and none is taken for an option`() {
        val urls = listOf("https://a.example", "--exec=x")

        val command = arguments.command(urls, File("/t/config.txt"), File("/t/results.txt"))

        assertEquals("/t/config.txt", command.valueOf("--config-locations"))
        assertEquals(listOf("--") + urls, command.takeLast(3))
    }

    @Test
    fun `a command without any settings only gets the template`() {
        val config = commandConfig("--foo")

        assertEquals("--foo", config.trim().lines().last())
        assertFalse("--paths" in config)
        assertFalse("--restrict-filenames" in config)
        assertFalse("--download-archive" in config)
        assertFalse("--limit-rate" in config)
        assertFalse("--concurrent-fragments" in config)
    }

    @Test
    fun `a command is as fast as the settings allow unless it says something else`() {
        val connection = ConnectionSettings(concurrentFragments = 8, maxRate = 500)

        val config = commandConfig("--limit-rate 1M", connection)

        val (defaults, template) = config.trim().lines()
        assertTrue(defaults, "'--retry-sleep' 'http:linear=1:5'" in defaults)
        assertTrue(defaults, "'--concurrent-fragments' '8'" in defaults)
        assertTrue(defaults, "'--limit-rate' '500000'" in defaults)
        assertEquals("What comes last counts", "--limit-rate 1M", template)
    }

    @Test
    fun `whoever saves at home finds it in the folder for commands`() {
        val paths =
            mapOf(
                """-o "~/MyVideos/%(title)s.%(ext)s"""" to """-o "MyVideos/%(title)s.%(ext)s"""",
                "-P ~/MyVideos -x" to "-P MyVideos -x",
                """-P 'home:~/a b' --paths="temp:~//c"""" to """-P 'home:a b' --paths="temp:c"""",
                "--download-archive=~/done.txt" to "--download-archive=done.txt",
                """--exec "cp {} ~/Music"""" to """--exec "cp {} Music"""",
                "-P ~/" to "-P .",
                """-P "~/" -x""" to """-P "." -x""",
            )
        for ((written, meant) in paths) {
            assertEquals(meant, commandConfig(written).trim().lines().last())
        }
        val others =
            listOf(
                """--match-filters "title~='(?i)a~/b'"""",
                "-S res~720,abr:~128",
                """--replace-in-metadata title "~" "-"""",
                "https://example.com/~me/video.mp4",
            )
        for (other in others) assertEquals(other, commandConfig(other).trim().lines().last())
    }

    @Test
    fun `a command uses aria2c as well`() {
        val connection = ConnectionSettings(useAria2c = true, concurrentFragments = 8)

        val config = commandConfig("-x", connection)

        assertTrue(config, "'--downloader' 'libaria2c.so'" in config)
        assertTrue(config, "'--concurrent-fragments' '8'" in config)
    }
}
