package app.brokoli5191.selkie.ui.playlist

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.DialogCheck
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.theme.counting

/**
 * Chooses everything from one number to another.
 *
 * @param chosen the positions that are chosen so far
 */
@Composable
internal fun RangeDialog(
    videos: PlaylistVideos,
    chosen: Set<Int>,
    onConfirm: (positions: Set<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    val start = rememberTextFieldState((chosen.minOrNull() ?: 1).toString())
    val end = rememberTextFieldState((chosen.maxOrNull() ?: videos.lastPosition).toString())
    val startFocus = remember { FocusRequester() }
    val endFocus = remember { FocusRequester() }
    var keepsOthers by rememberSaveable { mutableStateOf(false) }

    val from = start.number
    val to = end.number
    val problem = videos.problemWith(from, to)
    val range =
        if (from == null || to == null || problem != null) emptySet()
        else videos.positionsBetween(from, to)
    fun confirm() {
        onDismiss()
        onConfirm(if (keepsOthers) chosen + range else range)
    }
    CardDialog(
        title = stringResource(R.string.playlist_range),
        onDismiss = onDismiss,
        confirm =
            PairedAction(
                text =
                    if (range.isEmpty()) stringResource(R.string.playlist_select_videos)
                    else pluralStringResource(R.plurals.playlist_select, range.size, range.size),
                onClick = ::confirm,
                isEnabled = range.isNotEmpty(),
            ),
    ) {
        val count = videos.all.size
        val last = videos.lastPosition
        // In a post, the number of videos says nothing about the last one.
        val ofPost = if (last > count) stringResource(R.string.playlist_last_number, last) else null
        val tooLarge = ofPost ?: pluralStringResource(R.plurals.playlist_only_has, count, count)
        Column(Modifier.verticalScroll(rememberScrollState())) {
            NumberInput(
                state = start,
                label = stringResource(R.string.playlist_range_from),
                focus = startFocus,
                problem =
                    when (problem) {
                        RangeProblem.StartsAtZero -> stringResource(R.string.playlist_first_is_one)
                        RangeProblem.StartsAfterLast -> tooLarge
                        else -> null
                    },
                action = ImeAction.Next,
                onAction = { endFocus.takeOver(end) },
            )
            NumberInput(
                state = end,
                label = stringResource(R.string.playlist_range_to),
                focus = endFocus,
                problem =
                    when (problem) {
                        RangeProblem.EndsAfterLast -> tooLarge
                        RangeProblem.EndsBeforeStart ->
                            stringResource(R.string.playlist_range_reversed)
                        RangeProblem.NothingThere -> stringResource(R.string.playlist_range_missing)
                        else -> null
                    },
                action = ImeAction.Done,
                onAction = { if (range.isNotEmpty()) confirm() },
                modifier = Modifier.padding(top = 8.dp),
                hint = ofPost ?: pluralStringResource(R.plurals.playlist_has, count, count),
            )
            // If everything is chosen, a range can only mean less.
            if (chosen.isNotEmpty() && chosen.size < videos.available.size) {
                DialogCheck(
                    text = stringResource(R.string.playlist_keep_others),
                    checked = keepsOthers,
                    onCheckedChange = { keepsOthers = it },
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
    LaunchedEffect(startFocus) { startFocus.takeOver(start) }
}

@Composable
private fun NumberInput(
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
        inputTransformation = OnlyDigits,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = action),
        onKeyboardAction = { onAction() },
    )
}

/** Null as long as nothing is written. */
private val TextFieldState.number: Int?
    get() = text.toString().toIntOrNull()

/** Whoever types something new does not have to delete the old text first. */
private fun FocusRequester.takeOver(field: TextFieldState) {
    field.edit { selectAll() }
    requestFocus()
}

private object OnlyDigits : InputTransformation {
    /** No playlist is so long that it needs more. */
    private const val MOST_DIGITS = 6

    override fun TextFieldBuffer.transformInput() {
        val text = asCharSequence().toString()
        val digits = text.filter(Char::isDigit).take(MOST_DIGITS)
        if (digits != text) replace(0, length, digits)
    }
}
