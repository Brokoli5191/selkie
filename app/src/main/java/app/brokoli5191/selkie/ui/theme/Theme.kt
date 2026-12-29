package app.brokoli5191.selkie.ui.theme

import android.database.ContentObserver
import android.graphics.Color.TRANSPARENT
import android.os.Handler
import android.os.Looper
import android.provider.Settings.Global
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.ui.component.DoubleTapsCountOnce

/** Shows [content] from edge to edge and in the look that the user chose. */
fun ComponentActivity.setSelkieContent(settings: Settings, content: @Composable () -> Unit) {
    val recomposer =
        window.decorView.createLifecycleAwareWindowRecomposer(
            coroutineContext = MotionSpeed(settings) { readAnimationScale() },
            lifecycle = lifecycle,
        )
    setContent(parent = recomposer) {
        val isDark = settings.isDark()
        FadingColors(settings.colors(isDark), settings.motion()) { colors, scheme ->
            SelkieTheme(colors, settings.motion(), settings[Appearance.Haptics], scheme) {
                SystemBars(isDark)
                DoubleTapsCountOnce(content)
            }
        }
    }
}

/** The look that the user chose. */
@Composable
fun SelkieTheme(settings: Settings, content: @Composable () -> Unit) {
    SelkieTheme(
        colors = settings.colors(settings.isDark()),
        motion = settings.motion(),
        hasHaptics = settings[Appearance.Haptics],
        content = content,
    )
}

@Composable
fun SelkieTheme(
    colors: ColorScheme = selkieColors(isSystemInDarkTheme()),
    motion: Motion = Motion.Full,
    hasHaptics: Boolean = true,
    motionScheme: MotionScheme = motion.scheme,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalMotion provides motion,
        LocalHapticFeedback provides if (hasHaptics) LocalHapticFeedback.current else NoHaptics,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colors,
            motionScheme = motionScheme,
            shapes = MaterialShapes,
            typography = selkieTypography(LocalLayoutDirection.current),
            content = content,
        )
    }
}

@Composable
private fun Settings.motion(): Motion = motion(this[Appearance.Animations], systemAnimationScale())

@Composable
private fun Settings.isDark(): Boolean =
    when (this[Appearance.Theme]) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

/** The icons in the bars have to follow the theme of the app, not that of Android. */
@Composable
private fun SystemBars(isDark: Boolean) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    LaunchedEffect(activity, isDark) {
        val style = SystemBarStyle.auto(TRANSPARENT, TRANSPARENT) { isDark }
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}

/** Follows the setting of Android that removes animations. */
@Composable
private fun systemAnimationScale(): Float {
    val context = LocalContext.current
    var scale by remember(context) { mutableFloatStateOf(context.readAnimationScale()) }
    DisposableEffect(context) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    scale = context.readAnimationScale()
                }
            }
        val setting = Global.getUriFor(Global.ANIMATOR_DURATION_SCALE)
        context.contentResolver.registerContentObserver(setting, false, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return scale
}

private object NoHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}
