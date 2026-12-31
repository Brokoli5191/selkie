package app.brokoli5191.selkie.errors

/**
 * Finds out from the error output of yt-dlp why it failed.
 *
 * The rules come from the messages in yt-dlp's source and from real runs, and their order matters:
 * many messages contain words that belong to another category. Every rule looks at `ERROR:` blocks
 * only. Warnings decide in a few places, see [formatMissing], [transferFailed], [noPlayerResponse],
 * [Log.wantsBrowser], [mayBeOutdated] and [asksForBreak]. If two explanations are possible, the
 * answer is [ErrorCategory.Unknown].
 *
 * Android compiles regular expressions with ICU, which is stricter than the JVM: literal braces
 * have to be escaped, and a lookbehind needs a limited length.
 */
object YtDlpErrors {

    /**
     * @param stdout only counts if aria2c has given up. It says there what has gone wrong, and
     *   yt-dlp knows nothing but its exit code.
     */
    fun categoryOf(stderr: String, stdout: String = ""): ErrorCategory {
        PythonErrors.categoryOf(stderr)?.let {
            return it
        }
        if (ProxyErrors.areIn(stderr)) return ErrorCategory.ProxyRefused
        val log = parse(normalize(stderr), stdout)
        if (log.errors.isEmpty()) return ErrorCategory.Unknown
        val all = log.errors.map { classifyError(it, log) }
        // The device is full or the folder is unusable: true for the whole job, whatever else
        // failed.
        all.firstOrNull { it in ABOUT_THE_PLACE }
            ?.let {
                return it
            }
        // Follow-up errors ("fragment 2 not found, unable to continue") say nothing on their own.
        val causes =
            log.errors
                .zip(all)
                .filterNot { (text, _) -> FOLLOW_UP.containsMatchIn(text) }
                .map { it.second }
        return causes.distinct().singleOrNull() ?: ErrorCategory.Unknown
    }

    /**
     * Whether the connection broke or an answer did not come in time, which can be over in a
     * moment. A website that has too much to do is another matter.
     */
    fun isBrokenConnection(stderr: String): Boolean =
        categoryOf(stderr) == ErrorCategory.Network &&
            !HTTP_ANY.containsMatchIn(stderr) &&
            !RATE_LIMIT.containsMatchIn(stderr)

    /**
     * Whether the website has asked for fewer requests. That is something else than a server that
     * is down or a router that does not answer, because every further request makes it last longer.
     */
    fun asksForBreak(stderr: String): Boolean {
        if (categoryOf(stderr) != ErrorCategory.Network) return false
        val log = parse(normalize(stderr), stdout = "")
        return log.errors
            // SponsorBlock has servers of its own.
            .filterNot { FOLLOW_UP.containsMatchIn(it) || POSTPROCESSING.containsMatchIn(it) }
            .any {
                TOO_MANY_REQUESTS.containsMatchIn(it) ||
                    RATE_LIMIT.containsMatchIn(it) ||
                    // It does not say why, but the warnings before it do.
                    NO_PLAYER_RESPONSE.containsMatchIn(it) &&
                        log.warnings.any(API_REFUSES::containsMatchIn)
            }
    }

    /**
     * Whether a newer yt-dlp may get further. [ErrorCategory.ExtractorBroken] says so for sure, but
     * websites turn an outdated one away in other ways too, and those can have other reasons.
     *
     * @param stdout for aria2c, as in [categoryOf]
     */
    fun mayBeOutdated(stderr: String, stdout: String = ""): Boolean {
        val log = parse(normalize(stderr), stdout)
        val causes = log.errors.filterNot(FOLLOW_UP::containsMatchIn)
        // YouTube can also hand out files with nothing in them.
        if (causes.isEmpty()) return log.errors.any(NOTHING_CAME::containsMatchIn)
        return causes.all { mayBeOutdated(it, log) }
    }

