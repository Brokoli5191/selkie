package app.brokoli5191.selkie.gallery

/** What gallery-dl reports while it downloads the parts of a post. */
sealed interface PostEvent {
    /** The next part begins. They come in the order of their numbers. */
    data object Begins : PostEvent

    /** @param bytesPerSecond null if it is not known */
    data class Progress(val percent: Int, val bytesPerSecond: Long?) : PostEvent

    /** @param path the complete file. Its extension can differ from what was announced. */
    data class Finished(val path: String) : PostEvent

    /** The reason stands in the log. */
    data object Failed : PostEvent
}

/** Lets gallery-dl print lines that can be told apart from its log, and reads them. */
object PostEvents {
    private const val MARK = "@selkie@ "

    /** Different for each file of a page, and the same when a download goes on after a stop. */
    const val FILE_NAME = "{num:>03}_{filename[b:60]}.{extension}"

    // Each one contains a space. gallery-dl takes a text without any for the name of a field.
    val arguments: List<String> =
        listOf("--Print", "prepare:${MARK}begins") +
            listOf("--Print", "after:${MARK}finished {_path.path}") +
            listOf("--Print", "error:${MARK}failed") +
            // Without this, the path is not among the fields.
            listOf("--option", "metadata-path=_path") +
            listOf("--option", "output.mode=${outputMode()}") +
            // It would cut lines that are longer than a screen, and wait three seconds.
            listOf("--option", "output.shorten=false") +
            listOf("--option", "downloader.progress=0.5")

    private fun outputMode(): String {
        val unknown = "${MARK}progress -1 {1}\\n"
        val known = "${MARK}progress {3} {1}\\n"
        return """{"start":"","skip":"","success":"",""" +
            """"progress":"$unknown","progress-total":"$known"}"""
    }

    /** Returns null for lines that belong to the log. */
    fun parse(line: String): PostEvent? {
        if (!line.startsWith(MARK)) return null
        val (kind, value) = line.removePrefix(MARK).split(' ', limit = 2) + ""
        return when (kind) {
            "begins" -> PostEvent.Begins
            "finished" -> PostEvent.Finished(value)
            "failed" -> PostEvent.Failed
            "progress" -> {
                val (percent, speed) = value.split(' ', limit = 2) + ""
                PostEvent.Progress(percent.toIntOrNull() ?: -1, bytesOf(speed))
            }
            else -> null
        }
    }

    /** Reads sizes such as `627.69K`. */
    private fun bytesOf(text: String): Long? {
        val unit = "KMGT".indexOf(text.lastOrNull() ?: return null) + 1
        val number = (if (unit == 0) text else text.dropLast(1)).toDoubleOrNull() ?: return null
        return generateSequence(number) { it * 1000 }.elementAt(unit).toLong()
    }
}
