package app.brokoli5191.selkie.engine

import java.io.IOException
import kotlin.time.Duration
import kotlinx.coroutines.withTimeoutOrNull

/**
 * This phone cannot run a new version of a program.
 *
 * @param output what the program left behind, or null if it did not come to an end
 */
class DoesNotStartException(program: String, output: ProcessOutput?) :
    IOException("$program does not start on this device${output.reason}")

/** If Android itself has stopped the program, the exit code is all there is. */
private val ProcessOutput?.reason: String
    get() =
        if (this == null) ", because it takes too long"
        else " (exit code $exitCode)\n${stderr.ifBlank { stdout }}".trimEnd()

/**
 * Makes sure that a new version works on this device before it replaces the one in use.
 *
 * @param tryOut starts the program for a moment
 * @throws DoesNotStartException if it ends with an error or takes longer than [limit]
 */
internal suspend fun requireStart(
    program: String,
    limit: Duration,
    tryOut: suspend () -> ProcessOutput,
) {
    val output = withTimeoutOrNull(limit) { tryOut() }
    if (output?.succeeded != true) throw DoesNotStartException(program, output)
}