    private fun mayBeOutdated(e: String, log: Log): Boolean =
        when (classifyError(e, log)) {
            ErrorCategory.ExtractorBroken -> true

            // The file is refused, there are formats that only a newer version can get, or YouTube
            // does not know the app any more that yt-dlp claims to be.
            ErrorCategory.Unknown ->
                TRANSFER.containsMatchIn(e) && "HTTP Error 403" in e ||
                    "aria2c exited" in e && ARIA2C_REFUSED.containsMatchIn(log.stdout) ||
                    FORMAT.containsMatchIn(e) ||
                    BAD_REQUEST.containsMatchIn(e) ||
                    WAS_OUTDATED.containsMatchIn(e) ||
                    STUMBLED.containsMatchIn(e)

            // The website may have changed all the same. Nobody can tell the two apart.
            ErrorCategory.BrowserOnly -> BROKEN.containsMatchIn(e)

            // Then it asks for a login as well.
            ErrorCategory.LoginRequired ->
                PLEASE_SIGN_IN.containsMatchIn(e) && log.warnings.any(BAD_REQUEST::containsMatchIn)

            else -> false
        }

    private class Log(
        val errors: List<String>,
        val warnings: List<String>,
        val text: String,
        val stdout: String,
    ) {
        /**
         * Whether yt-dlp wanted to pass for a browser, because the website may turn everything else
         * away. It has tried it nevertheless, and often that goes well.
         */
        val wantsBrowser: Boolean
            get() = warnings.any(NO_BROWSER::containsMatchIn)
    }

    private val ABOUT_THE_PLACE =
        setOf(
            ErrorCategory.StorageFull,
            ErrorCategory.FolderProblem,
            ErrorCategory.FileTooLarge,
            ErrorCategory.NameTooLong,
        )

    private val ANSI = Regex("\u001B\\[[0-9;]*[A-Za-z]")

    private fun normalize(s: String): String =
        s.replace(ANSI, "")
            .replace("\r\n", "\n")
            // The message about the last failed attempt of a transfer returns the carriage first.
            .replace(Regex("ERROR: [\r\n]+"), "ERROR: ")
            .replace('\r', '\n')
            .replace('\u2019', '\'')
            .replace('\u2018', '\'') // YouTube: "you’re not a bot"

    private val NEW_BLOCK =
        Regex(
            "^(?:ERROR:|WARNING:|Deprecated Feature:|\\[debug\\]|Traceback \\(most recent|Exception ignored in| {2}File \"|Usage: )",
        )
    private val EXCEPTION_LINE = Regex("^[\\w.]*(?:Error|Exception|Interrupt)(?:: .*)?$")

    private fun parse(s: String, stdout: String): Log {
        val errors = ArrayList<StringBuilder>()
        val warnings = ArrayList<StringBuilder>()
        var current: StringBuilder? = null
        var lastException: String? = null
        for (line in s.split('\n')) {
            if (NEW_BLOCK.containsMatchIn(line)) current = null
            when {
                line.startsWith("ERROR:") ->
                    current =
                        StringBuilder(line.removePrefix("ERROR:").trim()).also { errors += it }
                line.startsWith("WARNING:") ->
                    current =
                        StringBuilder(line.removePrefix("WARNING:").trim()).also { warnings += it }
                line.isBlank() -> current = null
                current != null -> current.append('\n').append(line.trim())
                EXCEPTION_LINE.matches(line) -> lastException = line
            }
        }
        // An uncaught exception ends the process without any "ERROR:" line.
        if (errors.isEmpty() && lastException != null) errors += StringBuilder(lastException)
        return Log(errors.map { it.toString() }, warnings.map { it.toString() }, s, stdout)
    }

