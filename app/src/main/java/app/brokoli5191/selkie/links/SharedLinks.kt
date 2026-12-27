package app.brokoli5191.selkie.links

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.content.getSystemService

/** The links that another app has sent. Often there is more text around them. */
fun Intent.sharedLinks(): List<String> {
    // Whoever opens the app from the list of recent apps gets the old intent once more.
    if (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return emptyList()
    return when (action) {
        Intent.ACTION_VIEW -> findLinks(dataString.orEmpty())
        Intent.ACTION_SEND ->
            findLinks(getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty())
        else -> emptyList()
    }
}

/** Android tells the user about this, so it is only for when somebody has asked for it. */
fun Context.linksInClipboard(): List<String> {
    val clip = getSystemService<ClipboardManager>()?.primaryClip ?: return emptyList()
    val texts = (0 until clip.itemCount).map { clip.getItemAt(it).coerceToText(this) }
    return findLinks(texts.joinToString("\n"))
}

/** A link as people write it, for example `youtube.com/watch?v=abc`. */
val String.withoutScheme: String
    get() = substringAfter("://").removePrefix("www.")

/**
 * The website of a link, for example `youtube.com`, without the login that can be in front of it.
 */
val String.host: String
    get() =
        substringAfter("://")
            .takeWhile { it !in "/?#\n" }
            .substringAfterLast('@')
            .removePrefix("www.")
