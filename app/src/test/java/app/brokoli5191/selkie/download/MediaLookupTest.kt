package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.errors.ErrorCategory
import java.io.File
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The answers have the form of real ones from yt-dlp 2026.12.12, but not all of their fields. */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaLookupTest {
    @get:Rule val temporary = TemporaryFolder()

    private val url = "https://odd.test/x1"
    private val preferences = DownloadPreferences()
    private val connections = FakeConnections()
    private var passed = Duration.ZERO
    private var attempts = 0

    private fun lookup(folder: File = File(temporary.root, "lookups"), ytDlp: FakeYtDlp) =
        MediaLookup(
            ytDlp,
            YtDlpArguments("") { false },
            connections,
            LookupRetries({ true }),
            folder,
            Dispatchers.Unconfined,
        ) {
            System.currentTimeMillis() + passed.inWholeMilliseconds
        }

    private fun answering(answer: String) =
        lookup(ytDlp = FakeYtDlp { _, _ -> ProcessOutput(0, answer) })

    private suspend fun media(fields: String) =
        answering("""{"id": "x1", "title": "T", "_type": "video", $fields}""")
            .lookUp(url, preferences) as MediaLookup.Result.Media

    private suspend fun playlist(entries: String) =
        answering("""{"id": "p", "title": "P", "_type": "playlist", "entries": [$entries]}""")
            .lookUp(url, preferences) as MediaLookup.Result.Playlist

    private fun MediaLookup.Result.error() = (this as MediaLookup.Result.Failed).error

    @Test
    fun `a video is remembered for its download`() = runTest {
        val answer = """{"id": "x1", "title": "T", "_type": "video", "is_live": true}"""
        val lookup = answering(answer)

        val result = lookup.lookUp(url, preferences) as MediaLookup.Result.Media

        assertEquals("T", result.info.title)
        assertEquals(answer, lookup.find(url, preferences, isSignedIn = false)?.readText())
        assertNull(lookup.find("https://odd.test/other", preferences, isSignedIn = false))
    }

    // The download reads it, and then yt-dlp adds the time to the title once more.
    @Test
    fun `a live stream is remembered without the time in its title`() = runTest {
        val seen = "Night walk 2026-12-28 08:56"
        val answer =
            """{"id": "x1", "title": "$seen", "fulltitle": "Night walk", "is_live": true, """ +
                """"fps": 29.970, "formats": [{"format_id": "0", "abr": null, """ +
                """"url": "https://odd.test/\ud83c\udf19.m3u8?a=\"1\""}]}"""
        val lookup = answering(answer)

        val result = lookup.lookUp(url, preferences) as MediaLookup.Result.Media

        assertEquals(seen, result.info.title)
        assertEquals(
            Json.parseToJsonElement(answer.replace(seen, "Night walk")),
            Json.parseToJsonElement(lookup.find(url, preferences, isSignedIn = false)!!.readText()),
        )
    }

    @Test
    fun `a video that is not live is remembered word for word`() = runTest {
        val answer = """{"id": "x1", "title": "T", "fulltitle": "Other", "is_live": false}"""
        val lookup = answering(answer)

        lookup.lookUp(url, preferences)

        assertEquals(answer, lookup.find(url, preferences, isSignedIn = false)?.readText())
    }

    // yt-dlp says so, but they have the times of the whole video.
    @Test
    fun `a clip that was made on YouTube has no chapters`() = runTest {
        val answer =
            """{"id": "x1", "title": "T", "chapters": [{"start_time": 0}, {"start_time": 90}]}"""
        suspend fun chapters(link: String) =
            (answering(answer).lookUp(link, preferences) as MediaLookup.Result.Media).info.chapters

        assertEquals(2, chapters("https://www.youtube.com/watch?v=x1")?.size)
        assertNull(chapters("https://www.youtube.com/clip/UgkxZ1"))
    }

    // The cookies are in the answer, and yt-dlp would send them again.
    @Test
    fun `an answer for somebody who was signed in is not used without cookies`() = runTest {
        connections.settings = ConnectionSettings(cookies = File("cookies.txt"))
        val lookup = answering("""{"id": "x1", "title": "T", "_type": "video"}""")

        lookup.lookUp(url, preferences)

        assertNull(lookup.find(url, preferences, isSignedIn = false))
        assertTrue(lookup.find(url, preferences, isSignedIn = true)!!.exists())
    }

    // yt-dlp leaves them out unless somebody wants them, so they are not in the earlier answer.
    @Test
    fun `whoever wants translated subtitles afterwards gets a new answer`() = runTest {
        val lookup = answering("""{"id": "x1", "title": "T", "_type": "video"}""")
        val translated = preferences.copy(subtitles = SubtitlePreferences(translated = true))

        lookup.lookUp(url, preferences)

        assertNull(lookup.find(url, translated, isSignedIn = false))
        lookup.lookUp(url, translated)
        assertTrue(lookup.find(url, translated, isSignedIn = false)!!.exists())
        assertTrue(lookup.find(url, preferences, isSignedIn = false)!!.exists())
    }

    // Signing out deletes the whole folder, and this one was still on its way.
    @Test
    fun `an answer that arrives after signing out is not kept`() = runTest {
        connections.settings = ConnectionSettings(cookies = File("cookies.txt"))
        val folder = File(temporary.root, "lookups")
        val answer = """{"id": "x1", "title": "T", "_type": "video"}"""
        val lookup =
            lookup(
                folder,
                FakeYtDlp { _, _ ->
                    folder.deleteRecursively()
                    ProcessOutput(0, answer)
                },
            )

        assertTrue(lookup.lookUp(url, preferences) is MediaLookup.Result.Media)

        assertFalse(folder.exists())
    }

    // Its links are dead, and it says who has looked at what, sometimes with their cookies.
    @Test
    fun `nothing stays of an old answer`() = runTest {
        val folder = File(temporary.root, "lookups")
        val lookup = answering("""{"id": "x1", "title": "T", "_type": "video"}""")
        val other = "https://odd.test/other"
        val ways =
            listOf<suspend () -> Unit>(
                { assertNull(lookup.find(url, preferences, isSignedIn = false)) },
                { lookup.lookUp(other, preferences) },
                { lookup.deleteOld() },
            )
        // The clock was wrong before it.
        for (time in listOf(31.minutes, (-1).minutes)) {
            for (way in ways) {
                passed = Duration.ZERO
                lookup.lookUp(url, preferences)
                val answer = lookup.find(url, preferences, isSignedIn = false)!!

                passed = time
                way()

                assertFalse(answer.exists())
                folder.deleteRecursively()
            }
        }
    }

    @Test
    fun `an answer that somebody can still use stays`() = runTest {
        val lookup = answering("""{"id": "x1", "title": "T", "_type": "video"}""")
        lookup.lookUp(url, preferences)

        passed = 29.minutes
        lookup.lookUp("https://odd.test/other", preferences)
        lookup.deleteOld()

        assertTrue(lookup.find(url, preferences, isSignedIn = false)!!.exists())
    }

    @Test
    fun `a playlist is not taken for a video`() = runTest {
        val lookup =
            answering(
                """{"id": "p", "title": "P", "_type": "playlist", "webpage_url": "$url", """ +
                    """"entries": [{"ie_key": "Odd", "id": "x1", "title": "One", "_type": "url", """ +
                    """"url": "https://odd.test/x1", "__x_forwarded_for_ip": null}]}""",
            )

        val result = lookup.lookUp(url, preferences) as MediaLookup.Result.Playlist

        assertEquals("One", result.playlist.entries?.single()?.title)
        assertNull(lookup.find(url, preferences, isSignedIn = false))
    }

    @Test
    fun `the videos of a channel are in one list and not in one for each tab`() = runTest {
        fun tab(name: String, vararg ids: String) =
            """{"id": "UC1", "title": "Mira - $name", "_type": "playlist", "entries": [""" +
                ids.joinToString {
                    """{"id": "$it", "title": "Video $it", "_type": "url", "ie_key": "Youtube", """ +
                        """"url": "https://www.youtube.com/watch?v=$it"}"""
                } +
                "]}"

        // What was live once can be in both tabs.
        val tabs = listOf(tab("Videos", "a", "b"), "null", tab("Live", "b"), tab("Shorts", "c"))
        val channel = playlist(tabs.joinToString()).playlist

        assertFalse(channel.isPost)
        assertEquals(listOf("a", "b", null, "c"), channel.entries?.map { it?.id })
        assertEquals(
            listOf("a", "c").map { "https://www.youtube.com/watch?v=$it" },
            channel.toTasks(listOf(1, 4), preferences).map { it.url },
        )
    }

    @Test
    fun `a video that somebody has put into a playlist twice is there twice`() = runTest {
        val video =
            """{"id": "a", "_type": "url", "ie_key": "Youtube", "url": "https://youtu.be/a"}"""

        assertEquals(2, playlist("$video, $video").playlist.entries?.size)
    }

    // yt-dlp only finds such a video by its place in the list.
    @Test
    fun `a list inside of a page stays a list if its videos have no pages`() = runTest {
        val songs =
            """{"id": "s", "title": "Songs", "_type": "playlist", "entries": [""" +
                """{"id": "1", "title": "One", "formats": []}]}"""

        val page = playlist("""{"id": "v", "title": "Video", "formats": []}, $songs""").playlist

        assertFalse(page.isPost)
        assertEquals(listOf("Video", "Songs"), page.entries?.map { it?.title })
    }

    @Test
    fun `a video in several parts can be chosen from like a playlist`() = runTest {
        // BiliBili, SOOP and others. There are no formats for the whole.
        val lookup =
            answering(
                """{"_type": "multi_video", "id": "m", "title": "M", "entries": [""" +
                    """{"id": "m1", "title": "T", "url": "http://127.0.0.1/clip.mp4"}, """ +
                    """{"id": "m2", "title": "T", "url": "http://127.0.0.1/clip.mp4"}]}""",
            )

        val result = lookup.lookUp(url, preferences)

        assertTrue("$result", result is MediaLookup.Result.Playlist)
    }

    @Test
    fun `understands subtitles that are part of the answer`() = runTest {
        // BiliBili, Pinterest and others have no link for them.
        val result = runCatching {
            media(""""subtitles": {"en": [{"ext": "srt", "data": "1\n00:00 --> 00:01\nhi"}]}""")
        }

        assertEquals(setOf("en"), result.getOrNull()?.info?.subtitles?.keys)
    }

    @Test
    fun `understands a video without subtitles`() = runTest {
        val result = runCatching { media(""""subtitles": null, "automatic_captions": null""") }

        assertEquals("T", result.getOrNull()?.info?.title)
    }

    @Test
    fun `understands counts with decimals`() = runTest {
        val result = runCatching {
            media(""""like_count": 1200.0, "comment_count": 3.0, "view_count": 10.0""")
        }

        assertEquals("T", result.getOrNull()?.info?.title)
    }

    @Test
    fun `understands a number for the uploader`() = runTest {
        val result = runCatching { media(""""uploader_id": 123""") }

        assertEquals("T", result.getOrNull()?.info?.title)
    }

    @Test
    fun `a missing video does not spoil the whole playlist`() = runTest {
        val result = runCatching {
            playlist("""null, {"id": "x1", "title": "One", "_type": "url", "url": "$url"}""")
        }

        val playlist = result.getOrNull()?.playlist
        val tasks = playlist?.toTasks(listOf(1, 2), preferences)
        assertEquals(listOf("One"), tasks?.map { it.info.title })
    }

    @Test
    fun `pictures of unknown size do not spoil the whole playlist`() = runTest {
        // If YouTube does not tell the size, yt-dlp passes that on as null.
        val result = runCatching {
            playlist(
                """{"id": "x1", "title": "One", "_type": "url", "url": "$url", "duration": null, """ +
                    """"thumbnails": [{"url": "http://127.0.0.1/t.png", """ +
                    """"height": null, "width": null}]}""",
            )
        }

        assertEquals("One", result.getOrNull()?.playlist?.entries?.single()?.title)
    }

    @Test
    fun `an error says that the lookup has failed and why`() = runTest {
        val stderr =
            "WARNING: [generic] Falling back on generic information extractor\n" +
                "ERROR: Unsupported URL: https://odd.test/x1"
        val lookup = lookup(ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1, "null", "$stderr\n") })

        val result = lookup.lookUp(url, preferences) as MediaLookup.Result.Failed

        assertEquals(ErrorCategory.UnsupportedSite, result.error.category)
        assertEquals(TaskError.Step.LookUp, result.error.step)
        assertEquals("ERROR: Unsupported URL: https://odd.test/x1", result.error.message)
        assertEquals("Nothing is left out", stderr, result.log)
    }

    @Test
    fun `an error says that yt-dlp may be too old`() = runTest {
        val refused =
            "ERROR: [youtube:tab] PL1: Unable to download API page: HTTP Error 400: Bad Request " +
                "(caused by <HTTPError 400: Bad Request>)"
        val lookup = lookup(ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1, stderr = refused) })

        val error = lookup.lookUp(url, preferences).error()

        assertEquals(ErrorCategory.Unknown, error.category)
        assertTrue(error.mayBeOutdated)
    }

    @Test
    fun `an error says that the website gets too many requests`() = runTest {
        val refused =
            "ERROR: [odd] 1: Unable to download webpage: HTTP Error 429: Too Many Requests"
        val lookup = lookup(ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1, stderr = refused) })

        assertTrue(lookup.lookUp(url, preferences).error().asksForBreak)
    }

    @Test
    fun `nobody has chosen anything yet that could be wrong`() = runTest {
        val errors =
            listOf(
                "ERROR: [odd] 1: Requested format is not available. Use --list-formats for a list",
                "ERROR: unable to open for writing: [Errno 30] Read-only file system: 'x'",
            )
        for (error in errors) {
            val lookup = lookup(ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1, stderr = error) })

            val result = lookup.lookUp(url, preferences).error()

            assertEquals(ErrorCategory.Unknown, result.category)
            assertEquals(error, result.message)
        }
    }

    @Test
    fun `cookies and passwords are in no log`() = runTest {
        val stderr =
            "[debug] Proxy map: {'all': 'http://mira:tulip7@proxy.test:8080'}\n" +
                "WARNING: Cookie: sessionid=5e11\nERROR: odd"
        val lookup = lookup(ytDlp = FakeYtDlp { _, _ -> ProcessOutput(1, stderr = stderr) })

        val log = (lookup.lookUp(url, preferences) as MediaLookup.Result.Failed).log

        assertEquals(3, log.lines().size)
        assertFalse("tulip7" in log)
        assertFalse("5e11" in log)
    }

    @Test
    fun `asks again if the connection breaks`() = runTest {
        val broken =
            "ERROR: [generic] hang: Unable to download webpage: timed out " +
                "(caused by TransportError('timed out'))"
        val ytDlp = FakeYtDlp { _, _ ->
            if (attempts++ < 3) ProcessOutput(1, "null", broken)
            else ProcessOutput(0, """{"id": "x1", "title": "T"}""")
        }

        val result = lookup(ytDlp = ytDlp).lookUp(url, preferences)

        assertTrue("$result", result is MediaLookup.Result.Media)
        assertEquals(4, ytDlp.calls.size)
        assertEquals(0, connections.borrowed)
    }

    @Test
    fun `a phone that is too full for yt-dlp is recognized`() = runTest {
        val full = IOException("write failed: ENOSPC (No space left on device)")
        val lookup = lookup(ytDlp = FakeYtDlp { _, _ -> throw IOException("Not unpacked", full) })

        val error = lookup.lookUp(url, preferences).error()

        assertEquals(ErrorCategory.StorageFull, error.category)
        assertTrue(error.message, "No space left on device" in error.message)
    }

    @Test
    fun `a missing program is no problem of the folder`() = runTest {
        val message = "Cannot run program \"/data/app/lib/libpython.so\": error=2, No such file"
        val lookup =
            lookup(ytDlp = FakeYtDlp { _, _ -> throw IOException("$message or directory") })

        assertEquals(ErrorCategory.Unknown, lookup.lookUp(url, preferences).error().category)
    }

    @Test
    fun `a program that does not start is an error of the lookup`() = runTest {
        val lookup = lookup(ytDlp = FakeYtDlp { _, _ -> throw IOException("error=13") })

        val error = lookup.lookUp(url, preferences).error()

        assertEquals(TaskError.Step.LookUp, error.step)
        assertTrue("error=13" in error.message)
    }

    @Test
    fun `nothing at all is an answer too`() = runTest {
        assertEquals(MediaLookup.Result.Nothing, answering("null\n").lookUp(url, preferences))
    }

    @Test
    fun `an answer that makes no sense is an error`() = runTest {
        assertEquals(TaskError.Step.LookUp, answering("").lookUp(url, preferences).error().step)
        assertEquals(TaskError.Step.LookUp, answering("[]").lookUp(url, preferences).error().step)
    }

    @Test
    fun `an answer that cannot be stored is still shown`() = runTest {
        val file = temporary.newFile()
        val ytDlp = FakeYtDlp { _, _ -> ProcessOutput(0, """{"id": "x1", "title": "T"}""") }

        // The same happens if the phone is full.
        val result = lookup(folder = file, ytDlp = ytDlp).lookUp(url, preferences)

        assertTrue("$result", result is MediaLookup.Result.Media)
    }

    @Test
    fun `closing the sheet stops yt-dlp`() = runTest {
        var isRunning = false
        val lookup =
            lookup(
                ytDlp =
                    FakeYtDlp { _, _ ->
                        isRunning = true
                        try {
                            awaitCancellation()
                        } finally {
                            isRunning = false
                        }
                    },
            )
        var result: MediaLookup.Result? = null
        val job = launch { result = lookup.lookUp(url, preferences) }
        runCurrent()
        assertTrue(isRunning)

        job.cancelAndJoin()

        assertFalse(isRunning)
        assertNull(result)
        assertEquals(0, connections.borrowed)
    }
}
