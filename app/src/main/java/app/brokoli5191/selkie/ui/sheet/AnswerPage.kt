package app.brokoli5191.selkie.ui.sheet

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.service.updateText
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.ScreenFrame
import app.brokoli5191.selkie.ui.component.experimental.Loading
import app.brokoli5191.selkie.ui.details.ErrorNotice

/**
 * A page that needs an [answer] before there is anything to show.
 *
 * @param content the page itself, with its own title and way back
 */
@Composable
internal fun AnswerPage(
    @StringRes title: Int,
    answer: Answer,
    onFix: (Remedy) -> Unit,
    onBack: () -> Unit,
    content: @Composable (Answer) -> Unit,
) {
    when (answer) {
        Answer.None,
        Answer.Loading,
        is Answer.Updating ->
            ScreenFrame(stringResource(title), onBack = onBack) { padding ->
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Loading()
                    if (answer is Answer.Updating) {
                        Text(
                            text = stringResource(updateText(answer.error, answer.isWaiting)),
                            modifier = Modifier.padding(top = 16.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

        is Answer.Failed ->
            Screen(stringResource(title), onBack = onBack) {
                item {
                    ErrorNotice(
                        error = answer.error,
                        details = answer.details,
                        isNewest = answer.isNewest,
                        onFix = onFix,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }
            }

        is Answer.Media,
        is Answer.Playlist,
        is Answer.Images -> content(answer)
    }
}
