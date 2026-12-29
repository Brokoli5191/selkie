package app.brokoli5191.selkie.errors

/**
 * Finds out from the log of gallery-dl why it failed.
 *
 * Its lines look like `[pinterest][error] NotFoundError: Requested pin could not be found`. The
 * rules come from the messages in its source and from real runs. As in [YtDlpErrors], the answer is
 * [ErrorCategory.Unknown] if a message can mean several things.
 */
object GalleryDlErrors {
    /** The exit code for a gallery-dl that Selkie has stopped because it no longer reacted. */
    const val STALLED = 124
    private const val UNSUPPORTED_URL = 64
    private const val YT_DLP = "downloader.ytdl"
    private const val SELKIE = "selkie"

    fun categoryOf(stderr: String, exitCode: Int): ErrorCategory {
        PythonErrors.categoryOf(stderr)?.let {
            return it
        }
        if (ProxyErrors.areIn(stderr)) return ErrorCategory.ProxyRefused
        val categories = causesIn(parse(stderr)).map(::classify).toSet()
        return when {
            // One of these is true for the whole post, or trying again helps a part of it.
            ErrorCategory.StorageFull in categories -> ErrorCategory.StorageFull
            ErrorCategory.FolderProblem in categories -> ErrorCategory.FolderProblem
            ErrorCategory.Network in categories -> ErrorCategory.Network
            categories.isNotEmpty() -> categories.singleOrNull() ?: ErrorCategory.Unknown
            exitCode == UNSUPPORTED_URL -> ErrorCategory.UnsupportedSite
            exitCode == STALLED -> ErrorCategory.Network
            else -> ErrorCategory.Unknown
        }
    }

    /** Whether the website has asked for fewer requests, see [YtDlpErrors.asksForBreak]. */
    fun asksForBreak(stderr: String, exitCode: Int): Boolean {
        if (categoryOf(stderr, exitCode) != ErrorCategory.Network) return false
        val blocks = parse(stderr)
        val causes = causesIn(blocks)
        if (causes.isNotEmpty()) return causes.any(::asksForBreak)
        // It was about to wait for longer than Selkie does.
        val lastWords = blocks.lastOrNull { it.source != SELKIE }?.text.orEmpty()
        return WAITS_FOR_LIMIT.containsMatchIn(lastWords)
    }

    /** Whether something went wrong. The rest of the log only says what gallery-dl does. */
    fun areIn(stderr: String): Boolean = parse(stderr).any { it.isError || it.level == "warning" }

    /** Whether gallery-dl has left a file to yt-dlp, and that has failed. */
    fun areOfYtDlp(stderr: String): Boolean =
        parse(stderr).any { it.isError && it.source == YT_DLP }

    /** The messages that are marked as errors, with the reason if a file is one of them. */
    fun messageOf(stderr: String): String {
        val blocks = parse(stderr)
        return blocks.indices
            .filter { blocks[it].isError }
            .joinToString("\n") { i ->
                val block = blocks[i]
                val cause = causeOf(i, blocks).text
                val text = if (cause == block.text) cause else "${block.text}\n$cause"
                "[${block.source}][error] $text"
            }
            .ifEmpty { stderr.trim() }
    }

    private class Block(val source: String, val level: String, var text: String) {
        val isError
            get() = level == "error"
    }

    private val START = Regex("""\[([^\]\s]+)]\[(debug|info|warning|error)] (.*)""")
    private val ANSI = Regex("\u001B\\[[0-9;]*[A-Za-z]")

    private fun parse(log: String): List<Block> {
        val blocks = mutableListOf<Block>()
        for (line in log.replace(ANSI, "").lines()) {
            val start = START.matchEntire(line)
            if (start != null) {
                val (source, level, text) = start.destructured
                blocks += Block(source, level, text)
            } else if (line.isNotBlank()) {
                blocks.lastOrNull()?.let { it.text += "\n" + line.trim() }
            }
        }
        return blocks
    }

    private fun causesIn(blocks: List<Block>): List<Block> =
        blocks.indices.filter { blocks[it].isError }.map { causeOf(it, blocks) }

    /**
     * That a file has failed is an error, the reason for it is a warning in front of that. The
     * error itself contains nothing but the name of the file, which can sound like a reason.
     */
    private fun causeOf(i: Int, blocks: List<Block>): Block {
        val block = blocks[i]
        if (block.source != "download" || !block.text.startsWith(FAILED_FILE)) return block
        return blocks
            .take(i)
            .takeLastWhile { it.source != "download" || !it.text.startsWith(FAILED_FILE) }
            .lastOrNull { it.source.startsWith("download") && it.level in REASONS }
            ?: Block(block.source, block.level, "")
    }

    internal const val FAILED_FILE = "Failed to download "
    private val REASONS = setOf("warning", "error")

    private fun classify(cause: Block): ErrorCategory {
        val text = cause.text
        if (cause.source == YT_DLP) {
            // The reason stays hidden, but half a minute of new attempts did not help.
            if (NO_FRAGMENT.containsMatchIn(text)) return ErrorCategory.Network
            return YtDlpErrors.categoryOf("ERROR: $text")
        }
        // The class of an exception is stronger than any wording.
        if (CONNECTION.containsMatchIn(text)) return ErrorCategory.Network
        ERRNO.find(text)?.let {
            return byErrno(it.groupValues[1].toInt())
        }
        STATUS.find(text)?.let {
            return byStatus(it.groupValues[1].toInt())
        }
        return RULES.firstOrNull { (rule, _) -> rule.containsMatchIn(text) }?.second
            ?: ErrorCategory.Unknown
    }

