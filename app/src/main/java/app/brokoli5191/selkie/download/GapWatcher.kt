package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory

/**
 * Notices that a video is not going to be whole. Many websites hand it out in hundreds of
 * fragments, and yt-dlp and ffmpeg can go on without those that they do not get. In the end they
 * say that all went well.
 *
 * yt-dlp only does so if it may, see [YtDlpArguments.download]. ffmpeg has no such switch, and it
 * loads most clips and the videos with an encryption that yt-dlp does not know.
 *
 * @param allowsGaps whether a few fragments may be missing if the website does not have them
 */
internal class GapWatcher(private val allowsGaps: Boolean) {
    private var fragments = 0

    /** How many are missing, by the line that says so. ffmpeg names the list of the fragments. */
    private val missing = mutableMapOf<String, Int>()

    /**
     * How often in a row the website has said that a fragment is not there, by its number. ffmpeg
     * loads one after the other and gives no number for what has failed.
     */
    private val refusals = mutableMapOf<String?, Int>()

    /** What ffmpeg has said about broken connections that somebody may have been using. */
    private val broken = mutableListOf<String>()
    private var lineBefore = ""

    /** @throws GapException as soon as the rest is not worth having */
    fun follow(line: String) {
        TOTAL.find(line)?.let {
            fragments = it.groupValues[1].toInt()
            missing.clear()
        }
        followConnection(line)
        lineBefore = line

        val number = NUMBER.find(line)?.groupValues?.get(1)
        val isGone = GONE.containsMatchIn(line)
        if (ERROR.containsMatchIn(line)) {
            if (isGone) refusals[number] = (refusals[number] ?: 0) + 1 else refusals -= number
        }
        // yt-dlp would ask ten times, get new links, and do the same with those. That is more than
        // a minute in which nothing happens.
        val isHopeless =
            number != null && refusals[number] == PATIENCE || isGone && GIVEN_UP in line
        if (!allowsGaps && isHopeless) throw GapException(line, isLack = true, isSkipped = false)

        if (!SKIPPED.containsMatchIn(line)) return
        if (refusals.remove(number) == null) throw GapException(line)
        // Links that have become too old would leave out everything from here on. ffmpeg does not
        // say how many fragments there are.
        val limit = if (allowsGaps) 1 + fragments / ENOUGH else 0
        if (count(line) > limit) throw GapException(line, isLack = true)
    }

    /** Picture and sound can have a list each, and then both lack the same moment. */
    private fun count(line: String): Int {
        val list = line.replace(WHICH, "")
        return ((missing[list] ?: 0) + 1).also { missing[list] = it }
    }

    /**
     * The same for a live stream. What it lacks does not come back, so it may have gaps. But when
     * the connection breaks, the programs do not record any more: they are content with what they
     * have, or they begin anew in the same file, or they ask for one fragment after the other that
     * is not there yet.
     */
    fun followLive(line: String) {
        val isTooFar = DASH_SKIPPED.containsMatchIn(line) && count(line) > TOO_FAR
        if (isTooFar || LIVE_IS_OVER.containsMatchIn(line)) {
            throw GapException(line, isSkipped = false)
        }
    }

    /**
     * ffmpeg takes the end of a connection for the end of a fragment. Only the encryption below
     * says that something is wrong, and it does the same if the connection was at rest between two
     * fragments. Then ffmpeg opens a new one, says so, and has lost nothing. It also asks for a
     * fragment in advance, and once more when it needs it.
     */
    private fun followConnection(line: String) {
        if (BROKEN_OFF.containsMatchIn(line)) throw GapException(line)
        if (BROKEN.containsMatchIn(line)) broken += line
        if (SESSION_IS_OVER.containsMatchIn(line)) {
            throw GapException(broken.lastOrNull() ?: line)
        }
        val reason = REPLACED.find(line)?.groupValues?.get(1)
        val index =
            when {
                reason != null -> broken.indexOfLast { it.endsWith(": $reason") }
                NOT_OPENED.containsMatchIn(line) -> broken.lastIndexOf(lineBefore)
                else -> -1
            }
        if (index >= 0) broken.removeAt(index)
    }

    /**
     * For the end of the program, because the last connection has nobody after it.
     *
     * @throws GapException if something is missing
     */
    fun finish() {
        broken.lastOrNull()?.let { throw GapException(it) }
    }

    private companion object {
        /** So often a website may say that it does not have a fragment. */
        const val PATIENCE = 3

        /** Among so many fragments, one more may be missing. */
        const val ENOUGH = 50

        /** So many fragments are not missing by chance. */
        const val TOO_FAR = 10

        const val GIVEN_UP = "Giving up after"

        val TOTAL = Regex("""^\[\w+] Total fragments: (\d+)""")
        val ERROR = Regex("""^\[[^\]]+] (?:Got error: |HTTP error \d)""")
        val NUMBER = Regex("""^\[download].* (?:Retrying|Skipping) fragment (\d+) """)
        val WHICH = Regex("""(?:[Ff]ragment|Segment) \d+""")

        /** Not if a login is missing or if it was too much at once. */
        val GONE = Regex("""HTTP [Ee]rror 4(?!01|07|08|25|29)\d\d\b""")
        val SKIPPED =
            Regex(
                """^\[download].* Skipping fragment \d+ """ +
                    """|^\[hls @ \w+] Segment \d+ of playlist \d+ failed too many times""" +
                    """|^\[dash @ \w+] Failed to open fragment of playlist""",
            )
        val DASH_SKIPPED = Regex("""^\[dash @ \w+] Failed to open fragment of playlist""")
        val LIVE_IS_OVER =
            Regex(
                """^\[hls @ \w+] Failed to reload playlist \d+""" +
                    """|^\[in#\d+/[^\]]+] Error during demuxing: """ +
                    """|^\[download] Got error: """,
            )
        val BROKEN_OFF =
            Regex(
                """^\[https? @ \w+] Stream ends prematurely at \d+, should be \d+""" +
                    """|^\[in#\d+/[^\]]+] Error during demuxing: """ +
                    "(?:I/O error|Input/output error|.*(?:[Cc]onnection|[Nn]etwork) )",
            )

        /** Without those that the website has closed, which happens after every few fragments. */
        val BROKEN = Regex("""^\[tls @ \w+] IO error: (?!End of file)""")
        val SESSION_IS_OVER = Regex("""^\[tls @ \w+] The specified session has been invalidated""")
        val REPLACED = Regex("""^\[hls @ \w+] keepalive request failed for .+ with error: '(.+)'""")
        val NOT_OPENED = Regex("""^\[hls @ \w+] Failed to open segment \d+ of playlist""")
    }
}

/**
 * Something is missing. Thrown while a program runs, it ends that program right away.
 *
 * @param isLack whether the website does not have it. Otherwise the connection has broken.
 * @param isSkipped whether the program has gone on without it, so the files are not worth anything
 */
internal class GapException(
    message: String,
    val isLack: Boolean = false,
    val isSkipped: Boolean = true,
) : Exception(message) {
    val category: ErrorCategory
        get() = if (isLack) ErrorCategory.Unknown else ErrorCategory.Network
}
