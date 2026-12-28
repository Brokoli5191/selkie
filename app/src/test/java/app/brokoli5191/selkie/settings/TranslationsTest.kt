package app.brokoli5191.selkie.settings

import android.icu.text.PluralRules
import java.io.File
import java.util.IllegalFormatException
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.w3c.dom.Element
import org.w3c.dom.NodeList

/**
 * Finds what is wrong with a translation even for somebody who does not speak the language.
 * docs/TRANSLATING.md explains how to add one.
 */
@RunWith(RobolectricTestRunner::class)
class TranslationsTest {
    /** @property forms the text for each quantity, or a single one for a text without a plural */
    private class Text(val name: String, val forms: Map<String, String>) {
        val isPlural
            get() = SINGLE !in forms
    }

    /** English counts as one of them, because the code relies on its placeholders. */
    private val languages: Map<String, List<Text>> =
        File("src/main/res")
            .listFiles { folder -> folder.name.startsWith("values") }
            .orEmpty()
            .sorted()
            .associate { it.name to textsIn(it) }
            .filterValues(List<Text>::isNotEmpty)

    private val english = languages.getValue("values").associateBy(Text::name)

    private fun textsIn(folder: File): List<Text> =
        folder
            .listFiles { file -> file.name.startsWith("strings") }
            .orEmpty()
            .flatMap { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it).texts() }

    private fun org.w3c.dom.Document.texts(): List<Text> =
        documentElement.childNodes
            .elements()
            .filterNot { it.getAttribute("translatable") == "false" }
            .map { element ->
                val forms =
                    if (element.tagName == "string") mapOf(SINGLE to element.textContent)
                    else
                        element.childNodes.elements().associate {
                            it.getAttribute("quantity") to it.textContent
                        }
                Text(element.getAttribute("name"), forms)
            }

    private fun NodeList.elements(): List<Element> =
        (0 until length).map(::item).filterIsInstance<Element>()

    /** @param problems what is wrong with a text in a language, compared to the English one */
    private fun assertNone(problems: (locale: Locale, text: Text, english: Text) -> List<String>) {
        val found = languages.flatMap { (folder, texts) ->
            texts.flatMap { text ->
                val original = english[text.name] ?: return@flatMap emptyList()
                problems(localeOf(folder), text, original).map { "$folder, ${text.name}: $it" }
            }
        }
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun `every language has a name and not only a code`() {
        val unknown =
            languages.keys.map(::localeOf).filter {
                it.ownName.equals(it.toLanguageTag(), ignoreCase = true)
            }
        assertEquals(emptyList<Locale>(), unknown)
    }

    @Test
    fun `every translation belongs to an English text`() {
        val lost = languages.flatMap { (folder, texts) ->
            texts.filter { it.isPlural != english[it.name]?.isPlural }.map { "$folder, ${it.name}" }
        }
        assertEquals(emptyList<String>(), lost)
    }

    @Test
    fun `nothing that Selkie puts into a text gets lost`() = assertNone { locale, text, english ->
        val values = valuesFor(english.forms.values.last())
        text.forms.mapNotNull { (quantity, form) ->
            // Then nobody fills it in, and a percent sign is only a percent sign.
            if (values.isEmpty()) {
                return@mapNotNull if (PLACEHOLDER in form) "\"$form\" has a placeholder" else null
            }
            // If a form is only there for a single number, a word can stand for it.
            val needed =
                if (locale.isForOneNumber(quantity)) values.filterNot { it is Int } else values
            val filled =
                try {
                    String.format(Locale.ROOT, form, *values.toTypedArray())
                } catch (e: IllegalFormatException) {
                    return@mapNotNull "\"$form\" cannot be filled in, $e"
                }
            val missing = needed.count { it.toString() !in filled }
            if (missing == 0) null else "\"$form\" has too few placeholders"
        }
    }

    // They stand in for every language that is not finished. In some of those, 21 has the form of
    // 1.
    @Test
    fun `all forms of an English plural have the number`() {
        fun hasNumber(form: String) = PLACEHOLDER.findAll(form).any { it.groupValues[2] == "d" }

        val incomplete =
            english.values.filter { text ->
                text.isPlural && text.forms.values.map(::hasNumber).distinct().size > 1
            }
        assertEquals(emptyList<String>(), incomplete.map(Text::name))
    }

    @Test
    fun `plurals have all forms of the language`() = assertNone { locale, text, _ ->
        val missing = if (text.isPlural) locale.neededForms - text.forms.keys else emptySet()
        missing.map { "the form \"$it\" is missing" }
    }

    /** Something for each placeholder that can be found again. */
    private fun valuesFor(text: String): List<Any> {
        val placeholders = PLACEHOLDER.findAll(text).toList()
        val types =
            placeholders.withIndex().associate { (index, placeholder) ->
                val (position, type) = placeholder.destructured
                (position.toIntOrNull() ?: (index + 1)) to type
            }
        return types.toSortedMap().map { (position, type) ->
            if (type == "d") 700 + position else "<$position>"
        }
    }

    private fun localeOf(folder: String): Locale =
        Locale.forLanguageTag(
            folder
                .removePrefix("values")
                .removePrefix("-")
                .removePrefix("b+")
                .replace("-r", "-")
                .replace('+', '-')
                .ifEmpty { "en-US" },
        )

    private val Locale.neededForms: Set<String>
        get() {
            val rules = PluralRules.forLocale(this)
            return (0..1000).map { rules.select(it.toDouble()) }.toSet()
        }

    private fun Locale.isForOneNumber(quantity: String): Boolean =
        PluralRules.forLocale(this).getUniqueKeywordValue(quantity) != PluralRules.NO_UNIQUE_VALUE

    private companion object {
        const val SINGLE = "single"

        /** Such as `%s`, `%1$d` or `%,d`. */
        val PLACEHOLDER = Regex("""%(?:(\d+)\$)?,?([sd])""")
    }
}
