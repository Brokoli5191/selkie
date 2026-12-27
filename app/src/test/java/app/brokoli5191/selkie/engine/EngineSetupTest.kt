package app.brokoli5191.selkie.engine

import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EngineSetupTest {
    private var attempts = 0

    private fun setup(time: Duration, fails: () -> Boolean = { false }) = EngineSetup {
        attempts++
        delay(time)
        if (fails()) throw IOException("No space left on device")
    }

    /** What somebody sees who looks at it all the time. */
    private fun TestScope.watch(setup: EngineSetup): List<Boolean> {
        val seen = mutableListOf<Boolean>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            setup.isSlow.toList(seen)
        }
        return seen
    }

    @Test
    fun `unpacks everything once, however many are waiting for it`() = runTest {
        val setup = setup(3.seconds)
        repeat(3) { launch { setup.ensureReady() } }
        testScheduler.advanceUntilIdle()

        setup.ensureReady()

        assertEquals(1, attempts)
    }

    @Test
    fun `tries again after a failure`() = runTest {
        val setup = setup(1.seconds, fails = { attempts == 1 })

        assertTrue(runCatching { setup.ensureReady() }.exceptionOrNull() is IOException)
        setup.ensureReady()

        assertEquals(2, attempts)
    }

    @Test
    fun `says nothing when everything is there already`() = runTest {
        val setup = setup(300.milliseconds)
        val seen = watch(setup)

        setup.ensureReady()
        testScheduler.advanceUntilIdle()

        assertTrue("$seen", true !in seen)
    }

    @Test
    fun `says when it takes longer, and when it is over`() = runTest {
        val setup = setup(5.seconds)
        val seen = watch(setup)

        launch { setup.ensureReady() }
        advanceTimeBy(2.seconds)
        assertEquals(listOf(false, true), seen)

        testScheduler.advanceUntilIdle()
        assertEquals(listOf(false, true, false), seen)
    }

    @Test
    fun `it is over after a failure as well`() = runTest {
        val setup = setup(5.seconds, fails = { true })
        val seen = watch(setup)

        runCatching { setup.ensureReady() }
        testScheduler.advanceUntilIdle()

        assertEquals(listOf(false, true, false), seen)
    }
}
