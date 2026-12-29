package app.brokoli5191.selkie.ui.settings

import app.brokoli5191.selkie.download.OutputTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FileNamesTest {
    private val video =
        mapOf(
            "title" to "My video",
            "id" to "a1B2c3D4e5F",
            "ext" to "mp4",
            "uploader" to "Selkie",
            "playlist_index" to "3",
            "height" to "1080",
        )

    private fun nameOf(template: String, isPlain: Boolean = false, title: String = "My video") =
        exampleName(template, video + ("title" to title), isPlain)

    // The names on the right side come from yt-dlp 2026.12.

    @Test
    fun `the example is the name that yt-dlp gives`() {
        val names =
            mapOf(
                OutputTemplate.TITLE to "My video.mp4",
                OutputTemplate.TITLE_AND_ID to "My video [a1B2c3D4e5F].mp4",
                "%(uploader)s/%(title).160B.%(ext)s" to "Selkie/My video.mp4",
                "%(playlist_index)03d - %(title).160B.%(ext)s" to "003 - My video.mp4",
                "%(title).160B %(height)dp.%(ext)s" to "My video 1080p.mp4",
                "%(title).2B.%(ext)s" to "My.mp4",
                "%(title).5s.%(ext)s" to "My vi.mp4",
                "%(title)-20s|.%(ext)s" to "My video            |.mp4",
                "100%% %(title).160B.%(ext)s" to "100% My video.mp4",
                "50% %(title).160B.%(ext)s" to "50% My video.mp4",
            )
        for ((template, name) in names) assertEquals(template, name, nameOf(template))
    }

    @Test
    fun `plain names have neither spaces nor accents`() {
        assertEquals(
            "My_video [a1B2c3D4e5F].mp4",
            nameOf(OutputTemplate.TITLE_AND_ID, isPlain = true),
        )
        assertEquals(
            "Uber_Apfel.mp4",
            nameOf(OutputTemplate.TITLE, isPlain = true, title = "Über Äpfel"),
        )
    }

    @Test
    fun `a limit does not cut a letter into pieces`() {
        assertEquals("Ä.mp4", nameOf("%(title).3B.%(ext)s", title = "ÄÄ"))
        assertEquals("ÄÄ.mp4", nameOf("%(title).4B.%(ext)s", title = "ÄÄ"))
    }

    @Test
    fun `there is no example for what only yt-dlp knows`() {
        assertNull(nameOf("%(like_count)s %(title).160B.%(ext)s"))
        assertNull(nameOf("%(title.:4)s.%(ext)s"))
        assertNull(nameOf("%(title)j.%(ext)s"))
        assertNull(nameOf("%(title"))
    }

    // What has to be right

    @Test
    fun `these templates work`() {
        val templates =
            listOf(
                OutputTemplate.TITLE,
                OutputTemplate.TITLE_AND_ID,
                "%(uploader)s/%(title).160B.%(ext)s",
                "%(title).40s.%(ext)s",
                "%(title.:40)s.%(ext)s",
                "%(fulltitle).100B.%(ext)s",
                "%(title,id).100B.%(ext)s",
                "a..b/%(title).160B.%(ext)s",
            )
        for (template in templates) assertNull(template, templateProblem(template))
    }

    // Of a link to a file, the ID can be the whole address.
    @Test
    fun `an ID needs a limit as well`() {
        for (template in listOf("%(id)s", "%(display_id)s")) {
            val name = "%(title).160B $template.%(ext)s"
            assertNotNull(name, templateProblem(name))
        }
        assertNull(templateProblem("%(title).160B %(id).40B.%(ext)s"))
    }

    private fun assertProblem(problem: TemplateProblem, vararg templates: String) =
        templates.forEach {
            assertEquals(it, problem, templateProblem(it))
        }

    @Test
    fun `the title of the video has to be in the name`() {
        assertProblem(
            TemplateProblem.NoTitle,
            "",
            "%(id)s.%(ext)s",
            "title.%(ext)s",
            "%(playlist_title).160B.%(ext)s",
            "%(section_title).160B.%(ext)s",
        )
    }

    @Test
    fun `a title needs a limit`() {
        assertProblem(
            TemplateProblem.NoLimit,
            "%(title)s.%(ext)s",
            "%(uploader)s - %(title)s.%(ext)s",
            "%(title).160B/%(title)s.%(ext)s",
            // yt-dlp needs some of the 255 bytes for itself while it works.
            "%(title).200B.%(ext)s",
        )
    }

    // One character can take four bytes.
    @Test
    fun `a limit of characters has to be a quarter of one of bytes`() {
        assertProblem(
            TemplateProblem.NoLimit,
            "%(title).160s.%(ext)s",
            "%(title).41S.%(ext)s",
            "%(title.:160)s.%(ext)s",
            "%(title.:300)s.%(ext)s",
        )
        assertProblem(
            TemplateProblem.NoIdLimit,
            "%(title).160B %(id).40s.%(ext)s",
            "%(title).160B %(id.:11)s.%(ext)s",
        )
        assertNull(templateProblem("%(title).40s %(id.:10)s.%(ext)s"))
    }

    @Test
    fun `a slice has to be short whatever the title is`() {
        for (slice in listOf(":40", "0:40", "10:50", "-40:", "-50:-10", "-60:40")) {
            assertNull(slice, templateProblem("%(title.$slice)s.%(ext)s"))
        }
        for (slice in listOf("40:", ":-5", "10:-5", ":", "0:41", "-41:", "0:100:2", "::-1")) {
            assertProblem(TemplateProblem.NoLimit, "%(title.$slice)s.%(ext)s")
        }
        // What is taken if the title is missing has no limit here.
        assertProblem(TemplateProblem.NoLimit, "%(title.:40,id)s.%(ext)s")
    }

    @Test
    fun `the extension has to be at the end`() {
        assertProblem(
            TemplateProblem.NoExtension,
            "%(title).160B",
            "%(title).160B.mp4",
            "%(title).160B%(ext)s",
            "%(title).160B.%(ext)s (1)",
        )
    }

    @Test
    fun `files cannot leave their folder`() {
        assertProblem(
            TemplateProblem.LeavesFolder,
            "/storage/%(title).160B.%(ext)s",
            "~/%(title).160B.%(ext)s",
            "../%(title).160B.%(ext)s",
            "Clips/../../%(title).160B.%(ext)s",
        )
    }

    @Test
    fun `mistakes are shown as they were written`() {
        assertProblem(TemplateProblem.Unreadable("%(title).%(ext)s"), "%(title).%(ext)s")
        assertProblem(TemplateProblem.Unreadable("%(id)"), "%(title).160B %(id) .%(ext)s")
        assertProblem(TemplateProblem.Unreadable("%(id"), "%(title).160B.%(ext)s %(id")
    }

    // Subfolders

    @Test
    fun `the example of a folder has only the parts that are on`() {
        fun folder(website: String?, playlist: String?, isPlain: Boolean = false) =
            exampleFolder("Download/Selkie", website, playlist, isPlain)

        assertEquals("Download/Selkie", folder(null, null))
        assertEquals("Download/Selkie/Youtube", folder("Youtube", null))
        assertEquals("Download/Selkie/My playlist", folder(null, "My playlist"))
        assertEquals("Download/Selkie/Youtube/My playlist", folder("Youtube", "My playlist"))
        assertEquals("Download/Selkie/Youtube/My_playlist", folder("Youtube", "My playlist", true))
    }
}
