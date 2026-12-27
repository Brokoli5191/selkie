package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.SelkieShapes

/** What a [Notice] is about. */
enum class NoticeKind {
    /** Good to know. */
    Hint,
    /** Something does not work until somebody acts. */
    Problem,
}

/** Something to know before going on, with at most one thing to do about it. */
@Composable
fun Notice(
    text: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    title: String? = null,
    kind: NoticeKind = NoticeKind.Hint,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Surface(modifier.fillMaxWidth(), shape = SelkieShapes.Card, color = kind.container) {
        Row(Modifier.padding(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 14.dp)) {
            Icon(painterResource(icon), contentDescription = null)
            Column(Modifier.padding(start = 16.dp)) {
                if (title != null) {
                    Text(
                        text = title,
                        modifier = Modifier.padding(bottom = 2.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Text(
                    text = text,
                    modifier = Modifier.padding(bottom = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (action != null) {
                    Button(
                        onClick = onAction,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.padding(top = 8.dp),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = kind.button,
                                contentColor = contentColorFor(kind.button),
                            ),
                    ) {
                        Text(action, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

private val NoticeKind.container: Color
    @Composable
    get() =
        when (this) {
            NoticeKind.Hint -> MaterialTheme.colorScheme.secondaryContainer
            NoticeKind.Problem -> MaterialTheme.colorScheme.errorContainer
        }

private val NoticeKind.button: Color
    @Composable
    get() =
        when (this) {
            NoticeKind.Hint -> MaterialTheme.colorScheme.secondary
            NoticeKind.Problem -> MaterialTheme.colorScheme.error
        }
