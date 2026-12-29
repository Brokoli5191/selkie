package app.brokoli5191.selkie.ui.sheet

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.service.updateText
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.ScreenFrame
import app.brokoli5191.selkie.ui.component.Succession
import app.brokoli5191.selkie.ui.component.Unfolding
import app.brokoli5191.selkie.ui.component.experimental.Loading
import app.brokoli5191.selkie.ui.details.ErrorNotice
import app.brokoli5191.selkie.ui.theme.balanced
import app.brokoli5191.selkie.ui.theme.curves

/**
 * A page that needs an [answer] before there is anything to show.
 *
 * @param isSettingUp whether the answer takes longer because the programs are being unpacked
 * @param content the page itself, with its own title and way back
 */
@Composable
internal fun AnswerPage(
    @StringRes title: Int,
    answer: Answer,
    onFix: (Remedy) -> Unit,
    onBack: () -> Unit,
    isSettingUp: Boolean = false,
    content: @Composable (Answer) -> Unit,
) {
    val motion = curves
    AnimatedContent(
        targetState = answer,
        transitionSpec = {
            fadeIn(motion.defaultEffectsSpec())
                .togetherWith(fadeOut(motion.fastEffectsSpec()))
                .using(null)
        },
        contentKey = { if (it.isOnItsWay) Answer.None::class else it::class },
    ) { shown ->
        when (shown) {
            Answer.None,
            Answer.Loading,
            is Answer.Updating ->
                ScreenFrame(stringResource(title), onBack = onBack) { padding ->
                    Waiting(
                        work = shown.work(isSettingUp),
                        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    )
                }

            is Answer.Failed ->
                Screen(stringResource(title), onBack = onBack) {
                    item {
                        ErrorNotice(
                            error = shown.error,
                            details = shown.details,
                            isNewest = shown.isNewest,
                            onFix = onFix,
                            modifier = Modifier.padding(bottom = 16.dp),
                        )
                    }
                }

            is Answer.Media,
            is Answer.Playlist,
            is Answer.Images -> content(shown)
        }
    }
}

/**
 * What is being done if an answer takes longer than usual, or null.
 *
 * @param isSettingUp whether the programs are being unpacked
 */
@StringRes
internal fun Answer.work(isSettingUp: Boolean): Int? =
    when {
        isSettingUp -> R.string.welcome_setting_up
        this is Answer.Updating -> updateText(error, isWaiting)
        else -> null
    }

/** @param work what is being done if it takes longer than usual */
@Composable
private fun Waiting(@StringRes work: Int?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Loading()
        Unfolding(work) { shown ->
            Succession(shown, Modifier.padding(top = 16.dp), Alignment.TopCenter) {
                Text(
                    text = stringResource(it),
                    textAlign = TextAlign.Center,
                    style = LocalTextStyle.current.balanced(),
                )
            }
        }
    }
}
