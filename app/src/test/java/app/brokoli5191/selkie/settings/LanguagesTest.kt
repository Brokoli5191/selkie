package app.brokoli5191.selkie.settings

import android.app.Application
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.crash.CrashReportActivity
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LanguagesTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `offers what Selkie is translated to, in the order of the names`() {
        val names = Languages.all(app).map { it.ownName }

        val german = names.indexOf("Deutsch")
        val english = names.indexOfFirst { it.startsWith("English") }
        assertTrue("$names", german in 0 until english)
        assertEquals(names.distinct(), names)
    }

    @Test
    fun `calls a language what its speakers call it`() {
        fun nameOf(tag: String) = Locale.forLanguageTag(tag).ownName

        assertEquals("Deutsch", nameOf("de"))
        // They write it with a small letter, but not at the beginning of a line.
        assertEquals("Français", nameOf("fr"))
        assertEquals("Português (Brasil)", nameOf("pt-BR"))
    }

    @Test
    fun `a language can be chosen and given up again`() {
        // AppCompat needs a page that is open.
        ActivityScenario.launch<CrashReportActivity>(CrashReportActivity.intent(app, "")).use {
            assertNull(Languages.chosen)

            Languages.chosen = Locale.GERMAN
            assertEquals("de", Languages.chosen?.language)

            Languages.chosen = null
            assertNull(Languages.chosen)
        }
    }
}
