package app.brokoli5191.selkie.ui.component

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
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

    fun open(file: String) = startWith { savedFiles.viewIntent(file) }

    fun share(files: List<String>) = startWith {
        savedFiles.shareIntent(files)?.let { Intent.createChooser(it, null) }
    }

    fun shareText(text: String) =
        start(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                null,
            ),
        )

    fun openPage(url: String) = start(Intent(Intent.ACTION_VIEW, url.toUri()))

    fun openStorageSettings() = start(StorageSettings)

    /** @param done what to say if Android does not say anything itself */
    fun copy(text: String, @StringRes done: Int) {
        if (!context.copyToClipboard(text)) say(done)
    }

    /** @param intentOf returns null if the files are gone */
    private fun startWith(intentOf: () -> Intent?) {
        scope.launch {
            val intent = withContext(Dispatchers.IO) { intentOf() }
            if (intent == null) say(R.string.file_unavailable) else start(intent)
        }
    }

    fun start(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            say(R.string.no_app_for_this)
        }
    }

    fun say(@StringRes text: Int) {
        scope.launch { snackbars.showSnackbar(context.getString(text)) }
    }
}

/** Shows what takes up the space on the phone. */
private val StorageSettings = Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)

/** For where there is no place for a snackbar. */
fun Context.openStorageSettings() {
    try {
        startActivity(StorageSettings)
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
