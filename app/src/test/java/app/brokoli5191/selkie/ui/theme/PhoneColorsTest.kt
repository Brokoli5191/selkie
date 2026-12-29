package app.brokoli5191.selkie.ui.theme

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.color.paletteColorScheme
import io.material.hct.Hct
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhoneColorsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val orange =
        PhonePalettes(
            accent1 = Color(0xFFA46A3E),
            accent2 = Color(0xFF8A725F),
            accent3 = Color(0xFF747A4F),
            neutral1 = Color(0xFF7E756F),
            neutral2 = Color(0xFF82756B),
        )

    private val gray = Color(0xFF777777).let { PhonePalettes(it, it, it, it, it) }

    private fun roles(isDark: Boolean): ColorScheme =
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

    /** One UI may still give this to apps when somebody has chosen another color long ago. */
    private fun rolesOfOneUi(isDark: Boolean): ColorScheme =
        roles(isDark).copy(primary = if (isDark) Color(0xFF93B7FF) else Color(0xFF387AFF))

    @Test
    fun `most phones have the right color for each role`() {
        for (isDark in listOf(false, true)) {
            val colors = context.phoneColors(isDark)

            assertEquals(roles(isDark).toString(), colors.scheme.toString())
            assertTrue(colors.hasContrast)
        }
    }

    @Test
    fun `colors that do not come from the palettes are not the ones that somebody has chosen`() {
        for (isDark in listOf(false, true)) {
            val colors = phoneColors(rolesOfOneUi(isDark), orange, isDark)

            assertFalse("needs the contrast of Android", colors.hasContrast)
            with(colors.scheme) {
                assertEquals(hueOf(orange.accent1), hueOf(primary), 5.0)
                assertEquals(hueOf(orange.accent1), hueOf(primaryContainer), 5.0)
                assertEquals(hueOf(orange.accent3), hueOf(tertiary), 5.0)
                assertEquals(hueOf(orange.neutral1), hueOf(screen), 15.0)
            }
        }
    }

    @Test
    fun `a gray phone has a gray app`() {
        for (isDark in listOf(false, true)) {
            val colors = phoneColors(rolesOfOneUi(isDark), gray, isDark).scheme
            val some =
                with(colors) { listOf(primary, secondaryContainer, tertiary, card, onSurface) }
            assertTrue("${some.map(::chromaOf)}", some.all { chromaOf(it) < 4 })
        }
    }

    @Test
    fun `black and white belong to a gray palette`() {
        for (primary in listOf(Color.Black, Color.White)) {
            val roles = roles(isDark = false).copy(primary = primary)
            assertEquals(roles, phoneColors(roles, gray, isDark = false).scheme)
        }
    }

    /** One color of a palette is enough to know all others. */
    @Test
    fun `the palettes come out as Android has them`() {
        fun color(id: Int) = Color(context.getColor(id))
        fun scheme(isDark: Boolean) =
            paletteColorScheme(
                accent1 = color(android.R.color.system_accent1_500),
                accent2 = color(android.R.color.system_accent2_500),
                accent3 = color(android.R.color.system_accent3_500),
                neutral1 = color(android.R.color.system_neutral1_500),
                neutral2 = color(android.R.color.system_neutral2_500),
                isDark = isDark,
            )
        val light = scheme(isDark = false)
        val dark = scheme(isDark = true)
        val expected =
            mapOf(
                android.R.color.system_accent1_600 to light.primary,
                android.R.color.system_accent1_100 to light.primaryContainer,
                android.R.color.system_accent1_700 to light.onPrimaryContainer,
                android.R.color.system_accent1_200 to dark.primary,
                android.R.color.system_accent2_100 to light.secondaryContainer,
                android.R.color.system_accent3_200 to dark.tertiary,
                android.R.color.system_neutral1_900 to light.onSurface,
                android.R.color.system_neutral1_100 to dark.onSurface,
                android.R.color.system_neutral2_700 to light.onSurfaceVariant,
                android.R.color.system_neutral2_200 to dark.onSurfaceVariant,
            )
        for ((id, made) in expected) {
            val wanted = color(id)
            val distance =
                listOf(wanted.red - made.red, wanted.green - made.green, wanted.blue - made.blue)
                    .maxOf(::abs)
            val name = context.resources.getResourceEntryName(id)
            assertTrue("$name is $wanted and not $made", distance < 0.03f)
        }
    }

    private fun hueOf(color: Color) = Hct.fromInt(color.toArgb()).hue

    private fun chromaOf(color: Color) = Hct.fromInt(color.toArgb()).chroma
}
