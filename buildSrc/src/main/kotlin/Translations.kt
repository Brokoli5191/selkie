import java.io.File
import java.io.StringWriter
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.options.Option
import org.gradle.work.DisableCachingByDefault
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * The texts of the app in all languages.
 *
 * @param files the files with texts. `values` is the folder of the English ones, `values-fr` the
 *   one of the French.
 */
class Translations(files: Iterable<File>) {
    private val folders = files.sorted().groupBy { it.parentFile.name }
    private val english = folders["values"].orEmpty().associate { it.name to textsIn(it) }
    private val names = english.values.flatMap { it.keys }

    /** Where the texts of each language are, except for the English ones. */
    private val folderOf: Map<String, String> =
        folders.keys.mapNotNull { folder -> languageOf(folder)?.let { it to folder } }.toMap()

    private val translated: Map<String, Set<String>> =
        folderOf.mapValues { (_, folder) ->
            folders.getValue(folder).flatMap { textsIn(it).keys }.toSet()
        }

    /** How much of the app there is in each language, in percent. */
    val shares: Map<String, Int> =
        buildMap {
            put(ENGLISH, 100)
            for (language in translated.keys.sorted()) {
                val known = namesIn(language)
                put(language, shareOf(names.count(known::contains)))
            }
        }

    /**
     * The languages that get into the app, with their shares. Android would even prefer one with a
     * few texts to another one that the user speaks and that is complete.
     */
    val ready: Map<String, Int> = run {
        val half = shares.filterValues { it >= HALF }.keys
        // Brazil also needs what is there for all who speak Portuguese.
        val general = half.map { it.substringBefore('-') }
        shares.filterKeys { it in half || it in general }
    }

    /** The same languages the way Android's tools call them, for example `pt-rBR`. */
    val readyQualifiers: Set<String> =
        ready.keys.mapNotNull(folderOf::get).map { it.removePrefix("values-") }.toSet()

    /** 100 only if nothing is missing, and 0 only if everything is. */
    private fun shareOf(count: Int): Int =
        if (count == 0) 0 else (count * 100 / names.size).coerceAtLeast(1)

    /** The English texts that a language does not have yet, sorted by the files they are in. */
    fun missingIn(language: String): Map<String, List<String>> {
        val known = namesIn(language)
        return english
            .mapValues { (_, texts) -> texts.filterKeys { it !in known }.values.map(::xmlOf) }
            .filterValues(List<String>::isNotEmpty)
    }

    /**
     * Somebody from Brazil also gets what is only there for all who speak Portuguese, and somebody
     * from Great Britain everything.
     */
    private fun namesIn(language: String): Set<String> {
        val general = language.substringBefore('-')
        return if (general == "en") names.toSet()
        else translated[language].orEmpty() + translated[general].orEmpty()
    }

    companion object {
        /** resources.properties says the same. */
        private const val ENGLISH = "en-US"

        private const val HALF = 50

        /** `values-fr`, `values-pt-rBR` or `values-b+sr+Latn`. */
        private val FOLDER = Regex("""values-(?:([a-z]{2,3})(?:-r(\w+))?|b\+([\w+]+))""")

        /** Null if the folder is there for something else, for example `values-night`. */
        fun languageOf(folder: String): String? {
            val (language, region, tag) = FOLDER.matchEntire(folder)?.destructured ?: return null
            if (tag.isNotEmpty()) return tag.replace('+', '-')
            return if (region.isEmpty()) language else "$language-$region"
        }

        private fun textsIn(file: File): Map<String, Element> =
            DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(file)
                .documentElement
                .let { root -> (0 until root.childNodes.length).map(root.childNodes::item) }
                .filterIsInstance<Element>()
                .filter { it.tagName == "string" || it.tagName == "plurals" }
                .filter { it.getAttribute("translatable") != "false" }
                .associateBy { it.getAttribute("name") }

        /** The text together with the comments above it. */
        private fun xmlOf(text: Element): String {
            val above = generateSequence(text.previousSibling, Node::getPreviousSibling)
            val comments =
                above.takeWhile { it !is Element }.filter { it.nodeType == Node.COMMENT_NODE }
            val xml = StringWriter()
            val writer = TransformerFactory.newInstance().newTransformer()
            writer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes")
            for (node in comments.toList().reversed() + text) {
                if (xml.buffer.isNotEmpty()) xml.append("\n    ")
                writer.transform(DOMSource(node), StreamResult(xml))
            }
            return xml.toString()
        }
    }
}

/** Counts the texts of the languages in the app, which shows the shares where one is chosen. */
@CacheableTask
abstract class CountTranslations : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val texts: ConfigurableFileCollection

    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun count() {
        val lines =
            Translations(texts).ready.map { (language, share) ->
                """    <translation language="$language" percent="$share" />"""
            }
        outputDirectory.file("xml/translations.xml").get().asFile.run {
            parentFile.mkdirs()
            writeText(
                """<?xml version="1.0" encoding="utf-8"?>""" +
                    lines.joinToString("\n", prefix = "\n<translations>\n", postfix = "\n</translations>\n"),
            )
        }
    }
}

/** `./gradlew :app:missingTexts --language fr` prints what is only there in English. */
@DisableCachingByDefault(because = "It only prints something")
abstract class MissingTexts : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val texts: ConfigurableFileCollection

    @get:Input
    @get:Option(option = "language", description = "For example fr or pt-BR")
    abstract val language: Property<String>

    @TaskAction
    fun print() {
        val missing = Translations(texts).missingIn(language.get())
        for ((file, texts) in missing) {
            println("$file\n")
            texts.forEach { println("    $it") }
            println()
        }
        println("${missing.values.sumOf(List<String>::size)} texts are missing.")
    }
}
