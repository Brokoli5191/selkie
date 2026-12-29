package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebsiteBreaksTest {
    /** A few seconds after a full minute. */
    private var now = (100.hours + 7.seconds).inWholeMilliseconds
    private var network = WIFI
    private var tasks = emptyList<Task>()

    private fun look() {
        tasks = tasks.withBreaks(now, network)
        assertEquals("Looking twice changes nothing", tasks, tasks.withBreaks(now, network))
    }

    private fun pass(time: Duration) {
        now += time.inWholeMilliseconds
        look()
    }

    private fun taskOf(id: Int) = tasks.first { it.id == "$id" }

    private fun change(id: Int, change: (Task) -> Task) {
        tasks = tasks.map { if (it.id == "$id") change(it) else it }
        look()
    }

    private fun begin(id: Int) = change(id) { it.copy(state = TaskState.LookingUp) }

    private fun getThrough(id: Int) {
        tasks = tasks.afterGettingThrough("$id")
        look()
    }

    private fun complete(id: Int) = change(id) { it.copy(state = TaskState.Completed(emptyList())) }

    /** The website turns a task away, which begins before that if it has not yet. */
    private fun refuse(id: Int) {
        if (!taskOf(id).state.isRunning) begin(id)
        val website = checkNotNull(taskOf(id).websiteToSpare)
        tasks = tasks.afterRefusal("$id", website, REFUSAL.error, now, network.id)
        look()
    }

    private val rest
        get() = tasks.firstNotNullOf(Task::websiteBreak)

    private val timeLeft
        get() = (rest.until - now).milliseconds

    private val heldBack
        get() = tasks.filter(Task::isHeldBack).map { it.id.toInt() }

    private val trying
        get() = tasks.filter(Task::isTrying).map { it.id.toInt() }

    /** Waits until the end of the break, and whoever goes first then is turned away as well. */
    private fun refuseAfterBreak() {
        pass(timeLeft)
        refuse(trying.single())
    }

    @Test
    fun `everything that needs the website waits together`() {
        tasks = List(4) { task(it) } + task(4).copy(url = "https://example.com/video")

        refuse(0)

        assertEquals(listOf(0, 1, 2, 3), heldBack)
        assertTrue(trying.isEmpty())
        assertEquals(1, tasks.mapNotNull(Task::websiteBreak).distinct().size)
        assertNull(taskOf(4).websiteBreak)
    }

    @Test
    fun `a break ends with a full minute and is never too short`() {
        tasks = listOf(task(0))

        refuse(0)

        assertEquals((100.hours + 2.minutes).inWholeMilliseconds, rest.until)
        assertEquals(rest.until, tasks.nextEndOfBreak(now))
    }

    @Test
    fun `whoever comes later waits as well`() {
        tasks = listOf(task(0))
        refuse(0)

        tasks = tasks + task(1)
        look()

        assertEquals(listOf(0, 1), heldBack)
        assertEquals(taskOf(0).websiteBreak, taskOf(1).websiteBreak)
    }

    @Test
    fun `one goes first, and then the others follow`() {
        tasks = List(3) { task(it) }
        refuse(0)

        pass(1.minutes)
        assertTrue(trying.isEmpty())
        pass(1.minutes)
        assertEquals(listOf(0), trying)
        assertEquals(listOf(1, 2), heldBack)

        begin(0)
        assertEquals(listOf(1, 2), heldBack)
        getThrough(0)
        assertTrue(heldBack.isEmpty())
        assertTrue(trying.isEmpty())

        complete(0)
        assertTrue(tasks.all { it.websiteBreak == null })
    }

    @Test
    fun `a download that is done at once is proof enough`() {
        tasks = List(3) { task(it) }
        refuse(0)
        pass(timeLeft)
        begin(0)

        complete(0)

        assertTrue(tasks.all { it.websiteBreak == null && !it.isTrying })
    }

    // It had begun before, so nobody has asked the website for anything new.
    @Test
    fun `a download that is done in the meantime proves nothing`() {
        tasks = List(3) { task(it) }
        begin(1)
        refuse(0)

        getThrough(1)
        complete(1)

        assertEquals(listOf(0, 2), heldBack)
        assertNull(taskOf(1).websiteBreak)
    }

    // Otherwise a playlist would wait again and again for a video that nobody ever gets.
    @Test
    fun `each break is longer, and somebody else goes first the next time`() {
        tasks = List(9) { task(it) }
        refuse(0)

        val lengths =
            List(4) {
                refuseAfterBreak()
                timeLeft.inWholeMinutes
            }

        assertEquals(listOf(5L, 15L, 30L, 60L), lengths)
        assertEquals(listOf(1, 1, 1, 1, 0, 0, 0, 0, 0), tasks.map(Task::refusals))
        assertEquals(9, heldBack.size)
        assertEquals(
            listOf(4, 5, 6, 7, 8, 0, 1, 2, 3),
            tasks.sortedWith(turns).map { it.id.toInt() },
        )
    }

    // All three were at it already when the first one was turned away.
    @Test
    fun `several refusals at the same time are one`() {
        tasks = List(4) { task(it) }
        repeat(3) { begin(it) }

        repeat(3) {
            refuse(it)
            now += 5_000
        }

        assertEquals(1, rest.number)
        assertEquals((100.hours + 2.minutes).inWholeMilliseconds, rest.until)
        assertEquals(listOf(0, 0, 0, 0), tasks.map(Task::refusals))
    }

    @Test
    fun `the first bytes do not count if nothing comes of them`() {
        tasks = List(3) { task(it) }
        refuse(0)
        pass(timeLeft)
        begin(0)
        getThrough(0)
        assertTrue(heldBack.isEmpty())

        pass(5.seconds)
        refuse(0)

        assertEquals(listOf(0, 1, 2), heldBack)
        assertEquals(2, rest.number)
    }

    @Test
    fun `an old break does not make the next one longer`() {
        tasks = List(3) { task(it) }
        refuse(0)
        pass(timeLeft)
        begin(0)
        getThrough(0)

        pass(2.hours)
        refuse(1)

        assertEquals(1, rest.number)
    }

    @Test
    fun `only one has failed when nothing helps`() {
        tasks = List(9) { task(it) }
        refuse(0)
        repeat(4) { refuseAfterBreak() }

        refuseAfterBreak()

        assertEquals(TaskState.Failed(REFUSAL.error), taskOf(4).state)
        val others = tasks.filterNot { it.id == "4" }.map(Task::state)
        assertEquals(List(8) { TaskState.Canceled(isInterrupted = true) }, others)
        assertTrue(tasks.all { it.websiteBreak == null })
    }

    @Test
    fun `nobody gives up as long as something still comes from there`() {
        tasks = List(9) { task(it) }
        begin(8)
        refuse(0)
        repeat(4) { refuseAfterBreak() }

        refuseAfterBreak()
        assertEquals(8, heldBack.size)
        assertEquals(60, timeLeft.inWholeMinutes)

        complete(8)
        refuseAfterBreak()
        assertTrue(heldBack.isEmpty())
    }

    @Test
    fun `one of them may try in another network`() {
        tasks = List(3) { task(it) }
        refuse(0)
        val before = rest

        network = OFFLINE
        look()
        assertTrue(trying.isEmpty())
        network = MOBILE_DATA
        look()
        assertEquals(listOf(0), trying)

        // It is not any better there.
        refuse(0)
        assertTrue(trying.isEmpty())
        assertEquals(before.copy(network = MOBILE_DATA.id), rest)
        assertEquals("It keeps its place", 0, taskOf(0).refusals)
    }

    @Test
    fun `whoever cannot try lets the next one go first`() {
        val states =
            listOf(
                TaskState.Canceled(),
                TaskState.Failed(REFUSAL.error.copy(asksForBreak = false)),
                TaskState.WaitingForNetwork(TaskState.Reason.NoAnswer),
                TaskState.Updating(REFUSAL.error),
            )
        for (state in states) {
            tasks = List(3) { task(it) }
            refuse(0)
            pass(timeLeft)
            begin(0)

            change(0) { it.copy(state = state) }

            assertEquals("$state", listOf(1), trying)
            assertFalse("$state", taskOf(0).isTrying)
        }
    }

    @Test
    fun `nobody waits for longer because of the clock`() {
        tasks = listOf(task(0))
        refuse(0)

        // Somebody has set it back.
        pass((-5).hours)
        val end = rest.until
        assertTrue("$timeLeft", timeLeft in 1.minutes..2.minutes)
        pass(30.seconds)
        assertEquals(end, rest.until)
        pass(timeLeft)
        assertEquals(listOf(0), trying)
    }

    private fun command(id: Int, vararg links: String) =
        task(id)
            .copy(
                url = links.joinToString("\n"),
                job = Task.Job.Command(CommandTemplate(1, "Music", "-x")),
            )

    @Test
    fun `a command waits for the website that takes the longest`() {
        val both = command(1, "https://example.org/a", "https://example.com/b")
        tasks = listOf(task(0), both, task(2).copy(url = "https://example.com/c"))
        assertNull("Nobody knows which one it was", both.websiteToSpare)
        refuse(0)
        assertEquals("example.org", taskOf(1).websiteBreak?.website)

        pass(1.minutes)
        refuse(2)
        assertEquals("example.com", taskOf(1).websiteBreak?.website)

        pass(1.minutes)
        assertEquals("The other one still needs a minute", listOf(0), trying)
        begin(0)
        pass(1.minutes)
        assertEquals(listOf(0, 1), trying)
    }

    @Test
    fun `a command for one website is like everything else from there`() {
        val command = command(0, "https://example.org/a", "https://example.org/b")
        tasks = listOf(command, task(1))
        assertEquals("example.org", command.websiteToSpare)

        refuse(0)

        assertEquals(listOf(0, 1), heldBack)
    }

    @Test
    fun `a live stream does not wait for anybody`() {
        val live = task(1).copy(info = MediaInfo(isLive = true))
        tasks = listOf(task(0), live, task(2).copy(recording = Task.Recording.Stopped))

        refuse(0)

        assertEquals(listOf(0), heldBack)
        assertNull(live.websiteToSpare)
    }

    @Test
    fun `there is one thing to say about each website`() {
        tasks =
            List(3) { task(it) } +
                List(2) { task(3 + it).copy(url = "https://example.com/$it") } +
                task(5).copy(url = "https://example.net/video")
        assertTrue(tasks.breakStatuses().isEmpty())

        refuse(0)
        pass(1.minutes)
        refuse(3)
        val statuses = tasks.breakStatuses()
        assertEquals(
            listOf("example.org", "example.com"),
            statuses.map { it.websiteBreak.website },
        )
        assertEquals(BreakStatus.Stage.Resting, statuses.first().stage)
        assertEquals("0", statuses.first().next.id)

        pass(1.minutes)
        assertEquals(BreakStatus.Stage.WaitingForPlace, tasks.breakStatuses().first().stage)
        begin(0)
        assertEquals(BreakStatus.Stage.Trying, tasks.breakStatuses().first().stage)

        getThrough(0)
        assertEquals("example.com", tasks.breakStatuses().single().websiteBreak.website)
    }

    @Test
    fun `there is nothing to say if nobody waits`() {
        tasks = listOf(task(0))
        refuse(0)
        pass(timeLeft)

        begin(0)

        assertTrue(tasks.breakStatuses().isEmpty())
        assertNull(tasks.nextEndOfBreak(now))
    }
}
