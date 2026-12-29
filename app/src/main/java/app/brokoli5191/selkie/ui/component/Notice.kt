package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.problem

/** What a [Notice] is about. */
enum class NoticeKind {
    /** Good to know. */
    Hint,
    /** Something does not work until somebody acts. */
    Problem,
}

/**
 * Something to know before going on. Its text and its buttons may change while somebody looks.
 *
 * @param text what [title] and [action] leave open
 * @param action the one thing to do about it
 * @param quietAction something else for those who want to know more, or the one thing to do where a
 *   main button stands next to it
 */
@Composable
fun Notice(
    text: String?,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    title: String? = null,
    kind: NoticeKind = NoticeKind.Hint,
    action: String? = null,
    onAction: () -> Unit = {},
    quietAction: String? = null,
    onQuietAction: () -> Unit = {},
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = SelkieShapes.Card,
        color = kind.container,
        contentColor = kind.content,
    ) {
        Row(Modifier.padding(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 14.dp)) {
            Icon(painterResource(icon), contentDescription = null)
            Column(Modifier.padding(start = 16.dp)) {
                if (title != null) {
                    DividingText(
                        text = title,
                        modifier = Modifier.padding(bottom = 2.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (text != null) {
                    ChangingText(
                        text = text,
                        modifier = Modifier.padding(bottom = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                val hasButtons = action != null || quietAction != null
                Unfolding((action to quietAction).takeIf { hasButtons }) { (strong, quiet) ->
                    FlowRow(
                        modifier = Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        strong?.let { Action(it, onAction, kind) }
                        val color = LocalContentColor.current
                        quiet?.let {
                            if (strong == null) InlineButton(it, onQuietAction, color)
                            else PlainButton(it, onQuietAction, color = color)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Action(text: String, onClick: () -> Unit, kind: NoticeKind) {
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = kind.button,
                contentColor = contentColorFor(kind.button),
            ),
    ) {
        Text(text)
    }
}

private val NoticeKind.container: Color
    @Composable
    get() =
        when (this) {
            NoticeKind.Hint -> MaterialTheme.colorScheme.secondaryContainer
            NoticeKind.Problem -> MaterialTheme.colorScheme.problem
        }

private val NoticeKind.content: Color
    @Composable
    get() =
        when (this) {
            NoticeKind.Hint -> MaterialTheme.colorScheme.onSecondaryContainer
            NoticeKind.Problem -> MaterialTheme.colorScheme.onErrorContainer
        }

private val NoticeKind.button: Color
    @Composable
    get() =
        when (this) {
            NoticeKind.Hint -> MaterialTheme.colorScheme.secondary
            NoticeKind.Problem -> MaterialTheme.colorScheme.error
        }
