package app.brokoli5191.selkie.settings

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.brokoli5191.selkie.R
import java.text.Collator
import java.util.Locale
import org.xmlpull.v1.XmlPullParser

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
    fun all(context: Context): List<Locale> {
        val languages = buildList {
            // The build collects them, and Android 13 reads the same file.
            context.resources.getXml(R.xml._generated_res_locale_config).use { xml ->
                while (xml.next() != XmlPullParser.END_DOCUMENT) {
                    if (xml.eventType == XmlPullParser.START_TAG && xml.name == "locale") {
                        add(Locale.forLanguageTag(xml.getAttributeValue(ANDROID, "name")))
                    }
                }
            }
        }
        return languages.sortedWith(compareBy(Collator.getInstance()) { it.ownName })
    }

    private const val ANDROID = "http://schemas.android.com/apk/res/android"
}

/** What speakers of a language call it. */
val Locale.ownName: String
    get() =
        when (language) {
            // Android has only the English word for it.
            "kmr" -> "Kurdî (Kurmancî)"
            else -> getDisplayName(this).replaceFirstChar { it.titlecase(this) }
        }
