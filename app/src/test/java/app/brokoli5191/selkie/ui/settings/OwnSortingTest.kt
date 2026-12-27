package app.brokoli5191.selkie.ui.settings

import app.brokoli5191.selkie.download.AudioFormat
import app.brokoli5191.selkie.download.AudioQuality
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.download.formatSelector
import app.brokoli5191.selkie.download.formatSorter
import app.brokoli5191.selkie.media.MediaType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OwnSortingTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `the start says the same as the settings`() {
        fun start(preferences: DownloadPreferences) = preferences.sortingToStartFrom(true)

        assertEquals("vcodec:av01,res,+hasaud,lang", start(DownloadPreferences()))
        assertEquals("vcodec:av01", start(DownloadPreferences(preferOriginalAudio = false)))
        assertEquals(
            "res:1080,vcodec:av01,+hasaud,lang,acodec:aac,abr~128",
            start(
                DownloadPreferences(
                    resolution = Resolution.P1080,
                    audioFormat = AudioFormat.M4a,
                    audioQuality = AudioQuality.Kbps128,
                ),
            ),
        )
        assertEquals(
            "proto,vcodec:h264,ext,res:720,+hasaud,lang",
            start(
                DownloadPreferences(
                    videoFormat = VideoFormat.Compatible,
                    resolution = Resolution.P720,
                ),
            ),
        )
    }

    @Test
    fun `the start does not depend on the order that is there already`() {
        val preferences = DownloadPreferences(customSorting = "+res", type = MediaType.Audio)

        assertEquals("vcodec:vp9.2,res,+hasaud,lang", preferences.sortingToStartFrom(false))
    }

    @Test
    fun `mistakes in an order are found`() {
        assertEquals("vcodec av01", unreadableField("res:1080,vcodec av01"))
        assertEquals("-res", unreadableField("-res"))
        assertNull(unreadableField(" res:1080, +size~50M ,,vcodec:vp9.2,lang"))
        assertNull(unreadableField(""))
    }

    /** Asks the yt-dlp that comes with the app. Without Python or ffmpeg, this is skipped. */
    @Test
    fun `the start picks the formats that the settings pick`() {
        val hasPrograms =
            listOf("python3" to "--version", "ffmpeg" to "-version").all { (program, option) ->
                runCatching { run(program, option) }.isSuccess
            }
        // On GitHub nobody would notice that this is skipped.
        if (System.getenv("CI") != null) assertTrue("Python or ffmpeg is missing", hasPrograms)
        assumeTrue(hasPrograms)
        val info = folder.newFile("info.json").apply { writeText(DUBBED_VIDEO) }
        val picked =
            mapOf(
                DownloadPreferences() to "401+140-en",
                DownloadPreferences(preferOriginalAudio = false) to "401+251-de",
                DownloadPreferences(resolution = Resolution.P1080) to "399+140-en",
                DownloadPreferences(
                    videoFormat = VideoFormat.Compatible,
                    audioFormat = AudioFormat.M4a,
                ) to "137+140-en",
                DownloadPreferences(type = MediaType.Audio) to "140-en",
            )

        for ((preferences, formats) in picked) {
            val own =
                preferences.copy(customSorting = preferences.sortingToStartFrom(decodesAv1 = true))
            assertEquals("$preferences", formats, formatsOf(info, preferences))
            assertEquals("$own", formats, formatsOf(info, own))
        }
    }

    private fun formatsOf(info: File, preferences: DownloadPreferences): String {
        val options = buildList {
            addAll(listOf("--ignore-config", "--no-cache-dir", "--no-warnings", "--simulate"))
            addAll(listOf("--load-info-json", info.path, "--print", "format_id"))
            addAll(listOf("--format-sort", preferences.formatSorter(decodesAv1 = true)))
            val selector = preferences.formatSelector()
            if (selector.isNotEmpty()) addAll(listOf("--format", selector))
            if (preferences.type == MediaType.Audio) add("--extract-audio")
        }
        return run("python3", System.getProperty("ytDlp")!!, *options.toTypedArray())
    }

    private fun run(vararg command: String): String {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText().trim()
        check(process.waitFor() == 0) { "${command.asList()}: $output" }
        return output
    }

    private companion object {
        fun picture(id: Int, height: Int, codec: String, rate: Int) =
            """{"format_id":"$id","url":"https://example.com/$id","ext":"mp4","vcodec":"$codec",
                "acodec":"none","height":$height,"tbr":$rate,"protocol":"https"}"""

        fun sound(id: String, codec: String, language: String, preference: Int, rate: Int) =
            """{"format_id":"$id-$language","url":"https://example.com/$id","ext":"m4a",
                "vcodec":"none","acodec":"$codec","abr":$rate,"tbr":$rate,"protocol":"https",
                "language":"$language","language_preference":$preference}"""

        /** A video in English like on YouTube. The best sound is the German one. */
        val DUBBED_VIDEO =
            """{"id":"1","title":"Otters","extractor":"youtube","extractor_key":"Youtube",
                "webpage_url":"https://example.com","_format_sort_fields":["quality","res","fps",
                "hdr:12","source","vcodec","channels","acodec","lang","proto"],"formats":[
                {"format_id":"18","url":"https://example.com/18","ext":"mp4","height":360,
                "vcodec":"avc1.42001E","acodec":"mp4a.40.2","tbr":500,"protocol":"https",
                "language":"en","language_preference":10},
                ${picture(137, 1080, "avc1.640028", 4000)},
                ${picture(248, 1080, "vp09.00.40.08", 2500)},
                ${picture(399, 1080, "av01.0.08M.08", 1800)},
                ${picture(313, 2160, "vp09.00.50.08", 16000)},
                ${picture(401, 2160, "av01.0.12M.08", 9000)},
                ${sound("140", "mp4a.40.2", "en", 10, 129)},
                ${sound("140", "mp4a.40.2", "de", -1, 130)},
                ${sound("251", "opus", "de", -1, 160)}]}"""
    }
}
