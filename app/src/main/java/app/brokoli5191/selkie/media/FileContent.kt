package app.brokoli5191.selkie.media

import java.io.File

/**
 * The usual ending for a file with this content, or null if it is nothing that Selkie saves. For
 * files of which nobody says what they are.
 */
fun File.extensionByContent(): String? {
    val start = ByteArray(BYTES_TO_TELL)
    val length = inputStream().use { it.read(start) }
    return extensionOf(start.copyOf(maxOf(length, 0)))
}

/** The names of the formats stand in the first few bytes. */
private const val BYTES_TO_TELL = 64

/** @param start the first bytes of a file */
internal fun extensionOf(start: ByteArray): String? {
    // One character for each byte.
    val text = String(start, Charsets.ISO_8859_1)
    fun has(mark: String, position: Int = 0) = text.startsWith(mark, position)
    fun hasBrand(vararg brands: String) = brands.any { has(it, 8) }
    return when {
        has("\u00FF\u00D8\u00FF") -> "jpg"
        has("\u0089PNG") -> "png"
        has("GIF8") -> "gif"
        has("RIFF") ->
            when {
                hasBrand("WEBP") -> "webp"
                hasBrand("WAVE") -> "wav"
                hasBrand("AVI ") -> "avi"
                else -> null
            }

        has("ftyp", 4) ->
            when {
                hasBrand("avif", "avis") -> "avif"
                hasBrand("hei", "hev") -> "heic"
                // Any kind of picture. Which one it is stands further back.
                hasBrand("mif1", "msf1") -> if ("avif" in text) "avif" else "heic"
                hasBrand("M4A ", "M4B ") -> "m4a"
                hasBrand("qt  ") -> "mov"
                hasBrand("3g") -> "3gp"
                else -> "mp4"
            }

        // Both are Matroska.
        has("\u001AE\u00DF\u00A3") -> if ("webm" in text) "webm" else "mkv"
        has("FLV") -> "flv"
        has("OggS") -> if ("OpusHead" in text) "opus" else "ogg"
        has("fLaC") -> "flac"
        has("ID3") || text.isSound("\u00FB\u00FA\u00F3\u00F2") -> "mp3"
        text.isSound("\u00F1\u00F9") -> "aac"
        else -> null
    }
}

/** Music without tags has no name for its format, only a second byte that no other one has. */
private fun String.isSound(formats: String): Boolean =
    length > 1 && this[0] == '\u00FF' && this[1] in formats
