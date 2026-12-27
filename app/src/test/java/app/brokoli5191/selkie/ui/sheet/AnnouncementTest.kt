package app.brokoli5191.selkie.ui.sheet

import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.history.SavedCopy
import app.brokoli5191.selkie.history.Wanted
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.ScreenReader
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.sheet.SheetState.Step
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What somebody hears who does not see the sheet. */
@RunWith(RobolectricTestRunner::class)
class AnnouncementTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val link = "https://example.com/1"
    private var state by
        mutableStateOf(SheetState(Step.Options, listOf(link), answer = Answer.Loading))
    private lateinit var reader: ScreenReader

    @Before
    fun show() {
        val manager = compose.activity.getSystemService(AccessibilityManager::class.java)
        reader = ScreenReader(compose, manager)
        compose.setContent {
            SelkieTheme(fakeSettings()) {
                SheetSteps(
                    state = state,
                    settings = fakeSettings(),
                    templates = emptyList(),
                    willFit = false,
                    isStorageClosed = false,
                    actions = nobody(),
                )
            }
        }
        reader.listen()
    }

    private fun heardAfter(answer: Answer): List<String> {
        state = state.copy(answer = answer)
        return reader.listen()
    }

    private val video =
        Answer.Media(
            VideoInfo(id = "1", title = "Otters", uploader = "Zoo"),
            DownloadPreferences(),
        )

    @Test
    fun `what the link leads to`() {
        assertEquals(listOf("Otters | Zoo"), heardAfter(video))
    }

    @Test
    fun `why nobody knows what the link leads to`() {
        val heard = heardAfter(Answer.Failed(Samples.error(ErrorCategory.Network))).single()

        assertTrue(heard, "Connection problem | The website cannot be reached" in heard)
    }

    @Test
    fun `that the same is already there`() {
        val copy = SavedCopy(listOf(HistoryFile("Otters.mp4", MediaType.Video)))

        state = state.copy(copies = mapOf(Wanted(link) to listOf(copy)))

        assertEquals(listOf("You already have this | Open"), reader.listen())
    }

    @Test
    fun `that a post has images`() {
        val parts = List(3) { PostPart(MediaType.Image, link, it + 1, it + 1, siblings = 3) }
        val post = Post("Example", "1", "Three otters", "Zoo", link, parts)

        assertEquals(listOf("Three otters"), heardAfter(Answer.Images.of(post, DownloadKind.Video)))
    }
}
