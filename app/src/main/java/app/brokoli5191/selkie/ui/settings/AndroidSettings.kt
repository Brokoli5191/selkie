package app.brokoli5191.selkie.ui.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect

private val Context.appUri: Uri
    get() = "package:$packageName".toUri()

internal fun Context.allowedByAndroid(): AllowedByAndroid =
    AllowedByAndroid(
        notifications = NotificationManagerCompat.from(this).areNotificationsEnabled(),
        background = getSystemService<PowerManager>()!!.isIgnoringBatteryOptimizations(packageName),
    )

/** Where the user can allow or forbid the notifications of Selkie. */
internal fun Context.notificationSettings(): Intent =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri)
    }

/**
 * Asks whether downloads may go on for as long as they need. If they may already, this is the list
 * in which the user can take it back.
 */
@SuppressLint("BatteryLife") // Selkie is not in the Play Store, and a download can take hours.
internal fun Context.backgroundSettings(): Intent =
    if (allowedByAndroid().background) {
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    } else {
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, appUri)
    }

/** Before version 8, Android has one switch for all apps and leads there itself. */
internal fun Context.canInstallApps(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()

/** Where the user can let Selkie install apps. */
@RequiresApi(Build.VERSION_CODES.O)
internal fun Context.installSettings(): Intent =
    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, appUri)

/** Where Android lets the user choose the language of Selkie. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun Context.languageSettings(): Intent =
    Intent(Settings.ACTION_APP_LOCALE_SETTINGS, appUri)

/** Something that the user can change outside of Selkie, so it is read again after every return. */
@Composable
internal fun <T> rememberOnResume(read: () -> T): T {
    val latest by rememberUpdatedState(read)
    var value by remember { mutableStateOf(read()) }
    LifecycleResumeEffect(Unit) {
        value = latest()
        onPauseOrDispose {}
    }
    return value
}
