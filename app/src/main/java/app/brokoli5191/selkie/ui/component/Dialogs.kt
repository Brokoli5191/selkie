package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.inset

/**
 * Asks before something happens.
 *
 * @param text what the [title] leaves open, or null if it says everything
 * @param action what will happen, as the label of the button
 * @param isDestructive whether something is lost by it
 */
@Composable
fun ConfirmDialog(
    title: String,
    text: String?,
    action: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    isDestructive: Boolean = false,
) {
    CardDialog(
        title = title,
        onDismiss = onDismiss,
        confirm =
            PairedAction(
                text = action,
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                isDestructive = isDestructive,
            ),
    ) {
        if (text != null) DividingText(text, Modifier.verticalScroll(rememberScrollState()))
    }
}

/** One of several things. A tap chooses and closes. */
@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    onDismiss: () -> Unit,
    explanation: (@Composable (T) -> String?)? = null,
) {
    CardDialog(title = title, onDismiss = onDismiss) {
        Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
            options.forEach { option ->
                DialogChoice(
                    text = label(option),
                    selected = option == selected,
                    onClick = {
                        onDismiss()
                        onSelect(option)
                    },
                    explanation = explanation?.invoke(option),
                )
            }
        }
    }
}

/** Any number of several things. */
@Composable
fun <T> MultiChoiceDialog(
    title: String,
    options: List<T>,
    selected: Set<T>,
    onConfirm: (Set<T>) -> Unit,
    label: @Composable (T) -> String,
    onDismiss: () -> Unit,
    explanation: (@Composable (T) -> String?)? = null,
) {
    var chosen by rememberSaveable { mutableStateOf(selected) }
    CardDialog(
        title = title,
        onDismiss = onDismiss,
        confirm =
            PairedAction(
                text = stringResource(R.string.save),
                onClick = {
                    onDismiss()
                    onConfirm(chosen)
                },
            ),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            options.forEach { option ->
                DialogCheck(
                    text = label(option),
                    checked = option in chosen,
                    onCheckedChange = { chosen = if (it) chosen + option else chosen - option },
                    explanation = explanation?.invoke(option),
                )
            }
        }
    }
}

/**
 * Asks for a text.
 *
 * @param hint what to write, below the field
 * @param canBeEmpty whether it means something to save nothing
 * @param problemOf says what is wrong with a text, or null if it can be saved
 */
@Composable
fun TextDialog(
    title: String,
    value: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    hint: String? = null,
    placeholder: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.SingleLine,
    canBeEmpty: Boolean = true,
    problemOf: @Composable (String) -> String? = { null },
) {
    val field = rememberTextFieldState(value)
    val problem = problemOf(field.text.toString())
    val canSave = problem == null && (canBeEmpty || field.text.isNotBlank())
    val focus = remember { FocusRequester() }
    fun confirm() {
        onDismiss()
        onConfirm(field.text.toString())
    }
    CardDialog(
        title = title,
        onDismiss = onDismiss,
        confirm =
            PairedAction(
                text = stringResource(R.string.save),
                onClick = ::confirm,
                isEnabled = canSave,
            ),
    ) {
        TextInput(
            state = field,
            modifier = Modifier.focusRequester(focus),
            placeholder = placeholder,
            hint = hint,
            problem = problem,
            keyboardOptions =
                KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            onKeyboardAction = { if (canSave) confirm() },
            lineLimits = lineLimits,
        )
    }
    LaunchedEffect(focus) {
        field.edit { selectAll() }
        focus.requestFocus()
    }
}

/**
 * A dialog that can always be left without a change. Its buttons fill it from side to side, so
 * nobody has to aim.
 *
 * @param confirm what the dialog is about
 * @param leave the label of the other button
 */
@Composable
fun CardDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: PairedAction? = null,
    leave: String = stringResource(R.string.cancel),
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                // Otherwise it depends on the phone how close it comes to the edges.
                usePlatformDefaultWidth = false,
                // A screen reader says it before it reads what is in there.
                windowTitle = title,
            ),
    ) {
        DoubleTapsCountOnce {
            Surface(
                modifier = Modifier.padding(24.dp).widthIn(max = 440.dp).fillMaxWidth().landing(),
                shape = SelkieShapes.Card,
                color = MaterialTheme.colorScheme.card,
            ) {
                Column {
                    val style = MaterialTheme.typography.headlineSmall
                    Text(
                        text = title,
                        modifier = Modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp),
                        autoSize = style.wholeWords,
                        style = style,
                    )
                    CompositionLocalProvider(
                        LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant,
                        LocalTextStyle provides MaterialTheme.typography.bodyMedium,
                    ) {
                        Box(
                            Modifier.weight(1f, fill = false)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                        ) {
                            content()
                        }
                    }
                    DialogButtons(PairedAction(leave, onClick = onDismiss), confirm)
                }
            }
        }
    }
}

@Composable
private fun DialogButtons(leave: PairedAction, confirm: PairedAction?) {
    val modifier = Modifier.padding(start = CardGap, end = CardGap, bottom = CardGap)
    val color = MaterialTheme.colorScheme.inset
    if (confirm == null) LoneButton(leave, color, modifier)
    else ButtonPair(leave, confirm, modifier, isMain = true, quietColor = color)
}

/** Comes a little closer when it opens, and settles gently. */
@Composable
private fun Modifier.landing(): Modifier {
    if (LocalMotion.current != Motion.Full) return this
    val size = remember { Animatable(0.88f) }
    val motion = curves
    LaunchedEffect(size) { size.animateTo(1f, motion.defaultSpatialSpec()) }
    return graphicsLayer {
        scaleX = size.value
        scaleY = size.value
    }
}

/** One of several things to choose from in a dialog. */
@Composable
fun DialogChoice(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    explanation: String? = null,
) {
    val haptics = LocalHapticFeedback.current
    OptionRow(
        label = text,
        explanation = explanation,
        modifier =
            modifier.selectable(selected, role = Role.RadioButton) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            },
    ) {
        RadioButton(selected, onClick = null)
    }
}

/** Something that can be added to what the dialog does. */
@Composable
fun DialogCheck(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    explanation: String? = null,
) {
    val haptics = LocalHapticFeedback.current
    OptionRow(
        label = text,
        explanation = explanation,
        modifier =
            modifier.toggleable(checked, role = Role.Checkbox) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onCheckedChange(it)
            },
    ) {
        CheckCircle(checked)
    }
}

@Composable
private fun OptionRow(
    label: String,
    explanation: String?,
    modifier: Modifier,
    control: @Composable () -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(SelkieShapes.Option)
                .then(modifier)
                .heightIn(min = 56.dp)
                .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        control()
        Column(Modifier.padding(start = 16.dp)) {
            DividingText(
                text = label,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (explanation != null)
                DividingText(explanation, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
