package app.brokoli5191.selkie.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.FormatChoice
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Screen

/**
 * All formats of a video, to pick some by hand.
 *
 * @param kind what was chosen on the sheet before
 */
@Composable
fun FormatScreen(
    info: VideoInfo,
    kind: DownloadKind,
    settings: Settings,
    onDownload: (FormatChoice) -> Unit,
    onBack: () -> Unit,
) {
    Screen(
        title = stringResource(R.string.format_selection),
        onBack = onBack,
        mainAction = {
            MainButton(
                text = stringResource(R.string.download),
                onClick = { onDownload(FormatChoice(info.suggestedFormats)) },
            )
        },
    ) {}
}
