package app.brokoli5191.selkie.service

import android.content.Context
import android.text.format.Formatter
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.links.forDisplay

/** The best name for a task that is known so far. */
val Task.title: String
    get() =
        when (val job = job) {
            is Task.Job.Media ->
                job.preferences.title.ifEmpty { info.title }.ifEmpty { url.forDisplay }
            is Task.Job.Command -> job.template.name
        }

/** What went wrong, in general terms. */
val TaskError.Step.message: Int
    get() =
        when (this) {
            TaskError.Step.LookUp -> R.string.fetch_info_error_msg
            TaskError.Step.Download -> R.string.download_error_msg
        }

/** For example "12 MB". No line ends between the number and its unit. */
fun Long.toSizeText(context: Context): String =
    Formatter.formatShortFileSize(context, this).replace(' ', '\u00A0')