    private fun classifyError(e: String, log: Log): ErrorCategory {
        // 1. The exception class is stronger than any wording. Before "please report this issue":
        // SSL, proxy and
        //    cut-off errors carry that sentence although they are plain network errors.
        if (NET_CAUSE.containsMatchIn(e)) return ErrorCategory.Network
        // 2. Operating system errors. Always final, so that a file name can never trigger a text
        // rule.
        ERRNO.find(e)?.let {
            return byErrno(it.groupValues[1].toInt(), e)
        }
        if (UNWRITTEN_FILE.containsMatchIn(e))
            return ErrorCategory.Unknown // yt-dlp swallows the reason
        // 3. ffmpeg, aria2c, --exec. Always final.
        if (POSTPROCESSING.containsMatchIn(e)) return byToolOutput(e, log.text)
        EXTERNAL_EXIT.find(e)?.let {
            return byExitCode(it.groupValues[1], it.groupValues[2].toInt(), log)
        }
        // 4. The transfer itself failed: only status 429/5xx and connection texts have a certain
        // meaning.
        if (TRANSFER.containsMatchIn(e)) return transferFailed(e, log)
        // 5. Whole site or post type.
        if (DRM.containsMatchIn(e)) return ErrorCategory.Drm
        if (IMAGE_POST_URL.containsMatchIn(e) || NO_VIDEO.containsMatchIn(e))
            return ErrorCategory.NoVideoInPost
        if (LOGIN_PAGE.containsMatchIn(e)) return ErrorCategory.LoginRequired
        if (UNSUPPORTED.containsMatchIn(e)) return ErrorCategory.UnsupportedSite
        if (NO_BROWSER.containsMatchIn(e)) return ErrorCategory.BrowserOnly
        if (NO_PROGRAM.containsMatchIn(e)) return ErrorCategory.LacksProgram
        // 6. Known texts whose cause is open.
        if (AMBIGUOUS.containsMatchIn(e)) return ErrorCategory.Unknown
        if (RATE_LIMIT.containsMatchIn(e) && !LOGIN_HINT.containsMatchIn(e))
            return ErrorCategory.Network
        // 7. Reasons that the site gave.
        if (GEO.containsMatchIn(e)) return ErrorCategory.GeoBlocked
        if (PRIVATE.containsMatchIn(e))
            return ErrorCategory
                .Unavailable // before LOGIN: yt-dlp appends the cookie hint here too
        if (LOGIN_HINT.containsMatchIn(e) || LOGIN.containsMatchIn(e))
            return ErrorCategory.LoginRequired
        if (HTTP_BUSY.containsMatchIn(e)) return ErrorCategory.Network
        if (NOT_YET_BEGUN.containsMatchIn(e)) return ErrorCategory.NotYetBegun
        if (HTTP_GONE.containsMatchIn(e) || UNAVAILABLE.containsMatchIn(e))
            return ErrorCategory.Unavailable
        // 8. Technical.
        if (FORMAT.containsMatchIn(e)) return formatMissing(log)
        if (NO_PLAYER_RESPONSE.containsMatchIn(e)) return noPlayerResponse(log)
        if (log.wantsBrowser && TURNED_AWAY.containsMatchIn(e)) return ErrorCategory.BrowserOnly
        if (HTTP_ANY.containsMatchIn(e))
            return ErrorCategory.Unknown // 400, 401, 403, 404 on an API step, 451
        // "X said: ..." is a reason from the site that we do not know, even with "please report
        // this issue" behind it
        if (BROKEN.containsMatchIn(e))
            return if (SITE_REASON.containsMatchIn(e)) ErrorCategory.Unknown
            else ErrorCategory.ExtractorBroken
        return ErrorCategory.Unknown
    }

    private fun byErrno(n: Int, e: String): ErrorCategory =
        when (n) {
            28,
            122 -> ErrorCategory.StorageFull // ENOSPC, EDQUOT
            27 -> ErrorCategory.FileTooLarge // EFBIG
            30 -> ErrorCategory.FolderProblem // EROFS
            36 -> ErrorCategory.NameTooLong // ENAMETOOLONG
            1,
            13 ->
                if (USER_PATH.containsMatchIn(e)) ErrorCategory.FolderProblem
                else ErrorCategory.Unknown // EPERM, EACCES
            2,
            17,
            20,
            21,
            22 ->
                if (OPEN_OR_MKDIR.containsMatchIn(e)) ErrorCategory.FolderProblem
                else ErrorCategory.Unknown
            100,
            101,
            103,
            104,
            110,
            111,
            112,
            113 -> ErrorCategory.Network
            else ->
                if (NET_TEXT.containsMatchIn(e)) ErrorCategory.Network else ErrorCategory.Unknown
        }

    private fun byToolOutput(e: String, log: String): ErrorCategory =
        when {
            // Without -v only the last ffmpeg line exists. With -v the whole ffmpeg output is in
            // the log.
            TOOL_NO_SPACE.containsMatchIn(log) -> ErrorCategory.StorageFull
            TOOL_TOO_LARGE.containsMatchIn(log) -> ErrorCategory.FileTooLarge
            TOOL_NAME_TOO_LONG.containsMatchIn(log) -> ErrorCategory.NameTooLong
            TOOL_READ_ONLY.containsMatchIn(log) -> ErrorCategory.FolderProblem
            SPONSORBLOCK_API.containsMatchIn(e) &&
                (NET_TEXT.containsMatchIn(e) || HTTP_BUSY.containsMatchIn(e)) ->
                ErrorCategory.Network
            else -> ErrorCategory.Unknown
        }

