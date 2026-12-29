package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.inset

/**
 * A place to write a password. Whoever holds the [state] must not save it anywhere.
 *
 * @param isNew whether somebody makes up the password here, so that a password manager offers one
 * @param isVisible whether everybody can read it
 * @param onVisibleChange gives the field an eye to change that
 * @param problem what is wrong with the password
 */
@Composable
fun PasswordInput(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    isNew: Boolean = false,
    isVisible: Boolean = false,
    onVisibleChange: ((Boolean) -> Unit)? = null,
    problem: String? = null,
    enabled: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    onKeyboardAction: KeyboardActionHandler? = null,
) {
    val type = if (isNew) ContentType.NewPassword else ContentType.Password
    val interactions = remember { MutableInteractionSource() }
    SecureTextField(
        state = state,
        modifier =
            modifier.fillMaxWidth().shaking(problem != null).semantics { contentType = type },
        enabled = enabled,
        label = { FieldLabel(label, interactions, enabled, problem != null) },
        trailingIcon =
            onVisibleChange?.let { onChange -> { Eye(isVisible) { onChange(!isVisible) } } },
        supportingText = problem?.let { { Text(it) } },
        isError = problem != null,
        textObfuscationMode =
            if (isVisible) TextObfuscationMode.Visible else TextObfuscationMode.System,
        keyboardOptions =
            KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password,
                imeAction = imeAction,
            ),
        onKeyboardAction = onKeyboardAction,
        shape = SelkieShapes.Field,
        colors = fieldColors(MaterialTheme.colorScheme.inset),
        interactionSource = interactions,
    )
}

@Composable
private fun Eye(isOpen: Boolean, onClick: () -> Unit) {
    IconAction(
        icon = if (isOpen) R.drawable.ic_visibility_off else R.drawable.ic_visibility,
        label = stringResource(if (isOpen) R.string.password_hide else R.string.password_show),
        onClick = onClick,
    )
}
