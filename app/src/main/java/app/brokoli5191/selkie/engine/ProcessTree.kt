package app.brokoli5191.selkie.engine

import android.os.Process
import java.io.File

/**
 * Stops a program together with everything it started. yt-dlp starts ffmpeg, aria2c and QuickJS,
 * and those would go on without it.
 *
 * Every program gets a random marker in its environment. The programs it starts inherit the marker
 * and keep it even when their parent is gone.
 */
class ProcessTree(
    private val procfs: File = File("/proc"),
    private val kill: (pid: Int) -> Unit = Process::killProcess,
) {
    fun stop(marker: String) {
        // A program can start another one while it is being stopped, so look again until nothing
        // is left. A stopped process loses its environment at once and is not found twice.
        repeat(ATTEMPTS) {
            val tree = find(marker)
            if (tree.isEmpty()) return
            tree.forEach(kill)
            Thread.sleep(PAUSE_MS)
        }
    }

    private fun find(marker: String): Set<Int> {
        val parents = parents()
        val tree = parents.keys.filterTo(mutableSetOf()) { marker in read(it, "environ") }
        do {
            val children = parents.filterValues { it in tree }.keys
        } while (tree.addAll(children))
        return tree
    }

    /** The parent of every process that this app can see. Android shows an app only its own. */
    private fun parents(): Map<Int, Int> =
        procfs
            .list()
            .orEmpty()
            .mapNotNull(String::toIntOrNull)
            .mapNotNull { pid -> parentOf(pid)?.let { pid to it } }
            .toMap()

    // "pid (name) state parent ...", where the name may contain spaces and brackets.
    private fun parentOf(pid: Int): Int? {
        val (state, parent) =
            read(pid, "stat").substringAfterLast(") ").split(' ').takeIf { it.size > 1 }
                ?: return null
        return parent.toIntOrNull().takeIf { state != ZOMBIE }
    }

    private fun read(pid: Int, name: String): String = runCatching {
        File(procfs, "$pid/$name").readText()
    }
        .getOrDefault("")

    companion object {
        const val MARKER = "SELKIE_PROCESS"
        private const val ZOMBIE = "Z"
        private const val ATTEMPTS = 50
        private const val PAUSE_MS = 20L
    }
}