    private fun byExitCode(tool: String, code: Int, log: Log): ErrorCategory =
        when {
            TOOL_NO_SPACE.containsMatchIn(log.text) -> ErrorCategory.StorageFull
            TOOL_TOO_LARGE.containsMatchIn(log.text) -> ErrorCategory.FileTooLarge
            TOOL_NAME_TOO_LONG.containsMatchIn(log.text) -> ErrorCategory.NameTooLong
            TOOL_READ_ONLY.containsMatchIn(log.text) -> ErrorCategory.FolderProblem
            tool != "aria2c" -> ErrorCategory.Unknown
            code == 9 -> ErrorCategory.StorageFull
            code == 16 || code == 18 -> ErrorCategory.FolderProblem
            code == 2 || code == 6 || code == 19 || code == 29 -> ErrorCategory.Network
            // "Unknown error"
            code == 1 && ARIA2C_CONNECTION.containsMatchIn(log.stdout) -> ErrorCategory.Network
            else -> ErrorCategory.Unknown
        }

    private fun transferFailed(e: String, log: Log): ErrorCategory =
        when {
            NET_TEXT.containsMatchIn(e) || HTTP_BUSY.containsMatchIn(e) -> ErrorCategory.Network
            // 403 for the media file alone has many causes. It counts as broken only if yt-dlp
            // warned beforehand.
            "HTTP Error 403" in e &&
                log.warnings.any {
                    FORMATS_LOST.containsMatchIn(it) || EXPECTS_403.containsMatchIn(it)
                } -> ErrorCategory.ExtractorBroken
            else -> ErrorCategory.Unknown
        }

    /**
     * "Requested format is not available" is only a wrong format choice if nothing else was wrong.
     */
    private fun formatMissing(log: Log): ErrorCategory =
        when {
            log.warnings.any { FORMATS_LOST.containsMatchIn(it) } -> ErrorCategory.ExtractorBroken
            log.warnings.any { FORMATS_SKIPPED.containsMatchIn(it) } -> ErrorCategory.Unknown
            else -> ErrorCategory.FormatUnavailable
        }

    private fun noPlayerResponse(log: Log): ErrorCategory =
        if (log.warnings.any { NET_CAUSE.containsMatchIn(it) || API_BUSY.containsMatchIn(it) })
            ErrorCategory.Network
        else ErrorCategory.ExtractorBroken

    private fun rx(vararg alternatives: String) =
        Regex(alternatives.joinToString("|"), RegexOption.IGNORE_CASE)

    /** The reason stands at the end of a line. Elsewhere, the words can come from a title. */
    private fun reasonOfTool(text: String) = Regex(": $text\\.?$", RegexOption.MULTILINE)

    private val NOTHING_CAME = rx("^The downloaded file is empty", "^Did not get any data blocks")

    /** What comes after the error that says why. */
    internal val FOLLOW_UP =
        rx(
            "^fragment \\d+ not found, unable to continue",
            "^Unable to download video: \\[Errno 2\\] [^\\n]*-Frag\\d+",
            "^(?:write to|flush of) closed file",
            NOTHING_CAME.pattern,
        )

    private val NET_CAUSE =
        Regex(
            "\\(caused by <?(?:TransportError|SSLError|CertificateVerifyError|ProxyError|IncompleteRead|URLError|RemoteDisconnected|Connection\\w*Error|TimeoutError|timeout)\\b",
        )
    private val NET_TEXT =
        rx(
            "timed out",
            "Connection (?:reset|refused|aborted)",
            "Network is unreachable",
            "No route to host",
            "No address associated with hostname",
            "Name or service not known",
            "Temporary failure in name resolution",
            "Failed to resolve",
            "Remote end closed connection",
            "\\bbytes read, \\d+ more expected",
            "Downloaded \\d+ bytes, expected \\d+ bytes",
            "\\[SSL: ",
            "_ssl\\.c:",
            "EOF occurred in violation of protocol",
            "Unable to connect to proxy",
            "Tunnel connection failed",
        )
    private val HTTP_BUSY = Regex("HTTP Error (?:429|5\\d\\d)\\b")

