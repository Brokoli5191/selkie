package app.brokoli5191.selkie.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.sp

/**
 * The font of the phone in the sizes of Material Design, but without its extra space between the
 * letters, which would look foreign next to One UI. The emphasized styles are for the title of a
 * screen and for the one number on it that counts, everything else uses the normal ones.
 */
internal val SelkieTypography: Typography =
    // Without a font family the emphasized styles would look like the normal ones.
    Typography(fontFamily = FontFamily.Default).run {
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

private fun TextStyle.heading(weight: FontWeight? = fontWeight) =
    copy(
        fontWeight = weight,
        letterSpacing = 0.sp,
        lineBreak = LineBreak.Heading,
        textDirection = TextDirection.Content,
    )

private fun TextStyle.paragraph() =
    copy(
        letterSpacing = 0.sp,
        lineBreak = LineBreak.Paragraph,
        textDirection = TextDirection.Content,
    )

/** Whether the letters are so large that things need more space than usual. */
val hasLargeText: Boolean
    @Composable @ReadOnlyComposable get() = LocalDensity.current.fontScale > 1.3f

/**
 * Large letters can make a single word wider than its place, and then it breaks anywhere. With this
 * it breaks between two syllables. Android would divide shorter words as well, only to fill the
 * lines, so a [title] without a long word stays as it is. So does an address, because a hyphen
 * would look like a part of it.
 */
@Composable
@ReadOnlyComposable
fun TextStyle.dividingLongWords(title: String): TextStyle {
    val hasLongWord = title.splitToSequence(' ').any { it.length > LONG_WORD && '/' !in it }
    return if (hasLargeText && hasLongWord) copy(hyphens = Hyphens.Auto) else this
}

private const val LONG_WORD = 12

/** Digits of equal width, so that a number does not jump around while it counts. */
fun TextStyle.counting(): TextStyle = copy(fontFeatureSettings = "tnum")
