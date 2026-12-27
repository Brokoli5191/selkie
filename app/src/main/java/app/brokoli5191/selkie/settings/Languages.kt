package app.brokoli5191.selkie.settings

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.brokoli5191.selkie.R
import java.text.Collator
import java.util.Locale
import org.xmlpull.v1.XmlPullParser

/** @property translated how much of the app there is in this language, in percent */
data class Language(val locale: Locale, val translated: Int) {
    val isComplete: Boolean
        get() = translated == 100
}

/** The language of the app. Android keeps it, or AppCompat before Android 13. */
object Languages {
    /** Null if Selkie follows Android. */
    var chosen: Locale?
        get() = AppCompatDelegate.getApplicationLocales()[0]
        set(value) {
            val list = value?.let { LocaleListCompat.create(it) }
            AppCompatDelegate.setApplicationLocales(list ?: LocaleListCompat.getEmptyLocaleList())
        }

    /** Everything there is a translation for, sorted by the names that the languages have. */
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

/** What speakers of a language call it. */
val Locale.ownName: String
    get() =
        when (language) {
            // Android has only the English word for it.
            "kmr" -> "Kurdî (Kurmancî)"
            else -> getDisplayName(this).replaceFirstChar { it.titlecase(this) }
        }