    // Amazon's servers say "503 Slow Down", for example.
    private val TOO_MANY_REQUESTS =
        rx("HTTP Error 429\\b", "HTTP Error 5\\d\\d: [^\\n]*(?:slow down|too many|rate limit)")
    private val HTTP_GONE =
        Regex("Unable to download (?:webpage|JSON metadata|API page): HTTP Error (?:404|410)\\b")
    private val HTTP_ANY = Regex("HTTP Error \\d{3}\\b")

    private val ERRNO = Regex("\\[Errno (-?\\d+)\\]")
    private val OPEN_OR_MKDIR = rx("unable to open for writing", "Unable to create directory")
    // Everything but the private files of an app: a denied libqjs.so is not a folder problem
    private val USER_PATH = Regex("(?:\\[Errno \\d+\\][^'\"]*|-> )['\"](?!/data/)[^'\"]")
    private val UNWRITTEN_FILE =
        Regex(
            "^Cannot write (?:\\w+ )?(?:metadata to JSON|description|video subtitles|internet shortcut)",
        )

    private val POSTPROCESSING = Regex("^(?:Post|Pre)processing: ")
    private val SPONSORBLOCK_API = Regex("Unable to communicate with \\w+ API")
    private val EXTERNAL_EXIT = Regex("^(\\w+) exited with code (-?\\d+)")
    private val ARIA2C_CONNECTION =
        Regex(
            "\\] errorCode=1 (?:Failed to (?:(?:receive|send|peek) data|establish connection|connect to the host)|SSL/TLS handshake failure|Got EOF from the server)",
        )
    private val ARIA2C_REFUSED =
        Regex("\\] errorCode=22 The response status is not successful\\. status=403")
    private val TRANSFER =
        rx(
            "^\\[download\\] Got error: ",
            "^unable to download video data: ",
            "^Unable to download video: ",
            "^Unable to download video subtitles ",
            "^content too short",
        )

    private val DRM =
        rx("This video is DRM protected", "known to use DRM protection", "^Unsupported DRM")
    private val IMAGE_POST_URL =
        Regex(
            "^Unsupported URL: https?://(?:\\w+\\.)?(?:tiktok\\.com/\\S*/photo/|reddit\\.com/gallery/)",
        )
    private val NO_VIDEO =
        rx(
            "There(?: is|'s) no video in this post",
            "Post does not contain a video or audio track",
            "The given url does not contain a video",
            "^\\[flickr\\] \\S+: not a video",
            "No video could be found in this (?:tweet|post)",
            "^\\[Reddit\\] \\S+: No media found",
            "^\\[Imgur\\] \\S+: \\S+ is not a video or animated image",
            "Maybe a plain image\\?",
            "^\\[twitter\\] \\S+: Media #\\d+ is not a video",
            "^\\[BiliBiliDynamic\\] \\S+: No valid video URL found",
            // None of these says it in its own words, and X only if a post has no preview of a link
            // and no poll. If one of them is broken indeed, gallery-dl finds the video as well.
            "^\\[(?:Instagram|Pinterest|Weibo|twitter)\\] \\S+: No video formats found!",
        )
    // The website has sent yt-dlp on to it. Only whole parts of the path count, because a title can
    // stand in there as well.
    private val LOGIN_PAGE =
        rx(
            "^Unsupported URL: https?://[^/?#\\s]+/(?:[^?#\\s]*/)?(?:log|sign)[-_]?in(?:\\.\\w+)?(?:[/?#\\s]|$)",
        )
    private val UNSUPPORTED =
        rx(
            "^Unsupported URL: ",
            "^No suitable extractor",
            "^\\[Piracy\\] ",
            "^\\[Liability\\] ",
            "This website is (?:no longer supported|not supported)",
        )

    private val TOOL_NO_SPACE = reasonOfTool("No space left on device")
    private val TOOL_TOO_LARGE = reasonOfTool("File too large")
    private val TOOL_NAME_TOO_LONG = reasonOfTool("File name too long")
    private val TOOL_READ_ONLY = reasonOfTool("Read-only file system")

