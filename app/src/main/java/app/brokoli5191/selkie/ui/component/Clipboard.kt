package app.brokoli5191.selkie.ui.component

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.core.content.getSystemService

/** @return whether Android itself tells the user about it, which it does since version 13 */
fun Context.copyToClipboard(text: String): Boolean {
    getSystemService<ClipboardManager>()?.setPrimaryClip(ClipData.newPlainText(null, text))
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}
