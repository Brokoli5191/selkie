package app.brokoli5191.selkie.ui.sheet

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.history.SavedCopy
import app.brokoli5191.selkie.history.Wanted
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.AnimationLevel
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.ScreenReader
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.playlist.PlaylistSamples
import app.brokoli5191.selkie.ui.playlist.PlaylistScreen
import app.brokoli5191.selkie.ui.sheet.SheetState.Step
import app.brokoli5191.selkie.ui.theme.MotionSpeed
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/** What somebody hears who does not see the sheet or the page with the videos. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class AnnouncementTest(animations: AnimationLevel) {
    private val settings = fakeSettings().apply { this[Appearance.Animations] = animations }

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>(MotionSpeed(settings) { 1f })

    private val link = "https://example.com/1"
    private var state by
        mutableStateOf(SheetState(Step.Options, listOf(link), answer = Answer.Loading))
    private var isStorageClosed by mutableStateOf(false)
    private var obstacle by mutableStateOf<TaskState.Reason?>(null)
    /** On the page with the videos, or null as long as that is closed. */
    private var imagesBelow by mutableStateOf<Int?>(null)
    private lateinit var reader: ScreenReader

    @Before
    fun show() {
        reader = ScreenReader(compose, compose.activity)
        compose.setContent {
            SelkieTheme(settings) {
                val images = imagesBelow
                if (images != null) {
                    PlaylistScreen(
                        playlist = PlaylistSamples.playlist(2),
                        chosen = null,
                        onChoose = {},
                        onDownload = {},
                        onBack = {},
                        images = images,
                    )
                } else {
                    SheetSteps(
                        state = state,
                        settings = settings,
                        templates = emptyList(),
                        willFit = false,
                        isStorageClosed = isStorageClosed,
                        actions = nobody(),
                        obstacle = obstacle,
                    )
                }
            }
        }
        reader.listen()
    }

    private fun heardAfter(change: SheetState.() -> SheetState): List<String> {
        state = state.change()
        return reader.listen()
    }

    private val video =
        Answer.Media(
            VideoInfo(id = "1", title = "Otters", uploader = "Zoo"),
            DownloadPreferences(),
        )
    private val post =
        Post(
            website = "Example",
            id = "1",
            title = "Three otters",
            author = "Zoo",
            url = link,
            parts = List(3) { PostPart(MediaType.Image, link, it + 1, it + 1, siblings = 3) },
        )

    private fun failed(category: ErrorCategory) = Answer.Failed(Samples.error(category))

    @Test
    fun `what the link leads to`() {
        assertEquals(listOf("Otters | Zoo"), heardAfter { copy(answer = video) })
    }

    @Test
    fun `that a post has images`() {
        val images = Answer.Images.of(post, DownloadKind.Video)

        assertEquals(listOf("Three otters"), heardAfter { copy(answer = images) })
    }

    @Test
    fun `that there are images besides the videos on the page`() {
        imagesBelow = 0
        reader.listen()

        imagesBelow = 2

        assertEquals(listOf("Add the 2 images from this post"), reader.listen())
    }

    @Test
    fun `why nobody knows what the link leads to`() {
        assertEquals(
            listOf(
                "example.com | example.com/1 | Connection problem | The website cannot be " +
                    "reached right now. Try again later. | Details",
            ),
            heardAfter { copy(answer = failed(ErrorCategory.Network)) },
        )
        assertEquals(listOf("Checking the link"), heardAfter { copy(answer = Answer.Loading) })
    }

    @Test
    fun `that yt-dlp has to be updated first`() {
        val updating = Answer.Updating(Samples.error(ErrorCategory.ExtractorBroken), false)

        assertEquals(listOf("Updating yt-dlp"), heardAfter { copy(answer = updating) })
    }

    @Test
    fun `that somebody has changed the type and there is a question now`() {
        assertEquals(emptyList<String>(), heardAfter { copy(answer = Answer.None) })
        assertEquals(listOf("Checking the link"), heardAfter { copy(answer = Answer.Loading) })
    }

    @Test
    fun `that the same is already there`() {
        val copy = SavedCopy(listOf(HistoryFile("Otters.mp4", MediaType.Video)))

        assertEquals(
            listOf("You already have this | Open"),
            heardAfter { copy(copies = mapOf(Wanted(link) to listOf(copy))) },
        )
        assertEquals(emptyList<String>(), heardAfter { copy(kind = DownloadKind.Audio) })
    }

    @Test
    fun `that the same is on its way`() =
        assertEquals(
            listOf("This is already on its way"),
            heardAfter { copy(underWay = mapOf(link to setOf(MediaType.Video))) },
        )

    @Test
    fun `that the images are missing`() {
        val music = video.copy(withoutImages = failed(ErrorCategory.ComponentMissing))

        // Both come up at once, and Compose does not care which one it names first.
        val (titles, problems) = heardAfter { copy(answer = music) }.partition { "Otters" in it }

        assertEquals(listOf("Otters | Zoo"), titles)
        val problem = problems.single()
        assertTrue(problem, problem.startsWith("Images need gallery-dl | This free program"))
        assertTrue(problem, problem.endsWith("Install | Details"))
    }

    @Test
    fun `that there are images as well`() {
        heardAfter { copy(answer = video) }

        assertEquals(
            listOf("Add the 3 images from this post"),
            heardAfter { copy(withImages = post) },
        )
        assertEquals(emptyList<String>(), heardAfter { copy(withImages = null) })
    }

    @Test
    fun `that Android does not let Selkie save anything`() {
        isStorageClosed = true

        val notice = reader.listen().single()
        assertTrue(notice, notice.endsWith("Open settings"))
    }

    @Test
    fun `that the downloads are going to wait`() {
        obstacle = TaskState.Reason.MobileData

        assertEquals(listOf("Downloads wait for Wi-Fi. | Use mobile data"), reader.listen())
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun levels() = listOf(AnimationLevel.System, AnimationLevel.Reduced, AnimationLevel.Off)
    }
}
