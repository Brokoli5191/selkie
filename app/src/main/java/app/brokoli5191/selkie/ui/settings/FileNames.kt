package app.brokoli5191.selkie.ui.settings

import app.brokoli5191.selkie.download.OutputTemplate
import java.text.Normalizer
import java.util.Locale

/** Why yt-dlp or Selkie cannot use a template for file names. */
internal sealed interface TemplateProblem {
    /** Somebody made a mistake in the language of yt-dlp. */
    data class Unreadable(val part: String) : TemplateProblem

    data object NoTitle : TemplateProblem

    /** Some titles are longer than a name on Android can be, and yt-dlp adds something to them. */
    data object NoLimit : TemplateProblem

    /** Of a link to a file, the ID can be the whole address. */
    data object NoIdLimit : TemplateProblem

    data object NoExtension : TemplateProblem

    /** Selkie only finds what is saved below its own folder. */
    data object LeavesFolder : TemplateProblem
}

/** What has to be changed before [template] can be used. */
internal fun templateProblem(template: String): TemplateProblem? {
    unreadablePart(template)?.let {
        return TemplateProblem.Unreadable(it)
    }
    val fields = Field.findAll(template)
    val titles = fields.filter { Title.containsMatchIn(it.name) }
    return when {
        titles.none() -> TemplateProblem.NoTitle
        titles.any { !it.isShort(OutputTemplate.MAX_TITLE_BYTES) } -> TemplateProblem.NoLimit
        // A field that can also be the title has the limit of titles.
        fields.any { it.isIdAlone && !it.isShort(OutputTemplate.MAX_ID_BYTES) } ->
            TemplateProblem.NoIdLimit
        !template.endsWith(OutputTemplate.EXTENSION) -> TemplateProblem.NoExtension
        template.startsWith('/') || template.startsWith('~') || ".." in template.split('/') ->
            TemplateProblem.LeavesFolder
        else -> null
    }
}

/** Everything else that begins with a percent sign is no field for yt-dlp and stays as it is. */
private fun unreadablePart(template: String): String? {
    val rest = Field.replace(template) { " ".repeat(it.value.length) }
    val start = rest.indexOf("%(")
    return if (start < 0) null else template.drop(start).takeWhile { it != ' ' }
}

/**
 * The name that [template] makes of a video, or null if it needs something that [video] does not
 * have.
 *
 * @param video its fields by the names that yt-dlp has for them
 * @param isPlain whether the fields may only have simple characters
 */
internal fun exampleName(template: String, video: Map<String, String>, isPlain: Boolean): String? {
    if (unreadablePart(template) != null) return null
    val fields =
        Field.findAll(template).toList().map { field ->
            field.range to if (field.value == "%%") "%" else field.write(video[field.name], isPlain)
        }
    if (fields.any { (_, text) -> text == null }) return null
    return fields.asReversed().fold(template) { name, (range, text) ->
        name.replaceRange(range, text.orEmpty())
    }
}

/** Where a video goes if there are subfolders, for example "Download/Selkie/Youtube/Songs". */
internal fun exampleFolder(
    place: String,
    website: String?,
    playlist: String?,
    isPlain: Boolean,
): String =
    listOfNotNull(place, website, if (isPlain) playlist?.plain() else playlist).joinToString("/")

/** `%(title).200B`: a name, then the width, the limit and the way to write it. */
private val Field =
    Regex("""%%|%\(([^)]*)\)([#0\-+ ]*\d*)(?:\.(\d+))?([diouxXeEfFgGcrsaljhqBUDS])""")

private val MatchResult.name: String
    get() = groupValues[1]

private val MatchResult.limit: Int?
    get() = groupValues[3].toIntOrNull()

/** Not the title of a playlist or of a chapter. */
private val Title = Regex("""(?<![\w.])(?:full)?title(?!\w)""")

/** Not the ID of a playlist or of a channel. */
private val Id = Regex("""(?<![\w.])(?:display_)?id(?!\w)""")

/** The title or the ID, maybe with the characters to take of it, as in `%(title.:40)s`. */
private val TitleOrId =
    Regex(
        """(?<![\w.])(?:(?:full)?title|(?:display_)?id)(?!\w)(?:\.(-?\d*):(-?\d*)(?![-\d:]))?""",
    )

private val MatchResult.isIdAlone: Boolean
    get() = Id.containsMatchIn(name) && !Title.containsMatchIn(name)

/** `B` counts bytes. Everything else counts characters, and one of them can have four. */
private fun MatchResult.isShort(maxBytes: Int): Boolean {
    val maxCharacters = maxBytes / BYTES_PER_CHARACTER
    val max = if (groupValues[4] == "B") maxBytes else maxCharacters
    if (limit?.let { it <= max } == true) return true
    // After `&` and `|` stands what is written instead of the value.
    val values = TitleOrId.findAll(name.substringBefore('&').substringBefore('|')).toList()
    return values.isNotEmpty() &&
        values.all { value -> value.mostCharacters?.let { it <= maxCharacters } == true }
}

/** How long a slice can get, or null if that depends on how long the whole text is. */
private val MatchResult.mostCharacters: Int?
    get() {
        val start = groupValues[1].toIntOrNull()
        val end = groupValues[2].toIntOrNull()
        val from = start ?: 0
        return listOfNotNull(
                // Up to a place counted from the front.
                end?.takeIf { it >= 0 }?.let { it - from.coerceAtLeast(0) },
                // The last ones, and maybe not all of them.
                if (from < 0) -from else null,
                if (from < 0 && end != null && end < 0) end - from else null,
            )
            .minOrNull()
            ?.coerceAtLeast(0)
    }

private const val BYTES_PER_CHARACTER = 4

private fun MatchResult.write(value: String?, isPlain: Boolean): String? {
    if (value == null) return null
    val width = groupValues[2]
    return when (groupValues[4]) {
        "d" -> value.toLongOrNull()?.let { format("%${width}d", it) }
        "B" -> format("%${width}s", value.firstBytes(limit).plainIf(isPlain))
        "s",
        "S" -> format("%${width}s", value.plainIf(isPlain).let { it.take(limit ?: it.length) })
        else -> null
    }
}

/** Null for combinations that only yt-dlp knows. */
private fun format(format: String, value: Any): String? = runCatching {
    format.format(Locale.ROOT, value)
}
    .getOrNull()

private fun String.firstBytes(limit: Int?): String {
    val bytes = encodeToByteArray()
    if (limit == null || bytes.size <= limit) return this
    return bytes.decodeToString(endIndex = limit).trimEnd('\uFFFD')
}

private fun String.plainIf(isPlain: Boolean): String = if (isPlain) plain() else this

/** About what yt-dlp makes of a text with `--restrict-filenames`. */
private fun String.plain(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD)
        .replace(Regex("""\p{M}"""), "")
        .replace(Regex("""[^A-Za-z0-9.\-_]+"""), "_")
        .trim('_')
