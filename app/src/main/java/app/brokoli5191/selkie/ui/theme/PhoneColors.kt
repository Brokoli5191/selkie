package app.brokoli5191.selkie.ui.theme

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import app.brokoli5191.selkie.color.isShadeOf
import app.brokoli5191.selkie.color.paletteColorScheme

/** The colors of the phone, made from its wallpaper or chosen in its settings. */
internal class PhoneColors(
    val scheme: ColorScheme,
    /** Whether the contrast that is set in Android is in there already. */
    val hasContrast: Boolean,
)

/** The palettes that Android makes for apps, each given by its color in the middle. */
internal class PhonePalettes(
    val accent1: Color,
    val accent2: Color,
    val accent3: Color,
    val neutral1: Color,
    val neutral2: Color,
)

@RequiresApi(Build.VERSION_CODES.S)
internal fun Context.phoneColors(isDark: Boolean): PhoneColors {
    val roles = if (isDark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
    return phoneColors(roles, palettes(), isDark)
}

/**
 * Since Android 14, Material reads one color for each role, such as `system_primary_light`. Android
 * makes them from its palettes, but One UI sometimes leaves its own blue in there although somebody
 * has chosen another color. The palettes are right even then.
 *
 * @param roles what Material makes of the colors of the phone
 */
internal fun phoneColors(
    roles: ColorScheme,
    palettes: PhonePalettes,
    isDark: Boolean,
): PhoneColors {
    if (roles.primary.isShadeOf(palettes.accent1)) return PhoneColors(roles, hasContrast = true)
    val scheme =
        with(palettes) { paletteColorScheme(accent1, accent2, accent3, neutral1, neutral2, isDark) }
    return PhoneColors(scheme, hasContrast = false)
}

@RequiresApi(Build.VERSION_CODES.S)
private fun Context.palettes() =
    PhonePalettes(
        accent1 = Color(getColor(android.R.color.system_accent1_500)),
        accent2 = Color(getColor(android.R.color.system_accent2_500)),
        accent3 = Color(getColor(android.R.color.system_accent3_500)),
        neutral1 = Color(getColor(android.R.color.system_neutral1_500)),
        neutral2 = Color(getColor(android.R.color.system_neutral2_500)),
    )
