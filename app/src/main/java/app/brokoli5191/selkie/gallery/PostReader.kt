package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.net.toHttpsUrl
import kotlin.math.roundToInt
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Reads what `gallery-dl --resolve-json` says about a link.
 *
 * The answer is one list, with an entry for every post, every file and every error. Each file
 * repeats all that is known about its post, which makes a megabyte for a few pictures. That is why
 * only one entry at a time is in the memory.
 *
 * Every website has other names for the same things, and none of them is certain to be there.
 */
class PostReader(private val link: String) {
    private val entries = JsonElements(::read)
    private val files = mutableListOf<File>()
    private val counters = mutableMapOf<String, Int>()
    private val mutableErrors = mutableListOf<String>()

    /** The names of the post, taken from the first entry about it. */
    private var post: JsonObject = JsonObject(emptyMap())

    /** What went wrong, in the format of the log. */
    val errors: String
        get() = mutableErrors.joinToString("\n")

    private class File(val type: MediaType, val page: String, val number: Int, val data: JsonObject)

    /** Takes the next line of the answer. */
    fun add(line: String) = entries.add(line)

    /** The post, or null if there is nothing in it that can be downloaded. */
    fun result(): Post? {
        val first = files.firstOrNull() ?: return null
        val website =
            Websites.nameOf(post.text("category") ?: first.data.text("category").orEmpty())
        // gallery-dl says of a story who has posted it, or in which highlight it is, but not which
        // one it is. All stories of a person would be the same.
        val isStory = website == "Instagram" && post.text("type") in STORIES
        val id =
            if (isStory) files.singleOrNull()?.data?.text("shortcode")
            else post.id() ?: first.data.id()
        val siblings = files.groupingBy { it.type }.eachCount()
        val positions = mutableMapOf<MediaType, Int>()
        val author = post.author()
        return Post(
            website = website,
            id = id.orEmpty(),
            title =
                post.title()
                    // Without an ID, nothing else would tell its files from those of other posts.
                    ?: first.data.text("filename").takeIf { id == null && !isStory }
                    ?: author
                    ?: website,
            author = author.orEmpty(),
            url = files.map { it.page }.distinct().singleOrNull() ?: link,
            parts =
                files.map { file ->
                    val position = positions.merge(file.type, 1, Int::plus) ?: 1
                    file.toPart(website, position, siblings.getValue(file.type))
                },
            isCut = counters.values.any { it >= GalleryDlArguments.MAX_PARTS },
        )
    }

    private fun read(text: String) {
        val entry =
            try {
                Json.parseToJsonElement(text) as? JsonArray ?: return
            } catch (_: SerializationException) {
                return
            }
        when ((entry.getOrNull(0) as? JsonPrimitive)?.intOrNull) {
            POST -> (entry.getOrNull(1) as? JsonObject)?.let { if (post.isEmpty()) post = it }

            FILE -> {
                val url = (entry.getOrNull(1) as? JsonPrimitive)?.contentOrNull ?: return
                readFile(url, entry.getOrNull(2) as? JsonObject ?: JsonObject(emptyMap()))
            }

            ERROR -> {
                val error = entry.getOrNull(1) as? JsonObject ?: return
                mutableErrors += "[gallery-dl][error] " + error.asInLog()
            }
        }
    }

    private fun readFile(url: String, data: JsonObject) {
        val page = data.text(PAGE)?.takeIf(String::isWebAddress) ?: link
        // Everything counts, also what Selkie does not offer, such as texts.
        val number = counters.merge(page, 1, Int::plus) ?: 1
        val type = typeOf(url, data) ?: return
        if (post.isEmpty()) post = data
        files += File(type, page, number, JsonObject(data + (ADDRESS to JsonPrimitive(url))))
    }

    private fun typeOf(url: String, data: JsonObject): MediaType? {
        if (url.startsWith("text:")) return null
        val extension = data.text("extension")
        if (extension != null) return MediaType.ofFile("file.$extension")
        val kind = data.text("type").orEmpty().lowercase()
        return when {
            url.startsWith("ytdl:") || kind.startsWith("video") -> MediaType.Video
            kind.startsWith("audio") -> MediaType.Audio
            kind.startsWith("image") || kind.startsWith("photo") -> MediaType.Image
            else -> null
        }
    }

    private fun File.toPart(website: String, position: Int, siblings: Int): PostPart {
        val url = data.text(ADDRESS).orEmpty()
        val preview =
            when (type) {
                MediaType.Image -> Websites.previewOf(url)
                MediaType.Video ->
                    listOf("thumbnail", "preview", "thumbnail_url").firstNotNullOfOrNull(data::text)
                MediaType.Audio -> null
            }
        // All others count in seconds.
        val second = if (website == "Pinterest") 1000 else 1
        return PostPart(
            type = type,
            page = page,
            number = number,
            position = position,
            siblings = siblings,
            previewUrl = preview?.takeIf(String::isWebAddress).toHttpsUrl(),
            width = data.number("width")?.toInt(),
            height = data.number("height")?.toInt(),
            duration =
                data
                    .number("duration")
                    ?.let { (it / second).roundToInt() }
                    ?.takeIf { it in 1 until SECONDS_PER_DAY },
            size = (data.number("size") ?: data.number("filesize"))?.toLong(),
        )
    }

