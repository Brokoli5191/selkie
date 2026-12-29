package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.YtDlp
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.PostPart
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class CommandRunnerTest {
    @get:Rule val temporary = TemporaryFolder()

    private val library by lazy { FakeMediaLibrary(temporary.root, temporary.root) }
    private val logs by lazy { TaskLogs(File(temporary.root, "logs")) }
    private val commands by lazy { File(temporary.root, "commands") }
    private val connections = FakeConnections(ConnectionSettings(proxy = "http://u:secret@a.b:1"))
    private val progress = mutableListOf<Progress>()

    private val updates =
        object : TaskRunner.Updates {
            override fun found(info: MediaInfo, images: List<PostPart>?) =
                error("Nobody looks anything up")

            override fun progress(progress: Progress) {
                this@CommandRunnerTest.progress += progress
            }
        }

    private fun runner(
        answer: suspend (arguments: List<String>, onLine: (String) -> Boolean) -> ProcessOutput,
    ) = runner(FakeYtDlp(answer))

    private fun runner(ytDlp: FakeYtDlp) =
        CommandRunner(
            ytDlp,
            YtDlpArguments("") { false },
            connections,
            folder = { File("/sdcard/Download") },
            restrictFilenames = { false },
            library,
            logs,
            commands,
            savedCommand = { savedCommand },
        )

    /** What somebody finds now on the page with the commands. */
    private var savedCommand: CommandTemplate? = null

    private fun task(url: String = "https://odd.test/x1") =
        Task(url, Task.Job.Command(CommandTemplate(1, "Song", "-x --audio-format mp3")), id = "1")

    private fun List<String>.after(option: String) = get(indexOf(option) + 1)

    private fun results(arguments: List<String>) =
        File(arguments.after("after_move:%(filepath)s").replace("%%", "%"))

    @Test
    fun `reports the finished files and tells the gallery`() = runTest {
        val runner = runner { arguments, _ ->
            results(arguments).writeText("/sdcard/a.mp3\n/sdcard/b.mp3\n/sdcard/b.mp3\n")
            ProcessOutput(0)
        }

        val result = runner.run(task(), updates)

        assertEquals(TaskRunner.Result.Completed(listOf("/sdcard/a.mp3", "/sdcard/b.mp3")), result)
        assertEquals(listOf(File("/sdcard/a.mp3"), File("/sdcard/b.mp3")), library.announced)
    }

    // The configuration contains the login of the proxy.
    @Test
    fun `what is left of a killed command can be deleted`() {
        for (id in listOf("killed", "waiting")) {
            File(commands, id).mkdirs()
            File(commands, "$id/config.txt").writeText("secret")
        }
        val runner = runner { _, _ -> error("Nobody runs it") }

        runner.deleteLeftovers {
            // It begins while the others are being looked for.
            File(commands, "new").mkdirs()
            setOf("waiting")
        }

        assertEquals(setOf("waiting", "new"), commands.list()!!.toSet())
    }

    @Test
    fun `a command that downloads nothing can succeed`() = runTest {
        val result = runner { _, _ -> ProcessOutput(0, "137 mp4 1080p") }.run(task(), updates)

        assertEquals(TaskRunner.Result.Completed(emptyList()), result)
    }

    @Test
    fun `says so if yt-dlp has left everything out`() = runTest {
        val archived = "[download] x1: One has already been recorded in the archive"

        val left = runner { _, _ -> ProcessOutput(0, archived) }.run(task(), updates)
        assertEquals(
            ErrorCategory.AlreadyInArchive,
            (left as TaskRunner.Result.Failed).error.category,
        )

        // Two links, and only one of them is new.
        val runner = runner { arguments, _ ->
            results(arguments).writeText("/sdcard/b.mp3\n")
            ProcessOutput(0, archived)
        }
        val result = runner.run(task(), updates)
        assertEquals(TaskRunner.Result.Completed(listOf("/sdcard/b.mp3")), result)
    }

    @Test
    fun `incognito leaves no trace in the archive`() = runTest {
        val usual = ConnectionSettings()
        connections.settings = usual.copy(archive = File("/archive.txt"))
        var config = ""
        val runner = runner { arguments, _ ->
            config = File(arguments.after("--config-locations")).readText()
            ProcessOutput(0)
        }

        runner.run(task(), updates)
        assertTrue(config, "'--download-archive' '/archive.txt'" in config)

        // Also if it waited for a network and incognito is off again.
        val command = Task.Job.Command(CommandTemplate(1, "Song", "-x"), incognito = true)
        runner.run(task().copy(job = command), updates)
        assertFalse(config, "--download-archive" in config)
    }

    @Test
    fun `the gallery also gets the files from before an error`() = runTest {
        val runner = runner { arguments, _ ->
            results(arguments).writeText("/sdcard/a.mp3\n")
            ProcessOutput(1, stderr = "WARNING: old\nERROR: [odd] x2: Video unavailable")
        }

        val error = (runner.run(task(), updates) as TaskRunner.Result.Failed).error

        assertEquals(ErrorCategory.Unavailable, error.category)
        assertEquals("ERROR: [odd] x2: Video unavailable", error.message)
        assertEquals(TaskError.Step.Download, error.step)
        assertEquals(listOf(File("/sdcard/a.mp3")), library.announced)
    }

    @Test
    fun `whoever starts a command again gets it as it is saved now`() = runTest {
        val formats = mutableListOf<String>()
        val runner = runner { arguments, _ ->
            val config = File(arguments.after("--config-locations")).readText()
            formats += config.trim().substringAfterLast(' ')
            ProcessOutput(0)
        }
        val again = task().let { it.copy(queuedAt = it.createdAt + 1) }
        val corrected = CommandTemplate(1, "Song", "-x --audio-format m4a")

        savedCommand = corrected
        runner.run(task(), updates)
        assertEquals("It waits as somebody has added it", listOf("mp3"), formats)

        runner.run(again, updates)
        assertEquals("m4a", formats.last())

        for (other in listOf(null, corrected.copy(name = "After a backup was restored"))) {
            savedCommand = other
            runner.run(again, updates)
            assertEquals("mp3", formats.last())
        }
    }

    // A command can name a file without its folder, for example with --download-archive.
    @Test
    fun `runs where the files of commands go`() = runTest {
        val folder = File(temporary.root, "videos")
        val ytDlp = FakeYtDlp { _, _ -> ProcessOutput(0) }
        val runner =
            CommandRunner(
                ytDlp,
                YtDlpArguments("") { false },
                connections,
                folder = { folder },
                restrictFilenames = { false },
                library,
                logs,
                commands,
                savedCommand = { null },
            )

        runner.run(task(), updates)

        assertEquals(listOf(folder), ytDlp.directories)
        assertTrue(folder.isDirectory)
    }

    @Test
    fun `runs in a folder of its own if the usual one cannot be made`() = runTest {
        var existed = false
        var directory: File? = null
        val ytDlp = FakeYtDlp { _, _ -> ProcessOutput(0) }
        val blocked = temporary.newFile("file")
        val runner =
            CommandRunner(
                object : YtDlp {
                    override suspend fun run(
                        arguments: List<String>,
                        where: File?,
                        onLine: (String) -> Boolean,
                    ): ProcessOutput {
                        directory = where
                        existed = where?.isDirectory == true
                        return ytDlp.run(arguments, where, onLine)
                    }
                },
                YtDlpArguments("") { false },
                connections,
                folder = { File(blocked, "videos") },
                restrictFilenames = { false },
                library,
                logs,
                commands,
                savedCommand = { null },
            )

        runner.run(task(), updates)

        assertEquals(File(commands, "1"), directory)
        assertTrue(existed)
    }

    @Test
    fun `counts the videos that a command could not save`() = runTest {
        val two = listOf("/sdcard/a/1.mp4", "/sdcard/b/1.mp4")

        assertEquals(TaskError.Partial(2, failed = 1), partialOf(emptyList(), two, links = 3))
        assertEquals(TaskError.Partial(2, failed = 1), partialOf(playlist(3), two))
        // Video and audio are two downloads, and each of them has its error.
        assertEquals(TaskError.Partial(2, failed = 1), partialOf(playlist(3), two, errors = 2))
        // The command has left out the others, for example with --match-filter.
        assertEquals(TaskError.Partial(2, failed = 1), partialOf(playlist(9), two))
        // A channel is a playlist of playlists.
        val channel = playlist(2)
        val tabs = channel.take(2) + playlist(2) + channel.drop(2) + playlist(1)
        assertEquals(TaskError.Partial(2, failed = 1), partialOf(tabs, two, errors = 2))
        // The same video in two formats.
        val formats = listOf("/sdcard/a.mp4", "/sdcard/a.m4a")
        assertEquals(TaskError.Partial(2, failed = 2), partialOf(playlist(3), formats, errors = 2))
    }

    // What --exec starts can fail as well, and then the file is there all the same.
    @Test
    fun `counts nothing if everything or nothing is there`() = runTest {
        val two = listOf("/sdcard/a/1.mp4", "/sdcard/b/1.mp4")

        assertEquals(null, partialOf(playlist(2), two, errors = 2))
        assertEquals(null, partialOf(playlist(2), emptyList(), errors = 2))
        assertEquals(null, partialOf(emptyList(), two.take(1)))
    }

    /** What yt-dlp prints about a playlist with that many entries. */
    private fun playlist(entries: Int): List<String> =
        listOf("[download] Downloading playlist: Mix") +
            List(entries) { "[download] Downloading item ${it + 1} of $entries" }

    /** What there is to say about a command that has failed. */
    private suspend fun partialOf(
        lines: List<String>,
        files: List<String>,
        errors: Int = 1,
        links: Int = 1,
    ): TaskError.Partial? {
        val runner = runner { arguments, onLine ->
            results(arguments).writeText(files.joinToString("\n"))
            lines.forEach { onLine(it) }
            // The lines from the beginning of a long command are gone by now.
            ProcessOutput(1, stderr = "ERROR: unable to download video data\n".repeat(errors))
        }
        val urls = List(links) { "https://odd.test/$it" }.joinToString(" ")
        return (runner.run(task(urls), updates) as TaskRunner.Result.Failed).error.partial
    }

    @Test
    fun `yt-dlp may be too old for a command as well`() = runTest {
        val refused =
            ProcessOutput(
                exitCode = 1,
                stderr = "ERROR: unable to download video data: HTTP Error 403: Forbidden",
            )
        val refusedToAria2c =
            ProcessOutput(
                exitCode = 1,
                stdout =
                    "Exception: [HttpSkipResponseCommand.cc:239] errorCode=22 The response status " +
                        "is not successful. status=403",
                stderr = "ERROR: aria2c exited with code 22",
            )

        for (output in listOf(refused, refusedToAria2c)) {
            val runner = runner { _, _ -> output }
            val error = (runner.run(task(), updates) as TaskRunner.Result.Failed).error
            assertEquals(ErrorCategory.Unknown, error.category)
            assertTrue(error.message, error.mayBeOutdated)
        }
    }

    @Test
    fun `a website can ask a command for fewer requests`() = runTest {
        val runner = runner { _, _ ->
            ProcessOutput(1, stderr = "ERROR: [odd] 1: HTTP Error 429: Too Many Requests")
        }

        val result = runner.run(task(), updates) as TaskRunner.Result.Failed

        assertTrue(result.error.asksForBreak)
    }

    @Test
    fun `takes several links and the template`() = runTest {
        var config = ""
        val ytDlp = FakeYtDlp { arguments, _ ->
            config = File(arguments.after("--config-locations")).readText()
            ProcessOutput(0)
        }

        runner(ytDlp).run(task("https://odd.test/1\nhttps://odd.test/2 \n"), updates)

        assertEquals(
            listOf("--", "https://odd.test/1", "https://odd.test/2"),
            ytDlp.calls.single().takeLast(3),
        )
        assertTrue(config, config.trim().endsWith("-x --audio-format mp3"))
        assertTrue(config, "/sdcard/Download" in config)
    }

    @Test
    fun `the log has the result of a download but not every step`() = runTest {
        val runner = runner { _, onLine ->
            onLine("[download] Destination: a.mp3")
            onLine("[download]  13.6% of  110.20KiB at   12.83MiB/s ETA 00:00")
            onLine("[download] 100% of  110.20KiB in 00:00:00 at 8.58MiB/s")
            ProcessOutput(0)
        }

        runner.run(task(), updates)

        assertEquals(
            listOf(
                "[download] Destination: a.mp3",
                "[download] 100% of  110.20KiB in 00:00:00 at 8.58MiB/s",
            ),
            logs.read("1"),
        )
        assertEquals(listOf(0.136f, 1f), progress.map { it.fraction })
    }

    @Test
    fun `a live stream does not push everything else out of the log`() = runTest {
        // The size is not known, and there are several lines like this every second for hours.
        val runner = runner { _, onLine ->
            onLine("[download] Destination: a.mp4")
            repeat(5000) { onLine("[download]  ${it}.00KiB at  509.24KiB/s (00:00:00)") }
            ProcessOutput(0)
        }

        runner.run(task(), updates)

        assertEquals("[download] Destination: a.mp4", logs.read("1").first())
    }

    @Test
    fun `nothing is left of a canceled command except its log`() = runTest {
        val runner = runner { _, onLine ->
            onLine("[download] Destination: a.mp3")
            awaitCancellation()
        }
        val job = launch { runner.run(task(), updates) }
        runCurrent()
        assertTrue(File(commands, "1").exists())

        job.cancelAndJoin()

        // The settings for yt-dlp in there contain the password of the proxy.
        assertTrue(commands.walk().none(File::isFile))
        assertEquals(listOf("[download] Destination: a.mp3"), logs.read("1"))
        assertEquals(0, connections.borrowed)
    }
}
