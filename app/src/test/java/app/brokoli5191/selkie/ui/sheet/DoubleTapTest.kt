package app.brokoli5191.selkie.ui.sheet

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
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
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.ui.Finger
import app.brokoli5191.selkie.ui.component.DoubleTapsCountOnce
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.home.HomeActions
import app.brokoli5191.selkie.ui.home.HomeScreen
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.sheet.SheetState.Step
import app.brokoli5191.selkie.ui.theme.MotionSpeed
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.update.current
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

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

    private val finger by lazy { Finger(compose) }
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val tweet = "https://x.com/mira/status/20"
    private val queue = TestQueue()
    private var timesClosed = 0

    private val home =
        object : HomeActions by nobody<HomeActions>() {
            override fun addLink() = viewModel.open()
        }

    /** The number at the end of the address says how many videos are in it. */
    private fun playlist(url: String): String {
        val videos =
            List(url.substringAfterLast('/').toInt()) {
                """{"_type": "url", "id": "$it", "title": "Video $it", "url": "$url/$it"}"""
            }
        return """{"_type": "playlist", "title": "Mix", "original_url": "$url",
            "entries": [${videos.joinToString()}]}"""
    }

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
        val url = arguments.last()
        when {
            url == tweet -> ProcessOutput(0, video)
            "/list/" in url -> ProcessOutput(0, playlist(url))
            // A website needs longer than a double tap.
            else -> awaitCancellation()
        }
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
            networks = queue.network,
        )
    }

    private val state: SheetState
        get() = viewModel.state.value

    private val downloads: List<String>
        get() = queue.downloader.tasks.value.map { it.url }

    @Before
    fun show() {
        // Android asks for that after the first download.
        settings[Memory.AskedForNotifications] = true
        // Until then it would only take note of the downloads.
        queue.settle()
        compose.setContent {
            SelkieTheme(settings) {
                DoubleTapsCountOnce {
                    HomeScreen(
                        state = null,
                        progressOf = { null },
                        app = current,
                        canInstall = true,
                        actions = home,
                        snackbars = remember { SnackbarHostState() },
                    )
                    DownloadFlow(viewModel, settings, onClosed = { timesClosed++ })
                }
            }
        }
        compose.waitForIdle()
        finger.letPass(400)
    }

    @After fun end() = queue.close()

    private fun open(vararg links: String) = settle { viewModel.open(links.asList()) }

    /** Whoever looks at what has changed needs longer than a double tap. */
    private fun settle(change: () -> Unit) {
        compose.runOnUiThread(change)
        compose.waitForIdle()
        finger.letPass(400)
    }

    private fun tap(text: String) = settle { finger.tap(compose.onNodeWithText(text)) }

    /** What moves is somewhere else after each pause. */
    private fun atAnySpeed(test: (pause: Long) -> Unit) {
        for (pause in listOf(64L, 144L, 224L, 288L)) {
            test(pause)
            settle { viewModel.close() }
            timesClosed = 0
        }
    }

    /** What is on the sheet after a double tap with that pause. */
    private fun assertSheet(pause: Long, step: Step, vararg links: String) {
        assertEquals("$pause ms", step, state.step)
        assertEquals("$pause ms", links.asList(), state.links)
        assertEquals("It is closed after $pause ms", 0, timesClosed)
    }

    @Test
    fun `opening the sheet does nothing else`() {
        settings[Memory.SavedLinks] = List(8) { "https://example.com/$it" }
        atAnySpeed { pause ->
            finger.tapTwice(compose.onNodeWithText("Add link"), pause)

            assertSheet(pause, Step.Links)
        }
    }

    // What has opened it can have been anywhere, a download on Home for example.
    @Test
    fun `nothing on a new sheet counts yet`() {
        open()
        val handle = finger.boundsOf(compose.onNodeWithContentDescription("Drag handle")).center
        val paste = finger.boundsOf(compose.onNodeWithText("Paste")).center
        settle { viewModel.close() }
        timesClosed = 0
        for (place in listOf(handle, paste, Offset(10f, 10f))) atAnySpeed { pause ->
            finger.quickly {
                viewModel.open()
                finger.letPass(pause)
                finger.tap(place)
            }

            assertSheet(pause, Step.Links)
        }
    }

    @Test
    fun `pasting a link does not start the download`() {
        app.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("", tweet))
        atAnySpeed { pause ->
            open()
            finger.tapTwice(compose.onNodeWithText("Paste"), pause)

            assertSheet(pause, Step.Options, tweet)
            assertEquals("$pause ms", emptyList<String>(), downloads)
        }
    }

    @Test
    fun `a saved link opens and the sheet stays`() {
        settings[Memory.SavedLinks] = List(6) { "https://example.com/$it" }
        atAnySpeed { pause ->
            open()
            finger.tapTwice(compose.onNodeWithText("example.com/0"), pause)

            assertSheet(pause, Step.Options, "https://example.com/0")
        }
    }

    @Test
    fun `only one saved link is forgotten`() = atAnySpeed { pause ->
        settings[Memory.SavedLinks] = List(3) { "https://example.com/$it" }
        open()
        finger.tapTwice(removeButton(1), pause)

        val left = listOf("https://example.com/0", "https://example.com/2")
        assertEquals("$pause ms", left, settings[Memory.SavedLinks])
    }

    private fun removeButton(number: Int) =
        compose.onAllNodesWithContentDescription("Remove this link")[number]

    @Test
    fun `only one link is taken away`() = atAnySpeed { pause ->
        open("https://example.com/1", "https://example.com/2", "https://example.com/3")
        finger.tapTwice(removeButton(1), pause)
        assertSheet(pause, Step.Options, "https://example.com/1", "https://example.com/3")
        finger.letPass(400)

        // Now the sheet gets so low that the button is where the sheet has ended before.
        finger.tapTwice(removeButton(0), pause)
        assertSheet(pause, Step.Options, "https://example.com/3")
    }

    @Test
    fun `changing the links leaves the sheet open`() = atAnySpeed { pause ->
        open("https://example.com/1", "https://example.com/2")
        finger.tapTwice(compose.onNodeWithText("example.com/1"), pause)

        assertSheet(pause, Step.Links, "https://example.com/1", "https://example.com/2")
    }

    @Test
    fun `adding the images leaves them chosen`() = atAnySpeed { pause ->
        open(tweet)
        finger.tapTwice(compose.onNodeWithText("Add the 2 images from this post"), pause)

        assertSheet(pause, Step.Options, tweet)
        assertEquals("$pause ms", 3, (state.answer as Answer.Images).chosen.size)
    }

    @Test
    fun `opening the page with the videos does not download them`() = atAnySpeed { pause ->
        open("https://example.com/list/2")
        finger.tapTwice(compose.onNodeWithText("Choose videos"), pause)

        assertSheet(pause, Step.Playlist, "https://example.com/list/2")
        assertEquals("$pause ms", emptyList<String>(), downloads)
    }

    @Test
    fun `going back to the sheet does not close it`() = atAnySpeed { pause ->
        open("https://example.com/list/2")
        settle { viewModel.showPlaylist() }
        finger.tapTwice(compose.onNodeWithContentDescription("Back"), pause)

        assertSheet(pause, Step.Options, "https://example.com/list/2")
    }

    // The dialog is not as high as the sheet, so the row below the finger can be next to it.
    @Test fun `the dialog for the format stays open`() = openFormat()

    @Test
    @Config(qualifiers = LARGER)
    fun `the dialog for the format stays open on a larger phone`() = openFormat()

    private fun openFormat() = atAnySpeed { pause ->
        open("https://example.com/1")
        finger.tapTwice(compose.onNodeWithText("Format"), pause)

        assertEquals("$pause ms", true, isFormatOpen)
        assertSheet(pause, Step.Options, "https://example.com/1")
    }

    private val isFormatOpen: Boolean
        get() = compose.onAllNodesWithText("Maximum resolution").fetchSemanticsNodes().isNotEmpty()

    @Test fun `saving the format changes nothing on the sheet`() = saveFormat()

    @Test
    @Config(qualifiers = LARGER)
    fun `saving the format changes nothing on the sheet of a larger phone`() = saveFormat()

    private fun saveFormat() = atAnySpeed { pause ->
        open("https://example.com/1")
        settle { viewModel.choose(DownloadKind.Video) }
        tap("Format")
        finger.tapTwice(compose.onNodeWithText("Save"), pause)

        assertEquals("$pause ms", false, isFormatOpen)
        assertEquals("$pause ms", DownloadKind.Video, state.kind)
        assertSheet(pause, Step.Options, "https://example.com/1")
    }

    @Test
    fun `choosing a range chooses all videos in it`() = atAnySpeed { pause ->
        open("https://example.com/list/8")
        settle { viewModel.showPlaylist() }
        tap("Select a range")
        finger.tapTwice(compose.onNodeWithText("Select 8 videos"), pause)

        val chosen = (state.playlist as Answer.Playlist).chosen
        assertEquals("$pause ms", (1..8).toSet(), chosen)
    }

    // The button of Home lies below the right end of this one.
    @Test
    fun `downloading does not open a new sheet`() = atAnySpeed { pause ->
        // For a link that is still on its way, the button would say something else.
        open("https://example.com/$pause")
        val button = finger.boundsOf(compose.onNodeWithText("Download"))
        val link = finger.boundsOf(compose.onNodeWithText("Add link"))
        val both = button.intersect(link)
        assertFalse("They do not lie above each other", both.isEmpty)
        assertDownload(pause) { finger.tapTwice(both.center, pause) }
    }

    @Test
    fun `downloading a choice of videos does not open a new sheet`() = atAnySpeed { pause ->
        open("https://example.com/list/2")
        settle { viewModel.showPlaylist() }
        assertDownload(pause) {
            finger.tapTwice(compose.onNodeWithText("Download 2 videos"), pause)
        }
    }

    private fun assertDownload(pause: Long, tapTwice: () -> Unit) {
        val before = downloads.size
        tapTwice()
        finger.letPass(400)

        assertTrue("$pause ms", downloads.size > before)
        assertEquals("$pause ms", Step.Closed, state.step)
    }

    @Test
    fun `everything works for those who look first`() {
        fun chosen() = (state.answer as Answer.Images).chosen.size
        tap("Add link")
        assertSheet(0, Step.Links)
        open(tweet)

        tap("Add the 2 images from this post")
        assertEquals(3, chosen())
        tap("Select all")
        assertEquals(0, chosen())
        tap("Select all")
        assertEquals(3, chosen())
        // A place above the sheet
        settle { finger.tap(Offset(10f, 10f)) }

        assertEquals(1, timesClosed)
        assertEquals(emptyList<String>(), downloads)
    }

    companion object {
        /** A Pixel. */
        const val LARGER = "w412dp-h915dp-normal-long-notround-any-420dpi-keyshidden-nonav"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun animations() = listOf(AnimationLevel.Full, AnimationLevel.Reduced, AnimationLevel.Off)
    }
}
