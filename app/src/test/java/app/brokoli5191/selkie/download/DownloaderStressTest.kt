package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.storage.FreeSpace
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Things that nobody would think of. */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloaderStressTest {
    @Test
    fun `the queue stays in order whatever happens`() {
        for (seed in 1..200) runTest { doAnything(seed) }
    }

    private fun TestScope.doAnything(seed: Int) {
        val random = Random(seed)
        val queue = TestQueue(this)
        val runner = queue.runner
        val actions = mutableListOf<String>()

        repeat(150) { step ->
            runner.timeToStop = random.nextInt(0, 1500).milliseconds
            val id = random.nextInt(0, step + 1)
            val run = runner.active.randomOrNull(random)
            val action = random.nextInt(21)
            actions += "$action($id, ${run?.task?.id})"
            when (action) {
                0 -> queue.downloader.enqueue(someTask(step))
                1 -> {
                    val stream = MediaStream(size = random.nextLong(2_000_000_000))
                    val info = MediaInfo(streams = listOf(stream))
                    queue.downloader.enqueue(someTask(step).copy(info = info))
                }
                2 -> queue.downloader.cancel("$id")
                3 -> queue.downloader.restart("$id")
                4 -> queue.downloader.remove("$id")
                5 -> queue.downloader.allow("$id", Consent.entries.random(random))
                6 ->
                    queue.networks.value =
                        listOf(WIFI, MOBILE_DATA, HOTSPOT, LOGIN_PAGE, OFFLINE).random(random)
                7 -> queue.mobileDataAllowed.value = random.nextBoolean()
                8 -> queue.isHeld.value = random.nextBoolean()
                9 -> run?.result?.complete(DONE)
                10 -> run?.result?.complete(failure(ErrorCategory.Network))
                11 -> run?.result?.completeExceptionally(IOException("Broken pipe"))
                12 -> run?.updates?.found(MediaInfo())
                13 -> run?.updates?.progress(Progress(Progress.Stage.entries.random(random)))
                14 -> run?.result?.complete(failure(ErrorCategory.StorageFull))
                15 -> {
                    queue.spaceMeter.free = FreeSpace(phone = random.nextLong(3_000_000_000))
                    queue.spaceMeter.timeToMeasure = random.nextInt(0, 1500).milliseconds
                }
                16 -> queue.downloader.tryNow("$id")
                17,
                18 -> run?.result?.complete(REFUSAL)
                19 -> queue.downloader.removeStopped(setOf("$id", "${id + 1}"))
                20 ->
                    backgroundScope.launch {
                        queue.downloader.startOver { staying ->
                            val listed = queue.downloader.tasks.value.map(Task::id).toSet()
                            val running = queue.runner.activeIds.filter { it in listed }
                            assertTrue("seed $seed: $actions", staying().containsAll(running))
                            0
                        }
                    }
            }
            // Sometimes the next thing happens before the queue has noticed this one.
            if (random.nextBoolean()) advanceTimeBy(random.nextInt(0, 2000).milliseconds)
            if (random.nextBoolean()) {
                runCurrent()
                queue.check("seed $seed: $actions")
            }
        }

        queue.networks.value = WIFI
        queue.isHeld.value = false
        queue.spaceMeter.free = FreeSpace.Unknown
        // Until then, everybody has had the next chance after a problem with the network, and all
        // websites have had their break.
        advanceTimeBy(20.minutes)
        while (runner.active.isNotEmpty()) {
            runner.active.toList().forEach { it.result.complete(DONE) }
            advanceTimeBy(2.seconds)
            queue.check("seed $seed: $actions")
        }
        val left = queue.downloader.tasks.value.filter { it.state.isActive }
        assertEquals("seed $seed: $actions", emptyList<Task>(), left)
        assertTrue(queue.downloader.progress.value.isEmpty())
    }

    /** From one of two websites. */
    private fun someTask(number: Int) =
        task(number).run {
            if (number % 3 == 0) copy(url = "https://example.com/$number") else this
        }

    private fun TestQueue.check(message: String) {
        val active = runner.activeIds
        assertTrue(message, active.size <= 3)
        assertEquals(message, active.distinct(), active)
        val running = downloader.tasks.value.filter { it.state.isRunning }.map { it.id }
        // After a problem with the network the queue waits a moment for a message from Android, and
        // after one with the storage it has to look how much is free.
        val problems = listOf(ErrorCategory.Network, ErrorCategory.StorageFull).map(::failure)
        val undecided =
            runner.runs
                .filter { it.result.isCompleted && it !in runner.active }
                .filter { it.result.getCompletionExceptionOrNull() == null }
                .filter { it.result.getCompleted() in problems }
                .map { it.task.id }
        assertTrue(
            "$message: $running run but only $active do",
            (active + undecided).containsAll(running),
        )
        checkBreaks(message)
        val cleaned = runner.events.filter { it.startsWith("clean up") }
        cleaned.forEach { event ->
            val id = event.substringAfterLast(' ')
            val last = runner.events.indexOfLast { it == "stop $id" || it == "run $id" }
            assertTrue("$message: $event", runner.events.indexOf(event) > last)
        }
    }

    private fun TestQueue.checkBreaks(message: String) {
        val tasks = downloader.tasks.value
        for ((website, breaks) in
            tasks.mapNotNull(Task::websiteBreak).groupBy(WebsiteBreak::website)) {
            assertEquals("$message: $website", 1, breaks.distinct().size)
        }
        // If a break is over, somebody has to find that out.
        val isWaitingForNobody =
            tasks
                .filter { it.isHeldBack && now >= it.websiteBreak!!.until }
                .any { held ->
                    tasks.none { it.isTrying && it.websiteBreak == held.websiteBreak }
                }
        assertFalse("$message: nobody tries", isWaitingForNobody)
        assertTrue(message, tasks.none { it.isTrying && it.websiteBreak?.isOver != false })
    }

    /** The app uses several threads, unlike all other tests. */
    @Test
    fun `no task runs twice at a time when many threads use the queue`() = runBlocking {
        val runner = BusyRunner()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val downloader =
            Downloader(
                scope = scope,
                runner = runner,
                store = FakeTaskStore(),
                networks = flowOf(WIFI),
                mobileDataAllowed = flowOf(false),
                isHeld = flowOf(false),
                repairOf = { FakeToolRepair() },
            )

        withTimeout(60.seconds) {
            downloader.enqueue(List(300) { task(it) })
            coroutineScope {
                repeat(4) { seed ->
                    launch(Dispatchers.Default) {
                        val random = Random(seed)
                        repeat(5000) {
                            val id = "${random.nextInt(300)}"
                            when (random.nextInt(10)) {
                                0 -> downloader.remove(id)
                                in 1..4 -> downloader.cancel(id)
                                else -> downloader.restart(id)
                            }
                            yield()
                        }
                    }
                }
            }
            downloader.tasks.first { tasks -> tasks.none { it.state.isActive } }
        }
        scope.cancel()

        assertEquals(emptyList<String>(), runner.problems.toList())
    }

    private class BusyRunner : TaskRunner {
        private val active = ConcurrentHashMap.newKeySet<String>()
        val problems = ConcurrentLinkedQueue<String>()

        override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
            if (!active.add(task.id)) problems += "${task.id} runs twice"
            if (active.size > 3) problems += "$active run at the same time"
            try {
                repeat(20) {
                    updates.progress(Progress(fraction = it / 20f))
                    yield()
                }
                return DONE
            } finally {
                // Not in one withContext, that would throw if it returns to a canceled coroutine.
                withContext(NonCancellable) { withContext(Dispatchers.IO) { yield() } }
                active -= task.id
            }
        }

        override suspend fun cleanUp(task: Task) {
            if (task.id in active) problems += "${task.id} was deleted while it ran"
        }
    }
}
