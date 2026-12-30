package app.brokoli5191.selkie.ui

import android.graphics.BitmapFactory
import android.graphics.Color.TRANSPARENT
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toDrawable
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Format
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.SeedColor
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.details.TaskDetails
import app.brokoli5191.selkie.ui.format.FormatSamples
import app.brokoli5191.selkie.ui.format.FormatScreen
import app.brokoli5191.selkie.ui.home.HomeActions
import app.brokoli5191.selkie.ui.home.HomeScreen
import app.brokoli5191.selkie.ui.home.HomeState
import app.brokoli5191.selkie.ui.home.homeSections
import app.brokoli5191.selkie.ui.playlist.PlaylistSamples
import app.brokoli5191.selkie.ui.playlist.PlaylistScreen
import app.brokoli5191.selkie.ui.settings.AppearanceScreen
import app.brokoli5191.selkie.ui.sheet.Answer
import app.brokoli5191.selkie.ui.sheet.SheetActions
import app.brokoli5191.selkie.ui.sheet.SheetState
import app.brokoli5191.selkie.ui.sheet.SheetSteps
import app.brokoli5191.selkie.ui.theme.SelkieShapes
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
 * The pages in README.md and README.de.md. They are compared like all the other pictures, so the
 * READMEs always show what Selkie looks like now.
 *
 * The tiles consist of the other pictures, so their name has to be the last one in the alphabet.
 * The header and the buttons come from `scripts/draw-readme.py`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ReadmeScreenshots(private val language: Language) : PictureTest() {
    enum class Language(val folder: String, val qualifiers: String) {
        English("en", "+en-rUS"),
        German("de", "+de-rAT"),
    }

    /** @param page the name of the picture that it shows */
    enum class Tile(
        val page: String,
        @param:DrawableRes val icon: Int,
        val seed: SeedColor,
        val isDark: Boolean,
        english: String,
        german: String,
    ) {
        Background(
            page = "home",
            icon = R.drawable.ic_download,
            seed = SeedColor.Water,
            isDark = false,
            english = "Runs in the\nbackground",
            german = "Läuft im\nHintergrund",
        ),
        Pictures(
            page = "images",
            icon = R.drawable.ic_image,
            seed = SeedColor.Raspberry,
            isDark = false,
            english = "Pictures\nfrom posts",
            german = "Bilder aus\nBeiträgen",
        ),
        Playlists(
            page = "playlist",
            icon = R.drawable.ic_playlist_play,
            seed = SeedColor.Spruce,
            isDark = false,
            english = "Whole\nplaylists",
            german = "Ganze\nPlaylists",
        ),
        Format(
            page = "format",
            icon = R.drawable.ic_tune,
            seed = SeedColor.Lilac,
            isDark = true,
            english = "The format\nyou want",
            german = "Das Format\ndeiner Wahl",
        ),
        Errors(
            page = "error",
            icon = R.drawable.ic_error,
            seed = SeedColor.Brick,
            isDark = false,
            english = "Errors in\nplain words",
            german = "Fehler im\nKlartext",
        ),
        Colors(
            page = "appearance",
            icon = R.drawable.ic_palette,
            seed = SeedColor.Amber,
            isDark = true,
            english = "Your own\ncolors",
            german = "Deine\nFarben",
        );

        val texts = mapOf(Language.English to english, Language.German to german)
    }

    private val progress = Progress(fraction = 0.64f, bytesPerSecond = 3_400_000, secondsLeft = 95)

    @get:Rule(order = -2) val phoneLanguage = PhoneLanguage(language.qualifiers)

    private fun pathOf(name: String) = "../docs/screenshots/${language.folder}/$name.png"

    private fun photograph(tile: Tile, content: @Composable () -> Unit) {
        show { SelkieTheme(selkieColors(tile.isDark, tile.seed), content = content) }
        takePicture(pathOf(tile.page))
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

    @Test
    fun appearance() {
        val settings =
            fakeSettings().apply {
                this[Appearance.Theme] = if (Tile.Colors.isDark) ThemeMode.Dark else ThemeMode.Light
                this[Appearance.DynamicColor] = false
                this[Appearance.Seed] = Tile.Colors.seed
            }
        show {
            SelkieTheme(settings) {
                AppearanceScreen(settings = settings, onBack = {}, onLanguage = {})
            }
        }
        takePicture(pathOf(Tile.Colors.page))
    }

    @Test
    fun error() {
        val state = TaskState.Failed(Samples.error(ErrorCategory.LoginRequired))
        photograph(Tile.Errors) {
            Home()
            Sheet(onClosed = {}) { sheet ->
                TaskDetails(Samples.failed.copy(state = state), nobody(), sheet)
            }
        }
    }

    @Test
    fun format() =
        photograph(Tile.Format) {
            FormatScreen(
                info = FormatSamples.video,
                kind = DownloadKind.Video,
                settings = fakeSettings(),
                onDownload = {},
                onBack = {},
                willFit = true,
            )
        }

    @Test fun home() = photograph(Tile.Background) { Home() }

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
        photograph(Tile.Pictures) {
            Home()
            Sheet(onClosed = {}) {
                SheetSteps(
                    state =
                        SheetState(
                            step = SheetState.Step.Options,
                            links = listOf(LINK),
                            answer = Answer.Images.of(post, DownloadKind.Video),
                        ),
                    settings = fakeSettings(),
                    templates = emptyList(),
                    willFit = true,
                    isStorageClosed = false,
                    actions = nobody<SheetActions>(),
                )
            }
        }
    }

    @Test
    fun playlist() =
        photograph(Tile.Playlists) {
            PlaylistScreen(
                playlist = PlaylistSamples.playlist(8),
                chosen = setOf(1, 3, 4, 7),
                onChoose = {},
                onDownload = {},
                onBack = {},
            )
        }

    /** What Selkie does, with the page for it. Every tile has a color of the app. */
    @Test
    @Config(qualifiers = "w640dp-h660dp-port-xxhdpi")
    fun tiles() {
        // Nothing but the page of the README between the tiles.
        compose.runOnUiThread {
            compose.activity.window.setBackgroundDrawable(TRANSPARENT.toDrawable())
        }
        show {
            Column(verticalArrangement = Arrangement.spacedBy(TILE_GAP)) {
                for (row in Tile.entries.chunked(2)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
                        modifier = Modifier.weight(1f),
                    ) {
                        for (tile in row) TileCard(tile, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
        takePicture(pathOf("tiles"), scale = 1.0, isDrawnAnew = false)
    }

    @Composable
    private fun TileCard(tile: Tile, modifier: Modifier) =
        SelkieTheme(selkieColors(tile.isDark, tile.seed)) {
            val colors = MaterialTheme.colorScheme
            Box(modifier.background(colors.primaryFixedDim, SelkieShapes.Card).clipToBounds()) {
                Column(Modifier.fillMaxHeight().padding(22.dp).width(136.dp)) {
                    Icon(
                        painter = painterResource(tile.icon),
                        contentDescription = null,
                        modifier =
                            Modifier.background(colors.onPrimaryFixed, SelkieShapes.Pill)
                                .padding(10.dp),
                        tint = colors.primaryFixedDim,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = tile.texts.getValue(language),
                        color = colors.onPrimaryFixed,
                        style =
                            MaterialTheme.typography.headlineSmallEmphasized.copy(
                                lineHeight = 28.sp,
                            ),
                    )
                }
                Phone(tile.page, colors.onPrimaryFixed, Modifier.offset(160.dp, 22.dp))
            }
        }

    /** @param page the name of a picture that has been taken before */
    @Composable
    private fun Phone(page: String, color: Color, modifier: Modifier) {
        val picture = BitmapFactory.decodeFile(pathOf(page)).asImageBitmap()
        val edge = 4.dp
        val corner = 18.dp
        val width = 126.dp - edge * 2
        Box(
            modifier
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .background(color, RoundedCornerShape(corner))
                .padding(edge),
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

        private val TILE_GAP = 12.dp

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Language> = Language.entries
    }
}
