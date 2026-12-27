package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.errors.YtDlpErrors
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

/**
 * Asks a website again if the connection breaks, as it does on a weak network. yt-dlp repeats the
 * transfer of files by itself, but only for a few websites the questions before it.
 *
 * @param isOnline whether the phone itself has a connection. Without one nobody has to wait.
 */
class LookupRetries(
    private val isOnline: suspend () -> Boolean,
    private val time: TimeSource = TimeSource.Monotonic,
) {
    /**
     * @param outputOf what yt-dlp has said, or null if it got as far as the download
     * @param ask runs yt-dlp once
     */
    suspend fun <T> askUntilAnswered(
        outputOf: (T) -> ProcessOutput?,
        ask: suspend () -> T,
    ): T {
        val begin = time.markNow()
        var answer = ask()
        repeat(REPEATS) {
            val output = outputOf(answer)
            val isWorthIt =
                output?.succeeded == false &&
                    YtDlpErrors.isBrokenConnection(output.stderr) &&
                    begin.elapsedNow() < MAX_TIME &&
                    isOnline()
            if (!isWorthIt) return answer
            delay(PAUSE)
            answer = ask()
        }
        return answer
    }

    companion object {
        const val REPEATS = 3
        private val PAUSE = 1.seconds

        /** For YouTube, yt-dlp has tried it several times by then. */
        private val MAX_TIME = 1.minutes
    }
}
