package app.brokoli5191.selkie.service

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WakeLockTest {
    /** Lets go by itself when the time is over, as the real one does. */
    private class FakeWakeLock(private val now: () -> Long) : WakeLock {
        private var heldUntil = 0L
        var renewals = 0
            private set

        val isHeld: Boolean
            get() = now() < heldUntil

        override fun acquire(timeout: Duration) {
            heldUntil = now() + timeout.inWholeMilliseconds
            renewals++
        }

        override fun release() {
            heldUntil = 0
        }
    }

    @Test
    fun `is held without a gap for hours`() = runTest {
        val lock = FakeWakeLock { currentTime }
        val job = launch { lock.holdWhile(MutableStateFlow(true)) }
        runCurrent()

        repeat(180) {
            assertTrue("after $it minutes", lock.isHeld)
            advanceTimeBy(1.minutes)
        }

        assertTrue(lock.renewals > 1)
        job.cancelAndJoin()
    }

    @Test
    fun `is released when the last download ends`() = runTest {
        val lock = FakeWakeLock { currentTime }
        val isNeeded = MutableStateFlow(true)
        val job = launch { lock.holdWhile(isNeeded) }
        runCurrent()

        isNeeded.value = false
        runCurrent()
        assertFalse(lock.isHeld)

        isNeeded.value = true
        runCurrent()
        assertTrue(lock.isHeld)
        job.cancelAndJoin()
    }

    @Test
    fun `is released when the service ends`() = runTest {
        val lock = FakeWakeLock { currentTime }
        val job = launch { lock.holdWhile(MutableStateFlow(true)) }
        runCurrent()

        job.cancelAndJoin()

        assertFalse(lock.isHeld)
    }

    // Android releases it after this time, also if the process is frozen and cannot do it.
    @Test
    fun `is only asked for a few minutes at a time`() = runTest {
        val timeouts = mutableListOf<Duration>()
        val lock =
            object : WakeLock {
                override fun acquire(timeout: Duration) {
                    timeouts += timeout
                }

                override fun release() = Unit
            }
        val job = launch { lock.holdWhile(MutableStateFlow(true)) }

        advanceTimeBy(1.hours)
        job.cancel()

        assertTrue(timeouts.isNotEmpty())
        assertTrue("$timeouts", timeouts.all { it <= 10.minutes })
    }

    @Test
    fun `is not touched while nothing runs`() = runTest {
        val lock = FakeWakeLock { currentTime }
        val job = launch { lock.holdWhile(MutableStateFlow(false)) }
        runCurrent()

        assertEquals(0, lock.renewals)
        job.cancelAndJoin()
    }
}