    // yt-dlp warns about files in a similar way. On YouTube, these are the subtitles, which says
    // nothing about the video.
    private val NO_BROWSER =
        rx(
            "The extractor is attempting impersonation",
            "Cloudflare anti-bot challenge",
            "blocked due to its TLS fingerprint",
        )

    // yt-dlp says how to install them, and that only works on a computer.
    private val NO_PROGRAM =
        rx("PhantomJS (?:executable )?not found", "This request requires WebSocket support")

    // A website can also have a page for all others, in which yt-dlp does not find what it needs.
    private val TURNED_AWAY =
        rx(
            "HTTP Error 403\\b",
            "No video formats found",
            "\\bUnable to extract\\b",
            "Unexpected response from webpage",
        )
    private val AMBIGUOUS =
        rx(
            "Playback on other websites has been disabled",
            "Google Workspace administrator",
            "not available on this app",
            "The page needs to be reloaded",
            "deleted or geo-restricted",
            "geo-restriction, or not being authenticated",
            "IP (?:address )?is (?:likely being )?(?:blocked|unable)",
            "may be blocked",
            "No video found\\. Check if this post is accessible",
            "protected by a password",
            "password[- ]protected",
            "Cannot download embed-only video",
            "has been blocked by (?:Websense|Indian censorship|decision of)",
            "Unable to log ?in\\b",
            "Login failed",
            "bad username or password",
            "Unable to handle request",
            "(?:incorrect|wrong|invalid)[^.\\n]*\\bpassword",
            "\\bpassword[^.\\n]*(?:incorrect|not correct|invalid)",
            "\\beither\\b[^.\\n]*\\bor is DRM protected",
        )

    private val RATE_LIMIT =
        rx(
            "rate-limited by",
            "content isn't available, try again later",
            "exceeded the rate limit",
            "You are rate-limited",
        )

    // The last sentence of every GeoRestrictedError, whatever language the site used (YoutubeDL.py)
    private val GEO =
        rx(
            "You might want to use a VPN or a proxy server \\(with --proxy\\) to workaround",
            "(?:available|blocked|restricted|viewable|accessible|watched)\\b[^.\\n]{0,40}\\b(?:in|from) your (?:country|region|location|territory)",
            "blocked in this region",
            "in deinem Land nicht",
            "bloqueado en tu país",
            "dans votre pays",
            "em seu país",
            "nel tuo paese",
            "в вашей стране",
            "お住まいの国では",
            "w Twoim kraju",
            "ülkenizde",
        )
    private val PRIVATE =
        rx(
            "^\\[youtube\\S*\\] \\S+: Private video\\b",
            "\\bThis (?:video|playlist|VOD) is private\\b",
        )
    private val LOGIN_HINT =
        Regex(
            "--(?:cookies|username)\\b[^\\n]*(?:for the authentication|to provide account credentials)",
        )
    private val PLEASE_SIGN_IN = rx("^\\[youtube\\S*\\] \\S+: Please sign in\\b")
    private val LOGIN =
        rx(
            "Sign in to confirm (?:you're not a bot|your age)",
            PLEASE_SIGN_IN.pattern,
            "requiring a captcha challenge before playback",
            "members-only content",
            "to this channel's members",
            "available to Music Premium members",
            "Login details are needed",
            "cookies \\(not necessarily logged in\\) are needed",
            // Instagram, instead of an age
            "This content may be inappropriate: It's unavailable for certain audiences",
            "Session cookies are required",
            "only available for (?:registered users|subscribers)",
            "for subscribers only",
            "You do not have access to this post",
            "does not have access to this subscriber-only content",
            "you'll need to log in",
            "This is a supporter-only video",
            // youtube:lang=xx or account language, all seen in real runs
            "Melde dich an, um dein Alter",
            "Inicia sesión (?:y confirma|para confirmar)",
            "^\\[youtube\\] \\S+: Connexion requise\\.",
            "Faça login para confirmar",
            "Accedi per confermare",
            "Войдите в свой аккаунт",
            "年齢確認のためログイン",
            "Zaloguj się, aby potwierdzić",
            "Yaşınızı doğrulamak için oturum",
        )
    private val UNAVAILABLE =
        rx(
            "\\bThis (?:\\w+ )?(?:video|clip|broadcast|content|playlist|event video|livestream|episode|post|track|channel) (?:is|has been|was) (?:unavailable|not available|no longer available|removed|deleted|expired)",
            "\\bVideo unavailable\\b",
            "Requested tweet is unavailable",
            "Video #\\d+ is unavailable",
            "is no longer available",
            "no longer exists",
            "has been removed by",
            "has been terminated",
            "\\S+ does not exist\\b",
            "^\\[\\S+\\] (?:\\S+: )?Not found\\.?$",
            "Twitter Space not found",
            "\\bnot been made available to anyone",
            "Channel \"[^\"]*\" not found",
            "\\bwas not found\\.?$",
            "Video not available, status code [1-9]\\d{3,}",
            "Requested entity was not found",
            "not (?:currently |yet )?live\\b",
            "ended but not downloadable yet",
            "ended and replay is disabled",
            "\\b(?:live ?stream|live event|live|event|broadcast) has ended",
            "\\b(?:The )?Video (?:\\S+ )?(?:is|was|has been) (?:currently )?(?:not available|unavailable|deleted|removed)\\b",
            "live stream recording is not available",
            "This video is processing",
            "is not yet available\\.?$",
            "is offline\\.?$",
            "does not have any videos posted",
            "Video nicht verfügbar",
            "Dieses Video ist nicht verfügbar",
        )

