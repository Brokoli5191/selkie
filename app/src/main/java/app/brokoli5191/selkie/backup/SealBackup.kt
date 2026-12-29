package app.brokoli5191.selkie.backup

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import app.brokoli5191.selkie.download.tidied
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.media.MediaType
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * What somebody can export from Seal. Selkie writes its own templates in the same way, so that each
 * of the two apps can read what comes from the other.
 *
 * A list is null if it is no part of the export. Seal writes either [templates] and [shortcuts]
 * together or only the [downloadHistory].
 */
@Serializable
data class SealBackup(
    val templates: List<CommandTemplate>? = null,
    val shortcuts: List<OptionShortcut>? = null,
    /** The oldest first, but all songs before all videos. */
    val downloadHistory: List<SealDownload>? = null,
) {
    fun write(): String = Format.encodeToString(this)

    /** Null if there is nothing about commands in it. */
    val commands: SavedCommands?
        get() =
            if (templates == null && shortcuts == null) null
            else SavedCommands(templates.orEmpty(), shortcuts.orEmpty())

    /** The same as one of Selkie's own backups. */
    fun toBackup(): Backup =
        Backup(
            commands = commands,
            // Only the IDs tell which one is the latest. Seal counts them upwards.
            history =
                downloadHistory?.let { all ->
                    SavedHistory(all.sortedByDescending { it.id }.map { it.toEntry() })
                },
        )

    companion object {
        private val Format = Json { prettyPrint = true }

        /**
         * Takes what it can get: fields that nobody knows are ignored, and entries that say nothing
         * are left out.
         *
         * @return null if [text] is something else
         */
        fun read(text: String): SealBackup? {
            val content =
                try {
                    Format.parseToJsonElement(text)
                } catch (_: SerializationException) {
                    return null
                }
            val backup =
                when (content) {
                    is JsonObject ->
                        SealBackup(
                            templates = content.list("templates") { it.toTemplate() },
                            shortcuts = content.list("shortcuts") { it.toShortcut() },
                            downloadHistory = content.list("downloadHistory") { it.toDownload() },
                        )
                    // Until the beginning of 2023, an export was nothing but a list of templates.
                    is JsonArray -> SealBackup(content.entries { it.toTemplate() }.ifEmpty { null })
                    is JsonPrimitive -> SealBackup()
                }
            return backup.takeIf { it != SealBackup() }
        }

        /**
         * The other way in which Seal exports its history: nothing but the links, one in each line.
         *
         * @return null if there is anything else in [text]
         */
        fun readLinks(text: String): List<String>? {
            val lines = text.lineSequence().map(String::trim).filter(String::isNotEmpty)
            return if (lines.any() && lines.all(LINK::matches)) lines.toList() else null
        }

        private val LINK = Regex("https?://\\S+")
    }
}

/** Something in the history of Seal. If a download has several files, each has its own entry. */
@Serializable
data class SealDownload(
    val id: Int,
    val videoTitle: String,
    val videoAuthor: String,
    val videoUrl: String,
    val thumbnailUrl: String,
    /** A path, or a `content:` link if the file is on an SD card. */
    val videoPath: String,
    /** The name that yt-dlp has for the website. */
    val extractor: String = "Unknown",
)

private fun SealDownload.toEntry() =
    HistoryEntry(
        title = videoTitle,
        uploader = videoAuthor,
        url = videoUrl,
        thumbnailUrl = thumbnailUrl,
        website = extractor,
        files =
            if (videoPath.isEmpty()) emptyList()
            else
                listOf(
                    HistoryFile(
                        path = videoPath,
                        type = MediaType.ofFile(videoPath) ?: MediaType.Video,
                    ),
                ),
    )

private fun <T : Any> JsonObject.list(name: String, read: (JsonObject) -> T?): List<T>? =
    (get(name) as? JsonArray)?.entries(read)

private fun <T : Any> JsonArray.entries(read: (JsonObject) -> T?): List<T> = mapNotNull {
    (it as? JsonObject)?.let(read)
}

/** Seal also takes what only works in a shell, so it becomes what Selkie would have saved. */
private fun JsonObject.toTemplate(): CommandTemplate? {
    val template = text("template").tidied()
    if (template.isEmpty()) return null
    return CommandTemplate(
        id = value("id")?.intOrNull ?: 0,
        // Nobody could find it in a list without a name.
        name = text("name").ifBlank { template.lineSequence().first() },
        template = template,
    )
}

private fun JsonObject.toShortcut(): OptionShortcut? {
    val option = text("option").trim()
    return if (option.isEmpty()) null else OptionShortcut(value("id")?.longOrNull ?: 0, option)
}

private fun JsonObject.toDownload(): SealDownload? {
    val title = text("videoTitle")
    val url = text("videoUrl")
    val path = text("videoPath")
    if (title.isBlank() && url.isBlank() && path.isBlank()) return null
    return SealDownload(
        id = value("id")?.intOrNull ?: 0,
        videoTitle = title,
        videoAuthor = text("videoAuthor"),
        videoUrl = url,
        thumbnailUrl = text("thumbnailUrl"),
        videoPath = path,
        extractor = text("extractor").ifBlank { "Unknown" },
    )
}

private fun JsonObject.value(name: String): JsonPrimitive? = get(name) as? JsonPrimitive

private fun JsonObject.text(name: String): String = value(name)?.contentOrNull.orEmpty()
