package app.brokoli5191.selkie.crash

private val PERSONAL =
    listOf(
        // Files are named after videos. There are spaces in those names, so a path only ends where
        // Android says what went wrong with it.
        Regex(
            """(?:file:/*)?/(?:storage|sdcard|mnt|data/(?:data|media|user|user_de))/.*?""" +
                """(?=: \w+ failed: |$)""",
            RegexOption.MULTILINE,
        ) to "[file]",
        Regex(
            """\b(?:[a-z][a-z\d+.-]*://|www\.)[^\s"'<>]*[^\s"'<>.,:;)]""",
            RegexOption.IGNORE_CASE,
        ) to "[link]",
        Regex("""(?<=\bhost ")[^"]+|(?<=\bconnect to )\S+|(?<=\bfrom )/\S+""") to "[host]",
        // What yt-dlp knows about a video, if something in there cannot be read.
        Regex("""(?<=\bJSON input: ).*""") to "[text]",
    )

/** Takes out what would tell everybody who reads a report what somebody watches or saves. */
fun String.withoutPersonalData(): String =
    PERSONAL.fold(this) { text, (personal, replacement) -> text.replace(personal, replacement) }
