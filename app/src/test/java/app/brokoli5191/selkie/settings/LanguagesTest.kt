package app.brokoli5191.selkie.settings

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.SelkieActivity
import app.brokoli5191.selkie.crash.CrashReportActivity
import app.brokoli5191.selkie.service.toLengthText
import app.brokoli5191.selkie.service.toSizeText
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
class LanguagesTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `offers what Selkie is translated to, in the order of the names`() {
        val names = Languages.all(app).map { it.locale.ownName }

        val german = names.indexOf("Deutsch")
        val english = names.indexOfFirst { it.startsWith("English") }
        assertTrue("$names", german in 0 until english)
        assertEquals(names.distinct(), names)
    }

    /** `./gradlew -q :app:missingTexts --language de` prints what is missing. */
    @Test
    fun `English and German are complete`() {
        val incomplete = Languages.all(app).filterNot { it.isComplete }.map { it.locale.language }

        assertEquals(emptySet<String>(), incomplete.toSet() intersect setOf("en", "de"))
    }

    @Test
    fun `offers the same languages as Android does on its own page`() {
        val offered = buildSet {
            app.resources.getXml(R.xml._generated_res_locale_config).use { xml ->
                while (xml.next() != XmlPullParser.END_DOCUMENT) {
                    if (xml.eventType == XmlPullParser.START_TAG && xml.name == "locale") {
                        val tag = xml.getAttributeValue(ANDROID, "name")
                        add(Locale.forLanguageTag(tag).toLanguageTag())
                    }
                }
            }
        }

        // Nobody speaks the first two. They are only in the debug build, see docs/TRANSLATING.md.
        // The
        // second one is a kind of Arabic to Android, so the debug build always has that as well.
        val different = setOf("en-XA", "ar-XB", "ar")
        val inSelkie = Languages.all(app).map { it.locale.toLanguageTag() }.toSet()
        assertEquals(offered - different, inSelkie - different)
    }

    @Test
    fun `calls a language what its speakers call it`() {
        fun nameOf(tag: String) = Locale.forLanguageTag(tag).ownName

        assertEquals("Deutsch", nameOf("de"))
        // They write it with a small letter, but not at the beginning of a line.
        assertEquals("Français", nameOf("fr"))
        assertEquals("Português (Brasil)", nameOf("pt-BR"))
    }

    // The texts are English for them. Android would write "84 Mo" in there, and "0 entry".
    @Test
    @Config(qualifiers = "fr-rFR")
    fun `if Selkie does not speak a language, the numbers do not either`() {
        val texts = app.inChosenLanguage()

        assertEquals("84\u00A0MB", 84_000_000L.toSizeText(texts))
        assertEquals("0 entries", texts.resources.getQuantityString(R.plurals.archive_count, 0, 0))
        assertEquals("en-FR", texts.language)
    }

    @Test
    @Config(qualifiers = "fa-rIR")
    fun `a page only turns around together with its texts`() {
        ActivityScenario.launch<CrashReportActivity>(CrashReportActivity.intent(app, "")).use {
            it.onActivity { activity ->
                assertEquals("en-IR", activity.language)
                assertEquals(
                    View.LAYOUT_DIRECTION_LTR,
                    activity.resources.configuration.layoutDirection,
                )
                assertEquals("1:12:40", 4_360.toLengthText(activity))
            }
        }
    }

    @Test
    @Config(qualifiers = "de-rAT")
    fun `whoever speaks German keeps the habits of Austria`() {
        assertEquals("de-AT", app.inChosenLanguage().language)
    }

    @Test
    @Config(qualifiers = "ar-rXB")
    fun `the languages for tests stay what they are`() {
        assertEquals("ar-XB", app.inChosenLanguage().language)
    }

    private val Context.language: String
        get() = resources.configuration.locales[0].toLanguageTag()

    @Test
    fun `every window has only one language`() {
        val packages = app.packageManager
        val windows =
            packages.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES).activities!!
        val own = windows.filter { it.name.startsWith(SelkieActivity::class.java.packageName) }

        assertTrue(own.isNotEmpty())
        for (window in own) {
            val type = Class.forName(window.targetActivity ?: window.name)
            assertTrue(type.name, SelkieActivity::class.java.isAssignableFrom(type))
        }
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

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
