package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

/**
 * Gives way below the finger and springs back. Each edge moves by the same length, however large
 * the thing is, because a wide row would jump otherwise and a small button would not move at all.
 *
 * @param interactions those of the button or the row itself
 */
fun Modifier.springy(interactions: InteractionSource): Modifier =
    this then SpringyElement(interactions)

private data class SpringyElement(val interactions: InteractionSource) :
    ModifierNodeElement<SpringyNode>() {
    override fun create() = SpringyNode(interactions)

    override fun update(node: SpringyNode) = node.follow(interactions)

    override fun InspectorInfo.inspectableProperties() {
        name = "springy"
    }
}

private class SpringyNode(private var interactions: InteractionSource) :
    Modifier.Node(), LayoutModifierNode, CompositionLocalConsumerModifierNode {
    /** 0 for a thing at rest and 1 for one that is pressed down. */
    private val depth = Animatable(0f)
    private var following: Job? = null

    private val layer: GraphicsLayerScope.() -> Unit = {
        val less = 2 * Depth.toPx() * depth.value
        val scale = 1f - less / size.maxDimension.coerceAtLeast(less + 1f)
        scaleX = scale
        scaleY = scale
    }

    override fun onAttach() = follow(interactions)

    fun follow(interactions: InteractionSource) {
        this.interactions = interactions
        following?.cancel()
        following = coroutineScope.launch {
            interactions.interactions.filterIsInstance<PressInteraction>().collectLatest {
                if (currentValueOf(LocalMotion) != Motion.Full) return@collectLatest
                // A short tap begins and ends at the same time, and somebody still has to see it.
                if (it !is PressInteraction.Cancel) depth.animateTo(1f, Down)
                if (it !is PressInteraction.Press) depth.animateTo(0f, Rebound)
            }
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0, layerBlock = layer)
        }
    }
}

private val Depth = 3.dp
private val Down = spring<Float>(stiffness = 2000f)
private val Rebound = spring<Float>(dampingRatio = 0.4f, stiffness = 500f)
