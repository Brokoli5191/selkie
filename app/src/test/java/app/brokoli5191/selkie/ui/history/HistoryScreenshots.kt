package app.brokoli5191.selkie.ui.history

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.nobody
import org.junit.Test

class HistoryScreenshots(look: Look) : ScreenshotTest(look) {
    private fun history(name: String, state: HistoryState, search: String? = null) =
        photograph("history/$name") {
            HistoryScreen(
                state = state,
                search = search?.let { TextFieldState(it) },
                actions = nobody<HistoryActions>(),
                snackbars = SnackbarHostState(),
            )
        }

    private fun search(name: String, words: String) =
        history(name, HistorySamples.state(filter = HistoryFilter(words)), search = words)

    @Test fun list() = history("list", HistorySamples.state(withoutFiles = setOf(11)))

    @Test fun search() = search("search", "train")

    @Test fun nothing() = search("nothing", "trumpet")

    @Test fun empty() = history("empty", HistorySamples.state(entries = emptyList()))

    @Test fun selection() = history("selection", HistorySamples.state(chosen = setOf(12, 10, 9)))
}