    private fun asksForBreak(cause: Block): Boolean =
        when {
            cause.source == YT_DLP -> YtDlpErrors.asksForBreak("ERROR: ${cause.text}")
            STATUS.containsMatchIn(cause.text) -> TOO_MANY_REQUESTS.containsMatchIn(cause.text)
            else -> LIMIT.containsMatchIn(cause.text) || HIDDEN_LIMIT.containsMatchIn(cause.text)
        }

    private fun byErrno(number: Int): ErrorCategory =
        when (number) {
            28, // ENOSPC
            122 -> ErrorCategory.StorageFull // EDQUOT

            1, // EPERM
            2, // ENOENT
            13, // EACCES
            17, // EEXIST
            20, // ENOTDIR
            21, // EISDIR
            22, // EINVAL
            27, // EFBIG
            30, // EROFS
            36 -> ErrorCategory.FolderProblem // ENAMETOOLONG

            in 100..113 -> ErrorCategory.Network
            else -> ErrorCategory.Unknown
        }

    private fun byStatus(status: Int): ErrorCategory =
        when (status) {
            401 -> ErrorCategory.LoginRequired
            404,
            410 -> ErrorCategory.Unavailable

            429,
            in 500..599 -> ErrorCategory.Network

            451 -> ErrorCategory.GeoBlocked
            // Above all 403, which can mean everything from a login to a blocked phone network.
            else -> ErrorCategory.Unknown
        }

    private val NO_FRAGMENT = Regex("^fragment \\d+ not found, unable to continue")
    private val CONNECTION =
        rx(
            "\\b(?:NewConnection|NameResolution|MaxRetry|Proxy|SSL|Protocol|Connection|ConnectionReset)Error\\b",
            "\\b(?:Connect|Read)Timeout(?:Error)?\\b",
            "\\bIncompleteRead\\(",
            "\\bRead timed out\\b",
            "\\bConnection (?:broken|aborted|refused|reset)\\b",
            "No address associated with hostname",
            "Failed to resolve ",
        )
    private val ERRNO = Regex("""\[Errno (\d+)]""")
    private val STATUS = Regex("""'(\d{3}) [^']*' for '""")

    /** In [STATUS]. Amazon's servers say "503 Slow Down", for example. */
    private val TOO_MANY_REQUESTS =
        Regex(
            "'(?:429 |5\\d\\d [^']*(?:slow down|too many|rate limit))",
            RegexOption.IGNORE_CASE,
        )

    private val LIMIT =
        rx(
            "^Rate limit (?:exceeded|reached)",
            "\\bRate limit will reset at\\b",
            "\\b429 Too Many Requests\\b",
            "temporarily blocked from",
        )

    /** Flickr has answered "429 Too Many Requests", and gallery-dl trips over that. */
    private val HIDDEN_LIMIT = rx("""can only concatenate str \(not "bytes"\) to str""")

    /** DeviantArt has a page of its own that turns people away for a while. */
    private val WAITS_FOR_LIMIT =
        rx(
            "^Waiting for .*\\((?:rate limit|429 Too Many Requests|CloudFront block)\\)$",
            "\\b429 Too Many Requests\\. Using \\d+s delay\\b",
        )

    private val RULES =
        listOf(
            // This page wants to know whether a person is asking, and only Instagram has it.
            rx("redirect to challenge page") to ErrorCategory.LoginRequired,
            rx("Cloudflare", "DDoS-Guard", "\\bchallenge\\b") to ErrorCategory.Unknown,
            // It needs a key that no website shows to its visitors.
            rx("gallery-dl oauth:") to ErrorCategory.UnsupportedSite,
            rx("Region locked") to ErrorCategory.GeoBlocked,
            LIMIT to ErrorCategory.Network,
            rx("'InternalServerError") to ErrorCategory.Network,
            // This one belongs to the post and not to an account, so signing in does not help.
            rx("^AuthRequired: password needed", "^AuthorizationError: Password required") to
                ErrorCategory.Unknown,
            rx(
                "^AuthRequired\\b",
                "^Auth(?:entication|orization)Error\\b",
                "redirect to login page",
                "Login required to access",
                "'Could not authenticate you'",
                "^User input required \\((?:Username|Password)",
                // Reddit goes on: "To continue, log in to your Reddit account".
                "blocked by network security",
            ) to ErrorCategory.LoginRequired,
            rx(
                "^NotFoundError\\b",
                "Requested post not available",
                "\\bcould not be found$",
                "^Tweet unavailable\\b",
                "^'Unavailable'$",
                "content isn't available right now",
                "^Empty file$",
            ) to ErrorCategory.Unavailable,
            rx("^Unsupported URL ", "URLs are not supported/enabled$") to
                ErrorCategory.UnsupportedSite,
            HIDDEN_LIMIT to ErrorCategory.Network,
            rx(
                "^An unexpected error occurred: ",
                "\\bFailed to extract .*\\((?:Attribute|Index|Key|Type|Value)Error: ",
                "^Failed to parse JSON data",
                "^Failed to load API data",
                "Received unknown error code",
                "\\bUnable to (?:extract|parse)\\b",
            ) to ErrorCategory.ExtractorBroken,
        )

    private fun rx(vararg alternatives: String) = Regex(alternatives.joinToString("|"))
}