    companion object {
        /** The name under which [GalleryDlArguments] asks for the page of each file. */
        const val PAGE = "selkie_page"
        private const val ADDRESS = "selkie_address"
        private const val SECONDS_PER_DAY = 24 * 60 * 60
        private val STORIES = setOf("story", "highlight")

        private const val ERROR = -1
        private const val POST = 2
        private const val FILE = 3
    }
}

/**
 * What a download would write into the log about the same error. [GalleryDlErrors] knows it from
 * there, and an answer only names the exception.
 *
 * @see app.brokoli5191.selkie.errors.GalleryDlErrors
 */
private fun JsonObject.asInLog(): String {
    val exception = text("error").orEmpty()
    val message = text("message").orEmpty()
    return when (exception) {
        "AbortExtraction" -> message
        in CRASHES -> "An unexpected error occurred: $exception - $message"
        else -> listOf(exception, message).filter(String::isNotEmpty).joinToString(": ")
    }
}

/** What Python says if a website no longer answers as expected. */
private val CRASHES =
    setOf("AttributeError", "IndexError", "JSONDecodeError", "KeyError", "TypeError", "ValueError")

/** Cuts a JSON list into its elements while its lines are still coming in. */
internal class JsonElements(private val onElement: (String) -> Unit) {
    private val element = StringBuilder()
    private var depth = 0
    private var isInText = false
    private var isEscaped = false

    fun add(line: String) {
        for (char in line) {
            if (!isInText && (char == '[' || char == '{')) depth++
            if (depth > 1) element.append(char)
            when {
                isEscaped -> isEscaped = false
                isInText && char == '\\' -> isEscaped = true
                char == '"' -> isInText = !isInText
                !isInText && (char == ']' || char == '}') -> {
                    depth--
                    if (depth == 1) {
                        onElement(element.toString())
                        element.clear()
                    }
                }
            }
        }
    }
}

private fun String.isWebAddress(): Boolean = startsWith("https://") || startsWith("http://")

private fun JsonObject.text(key: String): String? = this[key].text()

private fun JsonElement?.text(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)

private fun JsonObject.number(key: String): Double? =
    text(key)?.toDoubleOrNull()?.takeIf { it >= 1 }

/** An album is more than its first picture, so its name and its ID come first. */
private val JsonObject.album: JsonObject?
    get() = this["album"] as? JsonObject

private fun JsonObject.id(): String? =
    album?.text("id") ?: ID_NAMES.firstNotNullOfOrNull(::text)?.takeIf { it != "0" }

private fun JsonObject.title(): String? {
    val text = album?.text("title") ?: TITLE_NAMES.firstNotNullOfOrNull(::text) ?: return null
    return text.withoutTags().lineSequence().map(String::trim).firstOrNull(String::isNotEmpty)
}

private fun JsonObject.author(): String? = AUTHOR_NAMES.firstNotNullOfOrNull { name ->
    when (val author = this[name]) {
        is JsonObject -> PERSON_NAMES.firstNotNullOfOrNull(author::text)
        else -> author.text()
    }
}

// The short code is what stands in the address on Instagram, and what yt-dlp takes for the ID.
private val ID_NAMES = listOf("post_shortcode", "id", "tweet_id", "post_id", "gallery_id")
private val TITLE_NAMES =
    listOf("title", "grid_title", "name", "desc", "content", "text", "description", "summary") +
        "caption"
private val AUTHOR_NAMES =
    listOf("author", "user", "pinner", "account", "owner", "creator", "username", "uploader") +
        listOf("blog_name", "artist")
private val PERSON_NAMES =
    listOf("uniqueId", "nick", "full_name", "display_name", "displayName", "screen_name", "name") +
        listOf("username", "handle", "nickname")

private val TAG = Regex("<[^>]*>")
private val BREAK = Regex("<(?:br|/p|/div|/h\\d)\\b[^>]*>", RegexOption.IGNORE_CASE)
private val ENTITY = Regex("&(#?\\w+);")
private val ENTITIES =
    mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

/** Some websites hand out their texts as HTML. */
private fun String.withoutTags(): String {
    if (!TAG.containsMatchIn(this)) return this
    return replace(BREAK, "\n").replace(TAG, "").replace(ENTITY) { match ->
        val name = match.groupValues[1]
        val code =
            when {
                name.startsWith("#x") -> name.drop(2).toIntOrNull(16)
                name.startsWith("#") -> name.drop(1).toIntOrNull()
                else -> null
            }
        ENTITIES[name]
            ?: code?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) }
            ?: match.value
    }
}
