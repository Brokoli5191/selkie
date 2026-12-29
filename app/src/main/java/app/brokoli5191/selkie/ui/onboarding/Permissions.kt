package app.brokoli5191.selkie.ui.onboarding

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as Android
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.OtherApps
import app.brokoli5191.selkie.ui.sheet.asksAgain
import app.brokoli5191.selkie.ui.sheet.isGranted

/** Something that Android lets the user decide. */
@Immutable
internal class Permission(
    @StringRes val title: Int,
    /** What it is good for. */
    @StringRes val reason: Int,
    @DrawableRes val icon: Int,
    val answer: Answer,
    /** Asks, or opens the place where the answer can be changed. */
    val onClick: () -> Unit,
) {
    enum class Answer {
        /** Nobody was asked, or somebody has said no and can still be asked again. */
        None,
        Allowed,
        /** Android does not ask any more. */
        Refused,
    }
}

/** Everything there is to decide on this version of Android. */
@SuppressLint("InlinedApi") // Older versions do not ask about notifications.
@Composable
internal fun rememberPermissions(settings: Settings, otherApps: OtherApps): List<Permission> {
    val app = LocalContext.current.packageName
    val details = Intent(Android.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(app))
    return listOfNotNull(
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) null
        else
            runtimePermission(
                name = Manifest.permission.POST_NOTIFICATIONS,
                title = R.string.downloads_notifications,
                reason = R.string.welcome_notifications_desc,
                icon = R.drawable.ic_notifications,
                beforeAsking = { settings[Memory.AskedForNotifications] = true },
                openSettings = {
                    otherApps.start(
                        Intent(Android.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Android.EXTRA_APP_PACKAGE, app),
                    )
                },
            ),
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.Q) null
        else
            runtimePermission(
                name = Manifest.permission.WRITE_EXTERNAL_STORAGE,
                title = R.string.welcome_storage,
                reason = R.string.welcome_storage_desc,
                icon = R.drawable.ic_folder,
                openSettings = { otherApps.start(details) },
            ),
        batteryUse(openSettings = { otherApps.start(details) }, ask = otherApps::start),
    )
}

/** A permission that Android asks for itself, until somebody has said no twice. */
@Composable
private fun runtimePermission(
    name: String,
    @StringRes title: Int,
    @StringRes reason: Int,
    @DrawableRes icon: Int,
    openSettings: () -> Unit,
    beforeAsking: () -> Unit = {},
): Permission {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var isAllowed by readOnReturn { context.isGranted(name) }
    var isRefused by rememberSaveable { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(RequestPermission()) {
            isAllowed = it
            isRefused = !it && activity?.asksAgain(name) == false
        }
    return Permission(
        title = title,
        reason = reason,
        icon = icon,
        answer =
            when {
                isAllowed -> Permission.Answer.Allowed
                isRefused -> Permission.Answer.Refused
                else -> Permission.Answer.None
            },
        onClick = {
            if (isAllowed || isRefused) {
                openSettings()
            } else {
                beforeAsking()
                launcher.launch(name)
            }
        },
    )
}

/** Without it, some phones stop everything that goes on for long while nobody looks. */
@SuppressLint("BatteryLife") // Only Google's store does not want apps to ask.
@Composable
private fun batteryUse(openSettings: () -> Unit, ask: (Intent) -> Unit): Permission {
    val context = LocalContext.current
    val app = context.packageName
    val isAllowed by readOnReturn {
        context.getSystemService<PowerManager>()!!.isIgnoringBatteryOptimizations(app)
    }
    return Permission(
        title = R.string.work_in_background,
        reason = R.string.welcome_background_desc,
        icon = R.drawable.ic_battery_3_bar,
        answer = if (isAllowed) Permission.Answer.Allowed else Permission.Answer.None,
        onClick = {
            if (isAllowed) openSettings()
            else ask(Intent(Android.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri(app)))
        },
    )
}

private fun packageUri(app: String): Uri = Uri.fromParts("package", app, null)

/** Reads something again when somebody comes back from the settings of Android. */
@Composable
private fun readOnReturn(read: () -> Boolean): MutableState<Boolean> {
    val state = remember { mutableStateOf(read()) }
    LifecycleResumeEffect(Unit) {
        state.value = read()
        onPauseOrDispose {}
    }
    return state
}
