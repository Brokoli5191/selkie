package app.brokoli5191.selkie.ui

import android.graphics.BitmapFactory
import android.graphics.Color.TRANSPARENT
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toDrawable
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.Format
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.SeedColor
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.ui.backup.BackupScreen
import app.brokoli5191.selkie.ui.backup.BackupState
import app.brokoli5191.selkie.ui.backup.RestoreSamples
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.details.TaskDetails
import app.brokoli5191.selkie.ui.format.FormatSamples
import app.brokoli5191.selkie.ui.format.FormatScreen
import app.brokoli5191.selkie.ui.history.HistoryActions
import app.brokoli5191.selkie.ui.history.HistorySamples
import app.brokoli5191.selkie.ui.history.HistoryScreen
import app.brokoli5191.selkie.ui.home.HomeActions
import app.brokoli5191.selkie.ui.home.HomeScreen
import app.brokoli5191.selkie.ui.home.HomeState
import app.brokoli5191.selkie.ui.home.homeSections
import app.brokoli5191.selkie.ui.playlist.PlaylistSamples
import app.brokoli5191.selkie.ui.playlist.PlaylistScreen
import app.brokoli5191.selkie.ui.settings.AppearanceScreen
import app.brokoli5191.selkie.ui.settings.FolderActions
import app.brokoli5191.selkie.ui.settings.FolderSettingsScreen
import app.brokoli5191.selkie.ui.settings.FoldersState
import app.brokoli5191.selkie.ui.settings.sampleDownloadSettings
import app.brokoli5191.selkie.ui.settings.samplePhone
import app.brokoli5191.selkie.ui.sheet.Answer
import app.brokoli5191.selkie.ui.sheet.SheetActions
import app.brokoli5191.selkie.ui.sheet.SheetState
import app.brokoli5191.selkie.ui.sheet.SheetSteps
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import app.brokoli5191.selkie.ui.update.current
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The pictures in README.md and README.de.md. They are compared like all the others, so the READMEs
 * always show what Selkie looks like now.
 *
 * The title picture consists of others, so its name has to be the last one in the alphabet.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ReadmeScreenshots(private val language: Language) : PictureTest() {
    enum class Language(val folder: String, val qualifiers: String) {
        English("en", "+en-rUS"),
        German("de", "+de-rAT"),
    }

    private val progress = Progress(fraction = 0.64f, bytesPerSecond = 3_400_000, secondsLeft = 95)

    @get:Rule(order = -2) val phoneLanguage = PhoneLanguage(language.qualifiers)

    private fun pathOf(name: String) = "../docs/screenshots/${language.folder}/$name.png"

    private fun photograph(
        name: String,
        isDark: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        show { SelkieTheme(selkieColors(isDark), content = content) }
        takePicture(pathOf(name))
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
    private fun sheet(
        name: String,
        answer: Answer? = null,
        links: List<String> = listOf(LINK),
        isDark: Boolean = false,
    ) =
        photograph(name, isDark) {
            Home()
            Sheet(onClosed = {}) {
                SheetSteps(
                    state =
                        SheetState(SheetState.Step.Options, links).let {
                            if (answer == null) it else it.copy(answer = answer)
                        },
                    settings = fakeSettings(),
                    templates = emptyList(),
                    willFit = true,
                    isStorageClosed = false,
                    actions = nobody<SheetActions>(),
                )
            }
        }

    @Test
    fun appearance() {
        val settings =
            fakeSettings().apply {
                this[Appearance.Theme] = ThemeMode.Dark
                this[Appearance.DynamicColor] = false
                this[Appearance.Seed] = SeedColor.Amber
            }
        show {
            SelkieTheme(settings) {
                AppearanceScreen(settings = settings, onBack = {}, onLanguage = {})
            }
        }
        takePicture(pathOf("appearance"))
    }

    @Test
    fun backup() =
        photograph("backup", isDark = true) {
            BackupScreen(
                settings = fakeSettings(),
                state = BackupState(RestoreSamples.summary),
                actions = nobody(),
                snackbars = SnackbarHostState(),
            )
        }

    @Test
    fun error() {
        val state = TaskState.Failed(Samples.error(ErrorCategory.LoginRequired))
        photograph("error") {
            Home()
            Sheet(onClosed = {}) { sheet ->
                TaskDetails(Samples.failed.copy(state = state), nobody(), sheet)
            }
        }
    }

    @Test
    fun folders() {
        val settings = fakeSettings()
        val downloadSettings = sampleDownloadSettings(settings)
        photograph("folders", isDark = true) {
            FolderSettingsScreen(
                settings = settings,
                downloadSettings = downloadSettings,
                state = FoldersState(listOf(samplePhone())),
                isStorageClosed = false,
                actions = nobody<FolderActions>(),
            )
        }
    }

    @Test
    fun format() =
        photograph("format") {
            FormatScreen(
                info = FormatSamples.video,
                kind = DownloadKind.Video,
                settings = fakeSettings(),
                onDownload = {},
                onBack = {},
                willFit = true,
            )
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

    @Test fun home() = photograph("home") { Home() }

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
    fun links() =
        sheet(
            name = "links",
            links =
                listOf(LINK, "https://example.org/watch?v=42", "https://example.net/harbour-cam"),
            isDark = true,
        )

    @Test
    fun options() {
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
    fun playlist() =
        photograph("playlist") {
            PlaylistScreen(
                playlist = PlaylistSamples.playlist(8),
                chosen = setOf(1, 3, 4, 7),
                onChoose = {},
                onDownload = {},
                onBack = {},
            )
        }

    /** The seal of the icon and three pages of the app, all of them looking out of the water. */
    @Test
    @Config(qualifiers = "w640dp-h320dp-land-xxhdpi")
    fun title() {
        // Nothing but the page of the README behind the round corners.
        compose.runOnUiThread {
            compose.activity.window.setBackgroundDrawable(TRANSPARENT.toDrawable())
        }
        show { SelkieTheme(selkieColors(isDark = false)) { Title() } }
        takePicture(pathOf("title"), scale = 1.0, isDrawnAnew = false)
    }

    @Composable
    private fun Title() =
        Box(
            Modifier.fillMaxSize()
                .clip(RoundedCornerShape(24.dp))
                .background(colorResource(R.color.ic_launcher_background)),
        ) {
            Phone("home", x = 235.dp, y = 75.dp)
            Phone("video", x = 368.dp, y = 14.dp)
            Phone("history", x = 501.dp, y = 105.dp)
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier =
                    Modifier.offset(x = (-35).dp, y = SURFACE - SEAL * 66 / 108).requiredSize(SEAL),
            )
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier =
                    Modifier.align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .requiredHeight(320.dp - SURFACE)
                        .background(Water)
                        .padding(horizontal = 38.dp),
            ) {
                Text(
                    text = "Selkie",
                    color = Color(0xFFEEF1EF),
                    style = MaterialTheme.typography.displayMediumEmphasized,
                )
            }
        }

    /** @param page the name of a picture that has been taken before */
    @Composable
    private fun Phone(page: String, x: Dp, y: Dp) {
        val picture = BitmapFactory.decodeFile(pathOf(page)).asImageBitmap()
        val edge = 4.dp
        val corner = 18.dp
        val width = 118.dp - edge * 2
        Box(
            Modifier.offset(x, y).clip(RoundedCornerShape(corner)).background(Water).padding(edge),
        ) {
            Image(
                bitmap = picture,
                contentDescription = null,
                modifier =
                    Modifier.requiredSize(width, width * picture.height / picture.width)
                        .clip(RoundedCornerShape(corner - edge)),
            )
        }
    }

    companion object {
        private const val LINK = "https://www.example.com/p/8nqXHkfQ2zU"

        /** The water in the icon. */
        private val Water = Color(0xFF23363F)
        /** Where it begins in the title picture. */
        private val SURFACE = 260.dp
        /** The size of the whole icon around the seal. */
        private val SEAL = 313.dp

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Language> = Language.entries
    }
}
