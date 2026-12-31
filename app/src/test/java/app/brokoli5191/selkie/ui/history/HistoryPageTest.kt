package app.brokoli5191.selkie.ui.history

import android.app.Application
import android.content.ClipboardManager
import android.content.Intent
import android.database.sqlite.SQLiteFullException
import android.net.Uri
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.database.HistoryDao
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.history.FakeHistoryDao
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.service.TestQueue
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.ui.navigation.RecordingNavigator
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class HistoryPageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val queue = TestQueue()
    private val savedFiles = SavedFiles(application)
    private val stored = FakeHistoryDao()
    private var isFull = false
    private val entries =
        object : HistoryDao by stored {
            override suspend fun deleteAll(ids: List<Int>) {
                if (isFull) throw SQLiteFullException("database or disk is full")
                stored.deleteAll(ids)
            }
        }
    private val history = History(entries, savedFiles, Dispatchers.Unconfined)
    private val navigator = RecordingNavigator()

    @Before
    fun show() {
        // It keeps the folders of the test before this one, and every test has its own.
        ReflectionHelpers.getStaticField<MutableMap<*, *>>(FileProvider::class.java, "sCache")
            .clear()
        listOf("Rain", "Lanterns", "Otters").forEach(::add)
        val viewModel =
            HistoryViewModel(
                appScope = CoroutineScope(Dispatchers.Unconfined),
                downloader = queue.downloader,
                history = history,
                savedFiles = savedFiles,
                dispatcher = Dispatchers.Unconfined,
            )
        compose.setContent { SelkieTheme { HistoryPage(navigator, viewModel) } }
    }

    @After fun tearDown() = queue.close()

    private fun fileOf(title: String) =
        File(Environment.getExternalStorageDirectory(), "$title.mp4")

    private fun linkTo(title: String) = "https://example.com/$title"

    private fun add(title: String, link: String = linkTo(title)) = runBlocking {
        val file = fileOf(title).apply { writeText(title) }
        val info = MediaInfo(title = title, webpageUrl = link)
        history.add(info, listOf(file.path), sharedUrl = link, taskId = title)
    }

    private fun row(title: String) = compose.onNode(hasText(title) and hasClickAction())

    private fun button(label: String) = compose.onNodeWithContentDescription(label)

    private fun choose(first: String, vararg others: String) {
        row(first).performTouchInput { longClick() }
        others.forEach { row(it).performClick() }
    }

    private fun search(words: String) {
        button("Search").performClick()
        compose.onNode(hasSetTextAction()).performTextInput(words)
    }

    private fun goBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun assertTitle(title: String) = compose.onNodeWithText(title).assertIsDisplayed()

    private fun nextIntent(): Intent {
        compose.waitUntil { shadowOf(application).peekNextStartedActivity() != null }
        return shadowOf(application).nextStartedActivity
    }

    @Test
    fun `a tap opens the file`() {
        row("Lanterns").performClick()

        val intent = nextIntent()
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("Lanterns.mp4", intent.data?.lastPathSegment?.substringAfterLast('/'))
    }

    @Test
    fun `a tap shows the details if the file is gone`() {
        assertTrue(fileOf("Lanterns").delete())

        row("Lanterns").performClick()

        compose.onNodeWithText("Download again").performClick()
        compose.waitForIdle()
        assertEquals(listOf(listOf(linkTo("Lanterns"))), navigator.downloads)
        row("Lanterns").assert(hasText("File is gone"))
    }

    @Test
    fun `the button at the end shows the details`() {
        button("More about Rain").performClick()

        compose.onNodeWithText("Open website").performClick()

        val intent = nextIntent()
        assertEquals(Uri.parse(linkTo("Rain")), intent.data)
    }

    @Test
    fun `a long press starts a selection and taps go on with it`() {
        row("Lanterns").performTouchInput { longClick() }
        assertTitle("1 selected")
        row("Lanterns").assertIsOn()
        row("Rain").assertIsOff()

        row("Rain").performClick().assertIsOn()
        assertTitle("2 selected")

        row("Rain").performClick().assertIsOff()
        row("Lanterns").performClick()
        assertTitle("All downloads")
        assertEquals(null, shadowOf(application).nextStartedActivity)
    }

    @Test
    fun `a screen reader hears how many are chosen`() {
        choose("Lanterns", "Rain")

        compose
            .onNodeWithContentDescription("2 selected")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.LiveRegion,
                    LiveRegionMode.Polite,
                ),
            )
        compose
            .onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Selection"))
            .assertIsDisplayed()
    }

    @Test
    fun `everything can be chosen and let go again`() {
        choose("Otters")

        button("Select all").assertIsEnabled().performClick()
        assertTitle("3 selected")
        button("Select all").assertIsNotEnabled()

        button("End selection").performClick()
        assertTitle("All downloads")
        button("Share").assertDoesNotExist()
    }

    @Test
    fun `back ends the selection and then the search`() {
        search("otters")
        choose("Otters")
        assertTitle("1 selected")

        goBack()
        compose.onNode(hasSetTextAction()).assert(hasText("otters"))
        row("Rain").assertDoesNotExist()

        goBack()
        assertTitle("All downloads")
        row("Rain").assertIsDisplayed()

        button("Back").performClick()
        assertEquals(1, navigator.timesBack)
    }

    @Test
    fun `tapping twice on the arrow ends only the search`() {
        search("otters")
        compose.mainClock.autoAdvance = false
        button("Back").performClick()
        compose.mainClock.advanceTimeBy(100)
        assertTitle("All downloads")

        // The field is still on its way back into the magnifier.
        compose.onAllNodesWithContentDescription("Back").onFirst().performClick()
        compose.mainClock.autoAdvance = true

        assertTitle("All downloads")
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        assertEquals(0, navigator.timesBack)
    }

    @Test
    fun `finds what somebody types`() {
        search("LANT")
        row("Lanterns").assertIsDisplayed()
        row("Otters").assertDoesNotExist()

        compose.onNode(hasSetTextAction()).performTextInput(" zz")
        compose.onNodeWithText("Nothing found").assertIsDisplayed()

        button("Clear search").performClick()
        row("Otters").assertIsDisplayed()
    }

    @Test
    fun `shares the files that are still there`() {
        assertTrue(fileOf("Rain").delete())
        choose("Otters", "Lanterns", "Rain")

        button("Share").performClick()

        val chooser = nextIntent()
        val intent =
            IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
        val files =
            IntentCompat.getParcelableArrayListExtra(
                intent,
                Intent.EXTRA_STREAM,
                Uri::class.java,
            )
        assertEquals(
            listOf("Otters.mp4", "Lanterns.mp4"),
            files?.map { it.lastPathSegment?.substringAfterLast('/') },
        )
        // Nobody knows whether the other app has got them.
        assertTitle("3 selected")
    }

    @Test
    fun `says so if there are too many files to share`() {
        repeat(98) { add("Lesson $it") }
        choose("Lesson 97")
        button("Select all").performClick()

        button("Share").performClick()

        compose.onNodeWithText("You can share up to 100 files at once.").assertIsDisplayed()
        assertTitle("101 selected")
        assertEquals(null, shadowOf(application).nextStartedActivity)
    }

    @Test
    fun `copies one link per line`() {
        choose("Rain", "Otters")

        button("Copy links").performClick()

        val clip = application.getSystemService<ClipboardManager>()!!.primaryClip
        assertEquals("${linkTo("Otters")}\n${linkTo("Rain")}", clip?.getItemAt(0)?.text)
        assertTitle("All downloads")
    }

    @Test
    fun `no password gets into the clipboard`() {
        add("Puffins", link = "https://otter:secret@example.com/a")
        add("Seals", link = "https://example.com/b")
        choose("Puffins", "Seals")

        button("Copy links").performClick()

        val clip = application.getSystemService<ClipboardManager>()!!.primaryClip
        assertEquals("https://example.com/b\nhttps://example.com/a", clip?.getItemAt(0)?.text)
    }

    @Test
    fun `says so if there are too many links to copy`() {
        listOf("One", "Two").forEach { add(it, link = linkTo(it).padEnd(130_000, 'x')) }
        choose("One", "Two")

        button("Copy links").performClick()

        compose.onNodeWithText("Too many links to copy at once").assertIsDisplayed()
        assertTitle("2 selected")
        assertEquals(null, application.getSystemService<ClipboardManager>()!!.primaryClip)
    }

    @Test
    fun `downloads several things again`() {
        choose("Rain", "Otters")

        button("Download again").performClick()

        assertEquals(listOf(listOf(linkTo("Otters"), linkTo("Rain"))), navigator.downloads)
        assertTitle("All downloads")
    }

    @Test
    fun `what was only removed from the list can come back`() {
        choose("Rain", "Otters")
        button("Remove").performClick()
        compose.onNodeWithText("Remove 2 downloads from the list?").assertIsDisplayed()

        compose.onNodeWithText("Remove").performClick()
        assertTitle("All downloads")
        row("Rain").assertDoesNotExist()
        row("Otters").assertDoesNotExist()
        row("Lanterns").assertIsDisplayed()
        assertTrue(fileOf("Rain").exists())
        compose.onNodeWithText("2 downloads removed").assertIsDisplayed()

        compose.onNodeWithText("Undo").performClick()
        row("Rain").assertIsDisplayed()
        row("Otters").assertIsDisplayed()
    }

    @Test
    fun `what was deleted is gone for good`() {
        choose("Rain", "Otters")
        button("Remove").performClick()

        compose.onNodeWithText("Delete the 2 files as well").performClick()
        compose.onNodeWithText("Delete").performClick()

        row("Rain").assertDoesNotExist()
        assertFalse(fileOf("Rain").exists())
        assertFalse(fileOf("Otters").exists())
        assertTrue(fileOf("Lanterns").exists())
        compose.onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test
    fun `one download can be removed from its details`() {
        button("More about Rain").performClick()
        compose.onNodeWithText("Remove").performClick()
        compose.onNodeWithText("Remove from the list?").assertIsDisplayed()

        compose.onNodeWithText("Remove").performClick()

        row("Rain").assertDoesNotExist()
        compose.onNodeWithText("1 download removed").assertIsDisplayed()
    }

    @Test
    fun `nobody says that something was removed if the phone is too full for that`() {
        isFull = true
        choose("Rain")
        button("Remove").performClick()
        compose.onNodeWithText("Remove").performClick()

        row("Rain").assertIsDisplayed()
        compose.onNodeWithText("1 download removed").assertDoesNotExist()
    }

    @Test
    fun `asks only for the files that are still there`() {
        val files = listOf("Post 1", "Post 2").map { fileOf(it).apply { writeText(it) } }
        runBlocking {
            history.add(MediaInfo(title = "Post"), files.map { it.path }, linkTo("Post"), "Post")
        }
        files.first().delete()

        button("More about Post").performClick()
        compose.onNodeWithText("Remove").performClick()

        compose.onNodeWithText("Delete the file as well").assertIsDisplayed()
    }

    @Test
    fun `without any download there is nothing to search`() {
        choose("Rain", "Otters", "Lanterns")
        button("Remove").performClick()
        compose.onNodeWithText("Remove").performClick()

        compose.onNodeWithText("No downloads yet").assertIsDisplayed()
        button("Search").assertDoesNotExist()
    }
}
