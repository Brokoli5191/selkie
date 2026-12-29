package app.brokoli5191.selkie.download

import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class TaskLogsTest {
    @get:Rule val temporary = TemporaryFolder()

    private val folder by lazy { File(temporary.root, "logs") }
    private val logs by lazy { TaskLogs(folder) }

    /** Everything that somebody sees who looks at the log from now on. */
    private fun TestScope.watch(taskId: String): List<List<String>> {
        val seen = mutableListOf<List<String>>()
        backgroundScope.launch { logs.lines(taskId).collect { seen += it } }
        runCurrent()
        return seen
    }

    @Test
    fun `can be read while the task runs and afterwards`() = runTest {
        val log = logs.open("1")
        log.add("one")
        assertEquals(listOf("one"), logs.lines("1").first())

        log.add("two")
        log.close()

        assertEquals(listOf("one", "two"), logs.lines("1").first())
        assertEquals(listOf("one", "two"), TaskLogs(folder).read("1"))
    }

    @Test
    fun `shows new lines to somebody who is looking already`() = runTest {
        val log = logs.open("1")
        val seen = watch("1")

        log.add("one")
        log.close()
        advanceTimeBy(1.seconds)

        assertEquals(listOf("one"), seen.last())
    }

    @Test
    fun `shows the lines to somebody who came before the program started`() = runTest {
        // The task counts as running as soon as it is its turn. Its log is opened a little later,
        // for a command only after the cookies have been written.
        val seen = watch("1")

        logs.open("1").add("one")
        advanceTimeBy(1.seconds)

        assertEquals(listOf("one"), seen.last())
    }

    @Test
    fun `does not flood the screen but shows the last line`() = runTest {
        val log = logs.open("1")
        val seen = watch("1")

        repeat(1000) {
            log.add("$it")
            delay(1.milliseconds)
        }
        advanceTimeBy(1.seconds)

        assertTrue("${seen.size} updates", seen.size <= 12)
        assertEquals("999", seen.last().last())
    }

    @Test
    fun `drops the oldest lines of an endless log`() {
        val log = logs.open("1")

        repeat(5000) { log.add("$it") }

        assertEquals(2000, logs.read("1").size)
        assertEquals("4999", logs.read("1").last())
    }

    @Test
    fun `is the same while the task runs and afterwards`() {
        val log = logs.open("1")
        log.add("one")
        log.add("two\nthree")
        val before = logs.read("1")
        log.close()

        assertEquals(listOf("one", "two", "three"), before)
        assertEquals(before, logs.read("1"))
    }

    @Test
    fun `several programs write into the same log until a new attempt begins`() {
        logs.open("1").use { it.add("first") }

        logs.open("1").use { it.add("second") }

        assertEquals(listOf("first", "second"), logs.read("1"))

        logs.delete("1")
        logs.open("1").use { it.add("third") }

        assertEquals(listOf("third"), logs.read("1"))
    }

    @Test
    fun `the end of an old attempt does not hide the new one`() {
        val old = logs.open("1")
        val new = logs.open("1")
        new.add("new")

        old.close()

        assertEquals(listOf("new"), logs.read("1"))
    }

    @Test
    fun `deletes the logs of tasks that are gone`() {
        logs.open("1").use { it.add("one") }
        logs.open("2").use { it.add("two") }
        logs.open("3").use { it.add("three") }

        logs.delete("1")
        logs.deleteAllBut { setOf("3") }

        assertEquals(emptyList<String>(), logs.read("1"))
        assertEquals(emptyList<String>(), logs.read("2"))
        assertEquals(listOf("three"), logs.read("3"))
    }

    @Test
    fun `a dialog gets the end of an endless log without half a line`() {
        val lines = List(3000) { "[debug] line $it" }
        val shown = ("\n" + lines.joinToString("\n") + "\n").asLog().lines()

        assertEquals(lines.takeLast(shown.size), shown)
        assertTrue(shown.size in 1000..1200)
        assertEquals("via http://***@proxy.test", "via http://me:secret@proxy.test\n".asLog())
        // Half of a password would not look like one.
        assertEquals("", ("cookie: " + "secret".repeat(5000)).asLog())
    }

    @Test
    fun `secrets do not even get into the file`() {
        logs.open("1").use { it.add("header: Set-Cookie: SID=secret; path=/") }

        assertTrue(folder.listFiles().orEmpty().none { "secret" in it.readText() })
    }
}
