package app.brokoli5191.selkie.ui.history

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.TestQueue
import app.brokoli5191.selkie.history.FakeHistoryDao
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.SavedFiles
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HistoryViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    private lateinit var queue: TestQueue
    private lateinit var history: History
    private lateinit var viewModel: HistoryViewModel

    @After fun tearDown() = Dispatchers.resetMain()

    private fun runHistoryTest(test: suspend TestScope.() -> Unit) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        queue = TestQueue(this)
        val files = SavedFiles(ApplicationProvider.getApplicationContext<Context>())
        var time = 1_000L
        history = History(FakeHistoryDao(), files, dispatcher, now = { time++ })
        viewModel = HistoryViewModel(backgroundScope, queue.downloader, history, files, dispatcher)
        backgroundScope.launch { viewModel.state.collect {} }
        test()
    }

    private suspend fun TestScope.add(
        title: String,
        fileName: String = "$title.mp4",
        website: String = "Youtube",
        taskId: String = title,
    ) {
        val file = folder.root.resolve(fileName).apply { writeText(title) }
        history.add(
            info = MediaInfo(title = title, extractor = website),
            files = listOf(file.path),
            sharedUrl = "https://example.com/$title",
            taskId = taskId,
        )
        runCurrent()
    }

    private val state: HistoryState
        get() = viewModel.state.value!!

    private val titles: List<String>
        get() = state.list.entries.values.map { it.title }

    private val chosen: List<String>
        get() = state.chosenEntries.map { it.title }

    private fun entry(title: String): HistoryEntry =
        state.list.entries.values.single { it.title == title }

    private fun fileOf(title: String) = File(entry(title).files.single().path)

    private fun TestScope.choose(vararg titles: String) {
        titles.forEach { viewModel.toggle(entry(it)) }
        runCurrent()
    }

    @Test
    fun `nobody knows anything before the history has been read`() = runHistoryTest {
        assertNull(viewModel.state.value)

        runCurrent()

        assertTrue(state.list.isHistoryEmpty)
    }

    @Test
    fun `a new download comes up by itself`() = runHistoryTest {
        add("a")
        assertEquals(listOf("a"), titles)

        add("b")
        assertEquals(listOf("b", "a"), titles)
    }

    @Test
    fun `the search and the filters work together`() = runHistoryTest {
        add("Otters")
        add("Otters asleep", "asleep.m4a")
        add("Rain", "rain.m4a", website = "Vimeo")

        viewModel.search("otters")
        runCurrent()
        assertEquals(listOf("Otters asleep", "Otters"), titles)

        viewModel.toggle(MediaType.Audio)
        runCurrent()
        assertEquals(listOf("Otters asleep"), titles)

        viewModel.search("")
        viewModel.toggle("Vimeo")
        runCurrent()
        assertEquals(listOf("Rain"), titles)

        viewModel.toggle("Vimeo")
        viewModel.toggle(MediaType.Audio)
        runCurrent()
        assertEquals(3, titles.size)
    }

    @Test
    fun `chooses downloads and lets go of them`() = runHistoryTest {
        listOf("a", "b", "c").forEach { add(it) }

        choose("a", "c")
        assertEquals(listOf("c", "a"), chosen)

        choose("c")
        assertEquals(listOf("a"), chosen)

        viewModel.chooseAll()
        runCurrent()
        assertEquals(listOf("c", "b", "a"), chosen)

        viewModel.chooseNone()
        runCurrent()
        assertEquals(emptyList<String>(), chosen)
    }

    @Test
    fun `everything means everything in view`() = runHistoryTest {
        listOf("Otters", "Otters asleep", "Rain").forEach { add(it) }
        viewModel.search("otters")
        runCurrent()

        viewModel.chooseAll()
        runCurrent()

        assertEquals(listOf("Otters asleep", "Otters"), chosen)
    }

    @Test
    fun `what goes out of view is not chosen any more`() = runHistoryTest {
        listOf("Otters", "Rain").forEach { add(it) }
        choose("Otters", "Rain")

        viewModel.search("rain")
        runCurrent()
        assertEquals(listOf("Rain"), chosen)

        viewModel.search("")
        runCurrent()
        assertEquals(listOf("Rain"), chosen)
    }

    @Test
    fun `a new download does not change what is chosen`() = runHistoryTest {
        add("a")
        choose("a")

        add("b")

        assertEquals(listOf("a"), chosen)
    }

    @Test
    fun `removes entries together with their tasks and leaves the files alone`() = runHistoryTest {
        queue.enqueue(1, 2)
        queue.finish(1)
        queue.finish(2)
        add("a", taskId = "1")
        add("b", taskId = "2")
        val file = fileOf("a")
        choose("a")

        viewModel.remove(state.chosenEntries, withFiles = false)
        runCurrent()

        assertEquals(listOf("b"), titles)
        assertEquals(emptyList<String>(), chosen)
        assertEquals(listOf("2"), queue.downloader.tasks.value.map { it.id })
        assertTrue(file.exists())
    }

    @Test
    fun `deletes the files if the user wants that`() = runHistoryTest {
        listOf("a", "b", "c").forEach { add(it) }
        val files = listOf("a", "b", "c").map(::fileOf)

        viewModel.remove(listOf(entry("a"), entry("c")), withFiles = true)
        runCurrent()

        assertEquals(listOf("b"), titles)
        assertEquals(listOf(false, true, false), files.map { it.exists() })
    }

    @Test
    fun `brings back what was removed`() = runHistoryTest {
        listOf("a", "b", "c").forEach { add(it) }
        val before = state.list.entries
        val removed = listOf(entry("a"), entry("c"))

        viewModel.remove(removed, withFiles = false)
        runCurrent()
        assertEquals(listOf("b"), titles)
        viewModel.restore(removed)
        runCurrent()

        assertEquals(before, state.list.entries)
    }

    @Test
    fun `can bring something back before it is gone`() = runHistoryTest {
        add("a")
        val removed = listOf(entry("a"))

        viewModel.remove(removed, withFiles = false)
        viewModel.restore(removed)
        runCurrent()

        assertEquals(listOf("a"), titles)
    }

    @Test
    fun `notices files that were deleted in the meantime`() = runHistoryTest {
        listOf("a", "b").forEach { add(it) }
        assertEquals(emptySet<Int>(), state.withoutFiles)

        assertTrue(fileOf("a").delete())
        viewModel.checkFiles()
        runCurrent()

        assertEquals(setOf(entry("a").id), state.withoutFiles)
        assertEquals(emptyList<String>(), viewModel.filesOf(listOf(entry("a"))))
    }

    @Test
    fun `notices files that came back`() = runHistoryTest {
        add("a")
        val file = fileOf("a")
        assertTrue(file.delete())
        viewModel.checkFiles()
        runCurrent()
        assertEquals(setOf(entry("a").id), state.withoutFiles)

        assertTrue(file.createNewFile())
        viewModel.checkFiles()
        runCurrent()

        assertEquals(emptySet<Int>(), state.withoutFiles)
    }

    @Test
    fun `checks every file of a long history`() = runHistoryTest {
        repeat(250) { add("$it") }
        val gone = listOf("0", "120", "249")
        assertFalse(gone.map { fileOf(it).delete() }.contains(false))

        viewModel.checkFiles()
        runCurrent()

        assertEquals(gone.map { entry(it).id }.toSet(), state.withoutFiles)
    }
}
