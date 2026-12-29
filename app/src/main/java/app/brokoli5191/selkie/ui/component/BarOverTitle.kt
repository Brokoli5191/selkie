package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.Layout

/**
 * Lets another bar come in over the one with the title. That is only there while somebody can see
 * something of it.
 *
 * @param bar decides itself how it comes and goes, null while the title has the place for itself
 * @param titleBar gets how much of the large title can be seen, because the other bar does not
 *   reach down to it
 */
@Composable
internal fun BarOverTitle(
    bar: (@Composable AnimatedVisibilityScope.() -> Unit)?,
    titleBar: @Composable (alpha: () -> Float) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val transition = updateTransition(bar != null)
    val alpha =
        transition.animateFloat({
            if (targetState) motion.fastEffectsSpec() else motion.slowEffectsSpec()
        }) {
            if (it) 0f else 1f
        }
    val shown = latest(bar)
    Layout(
        contents =
            listOf(
                {
                    val isCovered = transition.currentState && transition.targetState
                    // The list has to make room for the title before that can come back.
                    if (!isCovered) titleBar { (2f * alpha.value - 1f).coerceIn(0f, 1f) }
                },
                {
                    transition.AnimatedVisibility(
                        visible = { it },
                        enter = EnterTransition.None,
                        exit = ExitTransition.None,
                    ) {
                        shown?.invoke(this)
                    }
                },
            ),
    ) { (below, above), constraints ->
        val titles = below.map { it.measure(constraints) }
        val others = above.map { it.measure(constraints) }
        // The list begins below the one that stays.
        val height = (if (bar == null) titles else others).maxOfOrNull { it.height } ?: 0
        layout(constraints.maxWidth, height) { (titles + others).forEach { it.place(0, 0) } }
    }
}
