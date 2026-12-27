package app.brokoli5191.selkie.ui.sheet

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.brokoli5191.selkie.net.LocalNetwork
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings

/** Whether files can be saved. Up to version 10, Android asks the user about that. */
fun Context.canSaveFiles(): Boolean =
    Build.VERSION.SDK_INT > Build.VERSION_CODES.Q ||
        isGranted(Manifest.permission.WRITE_EXTERNAL_STORAGE)

internal fun Context.isGranted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/** Gets the permission to save files before something needs it. */
@Stable
internal class StorageAccess(private val context: Context) {
    lateinit var launcher: ManagedActivityResultLauncher<String, Boolean>

    /** Called each time when the answer is no. */
    var onDenied: () -> Unit = {}
    private var waiting: (() -> Unit)? = null

    var isDenied by mutableStateOf(false)
        private set

    fun use(action: () -> Unit) {
        if (context.canSaveFiles()) {
            action()
        } else {
            waiting = action
            launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    fun onAnswer(isGranted: Boolean) {
        isDenied = !isGranted
        waiting?.takeIf { isGranted }?.invoke()
        waiting = null
        if (!isGranted) onDenied()
    }

    /** The user may have been in the settings of Android in the meantime. */
    fun onResume() {
        if (context.canSaveFiles()) isDenied = false
    }
}

/** @param onDenied where [StorageAccess.isDenied] cannot be seen */
@Composable
internal fun rememberStorageAccess(onDenied: () -> Unit = {}): StorageAccess {
    val context = LocalContext.current
    val access = remember(context) { StorageAccess(context) }
    access.onDenied = onDenied
    access.launcher = rememberLauncherForActivityResult(RequestPermission(), access::onAnswer)
    LifecycleResumeEffect(access) {
        access.onResume()
        onPauseOrDispose {}
    }
    return access
}

/**
 * Lets Android ask whether Selkie may reach the devices in the same network.
 *
 * @param openSettings for those who have said no twice, because Android does not ask them again
 * @return asks, and goes on with [onAllowed] if the answer is yes
 */
@Composable
internal fun rememberLocalNetworkQuestion(
    openSettings: () -> Unit,
    onAllowed: () -> Unit,
): () -> Unit {
    val activity = LocalActivity.current
    // Android says so after the first no, but not after the second one.
    fun canExplain() =
        activity?.shouldShowRequestPermissionRationale(LocalNetwork.PERMISSION) == true
    var couldExplain by rememberSaveable { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(RequestPermission()) { isAllowed ->
            when {
                isAllowed -> onAllowed()
                // There was no question at all. If somebody has closed the very first one without
                // an
                // answer, that looks the same, and the settings are where they can still agree.
                !couldExplain && !canExplain() -> openSettings()
            }
        }
    return {
        couldExplain = canExplain()
        launcher.launch(LocalNetwork.PERMISSION)
    }
}

/**
 * Asks once whether there may be notifications, right after the first download. Now everybody knows
 * what they are about.
 *
 * @return asks if necessary and then goes on with [then], whatever the answer is
 */
@SuppressLint("InlinedApi") // Older versions grant it to everybody.
@Composable
internal fun rememberNotificationQuestion(settings: Settings, then: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val goOn by rememberUpdatedState(then)
    val launcher = rememberLauncherForActivityResult(RequestPermission()) { goOn() }
    return {
        val isNews =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                settings[Behavior.Notifications] &&
                !settings[Memory.AskedForNotifications] &&
                !context.isGranted(Manifest.permission.POST_NOTIFICATIONS)
        if (isNews) {
            settings[Memory.AskedForNotifications] = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            goOn()
        }
    }
}
