package app.brokoli5191.selkie.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

/**
 * The font of the phone in the sizes of Material Design, but without its extra space between the
 * letters, which would look foreign next to One UI. The emphasized styles are for the title of a
 * screen and for the one number on it that counts, everything else uses the normal ones.
 */
internal fun selkieTypography(layout: LayoutDirection): Typography =
    if (layout == LayoutDirection.Ltr) FromTheLeft else FromTheRight

private val FromTheLeft by lazy { typography(TextAlign.Left) }
private val FromTheRight by lazy { typography(TextAlign.Right) }

/**
 * @param align where the lines begin. That is the same for the whole screen, so that a title in
 *   another writing does not stick to the other edge.
 */
private fun typography(align: TextAlign): Typography {
    fun TextStyle.heading(weight: FontWeight? = fontWeight) =
        copy(
            fontWeight = weight,
            letterSpacing = 0.sp,
            lineBreak = LineBreak.Heading,
            textAlign = align,
            textDirection = TextDirection.Content,
        )

    fun TextStyle.paragraph() =
        copy(
            letterSpacing = 0.sp,
            lineBreak = LineBreak.Paragraph,
            textAlign = align,
            textDirection = TextDirection.Content,
        )

    // Without a font family the emphasized styles would look like the normal ones.
    return Typography(fontFamily = FontFamily.Default).run {
        copy(
            displayLarge = displayLarge.heading(),
            displayMedium = displayMedium.heading(),
            displaySmall = displaySmall.heading(),
            headlineLarge = headlineLarge.heading(),
            headlineMedium = headlineMedium.heading(),
            headlineSmall = headlineSmall.heading(),
            titleLarge = titleLarge.heading(),
            titleMedium = titleMedium.heading(),
            titleSmall = titleSmall.heading(),
            bodyLarge = bodyLarge.paragraph(),
            bodyMedium = bodyMedium.paragraph(),
            bodySmall = bodySmall.paragraph(),
            labelLarge = labelLarge.copy(letterSpacing = 0.sp),
            labelMedium = labelMedium.copy(letterSpacing = 0.sp),
            labelSmall = labelSmall.copy(letterSpacing = 0.sp),
            displayLargeEmphasized = displayLargeEmphasized.heading(FontWeight.Bold),
            displayMediumEmphasized = displayMediumEmphasized.heading(FontWeight.Bold),
            displaySmallEmphasized = displaySmallEmphasized.heading(FontWeight.Bold),
            headlineLargeEmphasized = headlineLargeEmphasized.heading(FontWeight.Bold),
            headlineMediumEmphasized = headlineMediumEmphasized.heading(FontWeight.Bold),
            headlineSmallEmphasized = headlineSmallEmphasized.heading(FontWeight.Bold),
            titleLargeEmphasized = titleLargeEmphasized.heading(FontWeight.SemiBold),
        )
    }
}

/** Whether the letters are so large that things need more space than usual. */
val hasLargeText: Boolean
    @Composable @ReadOnlyComposable get() = LocalDensity.current.fontScale > 1.3f

/** Digits of equal width, so that a number does not jump around while it counts. */
fun TextStyle.counting(): TextStyle = copy(fontFeatureSettings = "tnum")

/** For a sentence in the middle of a page. A single word on its last line would look forgotten. */
fun TextStyle.balanced(): TextStyle = copy(lineBreak = LineBreak.Heading)

/** For what a program reads or writes. One reads that from left to right in every language. */
fun TextStyle.code(): TextStyle =
    copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr)

/** The same for several lines. They begin at the left, even if everything else is mirrored. */
fun TextStyle.codeBlock(): TextStyle = code().copy(textAlign = TextAlign.Left)
