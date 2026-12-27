package app.brokoli5191.selkie.storage

import app.brokoli5191.selkie.media.MediaType

/**
 * Finds a name for every file that is not taken yet, by adding a number like browsers do. Files
 * that belong together get the same number, so that players still find the subtitles of a video.
 *
 * @param paths relative to the target folder, in the order in which they are saved. A path that
 *   comes twice gets two names.
 * @param isTaken tells whether there is a file with this path already
 * @return the new paths in the same order
 */
fun freeNames(paths: List<String>, isTaken: (String) -> Boolean): List<String> {
    val originals = paths.mapTo(mutableSetOf(), String::lowercase)
    val repetitions = mutableMapOf<String, Int>()
    val groups =
        paths.indices.groupBy { i ->
            val repetition = repetitions.getOrElse(paths[i].lowercase()) { 0 }
            repetitions[paths[i].lowercase()] = repetition + 1
            paths[i].stem(among = paths) to repetition
        }
    // The shared storage of Android makes no difference between upper and lower case.
    val given = mutableSetOf<String>()
    val names = paths.toMutableList()
    for ((group, members) in groups) {
        val (stem) = group
        val number =
            generateSequence(0) { it + 1 }
                .first { n ->
                    members.none { i ->
                        val name = paths[i].numbered(stem, n)
                        val key = name.lowercase()
                        isTaken(name) || key in given || n > 0 && key in originals
                    }
                }
        for (i in members) {
            names[i] = paths[i].numbered(stem, number)
            given += names[i].lowercase()
        }
    }
    return names
}

private fun String.numbered(stem: String, number: Int): String =
    if (number == 0) this else "$stem ($number)" + removePrefix(stem)

/**
 * The path without the extension. For `Clip.en.vtt` this is `Clip` if there is a `Clip.mp4` too.
 */
private fun String.stem(among: List<String>): String {
    val own = withoutExtension()
    if (MediaType.ofFile(this) != null) return own
    return among
        .filter { MediaType.ofFile(it) != null }
        .map { it.withoutExtension() }
        .filter { own == it || own.startsWith("$it.") }
        .maxByOrNull(String::length) ?: own
}

private fun String.withoutExtension(): String {
    val dot = lastIndexOf('.')
    return if (dot > lastIndexOf('/') + 1) substring(0, dot) else this
}
