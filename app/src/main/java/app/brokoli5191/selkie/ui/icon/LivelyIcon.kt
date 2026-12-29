package app.brokoli5191.selkie.ui.icon

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

/**
 * An icon that does what it stands for when somebody taps what it stands on: the arrow of a
 * download falls into its tray, a lid opens, the land goes around on a globe. If the icon itself
 * changes, the new one comes into its place in a way of its own.
 *
 * @param interactions those of the button or the row that it stands on, or null if there is none
 * @param room how much space there is around it, for something that comes from outside
 * @param isNew whether it has come up just now, for example because something was chosen
 * @param about the icon also moves when this becomes something else, for example a value beside it
 */
@Composable
fun LivelyIcon(
    @DrawableRes icon: Int,
    interactions: InteractionSource?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
    room: Dp = 8.dp,
    isNew: Boolean = false,
    about: Any? = null,
) {
    val image = ImageVector.vectorResource(icon)
    Icon(
        imageVector = image,
        contentDescription = contentDescription,
        modifier =
            modifier.then(
                AnswerElement(interactions, icon, tint, room, image.autoMirror, isNew, about),
            ),
        tint = tint,
    )
}

private data class AnswerElement(
    val interactions: InteractionSource?,
    @param:DrawableRes val icon: Int,
    val color: Color,
    val room: Dp,
    val canBeMirrored: Boolean,
    val isNew: Boolean,
    val about: Any?,
) : ModifierNodeElement<AnswerNode>() {
    override fun create() = AnswerNode(this)

    override fun update(node: AnswerNode) = node.update(this)

    override fun InspectorInfo.inspectableProperties() {
        name = "answers"
    }
}

private class AnswerNode(private var look: AnswerElement) :
    Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val time = Animatable(0f)
    private var scene by mutableStateOf<Scene?>(null)
    private var answering: Job? = null
    private var following: Job? = null

    /** Whether a list has taken this for another row. Then nothing has happened to the icon. */
    private var isForAnother = false

    private class Scene(val answer: IconAnswer, val stage: IconStage)

    override fun onAttach() {
        follow()
        if (look.isNew && !isForAnother) play(arrivalOf(look.icon))
    }

    override fun onReset() {
        isForAnother = true
        answering?.cancel()
        scene = null
    }

    fun update(next: AnswerElement) {
        val before = look
        look = next
        if (next.interactions != before.interactions) follow()
        when {
            isForAnother -> if (next.isNew) play(arrivalOf(next.icon))
            next.icon != before.icon -> play(arrivalOf(next.icon))
            next.about != before.about -> play(answerOf(next.icon))
        }
        isForAnother = false
    }

    private fun follow() {
        following?.cancel()
        val interactions = look.interactions?.interactions ?: return
        following = coroutineScope.launch {
            interactions.filterIsInstance<PressInteraction.Release>().collect {
                play(answerOf(look.icon))
            }
        }
    }

    private fun play(answer: IconAnswer) {
        if (currentValueOf(LocalMotion) != Motion.Full) return
        val context = currentValueOf(LocalContext)
        val before = answer.before?.let { IconContours.of(it, context) }
        val stage = IconStage(IconContours.of(look.icon, context), before)
        answering?.cancel()
        answering = coroutineScope.launch {
            time.snapTo(0f)
            scene = Scene(answer, stage)
            val millis = (answer.seconds * 1_000).toInt()
            time.animateTo(answer.seconds, tween(millis, easing = LinearEasing))
            scene = null
        }
    }

    override fun ContentDrawScope.draw() {
        // The other row can look just the same. Then there was nothing to update.
        isForAnother = false
        val scene = scene ?: return drawContent()
        val isMirrored = look.canBeMirrored && layoutDirection == LayoutDirection.Rtl
        scale(if (isMirrored) -1f else 1f, 1f) {
            scene.stage.show(scene.answer, this, time.value, look.room.toPx(), look.color)
        }
    }
}
