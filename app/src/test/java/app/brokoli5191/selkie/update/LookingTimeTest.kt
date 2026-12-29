package app.brokoli5191.selkie.update

import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LookingTimeTest {
    @Test
    fun `an answer that is there at once waits a moment`() = runTest {
        assertEquals("1.0.1", lasting(900.milliseconds) { "1.0.1" })
        assertEquals(900, currentTime)
    }

    @Test
    fun `a slow answer comes no later than without that`() = runTest {
        lasting(900.milliseconds) { delay(2_000) }

        assertEquals(2_000, currentTime)
    }

    @Test
    fun `a failure waits as well`() = runTest {
        val failure = runCatching { lasting(900.milliseconds) { throw IOException("offline") } }

        assertEquals("offline", failure.exceptionOrNull()?.message)
        assertEquals(900, currentTime)
    }
}
