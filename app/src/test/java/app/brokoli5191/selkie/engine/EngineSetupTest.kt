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
import org.junit.Assert.assertFalse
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

    /** Everything that a [damagedSetup] has done. */
    private val done = mutableListOf<String>()

    private fun damagedSetup(
        startsPython: suspend () -> Boolean = { true },
        unpackAgain: suspend () -> Unit = {},
    ) =
        EngineSetup(
            startsPython = startsPython,
            unpackAgain = {
                done += "again"
                delay(5.seconds)
                unpackAgain()
            },
            unpack = { done += "unpack" },
        )

    @Test
    fun `unpacks everything once more if Python does not start`() = runTest {
        var isDamaged = true
        val setup = damagedSetup({ !isDamaged }) { isDamaged = false }

        setup.ensureReady()
        setup.ensureReady()

        assertEquals(listOf("unpack", "again"), done)
    }

    @Test
    fun `if that does not help, it is not done over and over`() = runTest {
        val setup = damagedSetup(startsPython = { false })
        setup.ensureReady()

        setup.repair()
        setup.ensureReady()

        assertEquals(listOf("unpack", "again"), done)
    }

    @Test
    fun `files that are damaged later are unpacked once, however many notice it`() = runTest {
        val setup = damagedSetup()
        setup.ensureReady()
        val seen = watch(setup)

        repeat(3) { launch { setup.repair() } }
        testScheduler.advanceUntilIdle()

        assertEquals(listOf("unpack", "again"), done)
        assertEquals("It takes longer", listOf(false, true, false), seen)
    }

    @Test
    fun `nothing starts while everything is unpacked again`() = runTest {
        val setup = damagedSetup()
        setup.ensureReady()
        launch { setup.repair() }
        advanceTimeBy(1.seconds)

        var isReady = false
        launch {
            setup.ensureReady()
            isReady = true
        }
        advanceTimeBy(1.seconds)
        assertFalse(isReady)

        testScheduler.advanceUntilIdle()
        assertTrue(isReady)
    }

    @Test
    fun `what could not be unpacked again is there for the next one who needs it`() = runTest {
        val setup = damagedSetup { throw IOException("No space left on device") }
        setup.ensureReady()

        assertTrue(runCatching { setup.repair() }.exceptionOrNull() is IOException)
        setup.ensureReady()

        assertEquals(listOf("unpack", "again", "unpack"), done)
    }
}
