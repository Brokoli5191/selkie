package app.brokoli5191.selkie.service

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.errors.isFinal
import app.brokoli5191.selkie.errors.remedy
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ErrorTextsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun error(category: ErrorCategory, step: TaskError.Step = TaskError.Step.Download) =
        TaskError(category, "message", step)

    private val refusal = error(ErrorCategory.Network).copy(asksForBreak = true)
    private val errors = ErrorCategory.entries.map { error(it) } + refusal

    private fun textsIn(locale: Locale): Context {
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        return context.createConfigurationContext(configuration)
    }

    @Test
    fun `every error has the button that helps against it`() {
        assertEquals(
            mapOf(
                ErrorCategory.LoginRequired to Remedy.SignIn,
                ErrorCategory.ExtractorBroken to Remedy.UpdateAndRetry,
                ErrorCategory.BrowserOnly to null,
                ErrorCategory.Unavailable to null,
                ErrorCategory.NotYetBegun to Remedy.Retry,
                ErrorCategory.GeoBlocked to null,
                ErrorCategory.Drm to null,
                ErrorCategory.FormatUnavailable to Remedy.ChooseFormat,
                ErrorCategory.UnsupportedSite to null,
                ErrorCategory.Network to Remedy.Retry,
                ErrorCategory.LocalNetwork to Remedy.AllowLocalNetwork,
                ErrorCategory.ProxyRefused to Remedy.ChangeProxy,
                ErrorCategory.ProxyUnreachable to Remedy.ChangeProxy,
                ErrorCategory.StorageFull to Remedy.FreeSpace,
                ErrorCategory.FolderProblem to Remedy.ChooseFolder,
                ErrorCategory.FileTooLarge to Remedy.ChooseFolder,
                ErrorCategory.NameTooLong to Remedy.Retry,
                ErrorCategory.LacksProgram to null,
                ErrorCategory.NoVideoInPost to null,
                ErrorCategory.ComponentMissing to Remedy.InstallComponent,
                ErrorCategory.DoesNotStart to null,
                ErrorCategory.PythonDoesNotStart to Remedy.Retry,
                ErrorCategory.PythonStillDoesNotStart to Remedy.DownloadSelkie,
                ErrorCategory.Playlist to Remedy.ChooseVideos,
                ErrorCategory.AlreadyInArchive to Remedy.DownloadAnyway,
                ErrorCategory.AlreadySaved to Remedy.DownloadAnyway,
                ErrorCategory.Unknown to Remedy.Retry,
            ),
            ErrorCategory.entries.associateWith { it.remedy },
        )
    }

    @Test
    fun `another try is only of no use if it ends the same way every time`() {
        assertEquals(
            listOf(
                ErrorCategory.Drm,
                ErrorCategory.AlreadyInArchive,
                ErrorCategory.AlreadySaved,
            ),
            ErrorCategory.entries.filter { it.isFinal },
        )
    }

    @Test
    fun `nobody can update what is the newest already`() {
        val broken = error(ErrorCategory.ExtractorBroken)
        assertEquals(Remedy.UpdateAndRetry, broken.remedyWith(isNewest = false))
        assertEquals(Remedy.Retry, broken.remedyWith(isNewest = true))
        for (error in errors - broken) {
            assertEquals(error.remedy, error.remedyWith(isNewest = true))
        }
    }

    @Test
    fun `after a failed installation the next step is to try that again`() {
        val remedies =
            mapOf(
                ErrorCategory.Network to Remedy.InstallComponent,
                ErrorCategory.Unknown to Remedy.InstallComponent,
                ErrorCategory.StorageFull to Remedy.FreeSpace,
                ErrorCategory.DoesNotStart to null,
                ErrorCategory.PythonDoesNotStart to Remedy.InstallComponent,
                ErrorCategory.PythonStillDoesNotStart to Remedy.DownloadSelkie,
            )
        for ((category, remedy) in remedies) {
            assertEquals(remedy, error(category, TaskError.Step.Install).remedy)
        }
    }

    @Test
    fun `gallery-dl is not to blame if nothing starts`() {
        val titles =
            listOf(
                ErrorCategory.Network to "gallery-dl could not be installed",
                ErrorCategory.DoesNotStart to "gallery-dl does not run on this phone",
                ErrorCategory.PythonDoesNotStart to "A part of Selkie does not start",
                ErrorCategory.PythonStillDoesNotStart to "A part of Selkie still does not start",
            )
        for ((category, title) in titles) {
            val error = error(category, TaskError.Step.Install)
            assertEquals(title, textsIn(Locale.ENGLISH).getString(error.title))
        }
    }

    @Test
    fun `an error with a part of a playlist says how much is there`() {
        val error =
            error(ErrorCategory.Unavailable).copy(partial = TaskError.Partial(3, failed = 1))

        assertEquals("3 files saved, 1 failed", error.headline(textsIn(Locale.ENGLISH)))
        assertEquals(
            "3 Dateien gespeichert, 1 fehlgeschlagen",
            error.headline(textsIn(Locale.GERMAN)),
        )
        val without = error(ErrorCategory.Unavailable)
        assertEquals(context.getString(without.title), without.headline(context))
    }

    // The number of files stands where the reason would be.
    @Test
    fun `every error with a part of a playlist still says why`() {
        for (category in ErrorCategory.entries) {
            val error = error(category).copy(partial = TaskError.Partial(3, failed = 1))

            assertNotNull("$category", error.advice(false, context))
        }
    }

    @Test
    fun `every error has its own words in both languages`() {
        for (locale in listOf(Locale.ENGLISH, Locale.GERMAN)) {
            val texts = textsIn(locale)
            val titles = errors.map { texts.getString(it.title) }
            val advice = errors.mapNotNull { it.advice(false, texts) }

            assertEquals(titles.size, titles.toSet().size)
            assertEquals(advice.size, advice.toSet().size)
            advice.forEach { assertTrue(it, it.endsWith(".")) }
            titles.forEach { assertTrue(it, it.length <= 45 && !it.endsWith(".")) }
        }
    }

    @Test
    fun `only a format that is gone needs no advice`() {
        val withoutAdvice =
            ErrorCategory.entries.filter { error(it).advice(false, context) == null }

        assertEquals(listOf(ErrorCategory.FormatUnavailable), withoutAdvice)
        assertEquals(Remedy.ChooseFormat, error(withoutAdvice.single()).remedy)
    }

    @Test
    fun `the German texts are really in German`() {
        val (english, german) = listOf(Locale.ENGLISH, Locale.GERMAN).map(::textsIn)

        for (error in errors) {
            assertNotEquals(english.getString(error.title), german.getString(error.title))
            for (isNewest in listOf(false, true)) {
                val advice = error.advice(isNewest, english) ?: continue
                assertNotEquals(advice, error.advice(isNewest, german))
            }
        }
    }

    // Nothing is wrong with the connection then, and nobody has to look for a mistake.
    @Test
    fun `a website that gets too many requests is no connection problem`() {
        val texts = textsIn(Locale.ENGLISH)

        assertEquals("Too many requests", texts.getString(refusal.title))
        assertEquals(
            "It usually works again later, or in another network.",
            refusal.advice(false, texts),
        )
        // That is pypi.org, and it has words of its own.
        val installing = refusal.copy(step = TaskError.Step.Install)
        val offline = error(ErrorCategory.Network, TaskError.Step.Install)
        assertEquals(offline.title, installing.title)
        assertEquals(offline.advice(false, texts), installing.advice(false, texts))
    }

    @Test
    fun `an unknown error says at least when it happened`() {
        val texts =
            TaskError.Step.entries.map {
                context.getString(error(ErrorCategory.Unknown, it).title)
            }

        assertEquals(
            listOf(
                "Could not check the link",
                "Download failed",
                "gallery-dl could not be installed",
            ),
            texts,
        )
    }

    @Test
    fun `what Selkie does not know is explained by the program`() {
        val message = "ERROR: [TikTok] 7: Your IP address is blocked from accessing this post"
        val error = TaskError(message = message, step = TaskError.Step.LookUp)
        val ofGalleryDl =
            error.copy(
                message = "[gofile][error] AuthorizationError: Password required",
                tool = Tool.GalleryDl,
            )

        assertEquals(
            "yt-dlp says: “Your IP address is blocked from accessing this post”",
            error.advice(false, textsIn(Locale.ENGLISH)),
        )
        assertEquals(
            "gallery-dl meldet: „Password required“",
            ofGalleryDl.advice(false, textsIn(Locale.GERMAN)),
        )
        assertEquals(
            "Selkie does not know this error.",
            error(ErrorCategory.Unknown).advice(false, textsIn(Locale.ENGLISH)),
        )
        // Selkie's own words help more.
        val known = error.copy(category = ErrorCategory.GeoBlocked)
        assertEquals(
            error(ErrorCategory.GeoBlocked).advice(false, context),
            known.advice(false, context),
        )
    }

    @Test
    fun `only an update can make a difference`() {
        val changed =
            ErrorCategory.entries.filter {
                error(it).advice(true, context) != error(it).advice(false, context)
            }

        assertEquals(listOf(ErrorCategory.ExtractorBroken), changed)
    }
}
