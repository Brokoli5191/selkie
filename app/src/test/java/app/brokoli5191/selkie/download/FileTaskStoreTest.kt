package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.errors.ErrorCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileTaskStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val file by lazy { folder.root.resolve("tasks.json") }
    private lateinit var store: FileTaskStore

    @Before
    fun setUp() {
        store = FileTaskStore(file)
    }

    private fun failed(number: Int, category: ErrorCategory) =
        task(number, TaskState.Failed(TaskError(category, "No", TaskError.Step.Download)))

    private fun edit(old: String, new: String) {
        val text = file.readText()
        assertTrue("$old is not in $text", old in text)
        file.writeText(text.replace(old, new))
    }

    @Test
    fun `brings back every kind of task`() {
        val command = Task.Job.Command(CommandTemplate(1, "Audio", "-x"))
        val rest =
            WebsiteBreak("example.org", until = 180_000, number = 3, network = 7, isOver = true)
        val picked = PlaylistItem("Süße Lieder 🎵", index = 3, isPicked = true)
        val tasks =
            listOf(
                task(1, TaskState.Canceled(0.4f)).copy(allowMobileData = true, queuedAt = 99),
                task(2, TaskState.WaitingForNetwork(TaskState.Reason.MeteredWifi))
                    .copy(allowMeteredWifi = true),
                task(3, TaskState.LookingUp).copy(job = command, url = "https://a.b\nhttps://c.d"),
                task(4)
                    .copy(
                        job =
                            Task.Job.Media(
                                DownloadPreferences(resolution = Resolution.P720),
                                picked,
                            ),
                        info =
                            MediaInfo(title = "\"Lied\"\u0000", streams = listOf(MediaStream("1"))),
                    ),
                failed(5, ErrorCategory.Drm),
                task(6, TaskState.Updating(failure(ErrorCategory.ExtractorBroken).error)),
                failed(7, ErrorCategory.ExtractorBroken).copy(wasRepaired = true),
                task(8, TaskState.Downloading).copy(recording = Task.Recording.Stopped),
                task(9, TaskState.Completed(listOf("/a.mp4"), missing = 1, size = 84)),
                task(10, TaskState.Completed(listOf("/b.mp4"))),
                task(11, TaskState.WaitingForSpace(2_000, missing = 500, isOnCard = true)),
                task(12).copy(ignoresSpace = true),
                task(13).copy(websiteBreak = rest, isTrying = true, refusals = 2),
                task(14, TaskState.Failed(REFUSAL.error)),
            )

        store.save(tasks)

        assertEquals(tasks, FileTaskStore(file).load())
    }

    @Test
    fun `starts empty if there is no file and no folder`() {
        assertEquals(emptyList<Task>(), store.load())
        assertEquals(emptyList<Task>(), FileTaskStore(file.resolve("not/there.json")).load())
    }

    @Test
    fun `starts empty if the file is damaged`() {
        store.save(listOf(task(1), task(2)))
        val text = file.readText()

        for (damaged in listOf("", "\u0000\u0000\u0000", "{}", "null", text.dropLast(20))) {
            file.writeText(damaged)
            assertEquals(emptyList<Task>(), store.load())
        }
    }

    @Test
    fun `can write again after the file was damaged`() {
        file.writeText("[{")
        file.resolveSibling("tasks.json.new").writeText("rubbish from a crash")

        store.save(listOf(task(1)))

        assertEquals(listOf(task(1)), store.load())
    }

    // Whatever they have so far must not be deleted, for example until an update understands them.
    @Test
    fun `tasks that it cannot read are put aside until it can`() {
        val lost = listOf(task(1), task(2))
        store.save(lost)
        val text = file.readText()
        file.writeText(text.dropLast(20))
        assertEquals(emptyList<Task>(), store.load())
        assertTrue(store.hasLostTasks)

        store.save(listOf(task(3)))
        val nextStart = FileTaskStore(file)
        assertEquals(listOf(task(3)), nextStart.load())
        assertTrue(nextStart.hasLostTasks)

        file.resolveSibling("tasks.json.damaged").writeText(text)
        assertEquals(listOf(task(3)) + lost, nextStart.load())
        assertFalse(nextStart.hasLostTasks)
        assertEquals(listOf("tasks.json"), folder.root.list()?.asList())
        assertEquals(listOf(task(3)) + lost, FileTaskStore(file).load())
    }

    // The process of the app may be about to do something with it.
    @Test
    fun `whoever only looks changes nothing`() {
        assertEquals(emptyList<Task>(), store.peek())
        store.save(listOf(task(1)))
        assertEquals(listOf(task(1)), store.peek())

        file.writeText("[{")
        assertEquals(emptyList<Task>(), store.peek())
        assertEquals("[{", file.readText())
        assertEquals(listOf("tasks.json"), folder.root.list()?.asList())
    }

    @Test
    fun `it has lost something only if none of the tasks makes sense`() {
        store.load()
        assertFalse(store.hasLostTasks)

        store.save(emptyList())
        store.load()
        assertFalse(store.hasLostTasks)

        store.save(listOf(task(1)))
        file.writeText(file.readText().replaceFirst("[", """[{"rubbish":1},"""))
        assertEquals(listOf(task(1)), store.load())
        assertFalse(store.hasLostTasks)

        file.writeText("""[{"rubbish":1}]""")
        assertEquals(emptyList<Task>(), store.load())
        assertTrue(store.hasLostTasks)
    }

    @Test
    fun `ignores fields that it does not know`() {
        store.save(listOf(task(1)))
        edit("\"url\":", "\"priority\":{\"level\":3},\"url\":")

        assertEquals(listOf(task(1)), store.load())
    }

    // Nobody knew anything about breaks for websites then.
    @Test
    fun `reads what an older version has written`() {
        val types = "app.brokoli5191.selkie.download"
        file.writeText(
            """
            [{
              "url": "https://example.org/1",
              "job": {"type": "$types.Task.Job.Media", "preferences": {}},
              "state": {
                "type": "$types.TaskState.Failed",
                "error": {"category": "Network", "message": "HTTP Error 429", "step": "Download"}
              },
              "id": "1",
              "createdAt": 1,
              "pauses": 3
            }]
            """
                .trimIndent(),
        )

        val error = TaskError(ErrorCategory.Network, "HTTP Error 429", TaskError.Step.Download)
        assertEquals(listOf(task(1, TaskState.Failed(error)).copy(pauses = 3)), store.load())
        assertFalse(error.asksForBreak)
    }

    // The value may come from a newer version, or a later one may have renamed it.
    @Test
    fun `an unknown category of an error does not take the other tasks with it`() {
        store.save(listOf(task(1), failed(2, ErrorCategory.Drm), task(3)))
        edit("\"Drm\"", "\"RateLimited\"")

        val others = store.load().filter { it.id != "2" }

        assertEquals(listOf(task(1), task(3)), others)
    }

    @Test
    fun `an unknown preference does not take the other tasks with it`() {
        val job = Task.Job.Media(DownloadPreferences(resolution = Resolution.P720))
        store.save(listOf(task(1), task(2).copy(job = job), task(3)))
        edit("\"P720\"", "\"P4320\"")

        val others = store.load().filter { it.id != "2" }

        assertEquals(listOf(task(1), task(3)), others)
    }

    @Test
    fun `an unknown state does not take the other tasks with it`() {
        store.save(listOf(task(1), task(2, TaskState.LookingUp), task(3)))
        edit("TaskState.LookingUp", "TaskState.Scheduled")

        val others = store.load().filter { it.id != "2" }

        assertEquals(listOf(task(1), task(3)), others)
    }
}
