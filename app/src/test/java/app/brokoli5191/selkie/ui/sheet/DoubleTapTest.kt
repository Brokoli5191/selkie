package app.brokoli5191.selkie.ui.sheet

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.database.FakeCommandDao
import app.brokoli5191.selkie.download.FakeConnections
import app.brokoli5191.selkie.download.FakeYtDlp
import app.brokoli5191.selkie.download.LinkLookup
import app.brokoli5191.selkie.download.LookupRetries
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.YtDlpArguments
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.history.FakeHistoryDao
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.service.TestQueue
import app.brokoli5191.selkie.settings.AnimationLevel
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.sheet.SheetState.Step
import app.brokoli5191.selkie.ui.theme.MotionSpeed
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * Some people tap everything twice. The second tap finds something else below the finger, and
 * nobody has seen that yet.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class DoubleTapTest(animations: AnimationLevel) {
    private val settings = fakeSettings().apply { this[Appearance.Animations] = animations }

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>(MotionSpeed(settings) { 1f })
    @get:Rule val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val list = "https://example.com/list"
    private val tweet = "https://x.com/mira/status/20"
    private val queue = TestQueue()
    private var timesClosed = 0

    private val videos =
        """{"_type": "playlist", "title": "Mix", "original_url": "$list", "entries": [
            {"_type": "url", "id": "1", "title": "A", "url": "https://example.com/a"},
            {"_type": "url", "id": "2", "title": "B", "url": "https://example.com/b"}]}"""

    private val video =
        """{"_type": "video", "id": "20", "title": "Otters", "ext": "mp4", "webpage_url": "$tweet",
            "extractor_key": "Twitter"}"""

    /** They have no address on the web, so nobody loads a preview. */
    private val images =
        """[
            [2, {"category": "twitter", "id": "20", "title": "Otters", "author": "Mira"}],
            [3, "none:1", {"extension": "jpg", "selkie_page": "$tweet"}],
            [3, "none:2", {"extension": "jpg", "selkie_page": "$tweet"}]
        ]"""

    private val ytDlp = FakeYtDlp { arguments, _ ->
        ProcessOutput(0, if (arguments.last() == tweet) video else videos)
    }
    private val galleryDl = FakeGalleryDl {
        answer(images)
        end()
    }

    private val viewModel by lazy {
        val connections = FakeConnections()
        SheetViewModel(
            lookup =
                LinkLookup(
                    MediaLookup(
                        ytDlp,
                        YtDlpArguments("certificates") { false },
                        connections,
                        LookupRetries({ true }),
                        folder.root,
                        Dispatchers.Unconfined,
                    ),
                    PostLookup(
                        galleryDl,
                        GalleryDlArguments("ffmpeg", folder.root),
                        connections,
                        Dispatchers.Unconfined,
                    ),
                ),
            downloader = queue.downloader,
            settings = settings,
            downloadSettings =
                DownloadSettings(settings, CookieStore(app), File(folder.root, "archive")),
            commands = FakeCommandDao(),
            history = History(FakeHistoryDao(), SavedFiles(app), Dispatchers.Unconfined),
            repairOf = { queue.repair },
        )
    }

    private val state: SheetState
        get() = viewModel.state.value

    private val downloads: List<String>
        get() = queue.downloader.tasks.value.map { it.url }

    @Before
    fun show() = compose.setContent {
        SelkieTheme(settings) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                Button(onClick = { viewModel.open() }) { Text("Link") }
            }
            DownloadFlow(viewModel, settings, onClosed = { timesClosed++ })
        }
    }

    @After fun end() = queue.close()

    private fun open(vararg links: String) {
        compose.runOnUiThread { viewModel.open(links.asList()) }
        compose.waitForIdle()
        letPass(400)
    }

    /** Between two frames there is time for other things on a phone as well. */
    private fun letPass(millis: Long) {
        val end = compose.mainClock.currentTime + millis
        while (compose.mainClock.currentTime < end) {
            compose.mainClock.advanceTimeByFrame()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** What is on top gets every touch. */
    private fun touch(place: Offset) =
        compose.onAllNodes(isRoot()).onLast().performTouchInput { click(place) }

    private fun placeOf(node: SemanticsNodeInteraction): Offset {
        compose.waitForIdle()
        return node.fetchSemanticsNode().boundsInRoot.center
    }

    private fun tapTwice(node: SemanticsNodeInteraction, pause: Long) {
        val place = placeOf(node)
        compose.mainClock.autoAdvance = false
        touch(place)
        letPass(pause)
        touch(place)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    /** What moves is somewhere else after each pause. The clock rounds them up to whole frames. */
    private fun atAnySpeed(test: (pause: Long) -> Unit) {
        for (pause in listOf(80L, 150L, 220L, 280L)) {
            test(pause)
            compose.runOnUiThread { viewModel.close() }
            compose.waitForIdle()
            letPass(400)
            timesClosed = 0
        }
    }

    @Test
    fun `opening the sheet does nothing else`() {
        settings[Memory.SavedLinks] = List(8) { "https://example.com/$it" }
        atAnySpeed { pause ->
            tapTwice(compose.onNodeWithText("Link"), pause)

            assertEquals("$pause ms", Step.Links, state.step)
            assertEquals("It is closed after $pause ms", 0, timesClosed)
        }
    }

    // What has opened it can have been anywhere, a download on Home for example.
    @Test
    fun `nothing on a new sheet counts yet`() {
        openAndTap { compose.onNodeWithContentDescription("Drag handle") }
        openAndTap { compose.onNodeWithText("Paste") }
    }

    private fun openAndTap(find: () -> SemanticsNodeInteraction) = atAnySpeed { pause ->
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { viewModel.open() }
        letPass(pause)
        touch(find().fetchSemanticsNode().boundsInRoot.center)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertEquals("$pause ms", Step.Links, state.step)
        assertEquals("It is closed after $pause ms", 0, timesClosed)
    }

    @Test
    fun `pasting a link does not start the download`() {
        app.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("", tweet))
        atAnySpeed { pause ->
            open()
            tapTwice(compose.onNodeWithText("Paste"), pause)

            assertEquals("$pause ms", Step.Options, state.step)
            assertEquals("$pause ms", emptyList<String>(), downloads)
        }
    }

    @Test
    fun `adding the images leaves them chosen`() = atAnySpeed { pause ->
        open(tweet)

        tapTwice(compose.onNodeWithText("Add the 2 images from this post"), pause)

        assertEquals("$pause ms", 3, (state.answer as Answer.Images).chosen.size)
    }

    @Test
    fun `opening the page with the videos does not download them`() = atAnySpeed { pause ->
        open(list)

        tapTwice(compose.onNodeWithText("Choose videos"), pause)

        assertEquals("$pause ms", Step.Playlist, state.step)
        assertEquals("$pause ms", emptyList<String>(), downloads)
    }

    @Test
    fun `going back to the sheet does not close it`() = atAnySpeed { pause ->
        open(list)
        compose.runOnUiThread { viewModel.showPlaylist() }
        letPass(400)

        tapTwice(compose.onNodeWithContentDescription("Back"), pause)

        assertEquals("$pause ms", Step.Options, state.step)
        assertEquals("It is closed after $pause ms", 0, timesClosed)
    }

    @Test
    fun `everything works for those who look first`() {
        open(tweet)
        fun tap(text: String) {
            touch(placeOf(compose.onNodeWithText(text)))
            compose.waitForIdle()
            letPass(400)
        }
        fun chosen() = (state.answer as Answer.Images).chosen.size

        tap("Add the 2 images from this post")
        assertEquals(3, chosen())
        tap("Select all")
        assertEquals(0, chosen())
        tap("Select all")
        assertEquals(3, chosen())
        // A place above the sheet
        touch(Offset(10f, 10f))
        compose.waitForIdle()

        assertEquals(1, timesClosed)
        assertEquals(emptyList<String>(), downloads)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun animations() = listOf(AnimationLevel.Full, AnimationLevel.Reduced, AnimationLevel.Off)
    }
}
