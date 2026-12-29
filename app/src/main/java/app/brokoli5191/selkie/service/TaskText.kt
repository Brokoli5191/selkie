package app.brokoli5191.selkie.service

import android.content.Context
import android.text.format.DateFormat
import android.text.format.Formatter
import android.view.View
import androidx.annotation.StringRes
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.BreakStatus
import app.brokoli5191.selkie.download.Consent
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.links.forDisplay
import java.text.NumberFormat
import java.util.Date

/** The best name for a task that is known so far. */
val Task.title: String
    get() =
        when (val job = job) {
            is Task.Job.Command -> job.template.name
            else -> preferences?.title.orEmpty().ifEmpty { info.title }.ifEmpty { url.forDisplay }
        }

/** What a task does that is [TaskState.Downloading]. */
val Task.downloadingText: Int
    @StringRes
    get() =
        when (recording) {
            Task.Recording.Running -> R.string.state_recording
            Task.Recording.Stopped -> R.string.state_almost_done
            null -> R.string.status_downloading
        }

/** What a task does at the moment, or null if the numbers of the download say more. */
val Progress.text: Int?
    @StringRes
    get() =
        when (stage) {
            Progress.Stage.Downloading -> null
            Progress.Stage.Waiting -> R.string.state_waiting_for_stream
            // There is a number as long as more videos of the same post follow.
            Progress.Stage.Processing -> R.string.state_almost_done.takeIf { fraction == null }
            Progress.Stage.SettingUp -> R.string.welcome_setting_up
        }

/** Why a task waits, or what to do about it. */
val TaskState.Reason.message: Int
    @StringRes
    get() =
        when (this) {
            TaskState.Reason.Offline -> R.string.state_waiting_for_network
            TaskState.Reason.WifiLogin,
            TaskState.Reason.WifiLoginOrMobileData -> R.string.state_wifi_login
            TaskState.Reason.MobileData -> R.string.state_waiting_for_wifi
            TaskState.Reason.MeteredWifi -> R.string.state_metered_wifi
            TaskState.Reason.MeteredVpn -> R.string.state_metered_vpn
            TaskState.Reason.NoAnswer -> R.string.state_no_answer
        }

/** The label of the button next to [message]. */
val Consent.label: Int
    @StringRes
    get() =
        when (this) {
            Consent.MobileData -> R.string.use_mobile_data
            Consent.MeteredWifi -> R.string.use_anyway
        }

/** Which website needs a break. */
fun BreakStatus.title(texts: Context): String =
    texts.getString(R.string.website_needs_break, websiteBreak.website)

/**
 * When it goes on there.
 *
 * @param isShort for a notification, where the first line has to say it
 */
fun BreakStatus.message(texts: Context, isShort: Boolean = false): String =
    when (stage) {
        BreakStatus.Stage.Resting ->
            texts.getString(
                if (isShort) R.string.break_until else R.string.website_needs_break_msg,
                DateFormat.getTimeFormat(texts).format(Date(websiteBreak.until)),
            )

        BreakStatus.Stage.WaitingForPlace -> texts.getString(R.string.break_needs_place)
        BreakStatus.Stage.Trying -> texts.getString(R.string.break_is_tested)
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

/** Several things in one line, for example "Video, 84 MB". */
fun List<String>.joined(context: Context): String =
    joined(
        separator = context.getString(R.string.list_separator),
        isMirrored = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL,
    )

/**
 * @param separator not all languages have the same comma
 * @param isMirrored whether one reads from right to left. Latin letters and numbers in between go
 *   the other way, so every part needs marks around it, or the commas end up in the wrong places.
 */
fun List<String>.joined(separator: String, isMirrored: Boolean): String =
    if (isMirrored) joinToString(separator) { "$ISOLATE$it$END_OF_ISOLATE" }
    else joinToString(separator)

private const val ISOLATE = '\u2068'
private const val END_OF_ISOLATE = '\u2069'

/** For example "40 %". */
fun Float.toPercentText(context: Context): String =
    NumberFormat.getPercentInstance(context.resources.configuration.locales[0])
        .format(toPercent() / 100.0)

/** In whole percents. There are a hundred of them only when nothing is missing any more. */
fun Float.toPercent(): Int = (this * 100 + ALMOST_NOTHING).toInt().coerceIn(0, 100)

/** What some fractions are too small by, for example that of 53 percent. */
private const val ALMOST_NOTHING = 0.001f

/** The length of a video as players write it, for example "1:12:40". */
fun Int.toLengthText(context: Context): String {
    val locale = context.resources.configuration.locales[0]
    val minutes = this / 60 % 60
    val seconds = this % 60
    return if (this < ONE_HOUR) String.format(locale, "%d:%02d", minutes, seconds)
    else String.format(locale, "%d:%02d:%02d", this / ONE_HOUR, minutes, seconds)
}

private const val ONE_HOUR = 60 * 60

/** For example "12 MB". No line ends between the number and its unit. */
fun Long.toSizeText(context: Context): String =
    Formatter.formatShortFileSize(context, this).replace(' ', '\u00A0')
