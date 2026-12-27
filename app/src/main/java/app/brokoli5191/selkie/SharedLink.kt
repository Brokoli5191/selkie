package app.brokoli5191.selkie

import android.content.Intent
import app.brokoli5191.selkie.util.matchUrlFromSharedText

/** The link that another app has sent, or null if there is none. */
fun Intent.sharedLink(): String? {
    // Whoever opens the app from the list of recent apps gets the old intent once more.
    if (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    val link =
        when (action) {
            Intent.ACTION_VIEW -> dataString
            Intent.ACTION_SEND -> getStringExtra(Intent.EXTRA_TEXT)?.let(::matchUrlFromSharedText)
            else -> null
        }
    return link?.takeIf(String::isNotEmpty)
}
