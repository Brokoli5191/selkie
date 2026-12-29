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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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

/**
 * What [StorageAccess] goes on with after a yes. If it lasts longer than the window, the answer
 * still finds it after a rotation, so nothing that belongs to a window may be in it then.
 */
internal class Waiting {
    var action: (() -> Unit)? = null
}

/** Gets the permission to save files before something needs it. */
@Stable
internal class StorageAccess(private val context: Context, private val waiting: Waiting) {
    lateinit var launcher: ManagedActivityResultLauncher<String, Boolean>

    /** Gets each answer, also if somebody has changed it in the settings of Android. */
    var onChange: (isGranted: Boolean) -> Unit = {}

    var isDenied by mutableStateOf(false)
        private set

    fun use(action: () -> Unit) {
        if (context.canSaveFiles()) return action()
        val isOpen = waiting.action != null
        waiting.action = action
        // While there is a question already, Android says no to a second one right away.
        if (!isOpen) launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    fun onAnswer(isGranted: Boolean) {
        val action = waiting.action
        waiting.action = null
        isDenied = !isGranted
        onChange(isGranted)
        if (isGranted) action?.invoke()
    }

    /** The user may have been in the settings of Android in the meantime. */
    fun onResume() {
        if (!context.canSaveFiles()) return
        isDenied = false
        onChange(true)
    }
}

/**
 * @param waiting by default it is gone with the window, and somebody has to tap a second time
 * @param onChange where [StorageAccess.isDenied] cannot be seen
 */
@Composable
internal fun rememberStorageAccess(
    waiting: Waiting = remember { Waiting() },
    onChange: (isGranted: Boolean) -> Unit = {},
): StorageAccess {
    val context = LocalContext.current
    val access = remember(context, waiting) { StorageAccess(context, waiting) }
    access.onChange = onChange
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
    settings: Settings,
    openSettings: () -> Unit,
    onAllowed: () -> Unit,
): () -> Unit {
    val activity = LocalActivity.current
    // Android says so after the first no, but not after the second one.
    fun canExplain() =
        activity?.shouldShowRequestPermissionRationale(LocalNetwork.PERMISSION) == true
    var couldExplain by rememberSaveable { mutableStateOf(false) }
    var isOpen by remember { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(RequestPermission()) { isAllowed ->
            isOpen = false
            when {
                isAllowed -> onAllowed()
                couldExplain || canExplain() -> settings[Memory.RefusedLocalNetwork] = true
                // There was no question at all. Before the first no, somebody has only closed it.
                settings[Memory.RefusedLocalNetwork] -> openSettings()
            }
        }
    return {
        // The window can be gone by the time a sheet has slid out, and then nobody can ask. While
        // there is a question already, Android says no to a second one right away.
        if (!isOpen && activity?.isDestroyed != true) {
            isOpen = true
            couldExplain = canExplain()
            launcher.launch(LocalNetwork.PERMISSION)
        }
    }
}

/**
 * For something that somebody changes in the settings of Android.
 *
 * @param open shows them
 * @param onReturn goes on when somebody comes back from there
 */
@Composable
internal fun rememberWayToSettings(open: () -> Unit, onReturn: () -> Unit): () -> Unit {
    var isThere by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (isThere) onReturn()
        isThere = false
    }
    return {
        isThere = true
        open()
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
