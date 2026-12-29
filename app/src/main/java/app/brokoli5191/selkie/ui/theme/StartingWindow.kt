package app.brokoli5191.selkie.ui.theme

import android.app.UiModeManager
import android.content.res.Resources
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.getSystemService
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.ThemeMode

/**
 * Tells Android which theme the user has chosen here. While an app starts, Android shows a window
 * in its name before it can say anything itself, and a light one would flash up before a dark page.
 *
 * Android remembers it. Versions before 12 cannot be told.
 */
@Composable
fun StartingWindow(settings: Settings) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val activity = LocalActivity.current ?: return
    val theme = settings[Appearance.Theme]
    val isPureBlack = settings[Appearance.PureBlack]
    LaunchedEffect(activity, theme) {
        activity.getSystemService<UiModeManager>()?.setApplicationNightMode(theme.nightMode)
    }
    LaunchedEffect(activity, isPureBlack) {
        activity.splashScreen.setSplashScreenTheme(
            if (isPureBlack) R.style.Theme_Selkie_PureBlack else Resources.ID_NULL,
        )
    }
}

private val ThemeMode.nightMode: Int
    get() =
        when (this) {
            ThemeMode.System -> UiModeManager.MODE_NIGHT_AUTO
            ThemeMode.Light -> UiModeManager.MODE_NIGHT_NO
            ThemeMode.Dark -> UiModeManager.MODE_NIGHT_YES
        }
