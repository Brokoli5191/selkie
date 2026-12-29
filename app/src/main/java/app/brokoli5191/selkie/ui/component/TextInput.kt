package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.fadingColor
import app.brokoli5191.selkie.ui.theme.inset
import app.brokoli5191.selkie.ui.theme.problem

/**
 * A place to write.
 *
 * @param label what belongs here, it stays in view while somebody writes
 * @param placeholder an example, only in view as long as nothing is written
 * @param hint more about it, below the field
 * @param problem what is wrong with the text, it takes the place of [hint]
 * @param container something other than the usual color, if the field does not lie on a card
 */
@Composable
fun TextInput(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    hint: String? = null,
    problem: String? = null,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    trailing: (@Composable () -> Unit)? = null,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    container: Color = MaterialTheme.colorScheme.inset,
    inputTransformation: InputTransformation? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.SingleLine,
) {
    val interactions = remember { MutableInteractionSource() }
    TextField(
        state = state,
        modifier = modifier.fillMaxWidth().shaking(problem != null),
        enabled = enabled,
        textStyle = textStyle,
        label = label?.let { { FieldLabel(it, interactions, enabled, problem != null) } },
        placeholder = placeholder?.let { { Text(it) } },
        leadingIcon = icon?.let { { Icon(painterResource(it), contentDescription = null) } },
        trailingIcon = trailing,
        supportingText = (problem ?: hint)?.let { { Text(it) } },
        isError = problem != null,
        inputTransformation = inputTransformation,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        lineLimits = lineLimits,
        shape = SelkieShapes.Field,
        colors = fieldColors(container),
        interactionSource = interactions,
    )
}

/**
 * It has the colors that Material would give it. But Material lets them fade by itself, and while
 * the theme turns dark, the label would stay behind.
 */
@Composable
internal fun FieldLabel(
    text: String,
    interactions: InteractionSource,
    isEnabled: Boolean,
    isWrong: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val isFocused by interactions.collectIsFocusedAsState()
    val usual = fadingColor(isFocused, on = colors.primary, off = colors.onSurfaceVariant)
    Text(
        text,
        color =
            when {
                !isEnabled -> colors.onSurface.copy(alpha = 0.38f)
                isWrong -> colors.onErrorContainer
                else -> usual
            },
    )
}

/** A tone of its own instead of a line around it or below it. */
@Composable
internal fun fieldColors(container: Color): TextFieldColors {
    val colors = MaterialTheme.colorScheme
    return TextFieldDefaults.colors(
        focusedContainerColor = container,
        unfocusedContainerColor = container,
        disabledContainerColor = container,
        errorContainerColor = colors.problem,
        errorTextColor = colors.onErrorContainer,
        errorLabelColor = colors.onErrorContainer,
        errorLeadingIconColor = colors.onErrorContainer,
        errorTrailingIconColor = colors.onErrorContainer,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
    )
}