    private val NOT_YET_BEGUN =
        rx(
            "Premieres in \\d",
            "Premiere will begin",
            "live event will begin",
            "has not yet started",
            "not started yet",
            "is scheduled (?:for|to start)",
            "\\bwill start at ",
        )

    private val FORMAT = rx("Requested format is not available")
    private val FORMATS_LOST =
        rx(
            "Only images are available for download",
            "No supported JavaScript runtime could be found",
            "challenge solving failed",
            "Signature solving failed",
            "nsig extraction failed",
            "Signature extraction failed",
        )
    private val FORMATS_SKIPPED =
        rx(
            "formats have been skipped",
            "formats require a GVS PO Token",
            "formats may be missing",
            "formats may not work",
            "DRM protected",
        )
    private val EXPECTS_403 = Regex("may yield HTTP Error 403")
    private val BAD_REQUEST =
        rx("Precondition check failed", "Unable to download API page: HTTP Error 400\\b")

    /**
     * Each of these was the sign of a change on the website that a newer version knew, but can also
     * mean what it says.
     */
    private val WAS_OUTDATED =
        rx(
            "^\\[youtube\\S*\\] \\S+: The page needs to be reloaded",
            "^\\[youtube\\S*\\] \\S+: The following content is not available on this app",
            "^\\[facebook\\S*\\] \\S+: No video found\\. Check if this post is accessible",
            "^\\[BiliBili\\S*\\] \\S+: Unable to download [^\\n]*: HTTP Error 412\\b",
        )

    /**
     * Something has come that yt-dlp did not expect, mostly because the website has changed. Then
     * the text of a Python exception is all that it says. If it does not go on after errors, that
     * is the last line of a traceback. A title never stands at the beginning.
     */
    private val STUMBLED =
        listOf(
                "'\\w+' object (?:is not |has no attribute '|does not support )",
                "argument of type '\\w+' is not ",
                "expected string or bytes-like object",
                "the JSON object must be str, bytes or bytearray, not ",
                "(?:string|list) indices must be integers",
                "unsupported operand type\\(s\\) for ",
                "(?:int|float)\\(\\) argument must be a string",
                "can only concatenate (?:str|list) ",
            )
            .joinToString("|", prefix = "^(?:\\w+Error: )?(?:", postfix = ")")
            .toRegex()
    private val API_BUSY = Regex("Unable to download API page: HTTP Error (?:429|5\\d\\d)")
    private val API_REFUSES = Regex("Unable to download API page: HTTP Error 429\\b")
    private val NO_PLAYER_RESPONSE = rx("Failed to extract any player response")
    private val SITE_REASON = rx("\\b(?:said|says):? ")
    private val BROKEN =
        rx(
            "please report this issue on",
            "\\bUnable to extract\\b",
            "nsig extraction failed",
            "Signature extraction failed",
        )
}
