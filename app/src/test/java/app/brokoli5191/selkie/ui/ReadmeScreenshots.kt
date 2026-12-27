package app.brokoli5191.selkie.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.Format
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.history.HistoryActions
import app.brokoli5191.selkie.ui.history.HistorySamples
import app.brokoli5191.selkie.ui.history.HistoryScreen
import app.brokoli5191.selkie.ui.home.HomeActions
import app.brokoli5191.selkie.ui.home.HomeScreen
import app.brokoli5191.selkie.ui.home.HomeState
import app.brokoli5191.selkie.ui.home.homeSections
import app.brokoli5191.selkie.ui.sheet.Answer
import app.brokoli5191.selkie.ui.sheet.SheetActions
import app.brokoli5191.selkie.ui.sheet.SheetState
import app.brokoli5191.selkie.ui.sheet.SheetSteps
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import app.brokoli5191.selkie.ui.update.current
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * The pictures in README.md and README.de.md. They are compared like all the others, so the READMEs
 * always show what Selkie looks like now.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class ReadmeScreenshots(private val language: Language) : PictureTest() {
    enum class Language(val folder: String, val qualifiers: String) {
        English("en", "+en-rUS"),
        German("de", "+de-rAT"),
    }

    private val progress = Progress(fraction = 0.64f, bytesPerSecond = 3_400_000, secondsLeft = 95)

    /** It has to be set before the activity starts. */
    @get:Rule(order = -2)
    val speaks =
        object : ExternalResource() {
            override fun before() = RuntimeEnvironment.setQualifiers(language.qualifiers)
        }

    private fun photograph(
        name: String,
        isDark: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        show { SelkieTheme(selkieColors(isDark), content = content) }
        takePicture("../docs/screenshots/${language.folder}/$name.png")
    }

    @Composable
    private fun Home() =
        HomeScreen(
            state =
                HomeState(homeSections(listOf(Samples.running) + Samples.waiting, Samples.done)),
            progressOf = { progress },
            app = current,
            canInstall = true,
            actions = nobody<HomeActions>(),
            snackbars = SnackbarHostState(),
        )

    /** The sheet as it lies above Home after a link was added. */
    private fun sheet(name: String, answer: Answer) =
        photograph(name) {
            Home()
            Sheet(onClosed = {}) {
                SheetSteps(
                    state = SheetState(SheetState.Step.Options, listOf(LINK), answer = answer),
                    settings = fakeSettings(),
                    templates = emptyList(),
                    willFit = true,
                    isStorageClosed = false,
                    actions = nobody<SheetActions>(),
                )
            }
        }

    @Test fun home() = photograph("home") { Home() }

    @Test
    fun video() {
        val picture =
            Format(
                formatId = "137",
                ext = "mp4",
                vcodec = "avc1",
                acodec = "none",
                width = 1920.0,
                height = 1080.0,
                fileSize = 184e6,
            )
        val video =
            VideoInfo(
                id = "1",
                title = "How sea caves are made",
                uploader = "Coast and Tide",
                thumbnail = "wide How sea caves are made",
                duration = 754.0,
                formats = listOf(picture),
                requestedFormats = listOf(picture),
            )
        sheet("video", Answer.Media(video, DownloadPreferences()))
    }

    @Test
    fun images() {
        val shapes = listOf("tall", "wide", "cover")
        val post =
            Post(
                website = "Instagram",
                id = "1",
                title = "The garden in October",
                author = "Mira Garten",
                url = LINK,
                parts =
                    List(8) { index ->
                        PostPart(
                            type = MediaType.Image,
                            page = LINK,
                            number = index + 1,
                            position = index + 1,
                            siblings = 8,
                            previewUrl = "${shapes[index % shapes.size]} $index",
                            width = 1080,
                            height = 1080,
                            duration = null,
                        )
                    },
                isCut = false,
            )
        sheet("images", Answer.Images.of(post, DownloadKind.Video))
    }

    @Test
    fun history() =
        photograph("history", isDark = true) {
            HistoryScreen(
                state = HistorySamples.state(),
                search = null,
                actions = nobody<HistoryActions>(),
                snackbars = SnackbarHostState(),
            )
        }

    companion object {
        private const val LINK = "https://www.example.com/p/8nqXHkfQ2zU"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Language> = Language.entries
    }
}
