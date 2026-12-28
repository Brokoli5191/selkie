import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class TranslationsTest {
    private val resources = Files.createTempDirectory("texts").toFile()

    @AfterTest
    fun cleanUp() {
        resources.deleteRecursively()
    }

    private fun write(path: String, content: String) {
        val file = resources.resolve(path)
        file.parentFile.mkdirs()
        file.writeText("<resources>\n$content\n</resources>")
    }

    private fun texts(vararg names: String) =
        names.joinToString("\n") { """<string name="$it">$it</string>""" }

    private fun translations() = Translations(resources.walk().filter(File::isFile).toList())

    @Test
    fun `counts how much of the app is translated`() {
        write("values/strings.xml", texts("a", "b"))
        write("values/strings_home.xml", texts("c"))
        write("values-de/strings.xml", texts("a", "b", "c"))
        write("values-fr/strings.xml", texts("c"))

        assertEquals(mapOf("en-US" to 100, "de" to 100, "fr" to 33), translations().shares)
    }

    @Test
    fun `nothing is complete as long as one text is missing`() {
        val names = List(1000) { "text$it" }.toTypedArray()
        write("values/strings.xml", texts(*names))
        write("values-fr/strings.xml", texts(*names.drop(1).toTypedArray()))
        write("values-it/strings.xml", texts(names.first()))
        write("values-pl/strings.xml", "")

        val shares = translations().shares
        assertEquals(99, shares["fr"])
        assertEquals(1, shares["it"])
        assertEquals(0, shares["pl"])
    }

    @Test
    fun `names and what no longer exists do not count`() {
        val name = """<string name="app_name" translatable="false">Selkie</string>"""
        write("values/strings.xml", texts("a", "b") + name)
        write("values-de/strings.xml", texts("a", "b"))
        write("values-fr/strings.xml", texts("a", "gone"))

        assertEquals(mapOf("en-US" to 100, "de" to 100, "fr" to 50), translations().shares)
    }

    @Test
    fun `a country has the texts of its language as well`() {
        write("values/strings.xml", texts("a", "b"))
        write("values-pt/strings.xml", texts("a"))
        write("values-pt-rBR/strings.xml", texts("b"))

        assertEquals(mapOf("en-US" to 100, "pt" to 50, "pt-BR" to 100), translations().shares)
    }

    @Test
    fun `a language gets into the app as soon as half of it is there`() {
        write("values/strings.xml", texts("a", "b", "c", "d"))
        write("values-de/strings.xml", texts("a", "b", "c", "d"))
        write("values-fr/strings.xml", texts("a"))
        write("values-zh-rTW/strings.xml", texts("a", "b"))
        write("values-b+sr+Latn/strings.xml", texts("a", "b", "c"))

        val expected = mapOf("en-US" to 100, "de" to 100, "sr-Latn" to 75, "zh-TW" to 50)
        assertEquals(expected, translations().ready)
        assertEquals(setOf("de", "b+sr+Latn", "zh-rTW"), translations().readyQualifiers)
    }

    @Test
    fun `a country brings its language along, but no other country`() {
        write("values/strings.xml", texts("a", "b", "c", "d"))
        write("values-pt/strings.xml", texts("a"))
        write("values-pt-rBR/strings.xml", texts("b"))
        write("values-pt-rPT/strings.xml", "")

        assertEquals(mapOf("en-US" to 100, "pt" to 25, "pt-BR" to 50), translations().ready)
        assertEquals(setOf("pt", "pt-rBR"), translations().readyQualifiers)
    }

    @Test
    fun `British English only needs the words that are different`() {
        write("values/strings.xml", texts("color", "size", "name"))
        write("values-en-rGB/strings.xml", texts("color"))

        assertEquals(mapOf("en-US" to 100, "en-GB" to 100), translations().ready)
        assertEquals(setOf("en-rGB"), translations().readyQualifiers)
    }

    @Test
    fun `lists what is missing, with the comments and the forms of the plural`() {
        write("values/strings.xml", texts("a"))
        write(
            "values/strings_home.xml",
            """
            <!-- Below the list -->
            <!-- %d is a number -->
            <plurals name="count">
                <item quantity="one">%d file</item>
                <item quantity="other">%d files &amp; more</item>
            </plurals>
            """
                .trimIndent() + texts("b"),
        )
        write("values-fr/strings.xml", texts("a", "b"))

        val expected =
            """
            <!-- Below the list -->
                <!-- %d is a number -->
                <plurals name="count">
                <item quantity="one">%d file</item>
                <item quantity="other">%d files &amp; more</item>
            </plurals>
            """
                .trimIndent()
        assertEquals(mapOf("strings_home.xml" to listOf(expected)), translations().missingIn("fr"))
        assertEquals(setOf("strings.xml", "strings_home.xml"), translations().missingIn("it").keys)
    }

    @Test
    fun `knows the languages by their folders`() {
        assertEquals("fr", Translations.languageOf("values-fr"))
        assertEquals("fil", Translations.languageOf("values-fil"))
        assertEquals("zh-TW", Translations.languageOf("values-zh-rTW"))
        assertEquals("sr-Latn", Translations.languageOf("values-b+sr+Latn"))
        for (folder in listOf("values", "values-night", "values-v31", "values-sw600dp", "xml")) {
            assertEquals(null, Translations.languageOf(folder), folder)
        }
    }
}
