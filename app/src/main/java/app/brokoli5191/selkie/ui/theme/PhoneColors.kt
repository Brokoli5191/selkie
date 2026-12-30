package app.brokoli5191.selkie.ui.theme

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme

/**
 * The colors of the phone, made from its wallpaper or chosen in its settings.
 *
 * Since Android 14, there is one color for each role, such as `system_primary_light`, and all of
 * them stay as they are. The palettes, such as `system_accent1_500`, are only for older versions:
 * if somebody chooses gray, One UI leaves blue or turquoise in there.
 */
@RequiresApi(Build.VERSION_CODES.S)
internal fun Context.phoneColors(isDark: Boolean): ColorScheme =
    if (isDark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
