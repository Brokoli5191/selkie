package app.brokoli5191.selkie.engine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class YtDlpGateTest {
    private val gate = YtDlpGate()
    private val events = mutableListOf<String>()

    @Test
    fun `replacing waits for everybody who uses it`() = runTest {
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        launch { gate.use { first.await() } }
        launch { gate.use { second.await() } }
        launch { gate.replace { events += "replaced" } }
        runCurrent()

        first.complete(Unit)
        runCurrent()
        assertTrue(events.isEmpty())

        second.complete(Unit)
        runCurrent()
        assertEquals(listOf("replaced"), events)
    }

    @Test
    fun `nobody can start while it is being replaced`() = runTest {
        val copied = CompletableDeferred<Unit>()
        launch {
            gate.replace {
                copied.await()
                events += "replaced"
            }
        }
        runCurrent()
        launch { gate.use { events += "used" } }
        runCurrent()
        assertTrue(events.isEmpty())

        copied.complete(Unit)
        runCurrent()
        assertEquals(listOf("replaced", "used"), events)
    }

    @Test
    fun `waiting for a replacement holds nobody back`() = runTest {
        val download = CompletableDeferred<Unit>()
        launch { gate.use { download.await() } }
        launch { gate.replace {} }
        runCurrent()

        var started = false
        launch { gate.use { started = true } }
        runCurrent()

        assertTrue(started)
        download.complete(Unit)
    }

    @Test
    fun `a canceled user leaves`() = runTest {
        val user = launch { gate.use { CompletableDeferred<Unit>().await() } }
        runCurrent()
        user.cancelAndJoin()

        var replaced = false
        gate.replace { replaced = true }

        assertTrue(replaced)
    }

    @Test
    fun `a failed replacement opens the gate again`() = runTest {
        val failure = runCatching { gate.replace { error("no space") } }

        assertFalse(failure.isSuccess)
        assertEquals("fine", gate.use { "fine" })
    }
}
