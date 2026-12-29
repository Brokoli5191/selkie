package app.brokoli5191.selkie.ui.format

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.VideoClip
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.text.lengthText
import app.brokoli5191.selkie.ui.theme.counting

/**
 * Asks for the exact times of a clip.
 *
 * @param length of the whole video in seconds
 * @param startsAtEnd whether somebody wants to change the end of it first
 */
@Composable
internal fun ClipDialog(
    clip: VideoClip,
    length: Int,
    startsAtEnd: Boolean,
    onConfirm: (VideoClip) -> Unit,
    onDismiss: () -> Unit,
) {
    val start = rememberTextFieldState(timeInput(clip.start))
    val end = rememberTextFieldState(timeInput(clip.end))
    val startFocus = remember { FocusRequester() }
    val endFocus = remember { FocusRequester() }
    val entered = VideoClip(secondsOf(start.text), secondsOf(end.text))
    val problem = entered.problemIn(length)
    fun confirm() {
        onDismiss()
        onConfirm(entered)
    }
    CardDialog(
        title = stringResource(R.string.format_start_and_end),
        onDismiss = onDismiss,
        confirm =
            PairedAction(
                text = stringResource(R.string.done),
                onClick = ::confirm,
                isEnabled = problem == null,
            ),
    ) {
        val tooLate = stringResource(R.string.format_video_ends_at, lengthText(length))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            TimeInput(
                state = start,
                label = stringResource(R.string.clip_start),
                focus = startFocus,
                problem = tooLate.takeIf { problem == ClipProblem.StartsAfterVideo },
                action = ImeAction.Next,
                onAction = { endFocus.takeOver(end) },
            )
            TimeInput(
                state = end,
                label = stringResource(R.string.clip_end),
                focus = endFocus,
                problem =
                    when (problem) {
                        ClipProblem.EndsAfterVideo -> tooLate
                        ClipProblem.EndsBeforeStart ->
                            stringResource(R.string.format_end_before_start)
                        else -> null
                    },
                action = ImeAction.Done,
                onAction = { if (problem == null) confirm() },
                modifier = Modifier.padding(top = 8.dp),
                hint = stringResource(R.string.format_cut_is_rough),
            )
        }
    }
    LaunchedEffect(startsAtEnd) {
        if (startsAtEnd) endFocus.takeOver(end) else startFocus.takeOver(start)
    }
}

@Composable
private fun TimeInput(
    state: TextFieldState,
    label: String,
    focus: FocusRequester,
    problem: String?,
    action: ImeAction,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    TextInput(
        state = state,
        modifier = modifier.focusRequester(focus),
        label = label,
        hint = hint,
        problem = problem,
        textStyle = MaterialTheme.typography.titleLarge.counting(),
        inputTransformation = TimeFormat,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = action),
        onKeyboardAction = { onAction() },
    )
}

/** Whoever types something new does not have to delete the old text first. */
private fun FocusRequester.takeOver(field: TextFieldState) {
    field.edit { selectAll() }
    requestFocus()
}

private object TimeFormat : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        // Somebody has only moved the cursor.
        if (changes.changeCount == 0) return
        val time = timeInput(asCharSequence())
        replace(0, length, time)
        placeCursorAtEnd()
    }
}
