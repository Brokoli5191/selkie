package app.brokoli5191.selkie.errors

/**
 * The last thing that yt-dlp or gallery-dl has said about why it failed. If Selkie does not know an
 * error, the website has often explained it, and the program passes that on.
 *
 * @param message the original one, in which the program has marked its errors
 * @return one line, or null if there is no such sentence
 */
fun lastSentenceOf(message: String): String? {
    val errors = message.split(MARK).drop(1).filter(String::isNotBlank)
    val error =
        errors.lastOrNull { !YtDlpErrors.FOLLOW_UP.containsMatchIn(it) }
            ?: errors.lastOrNull()
            ?: return null
    val sentence =
        error.replace(SPACE, " ").trim().replaceFirst(ORIGIN, "").replaceFirst(FOR_DEVELOPERS, "")
    // One word is only the name of something. But not every language has spaces between its words.
    if (sentence.all { it in '!'..'~' }) return null
    return if (sentence.length <= MAX_LENGTH) sentence
    else sentence.take(MAX_LENGTH).substringBeforeLast(' ') + "…"
}

/**
 * In front of every error. For a file that has failed, gallery-dl says only its name there, and the
 * reason comes in the next line, see [GalleryDlErrors.messageOf].
 */
private val MARK =
    Regex(
        listOf(
                "ERROR: ",
                // For options that do not exist, in a command for example.
                """\S+\.py: error: """,
                """\[download]\[error] ${GalleryDlErrors.FAILED_FILE}.*\n?""",
                """\[[^\]\s]+]\[error] """,
            )
            .joinToString("|", prefix = "^(?:", postfix = ")"),
        RegexOption.MULTILINE,
    )

private val SPACE = Regex("""\s+""")

/** What has failed: `[youtube] dQw4w9WgXcQ: `, `Postprocessing: ` or the name of an exception. */
private val ORIGIN = Regex("""^(?:\[[^\]]+] )?(?:\S+: )*""")

/** The exception behind it, and where the programs want to hear about it or explain an option. */
private val FOR_DEVELOPERS =
    Regex(
        """ \(caused by .*|(?:;|(?<=[.!?])) [^.;!?]*https://""" +
            """(?:github\.com/yt-dlp/yt-dlp|codeberg\.org/mikf/gallery-dl).*""",
    )

private const val MAX_LENGTH = 200
