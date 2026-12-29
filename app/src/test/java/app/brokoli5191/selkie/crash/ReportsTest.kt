package app.brokoli5191.selkie.crash

import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.gallery.InstalledGalleryDl
import app.brokoli5191.selkie.gallery.InstalledPackage
import app.brokoli5191.selkie.ui.Samples
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
class ReportsTest {
    @get:Rule val folder = TemporaryFolder()

    private val ytDlp by lazy { File(folder.root, "yt-dlp") }
    private val galleryDl by lazy { InstalledGalleryDl(File(folder.root, "gallery-dl")) }
    private val reports by lazy { Reports(InstalledYtDlp(ytDlp), galleryDl) }

    @Before
    fun choosePhone() {
        ShadowBuild.setManufacturer("samsung")
        ShadowBuild.setModel("SM-S928B")
    }

    @Test
    fun `says on what it happened`() {
        File(ytDlp.path + ".version").writeText("2026.12.12\n")

        val (selkie, ytDlp, android, phone) = reports.versions().lines()

        assertTrue(selkie, Regex("""Selkie \d+\.\d+\.\d+\S* \(\d+\)""").matches(selkie))
        assertEquals("yt-dlp 2026.12.12", ytDlp)
        assertTrue(android, Regex("""Android \S+ \(API 37\), [\w, -]+""").matches(android))
        assertEquals("Samsung SM-S928B", phone)
    }

    @Test
    fun `names gallery-dl only if it is there`() = runBlocking {
        assertFalse("gallery-dl" in reports.versions())

        galleryDl.replace(listOf(InstalledPackage("gallery-dl", "1.32.23", "")), File::mkdirs)

        assertEquals("gallery-dl 1.32.23", reports.versions().lines()[2])
    }

    @Test
    fun `a crash before yt-dlp is unpacked can be reported as well`() {
        assertEquals("yt-dlp is not unpacked", reports.versions().lines()[1])
    }

    @Test
    fun `a crash is reported with its cause and all calls`() {
        val crash = IllegalStateException("outside", IOException("inside"))

        val trace = reports.about(crash).substringAfter("\n\n").lines()

        assertEquals("java.lang.IllegalStateException: outside", trace.first())
        assertTrue("Caused by: java.io.IOException: inside" in trace)
        assertTrue(trace[1], trace[1].startsWith("\tat ${javaClass.name}.a crash is reported"))
    }

    @Test
    fun `nothing about the user is in the report about a crash`() {
        val crash =
            IOException(
                "http://anna:secret@127.0.0.1:1 refused",
                IOException("/storage/emulated/0/Movies/Holiday.mp4: open failed: ENOSPC"),
            )

        val report = reports.about(crash)

        for (secret in listOf("anna", "secret", "Holiday")) assertFalse(report, secret in report)
        assertTrue(report, "open failed: ENOSPC" in report)
    }

    @Test
    fun `the report about a failed download has its link and its log`() {
        val report = reports.about(Samples.failed, listOf("[debug] one", "ERROR: two"))

        assertTrue(report.startsWith(reports.versions()))
        assertTrue(
            report,
            report.endsWith("\nLink: ${Samples.failed.url}\n\n[debug] one\nERROR: two"),
        )
    }

    @Test
    fun `the error is there even if the log is gone`() {
        val report = reports.about(Samples.failed, emptyList())

        assertTrue(report, report.endsWith("\n\n[example] 1: This video is not available"))
    }

    @Test
    fun `the login in a link stays out of the report`() {
        val task = Samples.failed.copy(url = "https://anna:secret@example.com/clip")

        val report = reports.about(task, listOf("ERROR: two"))

        assertFalse(report, "secret" in report)
        assertTrue(report, "@example.com/clip" in report)
    }

    @Test
    fun `a report that Android could not hand over loses its middle`() {
        val log = List(50_000) { "line $it" }

        val report = reports.about(Samples.failed, log)

        assertTrue("${report.length}", report.length in 50_000..70_000)
        assertTrue("\nline 0\nline 1\n" in report)
        assertTrue("\n…\n" in report)
        assertTrue(report.endsWith("\nline 49998\nline 49999"))
    }
}
