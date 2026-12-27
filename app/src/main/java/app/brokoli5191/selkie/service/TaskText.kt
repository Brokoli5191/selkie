package app.brokoli5191.selkie.service

import android.content.Context
import android.text.format.Formatter
import androidx.annotation.StringRes
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.links.forDisplay

/** The best name for a task that is known so far. */
val Task.title: String
    get() =
        when (val job = job) {
            is Task.Job.Media ->
                job.preferences.title.ifEmpty { info.title }.ifEmpty { url.forDisplay }
            is Task.Job.Command -> job.template.name
        }

/** @param isWaiting whether downloads still use the old one */
@StringRes
fun ytDlpUpdateText(isWaiting: Boolean): Int =
    if (isWaiting) R.string.state_updating_yt_dlp_later else R.string.state_updating_yt_dlp

/** For example "12 MB". No line ends between the number and its unit. */
fun Long.toSizeText(context: Context): String =
    Formatter.formatShortFileSize(context, this).replace(' ', '\u00A0')
