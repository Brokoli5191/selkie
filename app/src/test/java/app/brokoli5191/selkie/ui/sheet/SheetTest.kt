package app.brokoli5191.selkie.ui.sheet

import android.app.Application
import android.content.Intent
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import app.brokoli5191.selkie.download.Consent
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.Shortage
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.history.SavedCopy
import app.brokoli5191.selkie.history.Wanted
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.press
import app.brokoli5191.selkie.ui.sheet.SheetState.Step
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class SheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val link = "https://example.com/1"
    private val otherLink = "https://example.com/2"
    private var state by mutableStateOf(SheetState())
    private val taken = mutableListOf<List<String>>()
    private val removed = mutableListOf<String>()
    private val opened = mutableListOf<String>()
    private val fixes = mutableListOf<Remedy>()
    private var downloads = 0
    private var obstacle by mutableStateOf<TaskState.Reason?>(null)
    private val settings = fakeSettings()
    private var shortage by mutableStateOf<Shortage?>(null)

    private val actions =
        object : SheetActions by nobody() {
            override fun take(links: List<String>) {
                taken += links
            }

            override fun remove(link: String) {
                removed += link
            }

            override fun open(file: String) {
                opened += file
            }

            override fun fix(remedy: Remedy) {
                fixes += remedy
            }

            override fun allow(consent: Consent) {
                if (consent == obstacle?.consent) obstacle = null
            }

            override fun openStorageSettings() {
                shortage = null
            }

            override fun download() {
                downloads++
            }
        }

    private val restoration by lazy { StateRestorationTester(compose) }

    private fun show(state: SheetState) {
        this.state = state
        restoration.setContent {
            SelkieTheme(settings) {
                SheetSteps(
                    state = this.state,
                    settings = settings,
                    templates = emptyList(),
                    willFit = false,
                    isStorageClosed = false,
                    actions = actions,
                    obstacle = obstacle,
                    shortage = shortage,
                )
            }
        }
    }

    private fun press(text: String) {
        compose.onNodeWithText(text).press()
        compose.waitForIdle()
    }

    private fun assertField(text: String) = compose.onNode(hasSetTextAction()).assert(hasText(text))

    // An export of Seal can have hundreds of them.
    @Test
    fun `whoever has saved many links can take them all at once`() {
        val links = List(LINKS_IN_VIEW + 5) { "https://example.com/saved/$it" }
        settings[Memory.SavedLinks] = links
        show(SheetState(Step.Links))
        compose.onNodeWithText("example.com/saved/19").assertExists()
        compose.onNodeWithText("example.com/saved/20").assertDoesNotExist()

        compose
            .onNodeWithText("Download 25 links")
            .performScrollTo()
            .assert(hasText("5 more links"))
        press("Download 25 links")

        assertEquals(listOf(links), taken)
    }

    @Test
    fun `finds several links in a text and shows them as a list`() {
        show(SheetState(Step.Links))

        compose
            .onNode(hasSetTextAction())
            .performTextInput("Look: $link, then $otherLink\nand $link again")
        press("Continue")

        assertEquals(listOf(listOf(link, otherLink)), taken)
        assertField("$link\n$otherLink")
    }

    @Test
    fun `the list can be edited as a text`() {
        show(SheetState(Step.Links, listOf(link, otherLink)))
        assertField("$link\n$otherLink")

        compose
            .onNode(hasSetTextAction())
            .performTextReplacement("$otherLink https://example.com/3")
        press("Continue")

        assertEquals(listOf(listOf(otherLink, "https://example.com/3")), taken)
    }

    @Test
    fun `says so if there is no link in the text`() {
        show(SheetState(Step.Links))

        compose.onNode(hasSetTextAction()).performTextInput("Look at this")
        press("Continue")

        assertEquals(emptyList<List<String>>(), taken)
        compose.onNodeWithText("There is no link in this text").assertIsDisplayed()
    }

    @Test
    fun `it goes on saying so when somebody turns the phone`() {
        show(SheetState(Step.Links))
        compose.onNode(hasSetTextAction()).performTextInput("hello")
        press("Continue")

        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("There is no link in this text").assertExists()

        compose.onNode(hasSetTextAction()).performTextInput(" again")
        compose.onNodeWithText("There is no link in this text").assertDoesNotExist()
    }

    @Test
    fun `each link can be taken out of the list`() {
        show(SheetState(Step.Options, listOf(link, otherLink)))

        compose.onAllNodesWithContentDescription("Remove this link")[1].press()

        assertEquals(listOf(otherLink), removed)
    }

    private fun copy(vararg types: MediaType) = SavedCopy(types.map { HistoryFile("$it", it) })

    @Test
    fun `the hint opens the file and goes away with its type`() {
        val copies = mapOf(Wanted(link) to listOf(copy(MediaType.Video)))
        show(SheetState(Step.Options, listOf(link), DownloadKind.Video, copies = copies))

        press("You already have this")
        assertEquals(listOf("Video"), opened)
        compose.onNodeWithText("Download again").assertIsDisplayed()

        state = state.copy(kind = DownloadKind.Audio)
        compose.waitForIdle()
        compose.onNodeWithText("You already have this").assertDoesNotExist()
        compose.onNodeWithText("Download again").assertDoesNotExist()
    }

    @Test
    fun `says once that there is an earlier download`() {
        val underWay = mapOf(link to setOf(MediaType.Video))
        show(SheetState(Step.Options, listOf(link), DownloadKind.Video, underWay = underWay))

        compose.onNodeWithText("This is already on its way").assertIsDisplayed()
        compose.onNodeWithText("Download again").assertIsDisplayed()

        // It is done while somebody still looks at the sheet.
        state = state.copy(copies = mapOf(Wanted(link) to listOf(copy(MediaType.Video))))
        compose.waitForIdle()
        compose.onNodeWithText("You already have this").assertIsDisplayed()
        compose.onNodeWithText("This is already on its way").assertDoesNotExist()
        compose.onNodeWithText("Download again").assertIsDisplayed()
    }

    @Test
    fun `what is behind the link comes out from under the buttons`() {
        show(SheetState(Step.Options, listOf(link), answer = Answer.Loading))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        val info = VideoInfo(title = "How sea caves are made", thumbnail = "https://example.com/1")
        state = state.copy(answer = Answer.Media(info, DownloadPreferences()))
        val areApart =
            List(25) {
                compose.mainClock.advanceTimeByFrame()
                val title =
                    compose.onAllNodesWithText("How sea caves are made").fetchSemanticsNodes()
                val button = compose.onNodeWithText("Audio").fetchSemanticsNode().boundsInRoot
                title.firstOrNull()?.boundsInRoot?.bottom?.let { it <= button.top }
            }

        assertEquals(listOf(true), areApart.filterNotNull().distinct())
    }

    @Test
    fun `the first video and the first image can be on the same page`() {
        val image = PostPart(MediaType.Image, link, number = 1, position = 1, siblings = 1)
        val post = Post("Example", "1", "Otters", "Zoo", link, listOf(image))
        val video = Answer.Media(VideoInfo(webpageUrl = link), DownloadPreferences())
        show(SheetState(Step.Options, listOf(link), answer = Answer.Images.of(post, video)))

        compose.onNodeWithContentDescription("Video 1 of 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Image 1 of 1").assertIsDisplayed()
        compose.onNodeWithText("Download 2 files").assertIsDisplayed()
    }

    @Test
    fun `on mobile data the sheet says that nothing is going to happen`() {
        val image = PostPart(MediaType.Image, link, number = 1, position = 1, siblings = 1)
        val post = Post("Example", "1", "Otters", "Zoo", link, listOf(image))
        show(SheetState(Step.Options, listOf(link)))

        for (answer in listOf(Answer.None, Answer.Images(post, setOf(image)))) {
            state = state.copy(answer = answer)
            obstacle = TaskState.Reason.MobileData
            compose.waitForIdle()
            compose.onNodeWithText("Downloads wait for Wi-Fi.").assertIsDisplayed()

            press("Use mobile data")
            compose.onNodeWithText("Downloads wait for Wi-Fi.").assertDoesNotExist()
        }
    }

    @Test
    fun `in a hotspot the sheet does not ask for Wi-Fi`() {
        show(SheetState(Step.Options, listOf(link)))
        val texts =
            mapOf(
                TaskState.Reason.MeteredWifi to
                    "Downloads wait because this Wi-Fi counts as mobile data.",
                TaskState.Reason.MeteredVpn to
                    "Downloads wait because your VPN counts as mobile data.",
            )

        for ((reason, text) in texts) {
            obstacle = reason
            compose.waitForIdle()
            compose.onNodeWithText(text).assertIsDisplayed()

            press("Use it anyway")
            compose.onNodeWithText(text).assertDoesNotExist()
        }
    }

    @Test
    fun `what does not fit says so and can be downloaded anyway`() {
        val image = PostPart(MediaType.Image, link, number = 1, position = 1, siblings = 1)
        val post = Post("Example", "1", "Otters", "Zoo", link, listOf(image))
        show(SheetState(Step.Options, listOf(link)))

        for (answer in listOf(Answer.None, Answer.Images(post, setOf(image)))) {
            state = state.copy(answer = answer)
            shortage = Shortage(needed = 3_400_000_000, free = 1_200_000_000)
            compose.waitForIdle()
            val notice = compose.onNodeWithText("This needs about", substring = true)
            notice.assertIsDisplayed()
            compose.onNodeWithText("Download").assertIsEnabled()

            press("Free up space")
            notice.assertDoesNotExist()
        }
    }

    // Only a part of the height of a phone on its side is left for the images.
    @Config(qualifiers = "w780dp-h360dp-land")
    @Test
    fun `in a low window the hint about images scrolls with them`() {
        val parts = List(30) { PostPart(MediaType.Image, link, it + 1, it + 1, siblings = 30) }
        val post = Post("Example", "1", "Otters", "Zoo", link, parts)
        val types = Array(30) { MediaType.Image }
        val copies = mapOf(Wanted(setOf(link), "Example", "1") to listOf(copy(*types)))
        show(SheetState(Step.Options, listOf(link), answer = Answer.Images(post, setOf(parts[0]))))
        state = state.copy(copies = copies)
        compose.waitForIdle()
        compose.onNodeWithText("You already have this").assertIsDisplayed()

        compose.onNode(hasScrollToNodeAction()).performScrollToIndex(20)

        compose.onNodeWithText("You already have this").assertDoesNotExist()
        compose.onNodeWithText("Download again").assertIsDisplayed()
    }

    @Test
    fun `there is no hint without a file`() {
        show(SheetState(Step.Options, listOf(link)))

        compose.onNodeWithText("You already have this").assertDoesNotExist()
        compose.onNodeWithText("Download").assertIsDisplayed()
    }

    private fun failed(category: ErrorCategory, kind: DownloadKind = DownloadKind.Video) =
        SheetState(Step.Options, listOf(link), kind, Answer.Failed(Samples.error(category)))

    @Test
    fun `if nobody knows what is behind the link, the main button is what helps`() {
        show(failed(ErrorCategory.LoginRequired))
        compose.onNodeWithText("Download").assertDoesNotExist()
        // There is no other button that says the same, or this could not tell which one it means.
        press("Sign in")

        state = failed(ErrorCategory.Unavailable)
        press("Retry")
        state = failed(ErrorCategory.Unknown)
        press("Retry")

        assertEquals(listOf(Remedy.SignIn, Remedy.Retry, Remedy.Retry), fixes)
        press("Details")
        compose.onNodeWithText("This video is not available", substring = true).assertExists()
    }

    @Test
    fun `without a connection the link can wait for one`() {
        obstacle = TaskState.Reason.Offline
        show(failed(ErrorCategory.Network))
        compose.onNodeWithText("You are offline").assertExists()
        compose.onNodeWithText("Connection problem").assertDoesNotExist()
        press("Retry")
        press("Download")
        assertEquals(listOf(Remedy.Retry), fixes)
        assertEquals(1, downloads)

        // It has another reason, and that is still true later on.
        state = failed(ErrorCategory.LoginRequired)
        press("Sign in")
        compose.onNodeWithText("Download").assertDoesNotExist()

        // Now it is the website that does not answer.
        state = failed(ErrorCategory.Network)
        for (reason in listOf(null, TaskState.Reason.MobileData)) {
            obstacle = reason
            press("Retry")
            compose.onNodeWithText("Connection problem").assertExists()
            compose.onNodeWithText("You are offline").assertDoesNotExist()
            compose.onNodeWithText("Download").assertDoesNotExist()
        }
        assertEquals(1, downloads)
    }

    @Test
    fun `a login page of the Wi-Fi is not the fault of the website`() {
        obstacle = TaskState.Reason.WifiLogin
        show(failed(ErrorCategory.Network))

        compose.onNodeWithText("Sign in to the Wi-Fi first").assertExists()
        compose.onNodeWithText("Connection problem").assertDoesNotExist()
        press("Download")
        assertEquals(1, downloads)
    }

    @Test
    fun `nothing helps against DRM, but the link can be kept`() {
        show(failed(ErrorCategory.Drm))

        compose.onNodeWithText("Download").assertIsNotEnabled()
        compose.onNodeWithContentDescription("More options").assertIsEnabled().press()
        compose.waitForIdle()
        compose.onNodeWithText("Save for later").assertIsEnabled()
    }

    @Test
    @Config(qualifiers = "w360dp-h400dp")
    fun `whoever turns the phone stays at the same place`() {
        show(SheetState(Step.Options, listOf(link)))
        val top = compose.onNodeWithText("example.com/1")
        compose.onNodeWithContentDescription("More options").press()
        compose.waitForIdle()
        compose.onNodeWithText("Save for later").assertIsDisplayed()
        top.assertIsNotDisplayed()
        top.performScrollTo()

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        compose.onNodeWithText("Save for later").assertExists()
        top.assertIsDisplayed()
    }

    @Test
    fun `a command starts anyway, so the card helps with the link`() {
        show(failed(ErrorCategory.LoginRequired, DownloadKind.Command))

        compose.onNodeWithText("Start").assertExists()
        press("Sign in")

        assertEquals(listOf(Remedy.SignIn), fixes)
    }

    @Test
    fun `whoever changes the format knows that it is not only for this download`() {
        show(SheetState(Step.Options, listOf(link)))
        press("Format")
        compose.onNodeWithText("Video format for all downloads").assertIsDisplayed()
        press("Cancel")

        state = state.copy(kind = DownloadKind.Audio)
        press("Format")
        compose.onNodeWithText("Audio format for all downloads").assertIsDisplayed()
    }

    @Test
    fun `whoever has an own sorting knows what another format does to it`() {
        val note = "Turns off your own sorting"
        settings[Formats.HasOwnSorting] = true
        show(SheetState(Step.Options, listOf(link)))
        press("Format")
        compose.onNodeWithText(note).assertExists()
        press("Cancel")
        assertTrue(settings[Formats.HasOwnSorting])

        press("Format")
        press("Save")
        assertFalse(settings[Formats.HasOwnSorting])
        press("Format")
        compose.onNodeWithText(note).assertDoesNotExist()
    }

    private var timesLeft = 0
    private lateinit var open: (String) -> Unit

    private fun showOpener() {
        // It keeps the folders of the test before this one, and every test has its own.
        ReflectionHelpers.getStaticField<MutableMap<*, *>>(FileProvider::class.java, "sCache")
            .clear()
        compose.setContent {
            val messages = remember { SnackbarHostState() }
            open = rememberFileOpener(messages) { timesLeft++ }
            SheetMessage(messages)
        }
    }

    private fun openFile(file: File) {
        compose.runOnIdle { open(file.path) }
        val application = compose.activity.application
        compose.waitUntil {
            shadowOf(application).peekNextStartedActivity() != null ||
                ShadowToast.getLatestToast() != null
        }
        compose.waitForIdle()
    }

    @Test
    fun `nobody needs the sheet any more when the file is open`() {
        showOpener()
        val file = File(Environment.getExternalStorageDirectory(), "Otters.mp4")
        openFile(file.apply { writeText("a") })

        val application: Application = compose.activity.application
        assertEquals(Intent.ACTION_VIEW, shadowOf(application).nextStartedActivity.action)
        assertEquals("It must not disappear before the other app is there", 0, timesLeft)
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals(1, timesLeft)
    }

    @Test
    fun `the sheet stays if the file is gone or if somebody comes back`() {
        showOpener()

        openFile(File("/gone.mp4"))

        assertEquals("The file is gone", ShadowToast.getTextOfLatestToast())
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals(0, timesLeft)
    }

    // That is how it is with the files of an earlier installation.
    @Test
    fun `if something can be done about a file, the sheet offers it`() {
        val answers = mutableListOf<SnackbarResult>()
        val messages = SnackbarHostState()
        compose.setContent {
            SelkieTheme(fakeSettings()) { SheetMessage(messages) }
            LaunchedEffect(messages) {
                repeat(2) { answers += messages.showSnackbar("Android says no.", "Allow") }
            }
        }

        compose.onNodeWithText("Android says no.").assertIsDisplayed()
        press("Allow")
        assertEquals(listOf(SnackbarResult.ActionPerformed), answers)

        press("Cancel")
        assertEquals(listOf(SnackbarResult.ActionPerformed, SnackbarResult.Dismissed), answers)
        compose.onNodeWithText("Android says no.").assertDoesNotExist()
        assertEquals(null, ShadowToast.getLatestToast())
    }
}
