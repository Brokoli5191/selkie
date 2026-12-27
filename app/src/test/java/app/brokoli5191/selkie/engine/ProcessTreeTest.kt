package app.brokoli5191.selkie.engine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProcessTreeTest {
    @get:Rule val procfs = TemporaryFolder()

    private val killed = mutableListOf<Int>()
    private var onKill: (pid: Int) -> Unit = {}
    private val tree by lazy {
        ProcessTree(procfs.root) { pid ->
            killed += pid
            onKill(pid)
            File(procfs.root, "$pid").deleteRecursively()
        }
    }

    private fun process(
        pid: Int,
        parent: Int,
        marker: String? = null,
        name: String = "python",
        state: Char = 'S',
    ) {
        val folder = File(procfs.root, "$pid").apply { mkdirs() }
        File(folder, "stat").writeText("$pid ($name) $state $parent 1 1 0 -1 4194560 100\n")
        val variables = listOfNotNull("HOME=/", marker?.let { "${ProcessTree.MARKER}=$it" })
        File(folder, "environ").writeText(variables.joinToString("") { "$it\u0000" })
    }

    private fun assertStops(vararg pids: Int) {
        tree.stop("mine")
        assertEquals(pids.toList(), killed.sorted())
    }

    @Test
    fun `leaves the app and other downloads alone`() {
        process(100, parent = 1, name = "selkie")
        process(200, parent = 100, marker = "mine")
        process(201, parent = 200, marker = "mine", name = "ffmpeg")
        process(300, parent = 100, marker = "other")
        process(301, parent = 300, marker = "other", name = "ffmpeg")

        assertStops(200, 201)
    }

    @Test
    fun `finds a helper that lost its parent`() {
        process(201, parent = 1, marker = "mine", name = "aria2c")

        assertStops(201)
    }

    @Test
    fun `finds helpers of any depth that have a clean environment`() {
        // The numbers wrap around, so a child can have a smaller one than its parent.
        process(200, parent = 100, marker = "mine")
        process(150, parent = 200)
        process(120, parent = 150)

        assertStops(120, 150, 200)
    }

    @Test
    fun `a strange program name does not confuse it`() {
        process(200, parent = 100, marker = "mine", name = "a) S 1 (b")
        process(201, parent = 200, name = "x) Z 1 (y z")

        assertStops(200, 201)
    }

    @Test
    fun `stops what is started in the meantime`() {
        process(200, parent = 100, marker = "mine")
        onKill = { pid -> if (pid == 200) process(202, parent = 1, marker = "mine") }

        assertStops(200, 202)
    }

    @Test
    fun `does not wait for a process that is dead but still listed`() {
        process(200, parent = 100, marker = "mine", state = 'Z')

        assertStops()
    }

    @Test
    fun `copes with processes that vanish while it looks and with other files`() {
        File(procfs.root, "199").mkdirs()
        File(procfs.root, "198").mkdirs()
        File(procfs.root, "198/stat").writeText("")
        File(procfs.root, "self").mkdirs()
        File(procfs.root, "uptime").writeText("1 2")
        process(200, parent = 100, marker = "mine")

        assertStops(200)
    }

    @Test
    fun `gives up on a process that cannot be stopped`() {
        process(200, parent = 100, marker = "mine", state = 'D')
        val stubborn = ProcessTree(procfs.root) { killed += it }

        stubborn.stop("mine")

        assertTrue(killed.size > 1)
    }
}
