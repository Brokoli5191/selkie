package app.brokoli5191.selkie.links

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.content.getSystemService

/** The links that another app has sent. Often there is more text around them. */
fun Intent.sharedLinks(): List<String> =
    when (action) {
        Intent.ACTION_VIEW -> findLinks(dataString.orEmpty())
        Intent.ACTION_SEND ->
            findLinks(getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty())
        else -> emptyList()
    }

/** Whoever opens the app from the list of recent apps gets the old intent once more. */
val Intent.isFromRecentApps: Boolean
    get() = flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0

/** Android tells the user about this, so it is only for when somebody has asked for it. */
fun Context.linksInClipboard(): List<String> {
    val clip = getSystemService<ClipboardManager>()?.primaryClip ?: return emptyList()
    val texts = (0 until clip.itemCount).map { clip.getItemAt(it).coerceToText(this) }
    return findLinks(texts.joinToString("\n"))
}

/**
 * A link as people write it, for example `youtube.com/watch?v=abc`. A login in front of the website
 * is left out, because others can see the screen and the notifications.
 */
val String.forDisplay: String
    get() = host + substringAfter("://").dropWhile { it !in END_OF_HOST }

/** The website of a link, for example `youtube.com`. */
val String.host: String
    get() =
        substringAfter("://")
            .takeWhile { it !in END_OF_HOST }
            .substringAfterLast('@')
            .removePrefix("www.")

private const val END_OF_HOST = "/?#\n"

/**
 * What to call a website, for example "Vimeo", or "example.com" if it has no name.
 *
 * @param extractor the name that yt-dlp has for it
 */
fun websiteName(extractor: String, link: String): String =
    if (extractor in WithoutName) link.host else extractor

/** For a website that nobody has looked at, one that yt-dlp does not know, and very old entries. */
private val WithoutName = setOf("", "Generic", "Unknown")
