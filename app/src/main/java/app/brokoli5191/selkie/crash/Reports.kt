package app.brokoli5191.selkie.crash

import android.os.Build
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.withoutSecrets
import app.brokoli5191.selkie.engine.InstalledYtDlp

/** Writes down what somebody needs to know who shall find out why something went wrong. */
class Reports(private val ytDlp: InstalledYtDlp) {

    fun versions(): String {
        val android =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Build.VERSION.RELEASE_OR_CODENAME
            else Build.VERSION.RELEASE
        return """
            Selkie ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})
            yt-dlp ${ytDlp.version.value.ifEmpty { "is not unpacked" }}
            Android $android (API ${Build.VERSION.SDK_INT}), ${Build.SUPPORTED_ABIS.joinToString()}
            ${Build.MANUFACTURER} ${Build.MODEL}
            """
            .trimIndent()
    }

    /**
     * About a crash. Everybody can read that later on, so there is nothing about the user in it.
     */
    fun about(e: Throwable): String {
        val trace = e.stackTraceToString().withoutSecrets().withoutPersonalData()
        return "${versions()}\n\n${trace.shorten()}"
    }

    /** @param log what the programs have printed, empty if nobody knows any more */
    fun about(task: Task, log: List<String>): String {
        val message = (task.state as? TaskState.Failed)?.error?.message.orEmpty()
        val output = log.joinToString("\n").ifBlank { message }
        return "${versions()}\nLink: ${task.url.withoutSecrets()}\n\n${output.shorten()}"
    }

    // The beginning says what happened, and the end where it began. An intent cannot carry more
    // than about a megabyte, and neither can the clipboard.
    private fun String.shorten(): String =
        if (length <= MAX_LENGTH) this
        else take(MAX_LENGTH / 2) + "\n…\n" + takeLast(MAX_LENGTH / 2)

    private companion object {
        const val MAX_LENGTH = 60_000
    }
}
