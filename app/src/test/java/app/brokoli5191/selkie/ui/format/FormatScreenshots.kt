package app.brokoli5191.selkie.ui.format

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.Shortage
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Test

class FormatScreenshots(look: Look) : ScreenshotTest(look) {
    private val settings = fakeSettings()

    private fun page(
        name: String,
        info: VideoInfo,
        kind: DownloadKind = DownloadKind.Video,
        willFit: Boolean = true,
        shortage: Shortage? = null,
        act: () -> Unit = {},
    ) {
        show {
            SelkieTheme(selkieColors(look.isDark)) {
                FormatScreen(
                    info = info,
                    kind = kind,
                    settings = settings,
                    onDownload = {},
                    onBack = {},
                    willFit = willFit,
                    shortageOf = { shortage },
                )
            }
        }
        act()
        photograph("format/$name")
    }

    /** @param key of a row or a heading */
    private fun scrollTo(key: Any) {
        compose.onNode(hasScrollToKeyAction()).performScrollToKey(key)
    }

    /** The main action can lie on top of a row, so this is no tap with a finger. */
    private fun press(text: String) {
        compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun enter(label: String, text: String) =
        compose.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(text)

    @Test fun video() = page("video", FormatSamples.video)

    @Test
    fun videos() =
        page("videos", FormatSamples.video) { scrollTo(R.string.format_video_without_sound) }

    @Test
    fun fullPhone() =
        page(
            name = "fullPhone",
            info = FormatSamples.video,
            shortage = Shortage(needed = 380_000_000, free = 210_000_000),
        ) {
            scrollTo("format 399")
            // Until then, it is only suggested.
            press("AV1, mp4, 172\u00A0MB")
        }

    @Test
    fun combination() =
        page("combination", FormatSamples.dubbed) {
            scrollTo("format 140-0")
            press("German, 130\u00A0kbps")
            scrollTo("format 399")
        }

    @Test
    fun silent() =
        page("silent", FormatSamples.dubbed) {
            scrollTo("format 140-2")
            // It is only suggested before the first tap.
            repeat(2) { press("English, original, 130\u00A0kbps") }
            scrollTo("format 399")
        }

    @Test fun song() = page("song", FormatSamples.song, DownloadKind.Audio)

    @Test fun file() = page("file", FormatSamples.file)

    @Test
    fun unknown() {
        settings[Formats.MaxResolution] = Resolution.P720
        page("unknown", FormatSamples.video, willFit = false)
    }

    @Test
    fun extras() {
        settings[Subtitles.IsOn] = true
        page("extras", FormatSamples.video) {
            scrollTo("languages")
            press("German")
            scrollTo("part")
            press("Download only a part")
            press("Start")
            enter("Start", "130")
            enter("End", "845")
            press("Done")
            scrollTo(R.string.format_subtitles)
        }
    }

    @Test
    fun times() =
        page("times", FormatSamples.video) {
            scrollTo("part")
            press("Download only a part")
            scrollTo("clip")
            press("End")
            enter("Start", "845")
            enter("End", "130")
        }

    @Test
    fun languages() =
        page("languages", FormatSamples.subtitled) {
            scrollTo("all languages")
            press("More languages")
        }
}
