package app.brokoli5191.selkie.ui.settings

import app.brokoli5191.selkie.download.DownloadArchive
import app.brokoli5191.selkie.history.HistoryEntry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ArchiveViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    private lateinit var file: File
    private lateinit var viewModel: ArchiveViewModel
    private val history =
        MutableStateFlow(
            listOf(
                HistoryEntry(id = 1, title = "Otters", website = "Youtube", mediaId = "a"),
                HistoryEntry(id = 2, title = "", website = "Vimeo", mediaId = "1"),
            ),
        )

    @Before
    fun setUp() {
        file = File(folder.root, "archive.txt")
        file.writeText("vimeo 1\nyoutube a\nyoutube b\n")
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun runArchiveTest(test: suspend TestScope.() -> Unit) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        viewModel =
            ArchiveViewModel(
                archive = DownloadArchive(file, dispatcher),
                appScope = backgroundScope,
                history = history,
                dispatcher = dispatcher,
            )
        backgroundScope.launch { viewModel.state.collect {} }
        assertNull(viewModel.state.value)
        viewModel.refresh()
        runCurrent()
        test()
    }

    /** What the page shows, with the titles where there are any. */
    private fun shown() = viewModel.state.value?.items?.map { it.title ?: it.entry.line }

    @Test
    fun `titles come from the history`() = runArchiveTest {
        assertEquals(listOf("youtube b", "Otters", "vimeo 1"), shown())

        history.value = emptyList()
        runCurrent()

        assertEquals(listOf("youtube b", "youtube a", "vimeo 1"), shown())
    }

    @Test
    fun `finds titles, websites and IDs`() = runArchiveTest {
        fun found(text: String): List<String>? {
            viewModel.search(text)
            runCurrent()
            return shown()
        }

        assertEquals(listOf("Otters"), found(" otter "))
        assertEquals(listOf("youtube b", "Otters"), found("YouTube"))
        assertEquals(listOf("youtube b"), found("youtube b"))
        assertEquals(emptyList<String>(), found("sea lions"))
        assertEquals(3, viewModel.state.value?.count)
    }

    @Test
    fun `removes one`() = runArchiveTest {
        viewModel.remove(viewModel.state.value!!.items.first())
        runCurrent()

        assertEquals(listOf("Otters", "vimeo 1"), shown())
        assertEquals(listOf("vimeo 1", "youtube a"), file.readLines().filter(String::isNotBlank))
    }

    @Test
    fun `removes only what was found`() = runArchiveTest {
        viewModel.search("youtube")
        runCurrent()

        viewModel.removeFound()
        runCurrent()
        assertEquals(emptyList<String>(), shown())

        viewModel.search("")
        runCurrent()
        assertEquals(listOf("vimeo 1"), shown())
        assertEquals(listOf("vimeo 1"), file.readLines().filter(String::isNotBlank))
    }

    @Test
    fun `shows what yt-dlp has added in the meantime`() = runArchiveTest {
        file.appendText("soundcloud 7\n")

        viewModel.refresh()
        runCurrent()

        assertEquals("soundcloud 7", shown()?.first())
    }

    @Test
    fun `says once that the file cannot be changed`() = runArchiveTest {
        val item = viewModel.state.value!!.items.first()
        file.delete()
        file.mkdir()

        viewModel.remove(item)
        runCurrent()
        assertEquals(ArchiveNews.Failed, viewModel.news.value)

        viewModel.onNewsShown()
        assertNull(viewModel.news.value)
    }

    @Test
    fun `imports what is not there yet`() = runArchiveTest {
        viewModel.import("youtube a\nTikTok 7\nyoutube c\n")
        runCurrent()

        assertEquals(ArchiveNews.Imported(2), viewModel.news.value)
        assertEquals(listOf("youtube c", "tiktok 7", "youtube b", "Otters", "vimeo 1"), shown())

        viewModel.import("youtube a")
        runCurrent()
        assertEquals(ArchiveNews.Imported(0), viewModel.news.value)
    }

    @Test
    fun `says that there is nothing to import`() = runArchiveTest {
        viewModel.import("https://www.example.com/watch?v=a")
        runCurrent()

        assertEquals(ArchiveNews.NoEntries, viewModel.news.value)
        assertEquals(3, viewModel.state.value?.count)
    }
}
