package app.brokoli5191.selkie.ui.sheet

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** One step on a sheet. Its button stays in view while everything above it scrolls. */
@Composable
internal fun SheetPage(
    button: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    SheetFrame(button, modifier) { place ->
        Column(place.verticalScroll(scroll), content = content)
    }
}

/** The same for something that scrolls on its own. */
@Composable
internal fun SheetFrame(
    button: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (place: Modifier) -> Unit,
) {
    Column(modifier.padding(horizontal = 16.dp)) {
        content(Modifier.weight(1f, fill = false))
        Box(Modifier.padding(vertical = 16.dp)) { button() }
    }
}

@Composable
internal fun SheetTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier =
            modifier.padding(start = 8.dp, end = 8.dp, bottom = 16.dp).semantics { heading() },
        style = MaterialTheme.typography.headlineSmallEmphasized,
    )
}
