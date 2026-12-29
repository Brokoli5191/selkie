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

    fun areIn(stderr: String): Boolean = NOT_LOADED.containsMatchIn(stderr)
}
