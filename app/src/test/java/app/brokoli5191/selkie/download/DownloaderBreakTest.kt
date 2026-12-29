package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.errors.ErrorCategory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the queue does when a website asks for fewer requests. */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloaderBreakTest {
    private val noAnswer = TaskState.WaitingForNetwork(TaskState.Reason.NoAnswer)

    /** From another website than the others. */
    private fun elsewhere(number: Int) = task(number).copy(url = "https://example.com/$number")

    private val TestQueue.tasks
        get() = downloader.tasks.value

    private val TestQueue.rest
        get() = tasks.firstNotNullOf(Task::websiteBreak)

    private val TestQueue.timeLeft
        get() = (rest.until - now).milliseconds

    private val TestQueue.heldBack
        get() = tasks.filter(Task::isHeldBack).map(Task::id)

    private fun TestScope.pass(time: Duration) {
        advanceTimeBy(time)
        runCurrent()
    }

    private fun TestScope.waitForEnd(queue: TestQueue) = pass(queue.timeLeft)

    private fun TestQueue.refuse(vararg numbers: Int) = numbers.forEach { finish(it, REFUSAL) }

    /** Waits until the end of the break, and whoever goes first then is turned away as well. */
    private fun TestScope.refuseAfterBreak(queue: TestQueue) {
        waitForEnd(queue)
        queue.refuse(queue.runner.activeIds.single().toInt())
    }

    /** The first bytes of a download are there. */
    private fun TestScope.getThrough(queue: TestQueue, number: Int) {
        queue.runner.latest(number).updates.progress(Progress(fraction = 0.1f))
        runCurrent()
    }

    private fun TestQueue.finishAll() {
        while (runner.active.isNotEmpty()) finish(runner.activeIds.first().toInt())
    }

    @Test
    fun `a playlist of a hundred gets through a limit without a single failure`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(*IntArray(100) { it })
        repeat(40) { queue.finish(it) }

        queue.refuse(40)
        assertEquals("Those that run may go on", listOf("41", "42"), queue.runner.activeIds)
        queue.finish(41)
        queue.refuse(42)
        assertTrue(queue.runner.active.isEmpty())
        assertEquals(59, queue.heldBack.size)
        assertEquals("One break is enough", 1, queue.rest.number)

        waitForEnd(queue)
        assertEquals(listOf("40"), queue.runner.activeIds)
        getThrough(queue, 40)
        assertEquals(listOf("40", "42", "43"), queue.runner.activeIds)

        queue.finishAll()
        assertTrue(queue.tasks.all { it.state is TaskState.Completed })
        assertEquals("Only two had to ask twice", 102, queue.runner.runs.size)
    }

    @Test
    fun `other websites take the free places`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4, 5)
        queue.downloader.enqueue(List(4) { elsewhere(6 + it) })
        queue.refuse(1, 2, 3)
        assertEquals(listOf("6", "7", "8"), queue.runner.activeIds)

        // The other one gets a break of its own.
        pass(30.seconds)
        queue.refuse(6)
        assertEquals(listOf("7", "8"), queue.runner.activeIds)
        assertEquals(
            setOf("example.org", "example.com"),
            queue.tasks.mapNotNull { it.websiteBreak?.website }.toSet(),
        )

        waitForEnd(queue)
        assertEquals(listOf("7", "8", "1"), queue.runner.activeIds)
        assertEquals(listOf("2", "3", "4", "5", "6", "9"), queue.heldBack)
    }

    @Test
    fun `each break is longer, and nobody loses an attempt because of that`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(*IntArray(10) { it })
        queue.refuse(0, 1, 2)

        val lengths =
            List(4) {
                refuseAfterBreak(queue)
                queue.timeLeft.inWholeMinutes
            }
        assertEquals(listOf(5L, 15L, 30L, 60L), lengths)
        assertEquals("One at a time", 3 + 4, queue.runner.runs.size)
        assertEquals(10, queue.heldBack.size)
        assertTrue(queue.tasks.all { it.pauses == 0 })

        waitForEnd(queue)
        queue.finishAll()
        assertTrue(queue.tasks.all { it.state is TaskState.Completed })
    }

    @Test
    fun `when nothing helps, one has failed and the others can go on later`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(*IntArray(10) { it })
        queue.refuse(0, 1, 2)

        repeat(5) { refuseAfterBreak(queue) }

        val states = queue.tasks.map(Task::state)
        val interrupted = TaskState.Canceled(isInterrupted = true)
        assertEquals(1, states.count { it == TaskState.Failed(REFUSAL.error) })
        assertEquals(9, states.count { it == interrupted })
        pass(5.hours)
        assertTrue(queue.runner.active.isEmpty())

        // Whoever goes on with them later begins with a short break again.
        queue.downloader.restartAll(queue.tasks)
        runCurrent()
        assertEquals(3, queue.runner.active.size)
        queue.refuse(queue.runner.activeIds.first().toInt())
        assertEquals(1, queue.rest.number)
    }

    @Test
    fun `nobody gives up while something still comes from the website`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(0, 1, 2)
        queue.refuse(1, 2)

        repeat(8) {
            waitForEnd(queue)
            queue.refuse(queue.runner.activeIds.single { it != "0" }.toInt())
        }

        assertEquals(listOf("1", "2"), queue.heldBack)
        assertEquals(60, queue.timeLeft.inWholeMinutes)
    }

    @Test
    fun `the first bytes do not count if nothing comes of them`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4)
        queue.refuse(1, 2, 3)
        waitForEnd(queue)
        getThrough(queue, 1)
        assertEquals(listOf("1", "2", "3"), queue.runner.activeIds)

        queue.refuse(1)
        queue.refuse(2, 3)

        assertEquals(4, queue.heldBack.size)
        assertEquals(2, queue.rest.number)
    }

    // The first one has reached the website, and it had nothing against that.
    @Test
    fun `another error makes room for the next one at once`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3)
        queue.refuse(1, 2, 3)
        waitForEnd(queue)

        queue.finish(1, failure(ErrorCategory.Unavailable))

        assertTrue(queue.stateOf(1) is TaskState.Failed)
        assertEquals(listOf("2"), queue.runner.activeIds)
    }

    @Test
    fun `whoever does not want to wait goes first`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4)
        queue.refuse(1, 2, 3)

        queue.downloader.tryNow("4")
        runCurrent()
        assertEquals(listOf("4"), queue.runner.activeIds)

        getThrough(queue, 4)
        assertEquals(listOf("4", "1", "2"), queue.runner.activeIds)
    }

    @Test
    fun `an attempt that came too early costs nothing`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4)
        queue.refuse(1, 2, 3)
        val before = queue.rest

        repeat(3) {
            queue.downloader.tryNow("2")
            runCurrent()
            queue.refuse(2)
        }

        assertEquals(before, queue.rest)
        assertEquals(0, queue.taskOf(2)?.refusals)
        waitForEnd(queue)
        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `whoever does not want to wait still needs a free place`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2)
        queue.refuse(1, 2)
        queue.downloader.enqueue(List(4) { elsewhere(3 + it) })
        runCurrent()

        queue.downloader.tryNow("2")
        runCurrent()
        assertEquals(listOf("3", "4", "5"), queue.runner.activeIds)

        queue.finish(3)
        assertEquals(listOf("4", "5", "2"), queue.runner.activeIds)
    }

    @Test
    fun `whoever is canceled in the meantime does not come back`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3)
        queue.refuse(1, 2, 3)

        queue.downloader.cancel("1")
        waitForEnd(queue)
        assertTrue(queue.stateOf(1) is TaskState.Canceled)
        assertEquals(listOf("2"), queue.runner.activeIds)

        // The next one takes its place without another break.
        queue.downloader.cancel("2")
        runCurrent()
        assertEquals(listOf("3"), queue.runner.activeIds)
    }

    @Test
    fun `nothing is left of a break when everything is canceled`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3)
        queue.refuse(1, 2, 3)

        queue.downloader.cancelAll()
        pass(1.hours)
        assertEquals(3, queue.runner.runs.size)

        queue.enqueue(4)
        assertEquals(listOf("4"), queue.runner.activeIds)
    }

    @Test
    fun `whatever comes later waits as well`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.refuse(1)

        queue.enqueue(2)

        assertTrue(queue.runner.active.isEmpty())
        assertEquals(listOf("1", "2"), queue.heldBack)
    }

    @Test
    fun `a break goes on after the app was closed`() = runTest {
        val store = FakeTaskStore()
        val before = TestQueue(this, store)
        before.enqueue(1, 2, 3, 4)
        before.refuse(1, 2)
        before.downloader.enqueue(elsewhere(5), elsewhere(6), elsewhere(7))
        pass(10.seconds)

        val queue = TestQueue(this, FakeTaskStore(store.writes.last()))

        // It was running or about to run, and it may be the reason why the app is gone.
        val interrupted = TaskState.Canceled(isInterrupted = true)
        assertEquals(List(4) { interrupted }, listOf(3, 5, 6, 7).map(queue::stateOf))
        assertEquals(listOf("1", "2", "4"), queue.heldBack)
        assertEquals(before.rest, queue.rest)

        waitForEnd(queue)
        assertEquals(listOf("1"), queue.runner.activeIds)
        queue.refuse(1)
        assertEquals("The website is still annoyed", 2, queue.rest.number)
    }

    private fun afterRestart(until: Long): List<Task> {
        val rest = WebsiteBreak("example.org", until, network = WIFI.id)
        return listOf(1, 2, 3).map { task(it).copy(websiteBreak = rest, isTrying = it == 2) }
    }

    @Test
    fun `nobody waits after a restart for what is long over`() = runTest {
        val queue = TestQueue(this, FakeTaskStore(afterRestart(until = 60_000)))
        assertEquals("Still one after the other", listOf("1"), queue.runner.activeIds)

        getThrough(queue, 1)

        assertEquals(listOf("1", "2", "3"), queue.runner.activeIds)
    }

    @Test
    fun `nobody waits after a restart because of another clock`() = runTest {
        val farAway = 1_000_000 + 300.hours.inWholeMilliseconds
        val queue = TestQueue(this, FakeTaskStore(afterRestart(farAway)))
        assertTrue(queue.runner.active.isEmpty())

        pass(2.minutes)

        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `the clock can change in the middle of a break`() = runTest {
        for (change in listOf((-5).hours, 5.hours)) {
            val queue = TestQueue(this)
            queue.now = 100.hours.inWholeMilliseconds
            queue.enqueue(1, 2)
            queue.refuse(1, 2)

            queue.now += change.inWholeMilliseconds
            assertTrue(queue.runner.active.isEmpty())
            pass(3.minutes)

            assertEquals("$change", listOf("1"), queue.runner.activeIds)
        }
    }

    @Test
    fun `another network is worth an attempt`() = runTest {
        val queue = TestQueue(this)
        queue.mobileDataAllowed.value = true
        queue.enqueue(1, 2, 3, 4)
        queue.refuse(1, 2, 3)
        val end = queue.rest.until

        queue.change(OFFLINE)
        pass(4.seconds)
        assertTrue(queue.runner.active.isEmpty())
        queue.change(MOBILE_DATA)
        assertEquals(listOf("1"), queue.runner.activeIds)

        // The website knows the phone there as well.
        queue.refuse(1)
        assertTrue(queue.runner.active.isEmpty())
        assertEquals(end, queue.rest.until)
        assertEquals(1, queue.rest.number)

        queue.change(WIFI)
        getThrough(queue, 1)
        assertEquals(listOf("1", "2", "3"), queue.runner.activeIds)
    }

    @Test
    fun `whoever has to wait for Wi-Fi does not go first`() = runTest {
        val queue = TestQueue(this, network = MOBILE_DATA)
        queue.enqueue(1, 2, 3)
        for (id in listOf("2", "3")) queue.downloader.allow(id, Consent.MobileData)
        runCurrent()
        queue.refuse(2, 3)

        waitForEnd(queue)

        val waiting = TaskState.WaitingForNetwork(TaskState.Reason.MobileData)
        assertEquals(waiting, queue.stateOf(1))
        assertEquals(listOf("2"), queue.runner.activeIds)
    }

    @Test
    fun `the break counts as well when the Wi-Fi is back`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2)
        queue.refuse(1, 2)

        queue.change(MOBILE_DATA)
        assertTrue(queue.heldBack.isEmpty())
        queue.change(WIFI)

        assertTrue(queue.runner.active.isEmpty())
        assertEquals(listOf("1", "2"), queue.heldBack)
    }

    // A server that is down has asked for nothing, and other videos may come from another one.
    @Test
    fun `a website that does not answer holds nobody back`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4)

        queue.finish(1, failure(ErrorCategory.Network))
        pass(1.seconds)

        assertEquals(noAnswer, queue.stateOf(1))
        assertEquals(listOf("2", "3", "4"), queue.runner.activeIds)
        assertTrue(queue.tasks.all { it.websiteBreak == null })
    }

    @Test
    fun `a live stream waits on its own`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4)
        queue.runner.latest(1).updates.found(MediaInfo(isLive = true))

        queue.refuse(1)
        pass(1.seconds)
        assertEquals(noAnswer, queue.stateOf(1))
        assertEquals(listOf("2", "3", "4"), queue.runner.activeIds)

        // It would be over by the time the others are allowed to go on.
        queue.refuse(2, 3, 4)
        pass(1.minutes)
        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    private fun command(number: Int, vararg links: String) =
        task(number)
            .copy(
                url = links.joinToString("\n"),
                job = Task.Job.Command(CommandTemplate(1, "Music", "-x")),
            )

    @Test
    fun `a command is like any other download of its website`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.downloader.enqueue(command(2, "https://example.org/a", "https://example.org/b"))
        runCurrent()

        queue.refuse(2)
        queue.enqueue(3)

        assertEquals(listOf("1"), queue.runner.activeIds)
        assertEquals(listOf("2", "3"), queue.heldBack)
    }

    @Test
    fun `nobody knows which website has turned away a command for several`() = runTest {
        val queue = TestQueue(this)
        queue.downloader.enqueue(command(1, "https://example.org/a", "https://example.com/b"))
        queue.enqueue(2)

        queue.refuse(1)
        pass(1.seconds)

        assertEquals(noAnswer, queue.stateOf(1))
        assertEquals(listOf("2"), queue.runner.activeIds)
    }

    @Test
    fun `an update of yt-dlp comes first`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2)
        queue.refuse(1, 2)

        queue.isHeld.value = true
        waitForEnd(queue)
        assertTrue(queue.runner.active.isEmpty())

        queue.isHeld.value = false
        runCurrent()
        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `whoever goes first can get a newer yt-dlp`() = runTest {
        val queue = TestQueue(this)
        queue.repair.isAllowed = true
        queue.enqueue(1, 2, 3)
        queue.refuse(1, 2, 3)
        waitForEnd(queue)

        queue.finish(1, failure(ErrorCategory.ExtractorBroken))

        assertTrue(queue.stateOf(1) is TaskState.Updating)
        assertEquals(listOf("2"), queue.runner.activeIds)
        assertFalse(queue.taskOf(1)!!.isTrying)
    }

    @Test
    fun `the phone stays awake until the break is over`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)

        queue.refuse(1)

        assertTrue(queue.stateOf(1)!!.keepsAwake)
    }
}
