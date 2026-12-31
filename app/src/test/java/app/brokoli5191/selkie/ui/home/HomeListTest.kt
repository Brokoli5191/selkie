package app.brokoli5191.selkie.ui.home

import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.WebsiteBreak
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.service.TestQueue
import app.brokoli5191.selkie.ui.home.HomeFilter.StateFilter
import app.brokoli5191.selkie.ui.home.HomeSection.Kind
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeListTest {
    private val vienna = TimeZone.getTimeZone("Europe/Vienna")

    // The night of 27 December 2026 in Vienna: a quarter to midnight and a quarter past.
    private val lateEvening = 1_798_411_500_000
    private val afterMidnight = lateEvening + 30 * 60_000

    private fun task(
        id: String,
        state: TaskState,
        queuedAt: Long = 0,
        type: MediaType = MediaType.Video,
    ) =
        Task(
            url = "https://example.com/$id",
            job = Task.Job.Media(DownloadPreferences(type = type)),
            state = state,
            info = MediaInfo(title = id),
            id = id,
            createdAt = queuedAt,
            queuedAt = queuedAt,
        )

    private fun entry(
        id: Int,
        finishedAt: Long? = lateEvening,
        taskId: String? = null,
        type: MediaType = MediaType.Video,
    ) =
        HistoryEntry(
            id = id,
            title = "$id",
            finishedAt = finishedAt,
            taskId = taskId,
            files = listOf(HistoryFile("/$id", type)),
        )

    private fun sections(
        tasks: List<Task> = emptyList(),
        history: List<HistoryEntry> = emptyList(),
        filter: HomeFilter = HomeFilter(),
        now: Long = Long.MAX_VALUE,
    ): List<Pair<Kind, List<String>>> =
        homeSections(tasks, history, filter, vienna, now).map { section ->
            section.kind to section.items.map { it.key }
        }

    @Test
    fun `there is nothing without downloads`() {
        assertTrue(sections().isEmpty())
    }

    @Test
    fun `what is running comes first and what is done comes last`() {
        val tasks =
            listOf(
                task("failed", TaskState.Failed(TestQueue.ERROR)),
                task("later", TaskState.Queued, queuedAt = 2),
                task("next", TaskState.Queued, queuedAt = 1),
                task("running", TaskState.Downloading),
            )

        assertEquals(
            listOf(
                Kind.Running to listOf("running"),
                Kind.Waiting to listOf("next", "later"),
                Kind.Stopped to listOf("failed"),
                Kind.Done(20814) to listOf("entry 1"),
            ),
            sections(tasks, listOf(entry(1))),
        )
    }

    @Test
    fun `an update runs or waits like everything else`() {
        fun updating(isWaiting: Boolean) = TaskState.Updating(TestQueue.ERROR, isWaiting)

        assertEquals(
            listOf(Kind.Running to listOf("a"), Kind.Waiting to listOf("b")),
            sections(listOf(task("a", updating(false)), task("b", updating(true)))),
        )
    }

    @Test
    fun `whatever waits for space has a place of its own`() {
        val full = TaskState.WaitingForSpace(needed = 2_000)
        val tasks =
            listOf(
                task("canceled", TaskState.Canceled()),
                task("series", full, queuedAt = 3),
                task("song", TaskState.Queued, queuedAt = 2),
                task("film", full, queuedAt = 1),
            )
        val active =
            listOf(
                Kind.Waiting to listOf("song"),
                Kind.WaitingForSpace to listOf("film", "series"),
            )

        assertEquals(active + (Kind.Stopped to listOf("canceled")), sections(tasks))
        assertEquals(active, sections(tasks, filter = HomeFilter(StateFilter.Active)))
    }

    @Test
    fun `a new day begins at midnight where the user is`() {
        val entries = listOf(entry(2, afterMidnight), entry(1, lateEvening), entry(0, null))

        assertEquals(
            listOf(
                Kind.Done(20815) to listOf("entry 2"),
                Kind.Done(20814) to listOf("entry 1"),
                Kind.Done(null) to listOf("entry 0"),
            ),
            sections(history = entries),
        )
    }

    @Test
    fun `a download keeps its key on the way into the history`() {
        val running = task("a", TaskState.Downloading)
        val done = task("a", TaskState.Completed(listOf("/a")))
        val entry = entry(7, taskId = "a")

        assertEquals(listOf(Kind.Running to listOf("a")), sections(listOf(running)))
        // For a moment it is in both.
        assertEquals(listOf(Kind.Running to listOf("a")), sections(listOf(running), listOf(entry)))
        assertEquals(
            listOf(Kind.Done(20814) to listOf("a")),
            sections(listOf(done), listOf(entry)),
        )
        assertEquals(listOf(Kind.Done(20814) to listOf("a")), sections(history = listOf(entry)))
    }

    @Test
    fun `what must not be in the history is there until the app is closed`() {
        val secret = task("secret", TaskState.Completed(listOf("/a")), queuedAt = afterMidnight)

        assertEquals(
            listOf(
                Kind.Done(20815) to listOf("secret"),
                Kind.Done(20814) to listOf("entry 1"),
            ),
            sections(listOf(secret), listOf(entry(1))),
        )
    }

    @Test
    fun `only the latest are there, however many were downloaded since the app was opened`() {
        val history = List(LATEST_DOWNLOADS) { entry(it, afterMidnight - it, taskId = "$it") }
        fun done(id: String, at: Long, isPrivate: Boolean = false) =
            task(id, TaskState.Completed(listOf("/$id")))
                .copy(
                    job = Task.Job.Media(DownloadPreferences(incognito = isPrivate)),
                    finishedAt = at,
                )
        fun keys(vararg tasks: Task, latest: List<HistoryEntry> = history) =
            sections(tasks.toList(), latest).flatMap { it.second }

        val earlier = done("earlier", afterMidnight - LATEST_DOWNLOADS)
        assertEquals(history.map { it.taskId }, keys(earlier))
        // The history comes a moment later than the end of the download.
        assertEquals("now", keys(done("now", afterMidnight + 1)).first())
        // These are nowhere else.
        val secret = done("secret", afterMidnight - LATEST_DOWNLOADS, isPrivate = true)
        assertEquals("secret", keys(secret).last())
        // As long as there is space, all of them have a place.
        assertEquals("earlier", keys(earlier, latest = history.drop(1)).last())
    }

    @Test
    fun `what is done now is there even if the clock was ahead for a while`() {
        val later = List(LATEST_DOWNLOADS) { entry(it, afterMidnight - it, taskId = "$it") }
        val now = lateEvening
        val done = task("now", TaskState.Completed(listOf("/now"))).copy(finishedAt = now)

        val keys = sections(listOf(done), later, now = now).flatMap { it.second }

        assertEquals(later.map { it.taskId } + "now", keys)
    }

    @Test
    fun `what was downloaded yesterday does not become the latest because it waited long`() {
        val early = task("early", TaskState.Completed(listOf("/a")), queuedAt = 1)
        val late = task("late", TaskState.Completed(listOf("/b")), queuedAt = 2)

        assertEquals(
            listOf(Kind.Done(20815) to listOf("early"), Kind.Done(20814) to listOf("late")),
            sections(
                listOf(
                    early.copy(finishedAt = afterMidnight),
                    late.copy(finishedAt = lateEvening),
                ),
            ),
        )
    }

    @Test
    fun `a download that starts again leaves the others that are done`() {
        val again = task("a", TaskState.Queued)

        assertEquals(
            listOf(Kind.Waiting to listOf("a")),
            sections(listOf(again), listOf(entry(1, taskId = "a"))),
        )
    }

    @Test
    fun `shows only one state`() {
        val tasks =
            listOf(
                task("running", TaskState.Downloading),
                task("waiting", TaskState.Queued),
                task("failed", TaskState.Failed(TestQueue.ERROR)),
            )
        fun keys(state: StateFilter) =
            sections(tasks, listOf(entry(1)), HomeFilter(state)).flatMap { it.second }

        assertEquals(listOf("running", "waiting"), keys(StateFilter.Active))
        assertEquals(listOf("failed"), keys(StateFilter.Stopped))
        assertEquals(listOf("entry 1"), keys(StateFilter.Done))
    }

    @Test
    fun `shows only one type`() {
        val tasks =
            listOf(
                task("song", TaskState.Queued, type = MediaType.Audio),
                task("video", TaskState.Queued),
            )
        val history = listOf(entry(1, type = MediaType.Image), entry(2, type = MediaType.Audio))

        assertEquals(
            listOf(
                Kind.Waiting to listOf("song"),
                Kind.Done(20814) to listOf("entry 2"),
            ),
            sections(tasks, history, HomeFilter(type = MediaType.Audio)),
        )
    }

    @Test
    fun `a website that needs a break stands once above what waits for it`() {
        val rest = WebsiteBreak("example.com", until = afterMidnight)
        fun song(id: String, queuedAt: Long) =
            task(id, TaskState.Queued, queuedAt, MediaType.Audio).copy(websiteBreak = rest)
        val tasks =
            listOf(
                song("turned away", queuedAt = 1).copy(refusals = 1),
                song("next", queuedAt = 2),
                task("from elsewhere", TaskState.Queued, queuedAt = 3),
                task("running", TaskState.Downloading),
            )
        fun breaks(filter: HomeFilter = HomeFilter()) =
            homeSections(tasks, emptyList(), filter).associate { section ->
                section.kind to section.breaks.map { it.websiteBreak to it.next.id }
            }

        assertEquals(
            listOf("from elsewhere", "next", "turned away"),
            sections(tasks).last().second,
        )
        assertEquals(
            mapOf(Kind.Running to emptyList<Any>(), Kind.Waiting to listOf(rest to "next")),
            breaks(),
        )
        assertEquals(
            mapOf(Kind.Waiting to listOf(rest to "next")),
            breaks(HomeFilter(type = MediaType.Audio)),
        )
        // Whoever looks only for videos sees nothing that waits for the website.
        assertTrue(breaks(HomeFilter(type = MediaType.Video)).values.all { it.isEmpty() })
    }

    private fun resumable(tasks: List<Task>, filter: HomeFilter = HomeFilter()) =
        homeSections(tasks, emptyList(), filter, vienna).flatMap { it.resumable }.map(Task::id)

    @Test
    fun `whatever needs nothing but a tap can go on together`() {
        fun failed(id: String, category: ErrorCategory) =
            task(id, TaskState.Failed(TestQueue.ERROR.copy(category = category)))
        val tasks =
            listOf(
                task("canceled", TaskState.Canceled(0.4f)),
                task("interrupted", TaskState.Canceled(isInterrupted = true)),
                failed("offline", ErrorCategory.Network),
                failed("proxy", ErrorCategory.ProxyUnreachable),
                failed("private", ErrorCategory.LoginRequired),
                failed("full", ErrorCategory.StorageFull),
                failed("strange", ErrorCategory.Unknown),
                failed("gone", ErrorCategory.Unavailable),
                task("running", TaskState.Downloading),
                task("waiting", TaskState.Queued),
                task("done", TaskState.Completed(listOf("/done"))),
            )

        assertEquals(
            listOf("canceled", "interrupted", "offline", "proxy", "strange"),
            resumable(tasks),
        )
    }

    // Nobody can get it a second time, so it only goes by itself.
    @Test
    fun `everything that has stopped can leave the list together, but no recording`() {
        val tasks =
            listOf(
                task("canceled", TaskState.Canceled(0.4f)),
                task("failed", TaskState.Failed(TestQueue.ERROR)),
                task("live", TaskState.Canceled()).copy(recording = Task.Recording.Stopped),
                task("queued", TaskState.Queued),
                task("running", TaskState.Downloading),
                task("done", TaskState.Completed(listOf("/done"))),
            )
        val removable = homeSections(tasks, emptyList(), HomeFilter(), vienna).map { it.removable }

        assertEquals(
            setOf("canceled", "failed"),
            removable.flatten().mapTo(mutableSetOf(), Task::id),
        )
    }

    @Test
    fun `what a filter hides does not go on with the others`() {
        val tasks =
            listOf(
                task("song", TaskState.Canceled(), type = MediaType.Audio),
                task("video", TaskState.Canceled()),
            )

        assertEquals(listOf("song"), resumable(tasks, HomeFilter(type = MediaType.Audio)))
    }

    @Test
    fun `a second tap on a filter takes it away`() {
        val once = HomeFilter().toggled(StateFilter.Active).toggled(MediaType.Audio)
        assertEquals(HomeFilter(StateFilter.Active, MediaType.Audio), once)

        assertEquals(HomeFilter(StateFilter.Done, MediaType.Audio), once.toggled(StateFilter.Done))
        assertEquals(HomeFilter(), once.toggled(StateFilter.Active).toggled(MediaType.Audio))
    }
}
