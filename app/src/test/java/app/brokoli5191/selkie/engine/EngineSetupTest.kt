package app.brokoli5191.selkie.engine

import app.brokoli5191.selkie.errors.ErrorCategory
import java.io.IOException
import java.util.zip.ZipException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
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

    private suspend fun assertFails(work: suspend () -> Unit): NotUnpackedException =
        runCatching { work() }.exceptionOrNull() as NotUnpackedException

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

        assertFails { setup.ensureReady() }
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

        assertFails { setup.repair() }
        setup.ensureReady()

        assertEquals(listOf("unpack", "again", "unpack"), done)
    }

    @Test
    fun `whoever asks for another try gets one, every time`() = runTest {
        val setup = damagedSetup()
        setup.ensureReady()
        assertFalse(setup.repair())
        done.clear()

        repeat(2) {
            setup.allowUnpacking()
            assertTrue(setup.repair())
        }

        assertEquals(listOf("again", "again"), done)
    }

    // For example "Resume all" for ten downloads that have failed because of it.
    @Test
    fun `ten taps at the same moment are one try`() = runTest {
        val setup = damagedSetup()
        setup.ensureReady()

        repeat(10) { setup.allowUnpacking() }
        val downloads = List(10) { async { setup.repair() } }
        // This one was too impatient, everything is being unpacked already.
        advanceTimeBy(1.seconds)
        setup.allowUnpacking()

        assertTrue(downloads.awaitAll().all { wasWanted -> wasWanted })
        assertEquals(listOf("unpack", "again"), done)
    }

    @Test
    fun `nobody has to ask again after Python has started`() = runTest {
        val setup = damagedSetup()
        setup.ensureReady()
        setup.allowUnpacking()

        setup.pythonHasStarted()

        assertFalse(setup.repair())
    }

    @Test
    fun `knows what it means if something cannot be unpacked`() = runTest {
        var problem = IOException("write failed: ENOSPC (No space left on device)")
        val setup = damagedSetup { throw problem }
        setup.ensureReady()
        assertEquals(ErrorCategory.StorageFull, assertFails { setup.repair() }.category)

        // There is room again, but a file in the APK is damaged.
        problem = ZipException("invalid stored block lengths")
        setup.allowUnpacking()

        assertEquals(
            ErrorCategory.PythonStillDoesNotStart,
            assertFails { setup.repair() }.category,
        )
    }

    @Test
    fun `being canceled is no problem with the files`() = runTest {
        val setup = EngineSetup { awaitCancellation() }

        val timeout = runCatching { withTimeout(1.seconds) { setup.ensureReady() } }

        assertTrue(timeout.exceptionOrNull() is TimeoutCancellationException)
    }
}
