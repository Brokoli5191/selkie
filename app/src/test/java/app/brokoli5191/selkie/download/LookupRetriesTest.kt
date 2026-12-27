package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import kotlin.time.Duration
import kotlin.time.Duration.Companion.ZERO
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LookupRetriesTest {
    private val answer = ProcessOutput(0, "{}")
    private var isOnline = true
    private var questions = 0

    private fun failed(error: String) = ProcessOutput(1, stderr = "ERROR: $error")

    private val broken =
        failed(
            "[generic] Unable to download webpage: ('Connection aborted.', " +
                "RemoteDisconnected('Remote end closed connection without response')) " +
                "(caused by TransportError(\"('Connection aborted.')\"))",
        )

    /** Every question gets the next one of the [answers], and the last one from then on. */
    private suspend fun TestScope.ask(
        vararg answers: ProcessOutput,
        time: Duration = ZERO,
    ): ProcessOutput =
        LookupRetries({ isOnline }, testTimeSource).askUntilAnswered(outputOf = { it }) {
            delay(time)
            answers.getOrElse(questions++) { answers.last() }
        }

    @Test
    fun `asks again until there is an answer`() = runTest {
        assertEquals(answer, ask(broken, broken, answer))

        assertEquals(3, questions)
        assertEquals("a second in between each time", 2_000, currentTime)
    }

    @Test
    fun `gives up after the third repetition`() = runTest {
        assertEquals(broken, ask(broken))

        assertEquals(4, questions)
    }

    @Test
    fun `an answer that will not change is not asked for again`() = runTest {
        val errors =
            listOf(
                "Unsupported URL: https://odd.test/x1",
                "[youtube] a: Video unavailable. This video is private",
                // Whoever is asked too often does not want to be asked even more.
                "[odd] a: Unable to download webpage: HTTP Error 429: Too Many Requests " +
                    "(caused by <HTTPError 429: Too Many Requests>)",
                "[odd] a: Unable to download webpage: HTTP Error 503: Service Unavailable " +
                    "(caused by <HTTPError 503: Service Unavailable>)",
            )
        for (error in errors) {
            questions = 0

            ask(failed(error), answer)

            assertEquals(error, 1, questions)
        }
    }

    @Test
    fun `nobody has to wait if the phone has no connection at all`() = runTest {
        isOnline = false

        assertEquals(broken, ask(broken, answer))

        assertEquals(1, questions)
    }

    @Test
    fun `nobody waits for minutes`() = runTest {
        assertEquals(broken, ask(broken, time = 40.seconds))

        assertEquals(2, questions)
    }
}
