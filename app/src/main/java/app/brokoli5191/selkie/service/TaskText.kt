package app.brokoli5191.selkie.service

import android.content.Context
import android.text.format.Formatter
import androidx.annotation.StringRes
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.links.forDisplay

/** The best name for a task that is known so far. */
val Task.title: String
    get() =
        when (val job = job) {
            is Task.Job.Command -> job.template.name
            else -> preferences?.title.orEmpty().ifEmpty { info.title }.ifEmpty { url.forDisplay }
        }

/**
 * Says which program is on its way.
 *
 * @param error what was not possible without it
 * @param isWaiting whether downloads still use the old one
 */
@StringRes
fun updateText(error: TaskError, isWaiting: Boolean): Int =
    when {
        error.remedy == Remedy.InstallComponent -> R.string.state_installing_gallery_dl
        error.tool == Tool.GalleryDl -> R.string.state_updating_gallery_dl
        isWaiting -> R.string.state_updating_yt_dlp_later
        else -> R.string.state_updating_yt_dlp
    }

/** For example "12 MB". No line ends between the number and its unit. */
fun Long.toSizeText(context: Context): String =
    Formatter.formatShortFileSize(context, this).replace(' ', '\u00A0')
