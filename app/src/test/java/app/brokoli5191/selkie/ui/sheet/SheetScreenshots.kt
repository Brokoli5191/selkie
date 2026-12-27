package app.brokoli5191.selkie.ui.sheet

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.Format
import app.brokoli5191.selkie.download.PlaylistEntry
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.press
import app.brokoli5191.selkie.ui.sheet.SheetState.Step
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Test

class SheetScreenshots(look: Look) : ScreenshotTest(look) {
    private val settings = fakeSettings()
    private val link = "https://www.example.com/watch?v=8nqXHkfQ2zU"
    private val picture =
        Format(
            formatId = "137",
            ext = "mp4",
            vcodec = "avc1",
            acodec = "none",
            width = 1920.0,
            height = 1080.0,
            fileSize = 184e6,
        )
    private val video =
        VideoInfo(
            id = "1",
            title = "How sea caves are made",
            uploader = "Coast and Tide",
            thumbnail = "https://example.com/wide",
            duration = 754.0,
            formats = listOf(picture),
            requestedFormats = listOf(picture),
        )
    private val song =
        VideoInfo(
            id = "2",
            title = "Lanterns",
            uploader = "Marta Holub",
            thumbnail = "https://example.com/cover",
            duration = 214.0,
            formats = listOf(Format("a", ext = "mp3", vcodec = "none", acodec = "mp3")),
        )

    private fun sheet(
        name: String,
        state: SheetState,
        press: String? = null,
        isOpen: Boolean = false,
    ) {
        show {
            SelkieTheme(selkieColors(look.isDark)) {
                Sheet(onClosed = {}) {
                    SheetSteps(
                        state = state,
                        settings = settings,
                        templates =
                            listOf(CommandTemplate(1, "Songs as FLAC", "-x --audio-format flac")),
                        willFit = true,
                        isStorageClosed = false,
                        actions = nobody<SheetActions>(),
                    )
                }
            }
        }
        if (isOpen) compose.onNodeWithContentDescription("More options").press()
        if (press != null) compose.onNodeWithText(press).press()
        photograph("sheet/$name")
    }

    private fun options(answer: Answer, kind: DownloadKind = DownloadKind.Video) =
        SheetState(Step.Options, listOf(link), kind, answer)

    @Test
    fun links() {
        settings[Memory.SavedLinks] = listOf("https://example.com/later", "https://example.org/a")
        sheet("links", SheetState(Step.Links))
    }

    @Test fun loading() = sheet("loading", options(Answer.Loading))

    @Test fun video() = sheet("video", options(Answer.Media(video, DownloadPreferences())))

    @Test
    fun more() = sheet("more", options(Answer.Media(video, DownloadPreferences())), isOpen = true)

    @Test
    fun song() =
        sheet("song", options(Answer.Media(song, DownloadPreferences()), DownloadKind.Audio))

    @Test
    fun several() =
        sheet(
            "several",
            SheetState(
                Step.Options,
                listOf(
                    link,
                    "https://example.org/a/very/long/address/that/does/not/fit",
                    "https://example.net/3",
                ),
            ),
        )

    @Test
    fun playlist() =
        sheet(
            "playlist",
            options(
                Answer.Playlist(
                    PlaylistResult(
                        title = "Dutch for sailors",
                        uploader = "Coast and Tide",
                        entries =
                            List(12) {
                                PlaylistEntry(
                                    title = "$it",
                                    type = "url",
                                    url = "https://example.com/$it",
                                )
                            },
                    ),
                ),
            ),
        )

    private fun failed(category: ErrorCategory) = options(Answer.Failed(Samples.error(category)))

    @Test fun failure() = sheet("failure", failed(ErrorCategory.LoginRequired))

    @Test fun unavailable() = sheet("unavailable", failed(ErrorCategory.Unavailable))

    @Test fun message() = sheet("message", failed(ErrorCategory.LoginRequired), press = "Details")

    @Test fun updating() = sheet("updating", options(Answer.Updating(isWaiting = true)))

    @Test
    fun command() {
        settings[Behavior.Commands] = true
        sheet("command", options(Answer.None, DownloadKind.Command))
    }

    @Test
    fun videoFormat() =
        sheet("videoFormat", options(Answer.Media(video, DownloadPreferences())), press = "Format")

    @Test
    fun audioFormat() =
        sheet(
            "audioFormat",
            options(Answer.Media(song, DownloadPreferences()), DownloadKind.Audio),
            press = "Format",
        )
}
