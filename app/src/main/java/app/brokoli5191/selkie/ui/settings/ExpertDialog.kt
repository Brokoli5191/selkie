package app.brokoli5191.selkie.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.InlineButton
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.TextInput

/**
 * Asks for something in the language of yt-dlp and leads to its documentation.
 *
 * @param problem why nobody can use what stands in the [field]
 * @param canSave can be false although there is no [problem], for example if nothing is written yet
 * @param more other help, right below the field
 */
@Composable
internal fun ExpertDialog(
    title: String,
    field: TextFieldState,
    hint: String?,
    problem: String?,
    onSave: () -> Unit,
    onOpenDocs: () -> Unit,
    onDismiss: () -> Unit,
    canSave: Boolean = problem == null,
    more: @Composable () -> Unit = {},
) {
    fun save() {
        onDismiss()
        onSave()
    }
    CardDialog(
        title = title,
        onDismiss = onDismiss,
        confirm =
            PairedAction(stringResource(R.string.save), onClick = ::save, isEnabled = canSave),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            TextInput(
                state = field,
                hint = hint,
                problem = problem,
                keyboardOptions =
                    KeyboardOptions(
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Done,
                    ),
                onKeyboardAction = { if (canSave) save() },
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2),
            )
            more()
            Box(Modifier.padding(top = 8.dp)) {
                InlineButton(stringResource(R.string.settings_yt_dlp_docs), onOpenDocs)
            }
        }
    }
}
