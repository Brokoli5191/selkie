package app.brokoli5191.selkie.errors

/**
 * Finds out from the output of yt-dlp or gallery-dl whether Android could not load Python for it.
 *
 * It says so in two ways, because Python loads some of its libraries only when it runs already:
 * - `CANNOT LINK EXECUTABLE "/.../libpython.so": library "libandroid-support.so" not found`
 * - `ImportError: dlopen failed: library "libcrypto.so.3" not found` at the end of a stack trace
 */
object PythonErrors {
    private val NOT_LOADED =
        Regex(
            "CANNOT LINK EXECUTABLE \"[^\"]*/libpython\\.so\"|^ImportError: dlopen failed: ",
            RegexOption.MULTILINE,
        )

    /** What Selkie adds to the output if somebody has asked for another try, and it was no use. */
    const val STILL_NOT_LOADED =
        "[selkie][info] Selkie has unpacked Python once more, and Android still cannot load it"

    fun areIn(stderr: String): Boolean = NOT_LOADED.containsMatchIn(stderr)

    /** Null if something else has gone wrong. */
    fun categoryOf(stderr: String): ErrorCategory? =
        if (areIn(stderr)) category(wasWanted = STILL_NOT_LOADED in stderr) else null

    /** @param wasWanted whether somebody has asked for another try, and this was it */
    fun category(wasWanted: Boolean): ErrorCategory =
        if (wasWanted) ErrorCategory.PythonStillDoesNotStart else ErrorCategory.PythonDoesNotStart
}

/** Whether nothing works because of it, neither yt-dlp nor gallery-dl. */
val ErrorCategory.isAboutPython: Boolean
    get() =
        this == ErrorCategory.PythonDoesNotStart || this == ErrorCategory.PythonStillDoesNotStart
