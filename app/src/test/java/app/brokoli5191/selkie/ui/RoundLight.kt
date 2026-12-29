package app.brokoli5191.selkie.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAncestors
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performMouseInput
import kotlin.math.abs
import org.junit.Assert.assertEquals

/**
 * Whatever somebody touches lights up, and that must not show a sharp corner. No picture would
 * tell, because nobody touches anything there. A mouse makes the same light, so one goes over
 * everything.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeTestRule.assertLightHasNoCorners() {
    val tappable = onAllNodes(LightsUp).fetchSemanticsNodes()
    tappable.forEachIndexed { index, it ->
        if (tappable.drop(index + 1).any { above -> above.covers(it) }) return@forEachIndexed
        val node = onNode(SemanticsMatcher("is ${it.words}") { other -> other.id == it.id })
        // A row stays lit while the mouse is on a button that lies on it.
        val rows = node.onAncestors().filter(hasClickAction())
        if (rows.fetchSemanticsNodes().isNotEmpty()) rows.onFirst().pointAt()
        waitForIdle()
        val before = node.captureToImage().toPixelMap()
        node.pointAt()
        waitForIdle()
        val lit = node.captureToImage().toPixelMap()
        node.performMouseInput { exit() }
        waitForIdle()
        assertEquals("Corners of ${it.words}", before.corners, lit.corners)
    }
}

/** The button of a page floats above its last rows. */
private fun SemanticsNode.covers(other: SemanticsNode) =
    root == other.root &&
        boundsInRoot.overlaps(other.boundsInRoot) &&
        generateSequence(parent) { it.parent }.none { it.id == other.id }

private val LightsUp =
    hasClickAction() and
        isEnabled() and
        !hasSetTextAction() and
        // A list keeps some rows that have gone out of view, and nobody can tap them there.
        SemanticsMatcher("is in its place") { it.layoutInfo.isPlaced } and
        SemanticsMatcher("is not cut off") {
            abs(it.boundsInRoot.width - it.size.width) < 1 &&
                abs(it.boundsInRoot.height - it.size.height) < 1
        }

/** Close to its upper edge, because the button of a row can be in its middle. */
@OptIn(ExperimentalTestApi::class)
private fun SemanticsNodeInteraction.pointAt() = performMouseInput {
    moveTo(Offset(centerX, height / 8f))
}

private val PixelMap.corners
    get() = listOf(0, width - 1).flatMap { x -> listOf(this[x, 0], this[x, height - 1]) }

private val SemanticsNode.words
    get() =
        config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
