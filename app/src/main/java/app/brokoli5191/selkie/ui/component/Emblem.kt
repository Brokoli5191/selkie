package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.Image
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.forDrawings
import app.brokoli5191.selkie.ui.theme.isDark
import app.brokoli5191.selkie.ui.theme.nextColors
import app.brokoli5191.selkie.ui.theme.turnedInto

/** The animal of the app icon in the colors of the theme, looking out of round water. */
@Composable
fun Emblem(modifier: Modifier = Modifier) {
    val colors = nextColors
    val target = remember(colors) { colors.forDrawings().emblemColors() }
    val look by turnedInto(target, mix = EmblemColors::mixedWith)
    val picture = remember(look) { draw(look) }
    Image(picture, contentDescription = null, modifier = modifier.clip(SelkieShapes.Pill))
}

internal class EmblemColors(val sky: Color, val fur: Color, val ink: Color, val water: Color) {
    fun mixedWith(other: EmblemColors, share: Float) =
        EmblemColors(
            sky = lerp(sky, other.sky, share),
            fur = lerp(fur, other.fur, share),
            ink = lerp(ink, other.ink, share),
            water = lerp(water, other.water, share),
        )
}

internal fun ColorScheme.emblemColors() =
    EmblemColors(
        sky = primaryContainer,
        fur = if (isDark) onPrimaryContainer else surfaceContainerLowest,
        ink = if (isDark) primaryContainer else onPrimaryContainer,
        water = if (isDark) lerp(primaryContainer, primary, 0.5f) else primary,
    )

private fun draw(colors: EmblemColors): ImageVector =
    ImageVector.Builder(
            defaultWidth = 128.dp,
            defaultHeight = 128.dp,
            viewportWidth = 76f,
            viewportHeight = 76f,
        )
        .addGroup(translationX = -16f, translationY = -14f)
        .addPath(addPathNodes("M0,0 H108 V108 H0 Z"), fill = SolidColor(colors.sky))
        .addPath(addPathNodes("$HEAD Z"), fill = SolidColor(lerp(colors.fur, colors.sky, 0.12f)))
        .addPath(addPathNodes(WHISKERS), fill = SolidColor(lerp(colors.fur, colors.ink, 0.4f)))
        .addPath(addPathNodes(MUZZLE), fill = SolidColor(colors.fur))
        .addPath(addPathNodes("$EYES $NOSE"), fill = SolidColor(colors.ink))
        .addPath(addPathNodes("M0,66 H108 V108 H0 Z"), fill = SolidColor(colors.water))
        .clearGroup()
        .build()

/** The same animal for a small place, looking out of the water below it. */
internal class SealFace {
    private val head = path("$HEAD V80 H25 Z")
    private val muzzle = path(MUZZLE)
    private val eyes = path(EYES)
    private val nose = path(NOSE)

    /**
     * Draws it [WIDTH] wide, with the middle of its chin at the origin.
     *
     * @param openEyes 1 for open and 0 for closed eyes
     */
    fun DrawScope.draw(head: Color, muzzle: Color, ink: Color, openEyes: Float) {
        translate(-54f, -66f) {
            drawPath(this@SealFace.head, head)
            drawPath(this@SealFace.muzzle, muzzle)
            scale(1f, openEyes, pivot = Offset(54f, 47f)) { drawPath(eyes, ink) }
            drawPath(nose, ink)
        }
    }

    private fun path(data: String) = PathParser().parsePathString(data).toPath()

    companion object {
        const val WIDTH = 58f
    }
}

// The same paths as in `ic_launcher_foreground.xml`.

private const val HEAD =
    "M25,66 C25,60.5 26.8,57 27.8,51 C30,37 40.4,27.5 54,27.5 C67.6,27.5 78,37 80.2,51 " +
        "C81.2,57 83,60.5 83,66"

private const val WHISKERS =
    "M37.14,55.71L29.54,54.51A0.9,0.9 0,0 0,29.26 56.29L36.86,57.49A0.9,0.9 0,0 0,37.14 55.71z " +
        "M36.93,59.9L28.93,60.5A0.9,0.9 0,0 0,29.07 62.3L37.07,61.7A0.9,0.9 0,0 0,36.93 59.9z " +
        "M71.14,57.49L78.74,56.29A0.9,0.9 0,0 0,78.46 54.51L70.86,55.71A0.9,0.9 0,0 0,71.14 57.49z " +
        "M70.93,61.7L78.93,62.3A0.9,0.9 0,0 0,79.07 60.5L71.07,59.9A0.9,0.9 0,0 0,70.93 61.7z"

private const val MUZZLE =
    "M38.8,57.4a8.2,8.2 0,1 0,16.4 0a8.2,8.2 0,1 0,-16.4 0z " +
        "M52.8,57.4a8.2,8.2 0,1 0,16.4 0a8.2,8.2 0,1 0,-16.4 0z"

private const val EYES =
    "M35.1,47a4.4,4.4 0,1 0,8.8 0a4.4,4.4 0,1 0,-8.8 0z " +
        "M64.1,47a4.4,4.4 0,1 0,8.8 0a4.4,4.4 0,1 0,-8.8 0z"

private const val NOSE =
    "M50,49.6 H58 C60.4,49.6 61.4,52.2 59.8,53.8 L56.2,57 C55,58.1 53,58.1 51.8,57 " +
        "L48.2,53.8 C46.6,52.2 47.6,49.6 50,49.6 Z"
