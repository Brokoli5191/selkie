package app.brokoli5191.selkie.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.history.HistoryActions
import app.brokoli5191.selkie.ui.history.HistorySamples
import app.brokoli5191.selkie.ui.history.HistoryScreen
import app.brokoli5191.selkie.ui.home.HomeActions
import app.brokoli5191.selkie.ui.home.HomeScreen
import app.brokoli5191.selkie.ui.home.HomeState
import app.brokoli5191.selkie.ui.home.homeSections
import app.brokoli5191.selkie.ui.log.LogScreen
import app.brokoli5191.selkie.ui.log.LogText
import app.brokoli5191.selkie.ui.settings.NetworkSettingsScreen
import app.brokoli5191.selkie.ui.sheet.Answer
import app.brokoli5191.selkie.ui.sheet.SheetActions
import app.brokoli5191.selkie.ui.sheet.SheetState
import app.brokoli5191.selkie.ui.sheet.SheetSteps
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import app.brokoli5191.selkie.ui.update.outdated
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * What changes in a language that one reads from right to left. Selkie does not speak one
 * completely yet, so the texts are the English ones, which the Android build tools turn around for
 * tests.
 */
@RunWith(RobolectricTestRunner::class)
class MirroredScreenshots : PictureTest() {
    @get:Rule(order = -2) val language = PhoneLanguage("+ar-rXB")

    private val progress = Progress(fraction = 0.64f, bytesPerSecond = 3_400_000, secondsLeft = 95)

    private fun photograph(name: String, content: @Composable () -> Unit) {
        show { SelkieTheme(selkieColors(isDark = false), content = content) }
        takePicture("src/test/screenshots/mirrored/$name.png")
    }

    @Test
    fun home() =
        photograph("home") {
            HomeScreen(
                state =
                    HomeState(
                        homeSections(listOf(Samples.running, Samples.failed), Samples.done),
                    ),
                progressOf = { progress },
                app = outdated(),
                canInstall = true,
                actions = nobody<HomeActions>(),
                snackbars = SnackbarHostState(),
            )
        }

    @Test
    fun sheet() =
        photograph("sheet") {
            Sheet(onClosed = {}) {
                SheetSteps(
                    state =
                        SheetState(
                            step = SheetState.Step.Options,
                            links = listOf("https://example.com/1"),
                            answer =
                                Answer.Media(
                                    VideoInfo(
                                        id = "1",
                                        title = "How sea caves are made, and why some of them sing",
                                        uploader = "Coast and Tide",
                                        thumbnail = "wide How sea caves are made",
                                        duration = 754.0,
                                    ),
                                    DownloadPreferences(),
                                ),
                        ),
                    settings = fakeSettings(),
                    templates = emptyList(),
                    willFit = true,
                    isStorageClosed = false,
                    actions = nobody<SheetActions>(),
                )
            }
        }

    @Test
    fun selection() =
        photograph("selection") {
            HistoryScreen(
                state = HistorySamples.state(chosen = setOf(12, 10, 9)),
                search = null,
                actions = nobody<HistoryActions>(),
                snackbars = SnackbarHostState(),
            )
        }

    @Test
    fun settings() {
        val settings = fakeSettings()
        settings[Connection.MobileData] = true
        settings[Connection.Proxy] = "socks5://192.168.1.5:1080"
        settings[Connection.UseProxy] = true
        photograph("settings") {
            NetworkSettingsScreen(settings, onBack = {}, onCookies = {}, onProxyChosen = {})
        }
    }

    @Test
    fun log() =
        photograph("log") {
            val lines =
                listOf(
                    "[Example] Extracting URL: https://example.com/watch?v=sea-caves",
                    "WARNING: [Example] sea-caves: Some formats are missing",
                    "[download] Destination: How sea caves are made [sea-caves].f248.webm",
                )
            LogScreen(
                task = Samples.running,
                progress = { progress },
                text = LogText(lines),
                actions = nobody(),
                snackbars = SnackbarHostState(),
            )
        }
}
