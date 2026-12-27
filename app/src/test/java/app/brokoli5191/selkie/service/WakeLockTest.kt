package app.brokoli5191.selkie.service

import kotlin.time.Duration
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

    @Test
    fun `ends by itself soon if nobody renews it`() = runTest {
        val lock = FakeWakeLock { currentTime }
        val job = launch { lock.holdWhile(MutableStateFlow(true)) }
        runCurrent()
        // The process is frozen from here on: nothing runs any more, but time goes by.
        job.cancel()
        lock.acquire(10.minutes)

        advanceTimeBy(10.minutes)

        assertFalse(lock.isHeld)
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
