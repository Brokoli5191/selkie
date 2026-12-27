package app.brokoli5191.selkie.ui.sheet

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.service.message
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.NoticeKind
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.ScreenFrame
import app.brokoli5191.selkie.ui.component.experimental.Loading

/**
 * A page that needs an [answer] before there is anything to show.
 *
 * @param content the page itself, with its own title and way back
 */
@Composable
internal fun AnswerPage(
    @StringRes title: Int,
    answer: Answer,
    onAskAgain: () -> Unit,
    onBack: () -> Unit,
    content: @Composable (Answer) -> Unit,
) {
    when (answer) {
        Answer.None,
        Answer.Loading ->
            ScreenFrame(stringResource(title), onBack = onBack) { padding ->
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Loading()
                }
            }

        is Answer.Failed ->
            Screen(stringResource(title), onBack = onBack) {
                item {
                    Notice(
                        text = stringResource(answer.error.step.message),
                        icon = R.drawable.ic_error,
                        modifier = Modifier.padding(bottom = 16.dp),
                        kind = NoticeKind.Problem,
                        action = stringResource(R.string.try_again),
                        onAction = onAskAgain,
                    )
                }
            }

        is Answer.Media,
        is Answer.Playlist -> content(answer)
    }
}
