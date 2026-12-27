package app.brokoli5191.selkie.ui.component

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.core.content.getSystemService

/**
 * @param isSecret keeps it out of the preview that Android shows
 * @return whether Android itself tells the user about it, which it does since version 13
 */
fun Context.copyToClipboard(text: String, isSecret: Boolean = false): Boolean {
    val clip = ClipData.newPlainText(null, text)
    if (isSecret) clip.description.extras = PersistableBundle().apply { putBoolean(SECRET, true) }
    getSystemService<ClipboardManager>()?.setPrimaryClip(clip)
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}

/** Android tells the user about this, so it is only for when somebody has asked for it. */
fun Context.textInClipboard(): String {
    val clip = getSystemService<ClipboardManager>()?.primaryClip ?: return ""
    return (0 until clip.itemCount).joinToString("\n") { clip.getItemAt(it).coerceToText(this) }
}

/** The same as ClipDescription.EXTRA_IS_SENSITIVE, which older versions do not know. */
private const val SECRET = "android.content.extra.IS_SENSITIVE"
