package app.brokoli5191.selkie.ui.component

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.storage.SavedFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Hands things over to other apps, and says so if that does not work. */
@Stable
class OtherApps(
    private val context: Context,
    private val scope: CoroutineScope,
    private val snackbars: SnackbarHostState,
) {
    private val savedFiles = SavedFiles(context)

    /** Opens the first one that is still there. */
    fun open(files: List<String>) =
        startWith(files) { files.firstNotNullOfOrNull(savedFiles::viewIntent) }

    fun share(files: List<String>) =
        startWith(files) { savedFiles.shareIntent(files)?.let { Intent.createChooser(it, null) } }

    fun shareText(text: String) =
        start(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                null,
            ),
        )

    fun openPage(url: String) = start(pageIntent(url))

    fun openStorageSettings() = start(StorageSettings)

    fun openAppSettings() = start(context.appSettings)

    /**
     * @param done what to say if Android does not say anything itself
     * @param isSecret whether somebody who looks at the screen should not see it
     */
    fun copy(text: String, @StringRes done: Int, isSecret: Boolean = false) {
        if (!context.copyToClipboard(text, isSecret)) say(done)
    }

    /** @param intentOf returns null if the [files] are gone */
    private fun startWith(files: List<String>, intentOf: () -> Intent?) {
        scope.launch {
            // The other app would only say that it cannot open the file.
            val isClosed = withContext(Dispatchers.IO) { files.any(savedFiles::isClosed) }
            if (isClosed) return@launch explain(R.string.file_of_earlier_installation)
            val intent = withContext(Dispatchers.IO) { intentOf() }
            if (intent == null) say(R.string.file_unavailable) else start(intent)
        }
    }

    /** For somebody who wanted to delete files that are still there. */
    fun sayNotDeleted() {
        scope.launch { explain(R.string.files_not_deleted) }
    }

    /**
     * Files of an earlier installation belong to nobody, and Selkie needs a permission for them.
     */
    private suspend fun explain(@StringRes problem: Int) {
        val answer =
            snackbars.showSnackbar(
                message = context.getString(problem),
                actionLabel = context.getString(R.string.allow_access),
                duration = SnackbarDuration.Long,
            )
        if (answer == SnackbarResult.ActionPerformed) askForAllFiles()
    }

    /** Shows where the user can let Selkie read and write everything on the phone. */
    fun askForAllFiles() {
        // Before Android 11 it is one of the permissions that every app has to ask for.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return openAppSettings()
        try {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, context.app),
            )
        } catch (_: ActivityNotFoundException) {
            // Some phones only have the list of all apps.
            start(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }

    fun start(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            say(R.string.no_app_for_this)
        }
    }

    /**
     * Asks another app for something, for example for a file.
     *
     * @param input what [launcher] needs to know
     */
    fun <I> ask(launcher: ActivityResultLauncher<I>, input: I) {
        try {
            launcher.launch(input)
        } catch (_: ActivityNotFoundException) {
            say(R.string.no_app_for_this)
        }
    }

    fun say(@StringRes text: Int) {
        scope.launch { snackbars.showSnackbar(context.getString(text)) }
    }
}

private fun pageIntent(url: String) = Intent(Intent.ACTION_VIEW, url.toUri())

/** Shows what takes up the space on the phone. */
private val StorageSettings = Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)

private val Context.app: Uri
    get() = Uri.fromParts("package", packageName, null)

/** Where the user can change what Selkie may do. */
private val Context.appSettings: Intent
    get() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)

// The rest is for where there is no place for a snackbar.

fun Context.openStorageSettings() = startOrSaySo(StorageSettings)

fun Context.openAppSettings() = startOrSaySo(appSettings)

fun Context.openPage(url: String) = startOrSaySo(pageIntent(url))

private fun Context.startOrSaySo(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.no_app_for_this, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun rememberOtherApps(snackbars: SnackbarHostState): OtherApps {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope, snackbars) { OtherApps(context, scope, snackbars) }
}
