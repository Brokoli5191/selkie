package app.brokoli5191.selkie.settings

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.LocaleManagerCompat
import androidx.core.os.ConfigurationCompat
import androidx.core.os.LocaleListCompat
import app.brokoli5191.selkie.R
import java.text.Collator
import java.util.Locale
import org.xmlpull.v1.XmlPullParser

/** @property translated how much of the app there is in this language, in percent */
data class Language(val locale: Locale, val translated: Int) {
    val isComplete: Boolean
        get() = translated == 100

    val tag: String
        get() = locale.toLanguageTag()
}

/** On the page of Android somebody can choose German as it is in Austria. Selkie has only one. */
fun List<Language>.closestTo(wanted: Locale): Language? =
    find { it.tag == wanted.toLanguageTag() }
        ?: find { LocaleListCompat.matchesLanguageAndScript(it.locale, wanted) }

/** The language of the app. Android keeps it, or AppCompat before Android 13. */
object Languages {
    /** Null if Selkie follows Android. */
    var chosen: Locale?
        get() = AppCompatDelegate.getApplicationLocales()[0]
        set(value) {
            val list = value?.let { LocaleListCompat.create(it) }
            AppCompatDelegate.setApplicationLocales(list ?: LocaleListCompat.getEmptyLocaleList())
        }

    /** The languages that are in the app, sorted by the names that they have. */
    fun all(context: Context): List<Language> {
        val languages = buildList {
            // CountTranslations writes it when the app is built.
            context.resources.getXml(R.xml.translations).use { xml ->
                while (xml.next() != XmlPullParser.END_DOCUMENT) {
                    if (xml.eventType == XmlPullParser.START_TAG && xml.name == "translation") {
                        val locale = Locale.forLanguageTag(xml.getAttributeValue(null, "language"))
                        add(Language(locale, xml.getAttributeValue(null, "percent").toInt()))
                    }
                }
            }
        }
        return languages.sortedWith(compareBy(Collator.getInstance()) { it.locale.ownName })
    }
}

/**
 * Has the texts in the language that was chosen for Selkie. Without an open window, Android gives
 * an app its own language again, and before Android 13 only windows get the chosen one.
 * Notifications and the tile have no window.
 */
fun Context.inChosenLanguage(): Context {
    // AppCompatDelegate cannot tell without a window either.
    val chosen = LocaleManagerCompat.getApplicationLocales(this)
    return if (chosen.isEmpty) inSpokenLanguage() else speaking(chosen)
}

/**
 * Has everything in the language that the texts are in. If Selkie does not speak that of the phone,
 * its texts are English, but Android would still write the numbers and dates in them, choose the
 * plurals and turn the page around as in the other one.
 */
fun Context.inSpokenLanguage(): Context {
    val locales = ConfigurationCompat.getLocales(resources.configuration)
    val phone = locales[0] ?: return this
    if (phone.country in INVENTED || Languages.all(this).closestTo(phone) != null) return this
    val english = Locale.Builder().setLanguage("en").setRegion(phone.country).build()
    // Android does the same for whoever has English in the list as well. The rest of the list
    // says how to draw the letters in the titles of videos.
    val others = List(locales.size()) { locales[it]!! }
    return speaking(LocaleListCompat.create(english, *others.toTypedArray()))
}

/** The countries of the languages that Android has for tests, see docs/TRANSLATING.md. */
private val INVENTED = setOf("XA", "XB")

private fun Context.speaking(locales: LocaleListCompat): Context {
    // Android 7 would also take the usual size of letters from it.
    val change = Configuration().apply { fontScale = 0f }
    ConfigurationCompat.setLocales(change, locales)
    return createConfigurationContext(change)
}

/** What speakers of a language call it. */
val Locale.ownName: String
    get() =
        when (language) {
            // Android has only the English word for it.
            "kmr" -> "Kurdî (Kurmancî)"
            else -> getDisplayName(this).replaceFirstChar { it.titlecase(this) }
        }
