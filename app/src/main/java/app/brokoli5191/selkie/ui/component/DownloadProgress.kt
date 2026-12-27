package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.inset

/**
 * How much of a download is there. The line waves while something happens and lies still when the
 * download waits.
 *
 * @param fraction from 0 to 1, or null while nobody can say
 */
@Composable
fun DownloadProgress(fraction: Float?, isRunning: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val canWave = LocalMotion.current == Motion.Full
    if (fraction == null && isRunning && canWave) {
        LinearWavyProgressIndicator(
            modifier = modifier.fillMaxWidth(),
            color = colors.primary,
            trackColor = colors.inset,
        )
        return
    }
    val shown by
        animateFloatAsState(
            targetValue = fraction ?: 0f,
            animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        )
    LinearWavyProgressIndicator(
        progress = { shown },
        modifier = modifier.fillMaxWidth(),
        color = if (isRunning) colors.primary else colors.outline,
        trackColor = colors.inset,
        amplitude = {
            if (isRunning && canWave) WavyProgressIndicatorDefaults.indicatorAmplitude(it) else 0f
        },
    )
}
