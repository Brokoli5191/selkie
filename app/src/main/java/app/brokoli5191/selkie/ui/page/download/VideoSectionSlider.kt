package app.brokoli5191.selkie.ui.page.download

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowRight
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.text.isDigitsOnly
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.ConfirmButton
import app.brokoli5191.selkie.ui.component.DismissButton
import app.brokoli5191.selkie.ui.component.SelkieDialog
import app.brokoli5191.selkie.ui.component.SelkieTextField
import app.brokoli5191.selkie.ui.component.TextButtonWithIcon
import app.brokoli5191.selkie.util.isNumberInRange
import app.brokoli5191.selkie.util.toDurationText
import app.brokoli5191.selkie.util.toIntRange
import kotlin.math.roundToInt

private const val TAG = "VideoSectionSlider"

@Composable
fun VideoSelectionSlider(
    modifier: Modifier = Modifier,
    value: ClosedFloatingPointRange<Float>,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
    onDurationClick: () -> Unit,
    onDiscard: () -> Unit,
) {
    val startText = value.start.roundToInt().toDurationText()
    val endText = value.endInclusive.roundToInt().toDurationText()
    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RangeSlider(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                valueRange = valueRange,
            )
        }

        Row(
            modifier = Modifier.padding(bottom = 16.dp).align(Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier.height(40.dp)
                        .clip(CircleShape)
                        .clickable(
                            onClick = onDurationClick,
                            onClickLabel = stringResource(id = R.string.edit),
                        ),
            ) {
                Text(
                    text = "$startText / $endText",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButtonWithIcon(
                onClick = onDiscard,
                icon = Icons.Outlined.Delete,
                text = stringResource(id = R.string.discard),
                contentColor = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
fun VideoClipDialog(
    onDismissRequest: () -> Unit,
    initialValue: ClosedFloatingPointRange<Float>,
    valueRange: ClosedFloatingPointRange<Float>,
    onConfirm: (ClosedFloatingPointRange<Float>) -> Unit,
) {
    var fromMin by remember {
        mutableStateOf(
            TextFieldValue(
                "%02d".format(initialValue.start.roundToInt() / 60),
                selection = TextRange(Int.MAX_VALUE),
            ),
        )
    }
    var toMin by remember {
        mutableStateOf(
            TextFieldValue(
                "%02d".format(initialValue.endInclusive.roundToInt() / 60),
                selection = TextRange(Int.MAX_VALUE),
            ),
        )
    }
    var fromSec by remember {
        mutableStateOf(
            TextFieldValue(
                "%02d".format(initialValue.start.roundToInt() % 60),
                selection = TextRange(Int.MAX_VALUE),
            ),
        )
    }
    var toSec by remember {
        mutableStateOf(
            TextFieldValue(
                "%02d".format(initialValue.endInclusive.roundToInt() % 60),
                selection = TextRange(Int.MAX_VALUE),
            ),
        )
    }

    var error by remember(fromMin.text, toMin, fromSec, toSec) { mutableStateOf(false) }
    val valueIntRange = valueRange.toIntRange()

    val start = stringResource(id = R.string.clip_start)
    val end = stringResource(id = R.string.clip_end)
    val minute = "," + stringResource(id = R.string.minute)
    val second = "," + stringResource(id = R.string.second)

    fun onDone() {
        val startTime = convertToSecs(fromMin.text, fromSec.text)
        val endTime = convertToSecs(toMin.text, toSec.text)
        if (
            startTime != -1 &&
                endTime != -1 &&
                startTime < endTime &&
                valueIntRange.contains(startTime) &&
                valueIntRange.contains(endTime)
        ) {
            onConfirm((startTime.toFloat())..endTime.toFloat())
            onDismissRequest()
        } else error = true
    }

    SelkieDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(id = R.string.clip_video)) },
        icon = { Icon(Icons.Outlined.ContentCut, null) },
        confirmButton = { ConfirmButton { onDone() } },
        dismissButton = { DismissButton { onDismissRequest() } },
        text = {
            Column() {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SelkieTextField(
                                modifier =
                                    Modifier.weight(1f).semantics {
                                        contentDescription = start + minute
                                    },
                                value = fromMin,
                                onValueChange = { if (it.text.isDigitsOnly()) fromMin = it },
                                keyboardOptions =
                                    KeyboardOptions(
                                        keyboardType = KeyboardType.NumberPassword,
                                        imeAction = ImeAction.Next,
                                    ),
                                singleLine = true,
                                isError = error,
                            )
                            Text(
                                modifier = Modifier.padding(horizontal = 4.dp),
                                text = ":",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            SelkieTextField(
                                modifier =
                                    Modifier.weight(1f).semantics {
                                        contentDescription = start + second
                                    },
                                value = fromSec,
                                onValueChange = { if (it.text.isDigitsOnly()) fromSec = it },
                                keyboardOptions =
                                    KeyboardOptions(
                                        keyboardType = KeyboardType.NumberPassword,
                                        imeAction = ImeAction.Next,
                                    ),
                                singleLine = true,
                                isError = error,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowRight,
                        contentDescription = null,
                    )
                    Row(
                        modifier = Modifier.weight(1f).padding(start = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SelkieTextField(
                            modifier =
                                Modifier.weight(1f).semantics { contentDescription = end + minute },
                            value = toMin,
                            onValueChange = { if (it.text.isDigitsOnly()) toMin = it },
                            keyboardOptions =
                                KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Next,
                                ),
                            singleLine = true,
                            isError = error,
                        )
                        Text(
                            modifier = Modifier.padding(horizontal = 4.dp),
                            text = ":",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        SelkieTextField(
                            modifier =
                                Modifier.weight(1f).semantics { contentDescription = end + second },
                            value = toSec,
                            onValueChange = { if (it.text.isDigitsOnly()) toSec = it },
                            keyboardOptions =
                                KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Done,
                                ),
                            keyboardActions = KeyboardActions(onDone = { onDone() }),
                            singleLine = true,
                            isError = error,
                        )
                    }
                }
            }
        },
    )
}

@Composable
@Preview
fun VideoClipDialogPreview() {
    VideoClipDialog(
        onDismissRequest = {},
        initialValue = 0f..560f,
        valueRange = 0f..660f,
        onConfirm = {},
    )
}

private fun convertToSecs(min: String, sec: String): Int {
    return if (sec.isNumberInRange(0, 60)) {
        if (min.isNumberInRange(0, Int.MAX_VALUE)) {
            min.toInt() * 60 + sec.toInt()
        } else -1
    } else -1
}
