package app.brokoli5191.selkie.ui.playlist

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Screen

/** All videos of a playlist, to choose some of them. */
@Composable
fun PlaylistScreen(
    playlist: PlaylistResult,
    onDownload: (positions: List<Int>) -> Unit,
    onBack: () -> Unit,
) {
    Screen(
        title = playlist.title.orEmpty(),
        onBack = onBack,
        mainAction = {
            MainButton(stringResource(R.string.download), onClick = { onDownload(listOf(1)) })
        },
    ) {}
}
