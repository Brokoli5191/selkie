package app.brokoli5191.selkie.storage

/**
 * Finds a name for every file that is not taken yet, by adding a number like browsers do. Files
 * that belong together get the same number, so that players still find the subtitles of a video.
 *
 * @param paths relative to the target folder, in the order in which they are saved
 * @param isTaken tells whether there is a file with this path already
 * @return the new path for each of [paths]
 */
fun freeNames(paths: List<String>, isTaken: (String) -> Boolean): Map<String, String> {
    val groups = paths.groupBy { path -> path.stem(among = paths) }
    return buildMap {
        for ((stem, members) in groups) {
            val number =
                generateSequence(0) { it + 1 }
                    .first { n -> members.none { isTaken(it.numbered(stem, n)) } }
            members.forEach { put(it, it.numbered(stem, number)) }
        }
    }
}

private fun String.numbered(stem: String, number: Int): String =
    if (number == 0) this else "$stem ($number)" + removePrefix(stem)

/**
 * The path without the extension. For `Clip.en.vtt` this is `Clip` if there is a `Clip.mp4` too.
 */
private fun String.stem(among: List<String>): String {
    val own = withoutExtension()
    return among
        .map { it.withoutExtension() }
        .filter { own.startsWith("$it.") }
        .minByOrNull(String::length) ?: own
}

private fun String.withoutExtension(): String {
    val dot = lastIndexOf('.')
    return if (dot > lastIndexOf('/') + 1) substring(0, dot) else this
}
