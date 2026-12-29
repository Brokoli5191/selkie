package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.net.NetworkState
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DownloaderNetworkTest {
    private val waiting = TaskState.WaitingForNetwork(TaskState.Reason.Offline)
    private val waitingForWifi = TaskState.WaitingForNetwork(TaskState.Reason.MobileData)
    private val inHotspot = TaskState.WaitingForNetwork(TaskState.Reason.MeteredWifi)
    private val waitingForLogin = TaskState.WaitingForNetwork(TaskState.Reason.WifiLogin)
    private val noAnswer = TaskState.WaitingForNetwork(TaskState.Reason.NoAnswer)

    @Test
    fun `running tasks wait when the connection is gone and go on when it is back`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4)

        queue.change(OFFLINE)
        advanceTimeBy(4.seconds)
        assertTrue(queue.runner.active.isEmpty())
        assertEquals(List(4) { waiting }, queue.downloader.tasks.value.map { it.state })

        queue.change(WIFI)
        assertEquals(listOf("1", "2", "3"), queue.runner.activeIds)
        assertEquals(TaskState.Queued, queue.stateOf(4))
    }

    @Test
    fun `a short interruption stops nothing`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)

        repeat(5) {
            queue.change(OFFLINE)
            advanceTimeBy(2.seconds)
            queue.change(WIFI)
            advanceTimeBy(1.seconds)
        }

        assertEquals(listOf("run 1"), queue.runner.events)
        assertEquals(TaskState.LookingUp, queue.stateOf(1))
    }

    @Test
    fun `a phone without connection does not even try`() = runTest {
        val queue = TestQueue(this, network = OFFLINE)

        queue.enqueue(1)

        assertTrue(queue.runner.runs.isEmpty())
        assertEquals(waiting, queue.stateOf(1))
    }

    @Test
    fun `a task that fails because the connection has just gone waits for it`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)

        queue.change(OFFLINE)
        advanceTimeBy(1.seconds)
        queue.finish(1, failure(ErrorCategory.Network))
        assertEquals(waiting, queue.stateOf(1))
        assertEquals(1, queue.runner.runs.size)

        queue.change(WIFI)
        assertEquals(TaskState.LookingUp, queue.stateOf(1))
    }

    @Test
    fun `a task that began after the connection had gone waits for it as well`() = runTest {
        val queue = TestQueue(this)
        queue.change(OFFLINE)
        advanceTimeBy(1.seconds)

        // Still within the time in which a missing connection counts as an interruption.
        queue.enqueue(1)
        if (queue.runner.runs.isNotEmpty()) queue.finish(1, failure(ErrorCategory.Network))
        advanceTimeBy(5.seconds)

        assertEquals(waiting, queue.stateOf(1))
    }

    @Test
    fun `a task that loses its connections in a change of the network tries again`() = runTest {
        val queue = TestQueue(this)
        queue.mobileDataAllowed.value = true
        queue.enqueue(1)

        queue.change(MOBILE_DATA)
        assertEquals(listOf("run 1"), queue.runner.events)
        queue.finish(1, failure(ErrorCategory.Network))

        assertEquals(listOf("run 1", "stop 1", "run 1"), queue.runner.events)
    }

    /** The website does not answer, or the router has lost its connection. */
    private fun TestScope.getNoAnswer(queue: TestQueue) {
        queue.finish(1, failure(ErrorCategory.Network))
        // Android can be a little later with its message about a lost network.
        advanceTimeBy(1.seconds)
        runCurrent()
    }

    @Test
    fun `a website that does not answer gets three more chances`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)

        for ((runs, pause) in listOf(1 to 1.minutes, 2 to 5.minutes, 3 to 15.minutes)) {
            getNoAnswer(queue)
            assertEquals(noAnswer, queue.stateOf(1))

            advanceTimeBy(pause)
            assertEquals(runs, queue.runner.runs.size)
            runCurrent()
            assertEquals(runs + 1, queue.runner.runs.size)
        }
        getNoAnswer(queue)

        assertTrue(queue.stateOf(1) is TaskState.Failed)
    }

    // The phone may only be in another network at the moment.
    @Test
    fun `a proxy that cannot be reached gets the same chances, one that refuses gets none`() =
        runTest {
            val queue = TestQueue(this)
            queue.enqueue(1, 2)

            queue.finish(1, failure(ErrorCategory.ProxyUnreachable))
            queue.finish(2, failure(ErrorCategory.ProxyRefused))
            advanceTimeBy(1.seconds)
            runCurrent()

            assertEquals(noAnswer, queue.stateOf(1))
            assertTrue(queue.stateOf(2) is TaskState.Failed)
        }

    @Test
    fun `others take the place of a task that waits for its next chance`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4)

        getNoAnswer(queue)

        assertEquals(listOf("2", "3", "4"), queue.runner.activeIds)
    }

    @Test
    fun `another network is a chance at once`() = runTest {
        val queue = TestQueue(this)
        queue.mobileDataAllowed.value = true
        queue.enqueue(1)

        getNoAnswer(queue)
        queue.change(OFFLINE)
        assertEquals(noAnswer, queue.stateOf(1))
        advanceTimeBy(1.seconds)
        queue.change(MOBILE_DATA)
        assertEquals(TaskState.LookingUp, queue.stateOf(1))

        getNoAnswer(queue)
        queue.change(OFFLINE)
        advanceTimeBy(4.seconds)
        assertEquals(waiting, queue.stateOf(1))
        queue.change(WIFI)
        assertEquals(TaskState.LookingUp, queue.stateOf(1))
    }

    @Test
    fun `nobody has to wait for the next chance`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        getNoAnswer(queue)

        queue.downloader.cancel("1")
        advanceTimeBy(1.hours)
        assertTrue(queue.stateOf(1) is TaskState.Canceled)
        assertEquals(1, queue.runner.runs.size)

        queue.downloader.restart("1")
        runCurrent()
        assertEquals(TaskState.LookingUp, queue.stateOf(1))
    }

    @Test
    fun `a task can have its next chance at once and keeps its place`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4, 5)
        getNoAnswer(queue)

        queue.downloader.tryNow("1")
        runCurrent()
        assertEquals(TaskState.Queued, queue.stateOf(1))
        queue.finish(2)
        assertEquals(listOf("3", "4", "1"), queue.runner.activeIds)

        // The pause is over, so it does not end once more in the middle of the download.
        advanceTimeBy(1.minutes)
        assertEquals(TaskState.LookingUp, queue.stateOf(1))
        assertEquals(0, queue.downloader.tasks.value.first { it.id == "1" }.pauses)
    }

    @Test
    fun `only a pause can be cut short`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.change(OFFLINE)
        advanceTimeBy(4.seconds)

        queue.downloader.tryNow("1")

        assertEquals(waiting, queue.stateOf(1))
    }

    @Test
    fun `whoever starts a task again gives it all its chances back`() = runTest {
        val used = task(1, TaskState.Failed(failure(ErrorCategory.Network).error)).copy(pauses = 3)
        val queue = TestQueue(this, FakeTaskStore(listOf(used)))

        queue.downloader.restart("1")
        runCurrent()
        getNoAnswer(queue)

        assertEquals(noAnswer, queue.stateOf(1))
    }

    @Test
    fun `a task still waits for its next chance after a restart of the app`() = runTest {
        val queue = TestQueue(this, FakeTaskStore(listOf(task(1, noAnswer).copy(pauses = 1))))

        assertEquals(noAnswer, queue.stateOf(1))
        advanceTimeBy(5.minutes)
        runCurrent()

        assertEquals(TaskState.LookingUp, queue.stateOf(1))
    }

    @Test
    fun `other errors stay errors when the connection is gone`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.change(OFFLINE)

        queue.finish(1, failure(ErrorCategory.StorageFull))
        advanceTimeBy(5.seconds)

        assertTrue(queue.stateOf(1) is TaskState.Failed)
    }

    @Test
    fun `a download stops at once when only mobile data is left and that is forbidden`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)

        queue.change(MOBILE_DATA)
        assertTrue(queue.runner.active.isEmpty())
        assertEquals(waitingForWifi, queue.stateOf(1))

        queue.change(WIFI)
        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `the setting for mobile data counts immediately`() = runTest {
        val queue = TestQueue(this, network = MOBILE_DATA)
        queue.enqueue(1)
        assertEquals(waitingForWifi, queue.stateOf(1))

        queue.mobileDataAllowed.value = true
        runCurrent()
        assertEquals(TaskState.LookingUp, queue.stateOf(1))

        queue.mobileDataAllowed.value = false
        runCurrent()
        assertEquals(waitingForWifi, queue.stateOf(1))
        assertTrue(queue.runner.active.isEmpty())
    }

    /** What a download waits for if nothing is allowed, a hotspot, or mobile data as well. */
    private fun assertObstacles(
        network: NetworkState,
        none: TaskState.Reason?,
        hotspot: TaskState.Reason?,
        mobileData: TaskState.Reason?,
    ) {
        val found =
            listOf(
                network.obstacle(allowsMobileData = false, allowsMeteredWifi = false),
                network.obstacle(allowsMobileData = false, allowsMeteredWifi = true),
                network.obstacle(allowsMobileData = true, allowsMeteredWifi = false),
            )
        assertEquals(listOf(none, hotspot, mobileData), found)
    }

    @Test
    fun `only what costs money needs a permission`() {
        val offline = TaskState.Reason.Offline
        assertObstacles(WIFI, null, null, null)
        assertObstacles(OFFLINE, offline, offline, offline)
    }

    // Whoever allows the Wi-Fi of a train does not mean their own mobile data.
    @Test
    fun `mobile data and a hotspot are not the same`() {
        val mobileData = TaskState.Reason.MobileData

        assertObstacles(MOBILE_DATA, mobileData, mobileData, null)
        assertObstacles(HOTSPOT, TaskState.Reason.MeteredWifi, null, null)
        assertObstacles(HOTSPOT.copy(hasMeteredVpn = true), TaskState.Reason.MeteredVpn, null, null)
    }

    @Test
    fun `a login page keeps everything from getting through`() {
        val login = TaskState.Reason.WifiLogin
        assertObstacles(LOGIN_PAGE, login, login, login)

        // Android goes on with mobile data until somebody has signed in.
        val either = TaskState.Reason.WifiLoginOrMobileData
        assertObstacles(MOBILE_DATA.copy(wantsLogin = true), either, either, null)
    }

    @Test
    fun `tasks go on by themselves when somebody has signed in to the Wi-Fi`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)

        // Android needs a moment to find the login page.
        queue.change(LOGIN_PAGE)
        advanceTimeBy(4.seconds)
        assertEquals(waitingForLogin, queue.stateOf(1))
        assertTrue(queue.runner.active.isEmpty())

        queue.change(WIFI)
        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `whoever allows a hotspot does not allow mobile data`() = runTest {
        val queue = TestQueue(this, network = HOTSPOT)
        queue.enqueue(1, 2)
        assertEquals(inHotspot, queue.stateOf(1))

        queue.downloader.allow("1", Consent.MeteredWifi)
        runCurrent()
        assertEquals(listOf("1"), queue.runner.activeIds)
        assertEquals(inHotspot, queue.stateOf(2))

        // The train has left the station.
        queue.change(MOBILE_DATA)
        assertTrue(queue.runner.active.isEmpty())
        assertEquals(List(2) { waitingForWifi }, listOf(1, 2).map(queue::stateOf))

        queue.change(HOTSPOT)
        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `mobile data can be allowed for a single task`() = runTest {
        val queue = TestQueue(this, network = MOBILE_DATA)
        queue.enqueue(1, 2)

        queue.downloader.allow("2", Consent.MobileData)
        runCurrent()

        assertEquals(waitingForWifi, queue.stateOf(1))
        assertEquals(listOf("2"), queue.runner.activeIds)
    }

    @Test
    fun `mobile data can be allowed for everything that waits for Wi-Fi`() = runTest {
        val queue = TestQueue(this, network = MOBILE_DATA)
        queue.enqueue(1, 2, 3)
        queue.downloader.cancel("3")

        queue.downloader.allowForAll(Consent.MobileData)
        runCurrent()
        assertEquals(listOf("1", "2"), queue.runner.activeIds)

        // Nobody has said anything about these two.
        queue.downloader.restart("3")
        queue.enqueue(4)
        assertEquals(List(2) { waitingForWifi }, listOf(3, 4).map(queue::stateOf))
    }

    @Test
    fun `the reason to wait changes with the network`() = runTest {
        val queue = TestQueue(this, network = OFFLINE)
        queue.enqueue(1)

        queue.change(MOBILE_DATA)
        assertEquals(waitingForWifi, queue.stateOf(1))

        queue.change(OFFLINE)
        advanceTimeBy(4.seconds)
        assertEquals(waiting, queue.stateOf(1))
    }

    @Test
    fun `a task that only processes its files needs no network`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2)
        queue.runner.latest(1).updates.found(MediaInfo())
        queue.runner.latest(1).updates.progress(Progress(Progress.Stage.Processing))
        runCurrent()

        queue.change(OFFLINE)
        advanceTimeBy(10.seconds)
        assertEquals(listOf("1"), queue.runner.activeIds)
        assertEquals(TaskState.Downloading, queue.stateOf(1))
        assertEquals(waiting, queue.stateOf(2))

        queue.finish(1)
        assertTrue(queue.stateOf(1) is TaskState.Completed)
    }

    @Test
    fun `a task waits if it needs the network again after processing`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        val updates = queue.runner.latest(1).updates
        updates.progress(Progress(Progress.Stage.Processing))
        runCurrent()
        queue.change(OFFLINE)
        advanceTimeBy(10.seconds)

        // The next video of the same post.
        updates.progress(Progress(fraction = 0.5f))
        runCurrent()

        assertTrue(queue.runner.active.isEmpty())
        assertEquals(waiting, queue.stateOf(1))
    }

    @Test
    fun `the connection comes back while the programs are still ending`() = runTest {
        val queue = TestQueue(this)
        queue.runner.timeToStop = 2.seconds
        queue.enqueue(1)
        queue.change(OFFLINE)
        advanceTimeBy(4.seconds)

        queue.change(WIFI)
        assertEquals(TaskState.Queued, queue.stateOf(1))
        assertEquals(listOf("run 1"), queue.runner.events)

        advanceTimeBy(2.seconds)
        assertEquals(listOf("run 1", "stop 1", "run 1"), queue.runner.events)
    }

    @Test
    fun `a waiting task can be canceled and does not go on afterwards`() = runTest {
        val queue = TestQueue(this, network = OFFLINE)
        queue.enqueue(1)

        queue.downloader.cancel("1")
        queue.change(WIFI)

        assertTrue(queue.stateOf(1) is TaskState.Canceled)
        assertTrue(queue.runner.runs.isEmpty())
    }

    @Test
    fun `restarting without a connection waits for it`() = runTest {
        val queue =
            TestQueue(this, FakeTaskStore(listOf(task(1, TaskState.Canceled()))), network = OFFLINE)

        queue.downloader.restart("1")
        runCurrent()

        assertEquals(waiting, queue.stateOf(1))
    }

    @Test
    fun `an update of yt-dlp also holds back tasks that waited for the network`() = runTest {
        val queue = TestQueue(this, network = OFFLINE)
        queue.enqueue(1)
        queue.isHeld.value = true

        queue.change(WIFI)
        assertEquals(TaskState.Queued, queue.stateOf(1))
        assertTrue(queue.runner.runs.isEmpty())

        queue.isHeld.value = false
        runCurrent()
        assertEquals(listOf("1"), queue.runner.activeIds)
    }
}
