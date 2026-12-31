package app.brokoli5191.selkie.ui.history

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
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

    @Test
    fun remove() =
        photograph("history/remove") {
            val entries = HistorySamples.entries.take(3)
            RemoveEntries(
                entries = entries,
                files = entries.filter { it.id != 11 }.flatMap { it.files },
                onConfirm = {},
                onDismiss = {},
            )
        }

    @Test
    fun undo() =
        photograph("history/undo") {
            val snackbars = remember { SnackbarHostState() }
            HistoryScreen(
                state = HistorySamples.state(HistorySamples.entries.drop(2)),
                search = null,
                actions = nobody<HistoryActions>(),
                snackbars = snackbars,
            )
            val message = pluralStringResource(R.plurals.history_removed, 2, 2)
            val undo = stringResource(R.string.undo)
            LaunchedEffect(snackbars) {
                snackbars.showSnackbar(message, undo, duration = SnackbarDuration.Indefinite)
            }
        }
}
