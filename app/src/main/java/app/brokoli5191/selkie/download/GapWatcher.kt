package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory

/**
 * Notices that a video is not going to be whole. Many websites hand it out in hundreds of
 * fragments, and yt-dlp and ffmpeg can go on without those that they do not get. In the end they
 * say that all went well.
 *
 * yt-dlp only does so if it may, see [YtDlpArguments.download]. ffmpeg has no such switch, and it
 * loads every clip and the videos with an encryption that yt-dlp does not know.
 */
internal class GapWatcher {
    private var fragments = 0
    private var missing = 0

    /** What failed last is not there at all, so it was not the connection. */
    private var isGone = false

    /** @throws GapException as soon as the rest is not worth having */
    fun follow(line: String) {
        TOTAL.find(line)?.let {
            fragments = it.groupValues[1].toInt()
            missing = 0
        }
        if (ERROR.containsMatchIn(line)) isGone = GONE.containsMatchIn(line)
        if (BROKEN_OFF.containsMatchIn(line)) throw GapException(ErrorCategory.Network, line)
        if (!SKIPPED.containsMatchIn(line)) return
        if (!isGone) throw GapException(ErrorCategory.Network, line)
        isGone = false
        missing++
        // Links that have become too old would leave out everything from here on. ffmpeg does not
        // say how many fragments there are.
        if (fragments > 0 && missing > 1 + fragments / ENOUGH) {
            throw GapException(ErrorCategory.Unknown, line)
        }
    }

    companion object {
        /**
         * Whether yt-dlp has given up because the website does not have a fragment. Some lists
         * promise one more than there is.
         */
        fun lacksFragment(stderr: String): Boolean =
            stderr.lineSequence().any { "Giving up after" in it && GONE.containsMatchIn(it) }

        /**
         * Whether yt-dlp has closed the unfinished file while it was still adding to it. Then it
         * counts a fragment that is not in there.
         */
        fun hasLostCount(stderr: String): Boolean = "closed file" in stderr

        /** Among so many fragments, one more may be missing. */
        private const val ENOUGH = 50

        private val TOTAL = Regex("""^\[\w+] Total fragments: (\d+)""")
        private val ERROR = Regex("""^\[[^\]]+] (?:Got error: |HTTP error \d)""")

        /** Not if a login is missing or if it was too much at once. */
        private val GONE = Regex("""HTTP [Ee]rror 4(?!01|07|08|25|29)\d\d\b""")
        private val SKIPPED =
            Regex(
                """^\[download].* Skipping fragment \d+ """ +
                    """|^\[hls @ \w+] Segment \d+ of playlist \d+ failed too many times""" +
                    """|^\[dash @ \w+] Failed to open fragment of playlist""",
            )
        private val BROKEN_OFF =
            Regex(
                """^\[https? @ \w+] Stream ends prematurely at \d+, should be \d+""" +
                    """|^\[in#\d+/[^\]]+] Error during demuxing: """ +
                    "(?:I/O error|Input/output error|.*(?:[Cc]onnection|[Nn]etwork) )",
            )
    }
}

/** Something is missing. Thrown while a program runs, it ends that program right away. */
internal class GapException(val category: ErrorCategory, message: String) : Exception(message)
