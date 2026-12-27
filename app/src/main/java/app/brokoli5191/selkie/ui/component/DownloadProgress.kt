package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion

/**
 * How much of a download is there. The line waves while something happens and lies still when the
 * download waits.
 *
 * Material puts a dot at the end of the track, because the track is pale. Here a number always says
 * the same, and the dot would look like a speck of dust.
 *
 * @param fraction from 0 to 1, or null while nobody can say
 * @param isFinishing whether everything is there and only has to be put together, which nobody can
 *   measure either
 */
@Composable
fun DownloadProgress(
    fraction: Float?,
    isRunning: Boolean,
    modifier: Modifier = Modifier,
    isFinishing: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val canWave = LocalMotion.current == Motion.Full
    val isUnknown = isRunning && (fraction == null || isFinishing)
    val color = if (isRunning) colors.primary else colors.outline
    // Shows on every card, whatever its color is.
    val trackColor = color.copy(alpha = 0.24f)
    if (isUnknown && canWave) {
        LinearWavyProgressIndicator(
            modifier = modifier.fillMaxWidth(),
            color = color,
            trackColor = trackColor,
        )
        return
    }
    val shown by
        animateFloatAsState(
            targetValue = if (isFinishing) 1f else fraction ?: 0f,
            animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        )
    LinearWavyProgressIndicator(
        progress = { shown },
        modifier =
            modifier.fillMaxWidth().semantics {
                if (isUnknown) progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            },
        color = color,
        trackColor = trackColor,
        stopSize = 0.dp,
        amplitude = {
            if (isRunning && canWave) WavyProgressIndicatorDefaults.indicatorAmplitude(it) else 0f
        },
    )
}
