package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.FakeProcessRunner
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.PythonRuntime
import app.brokoli5191.selkie.errors.ErrorCategory
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class LiveRunnerTest {
    @get:Rule val temporary = TemporaryFolder()

    private val library by lazy {
        FakeMediaLibrary(File(temporary.root, "staging"), File(temporary.root, "saved"))
    }
    private val staging by lazy { library.staging("1", hidden = false).apply { create() } }

    /** Makes a video by copying what there is of it. */
    private val ffmpeg = FakeProcessRunner { command, _ ->
        File(command[command.indexOf("-i") + 1]).copyTo(File(command.last()))
        ProcessOutput(0)
    }
    private val logs by lazy { TaskLogs(File(temporary.root, "logs")) }
    private val history = mutableListOf<Pair<MediaInfo, List<String>>>()
    private var beforeRemembering = {}
    private var isOnline = true
    private val updates = RecordedUpdates()

    /** The task of each time that the recording has begun. */
    private val begun = mutableListOf<Task>()

    /** One run of the program that records, the first one has the [number] 1. */
    private inner class Part(val number: Int, private val updates: TaskRunner.Updates) {
        fun begin(isLive: Boolean = true) = updates.found(stream.copy(isLive = isLive))

        /** What there is after a [duration] is not a finished file yet. */
        suspend fun record(duration: Duration) {
            begin()
            File(staging.parts, "Stream.mp4.part").writeText("part $number\n")
            delay(duration)
        }

        fun say(progress: Progress) = updates.progress(progress)

        fun say(secondsRecorded: Int) = say(Progress(secondsRecorded = secondsRecorded))

        suspend fun finish(): TaskRunner.Result {
            File(staging.parts, "Stream.mp4.part").delete()
            File(staging.media, "Stream.mp4").writeText("part $number\n")
            return logs.open("1").use { log ->
                updates.beforeSaving(log)
                library.deliver(staging, false, DownloadPreferences(), log) {
                    history += stream to it
                }!!
            }
        }
    }

    private lateinit var play: suspend Part.() -> TaskRunner.Result
    private val media =
        object : TaskRunner {
            override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
                begun += task
                return Part(begun.size, updates).play()
            }

            override suspend fun cleanUp(task: Task) = Unit
        }

    /** The same one until the app is closed. */
    private var runner: LiveRunner? = null

    private fun TestScope.newRunner(): LiveRunner {
        val runtime = PythonRuntime(File("/lib"), File("/packages"), File("/yt-dlp"), File("/tmp"))
        val remember: Remember = { _, info, files, _ ->
            beforeRemembering()
            history += info to files
        }
        return LiveRunner(
            media,
            Recordings(ffmpeg, runtime, prepare = {}),
            library,
            logs,
            { isOnline },
            remember,
            testTimeSource,
        )
    }

    /** Runs [task] with a program that does the same as [play] each time that it is started. */
    private suspend fun TestScope.runStream(
        task: Task = task(),
        play: suspend Part.() -> TaskRunner.Result,
    ): TaskRunner.Result {
        staging
        this@LiveRunnerTest.play = play
        val runner = runner ?: newRunner().also { runner = it }
        return runner.run(task, updates)
    }

    private val stream = MediaInfo(id = "x1", title = "Stream", isLive = true)

    private fun task(recording: Task.Recording? = null) =
        Task(
            url = "https://odd.test/x1",
            job = Task.Job.Media(DownloadPreferences()),
            info = if (recording == null) MediaInfo() else stream,
            id = "1",
            recording = recording,
        )

    private val broken = failure(ErrorCategory.Network)
    private val over = failure(ErrorCategory.Unavailable)

    /** The names of the files in the folder of the user, with their content. */
    private fun TaskRunner.Result.saved(): Map<String, String> {
        assertTrue("$this", this is TaskRunner.Result.Completed)
        val files = (this as TaskRunner.Result.Completed).files
        assertEquals(listOf(stream to files), history)
        assertTrue("The folder of the task is still there", !staging.root.exists())
        return files.associate { File(it).name to File(it).readText().trim() }
    }

    @Test
    fun `a video is not a live stream`() = runTest {
        val result = runStream {
            begin(isLive = false)
            broken
        }

        assertEquals(broken, result)
        assertEquals(1, begun.size)
        assertTrue(ffmpeg.commands.isEmpty())
    }

    @Test
    fun `whoever stops a recording gets what there is`() = runTest {
        launch {
            delay(10.seconds)
            updates.stop()
        }

        val result = runStream {
            record(1.hours)
            broken
        }

        assertEquals(mapOf("Stream.mp4" to "part 1"), result.saved())
        assertEquals(10_000, currentTime)
        assertEquals(Progress.Stage.Processing, updates.progress.last().stage)
    }

    @Test
    fun `a recording without an entry in the history is named in the log`() = runTest {
        beforeRemembering = { throw IllegalStateException("database or disk is full") }

        val result = runStream {
            record(10.seconds)
            updates.stop()
            broken
        }

        assertTrue("$result", result is TaskRunner.Result.Completed)
        assertTrue("database or disk is full" in logs.read("1").joinToString())
    }

    @Test
    fun `it may break off in the same moment`() = runTest {
        isOnline = false

        val result = runStream {
            record(10.seconds)
            updates.stop()
            broken
        }

        assertEquals(mapOf("Stream.mp4" to "part 1"), result.saved())
    }

    @Test
    fun `it may be over and just be saved`() = runTest {
        launch {
            delay(10.seconds)
            updates.stop()
        }

        val result = runStream {
            record(9.seconds)
            // An SD card is slow.
            withContext(NonCancellable) { delay(5.seconds) }
            finish()
        }

        assertEquals(mapOf("Stream.mp4" to "part 1"), result.saved())
    }

    @Test
    fun `without anything there is nothing to save`() = runTest {
        updates.stop()

        val result = runStream {
            begin()
            awaitCancellation()
        }

        assertEquals(TaskRunner.Result.Nothing, result)
        assertTrue(history.isEmpty())
    }

    @Test
    fun `what somebody has stopped before only has to be saved`() = runTest {
        File(staging.parts, "Stream.mp4.part").writeText("part 0")

        val result = runStream(task(Task.Recording.Stopped)) { finish() }

        assertEquals(mapOf("Stream.mp4" to "part 0"), result.saved())
        assertTrue(begun.isEmpty())
    }

    @Test
    fun `a stream goes on in another file if the connection breaks`() = runTest {
        val result = runStream {
            record(1.minutes)
            if (number < 3) broken else finish()
        }

        val files = mapOf("Stream.mp4" to 1, "Stream (1).mp4" to 2, "Stream (2).mp4" to 3)
        assertEquals(files.mapValues { "part ${it.value}" }, result.saved())
        assertEquals(3.minutes + 6.seconds, currentTime.milliseconds)
        // It has to ask the website, and it knows how to write a file that can end at any time.
        assertEquals(listOf(null, Task.Recording.Running), begun.map { it.recording }.distinct())
        assertEquals(listOf(MediaInfo(), stream, stream), begun.map { it.info })
    }

    @Test
    fun `the queue waits for the network, and then the stream goes on`() = runTest {
        isOnline = false
        val first = runStream {
            record(1.seconds)
            broken
        }
        assertEquals(broken, first)
        assertEquals("Nothing gets lost until then", 1, staging.recordings.size)

        isOnline = true
        val result = runStream(task(Task.Recording.Running)) { finish() }

        val files = mapOf("Stream.mp4" to "part 1", "Stream (1).mp4" to "part 2")
        assertEquals(files, result.saved())
    }

    private val lengths
        get() = updates.progress.map { it.secondsRecorded }

    @Test
    fun `a recording says how much there is and not how far it is`() = runTest {
        runStream {
            record(1.minutes)
            say(60)
            // The stream is over, and its file is complete.
            say(Progress(fraction = 1f))
            finish()
        }

        val amount = Progress(secondsRecorded = 60, bytesRecorded = PART)
        assertEquals(listOf(Progress(), amount, amount), updates.progress)
    }

    @Test
    fun `all parts of a stream count`() = runTest {
        runStream {
            record(1.minutes)
            say(60)
            if (number < 3) broken else finish()
        }

        // In between it waits, and in the end the videos are made.
        assertEquals(listOf(null, 60, null, 60, 120, null, 120, 180, null), lengths)
        assertEquals(3 * PART, updates.progress.last { it.bytesRecorded != null }.bytesRecorded)
    }

    @Test
    fun `what has left no file does not count`() = runTest {
        runStream {
            begin()
            say(10)
            if (number == 1) broken else finish()
        }

        assertEquals(listOf(null, 10, null, null, 10), lengths)
    }

    @Test
    fun `the length goes on after a break and begins anew after the app was closed`() = runTest {
        isOnline = false
        suspend fun recordAgain() =
            runStream(task(Task.Recording.Running)) {
                record(1.minutes)
                say(60)
                broken
            }

        recordAgain()
        recordAgain()
        assertEquals(
            Progress(secondsRecorded = 120, bytesRecorded = 2 * PART),
            updates.progress.last(),
        )

        runner = null
        recordAgain()
        assertEquals(
            Progress(secondsRecorded = 60, bytesRecorded = 3 * PART),
            updates.progress.last(),
        )
    }

    @Test
    fun `a recording goes on after the app was closed`() = runTest {
        File(staging.parts, "Stream.mp4.part").writeText("part 0")

        val result = runStream(task(Task.Recording.Running)) { finish() }

        val files = mapOf("Stream.mp4" to "part 0", "Stream (1).mp4" to "part 1")
        assertEquals(files, result.saved())
    }

    @Test
    fun `nothing gets lost when the stream is over`() = runTest {
        val result = runStream {
            if (number == 2) return@runStream over
            record(1.minutes)
            broken
        }

        assertEquals(mapOf("Stream.mp4" to "part 1"), result.saved())
        assertEquals(2, begun.size)
    }

    @Test
    fun `an error is one if there is nothing to save`() = runTest {
        val result = runStream {
            begin()
            over
        }

        assertEquals(over, result)
        assertEquals(1, begun.size)
    }

    // The router begins anew, or the website has a problem.
    @Test
    fun `a stream can be gone for some minutes`() = runTest {
        val reasons =
            listOf(broken, failure(ErrorCategory.Unknown), failure(ErrorCategory.ExtractorBroken))
        val result = runStream {
            when {
                currentTime < 60_000 -> record(1.minutes)
                currentTime < 600_000 -> delay(5.seconds)
                else -> {
                    begin()
                    return@runStream finish()
                }
            }
            reasons[number % 3]
        }

        assertEquals(
            mapOf("Stream.mp4" to 1, "Stream (1).mp4" to begun.size).mapValues {
                "part ${it.value}"
            },
            result.saved(),
        )
        // At first it asks often, and later twice a minute.
        assertTrue("${begun.size} times", begun.size in 15..25)
        val stages = updates.progress.map { it.stage }
        val expected =
            listOf(Progress.Stage.Downloading) +
                List(begun.size - 1) { Progress.Stage.Waiting } +
                listOf(Progress.Stage.Downloading, Progress.Stage.Processing)
        assertEquals(expected, stages)
    }

    @Test
    fun `it is over if it does not come back`() = runTest {
        val result = runStream {
            if (number == 1) record(1.hours) else delay(5.seconds)
            broken
        }

        assertEquals(mapOf("Stream.mp4" to "part 1"), result.saved())
        assertEquals(70.0, currentTime / 60_000.0, 1.0)
    }

    @Test
    fun `a stream that always breaks off ends as well`() = runTest {
        val result = runStream {
            record(2.seconds)
            broken
        }

        assertEquals(begun.size, result.saved().size)
        assertEquals(10.0, currentTime / 60_000.0, 1.0)
    }

    // Nobody knows its size, so it looks like a stream. But it begins anew each time.
    @Test
    fun `a file that always breaks off ends as well`() = runTest {
        val result = runStream {
            check(number < 50) { "It would go on like this for ever" }
            begin()
            File(staging.parts, "Stream.mp4.part").writeText("A film".take(3 + number % 2))
            delay(1.minutes)
            broken
        }

        assertEquals(mapOf("Stream.mp4" to "A fi"), result.saved())
        // The first part has brought something new.
        assertEquals(11.0, currentTime / 60_000.0, 1.0)
    }

    @Test
    fun `without anything of it nobody waits that long`() = runTest {
        val result = runStream {
            begin()
            broken
        }

        assertEquals(broken, result)
        assertEquals(1.0, currentTime / 60_000.0, 0.5)
    }

    @Test
    fun `the user has to make room for the rest`() = runTest {
        val isFull = failure(ErrorCategory.StorageFull)
        val first = runStream {
            record(1.hours)
            isFull
        }

        assertEquals(isFull, first)
        assertEquals(1, begun.size)
        assertEquals("Nothing gets lost until then", 1, staging.recordings.size)
        assertTrue(ffmpeg.commands.isEmpty())

        val result = runStream(task(Task.Recording.Running)) { over }

        assertEquals(mapOf("Stream.mp4" to "part 1"), result.saved())
    }

    // Many websites have the whole stream when it is over.
    @Test
    fun `without anything of the stream there may still be a video of it`() = runTest {
        val result = runStream {
            if (number == 1) {
                begin()
                broken
            } else {
                begin(isLive = false)
                over
            }
        }

        assertEquals("It is not a recording any more", over, result)
        assertEquals(2, begun.size)
        assertEquals(listOf(true, false), updates.found.map { it.isLive })
    }

    // The program did not lose it, it only cannot make a song of it. That is no reason to begin
    // anew.
    @Test
    fun `what has come to its end is not recorded again`() = runTest {
        val result = runStream {
            check(number < 5) { "It would go on like this for ever" }
            record(1.minutes)
            say(Progress(Progress.Stage.Processing))
            failure(ErrorCategory.Unknown)
        }

        assertEquals(mapOf("Stream.mp4" to "part 1"), result.saved())
        assertEquals(1, begun.size)
    }

    @Test
    fun `canceling the whole task keeps everything for later`() = runTest {
        val job = launch {
            runStream {
                record(1.hours)
                broken
            }
        }
        delay(1.minutes)
        job.cancelAndJoin()

        assertEquals(listOf("Stream.mp4.part"), staging.parts.list()!!.toList())
        assertTrue(history.isEmpty())
    }

    // Otherwise the queue would download it again.
    @Test
    fun `whatever has been saved stays saved when the task is canceled`() = runTest {
        var result: TaskRunner.Result? = null
        val job = launch {
            result = runStream {
                begin(isLive = false)
                withContext(NonCancellable) { delay(5.seconds) }
                finish()
            }
        }
        delay(2.seconds)
        job.cancelAndJoin()

        assertEquals(mapOf("Stream.mp4" to "part 1"), result!!.saved())
    }

    @Test
    fun `an exception does not count as the end of a recording`() {
        val exception =
            assertThrows(IllegalStateException::class.java) {
                runTest { runStream { error("no such program") } }
            }

        assertEquals("no such program", exception.message)
    }

    private companion object {
        /** The size of every file that has "part 1" and the end of the line in it. */
        const val PART = 7L
    }
}
