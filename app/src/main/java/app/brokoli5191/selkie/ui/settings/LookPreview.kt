package app.brokoli5191.selkie.ui.settings

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.MediaTitle
import app.brokoli5191.selkie.ui.component.RollingNumber
import app.brokoli5191.selkie.ui.component.SealProgress
import app.brokoli5191.selkie.ui.scene.Picture
import app.brokoli5191.selkie.ui.scene.Scene
import app.brokoli5191.selkie.ui.text.percentText
import app.brokoli5191.selkie.ui.text.timeLeftText
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.counting
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * A download as it looks on the first page, so that somebody sees at once what a setting does. A
 * screen reader passes over it.
 */
@Composable
internal fun LookPreview(modifier: Modifier = Modifier) {
    val share by rememberRunningDownload()
    Surface(
        modifier = modifier.clearAndSetSemantics {},
        shape = SelkieShapes.Card,
        color = MaterialTheme.colorScheme.card,
    ) {
        Column {
            Scene(
                picture = Picture.Appearance,
                modifier = Modifier.padding(CardGap).fillMaxWidth(),
                shape = SelkieShapes.InCard,
                move = { part ->
                    // Halfway between day and night neither of the two can be seen.
                    val height = abs(2 * night - 1)
                    when (part) {
                        "disc" -> y = 62 * (1 - height)
                        "ripples" -> scale = height
                    }
                },
            )
            Column(Modifier.padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 20.dp)) {
                MediaTitle(stringResource(R.string.preview_video))
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.Bottom,
                ) {
                    RollingNumber(
                        text = percentText(share),
                        style = MaterialTheme.typography.displaySmallEmphasized,
                    )
                    Text(
                        text = timeLeftText(((1 - share) * SECONDS).roundToInt()).orEmpty(),
                        modifier = Modifier.padding(bottom = 4.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium.counting(),
                    )
                }
                SealProgress(share)
            }
        }
    }
}

/** It goes on while somebody looks at it, and begins anew once it is done. */
@Composable
private fun rememberRunningDownload(): FloatState {
    val share = remember { mutableFloatStateOf(0.42f) }
    LaunchedEffect(share) {
        while (true) {
            // In a test, there is no end to wait for.
            withInfiniteAnimationFrameMillis {}
            delay(900)
            share.floatValue = if (share.floatValue < 0.99f) share.floatValue + 0.01f else 0f
        }
    }
    return share
}

/** How long all of it would take. */
private const val SECONDS = 90
