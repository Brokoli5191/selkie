package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.gallery.PostPart
import java.text.Normalizer

/**
 * Names the files of a post the way yt-dlp names a video, so that both look the same in a folder.
 * Templates of the user are written for yt-dlp, and gallery-dl does not understand them.
 */
class PostNames(private val info: MediaInfo, private val preferences: DownloadPreferences) {
    /** The path below the folder for this type of files, without an extension. */
    fun pathOf(part: PostPart): String {
        val folder = if (preferences.folderPerWebsite) clean(info.extractor) + "/" else ""
        val hasNoId = info.id.isEmpty() || preferences.outputTemplate == OutputTemplate.TITLE
        val id = if (hasNoId) "" else " [${clean(info.id).cutTo(OutputTemplate.MAX_ID_BYTES)}]"
        // With zeros in front, so that file managers put them in the right order.
        val number =
            if (part.siblings < 2) ""
            else " " + "${part.position}".padStart("${part.siblings}".length, '0')
        val title = clean(info.title).cutTo(OutputTemplate.MAX_TITLE_BYTES)
        return folder + title.trimEnd() + id + number
    }

    private fun clean(text: String): String =
        (if (preferences.restrictFilenames) text.toPlainCharacters() else text.toFileCharacters())
            .ifEmpty { "_" }
}

/** Looks almost the same, but every file system accepts it. */
private fun String.toFileCharacters(): String {
    val text = StringBuilder()
    for (char in this) {
        when (char) {
            '/' -> text.append('\u29F8')
            '\\' -> text.append('\u29F9')
            // Their counterparts for Chinese and Japanese texts are wider and have no meaning.
            in "\"*:<>?|" -> text.append(char + 0xFEE0)
            '\n',
            '\t' -> text.append(' ')

            else -> if (!char.isISOControl()) text.append(char)
        }
    }
    // A name with a dot at the beginning would be a hidden file.
    return text.trimStart(' ', '.').toString().trimEnd()
}

private fun String.toPlainCharacters(): String =
    Normalizer.normalize(replace("ß", "ss"), Normalizer.Form.NFKD)
        .replace(ACCENTS, "")
        .replace(SPECIAL, "_")
        .trim('_', '.')

private val ACCENTS = Regex("\\p{M}+")
private val SPECIAL = Regex("[^A-Za-z0-9.-]+")

/** Cuts between two characters, some of which consist of two halves. */
private fun String.cutTo(maxBytes: Int): String {
    var bytes = 0
    var end = 0
    while (end < length) {
        val next = offsetByCodePoints(end, 1)
        bytes += substring(end, next).encodeToByteArray().size
        if (bytes > maxBytes) break
        end = next
    }
    return substring(0, end)
}
