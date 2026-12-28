package app.brokoli5191.selkie.ui.playlist

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Test

class PlaylistScreenshots(look: Look) : ScreenshotTest(look) {
    private fun page(
        name: String,
        playlist: PlaylistResult,
        saved: Set<Int> = emptySet(),
        images: Int = 0,
        act: () -> Unit = {},
    ) {
        show {
            SelkieTheme(selkieColors(look.isDark)) {
                var chosen by remember { mutableStateOf<Set<Int>?>(null) }
                PlaylistScreen(
                    playlist = playlist,
                    chosen = chosen,
                    onChoose = { change -> chosen = change(chosen) },
                    onDownload = {},
                    onBack = {},
                    saved = saved,
                    images = images,
                )
            }
        }
        act()
        photograph("playlist/$name")
    }

    /** The main action can lie on top of a row, so this is no tap with a finger. */
    private fun press(text: String) {
        compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    /** @param key of a row */
    private fun scrollTo(key: Any) {
        compose.onNode(hasScrollToKeyAction()).performScrollToKey(key)
    }

    private fun toggle(position: Int, title: String) {
        scrollTo(position)
        press(title)
    }

    private fun enter(label: String, text: String) =
        compose.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(text)

    @Test fun all() = page("all", PlaylistSamples.playlist(8))

    @Test
    fun some() =
        page("some", PlaylistSamples.playlist(8)) {
            toggle(1, "How sea caves are made")
            toggle(3, "Otters holding hands")
            compose.onNode(hasScrollToKeyAction()).performScrollToIndex(0)
        }

    @Test fun losses() = page("losses", PlaylistSamples.withLosses)

    @Test
    fun saved() = page("saved", PlaylistSamples.withLosses, saved = setOf(1, 3)) { scrollTo("new") }

    @Test fun images() = page("images", PlaylistSamples.post, images = 2) { scrollTo("images") }

    @Test fun nothingChosen() = page("nothingChosen", PlaylistSamples.playlist(248))

    @Test
    fun search() =
        page("search", PlaylistSamples.playlist(24)) {
            enter("Search in this playlist", "otter")
            press("Select all results")
        }

    @Test
    fun range() =
        page("range", PlaylistSamples.playlist(24)) {
            scrollTo("range")
            press("Select a range")
            enter("From", "5")
            enter("To", "20")
        }

    @Test
    fun wrongRange() =
        page("wrongRange", PlaylistSamples.playlist(24)) {
            toggle(1, "How sea caves are made")
            scrollTo("range")
            press("Select a range")
            enter("From", "5")
            enter("To", "48")
        }
}
