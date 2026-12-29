package app.brokoli5191.selkie.ui.text

import android.icu.text.DateIntervalFormat
import android.icu.text.MeasureFormat
import android.icu.util.DateInterval
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.BreakStatus
import app.brokoli5191.selkie.download.Shortage
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.links.host
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.service.advice
import app.brokoli5191.selkie.service.downloadingText
import app.brokoli5191.selkie.service.headline
import app.brokoli5191.selkie.service.joined
import app.brokoli5191.selkie.service.message
import app.brokoli5191.selkie.service.title
import app.brokoli5191.selkie.service.toLengthText
import app.brokoli5191.selkie.service.toPercentText
import app.brokoli5191.selkie.service.toSizeText
import app.brokoli5191.selkie.service.updateText
import java.util.Locale

/** The language that the app speaks, which can be another one than that of the phone. */
private val locale: Locale
    @Composable @ReadOnlyComposable get() = LocalConfiguration.current.locales[0]

@get:StringRes
val MediaType.label: Int
    get() =
        when (this) {
            MediaType.Video -> R.string.video
            MediaType.Audio -> R.string.audio
            MediaType.Image -> R.string.images
        }

/** Several things in one line, for example "Video, 84 MB". */
@Composable
@ReadOnlyComposable
fun List<String>.joined(): String =
    joined(
        separator = stringResource(R.string.list_separator),
        isMirrored = LocalLayoutDirection.current == LayoutDirection.Rtl,
    )

/** A number in the digits of the language. */
@Composable
@ReadOnlyComposable
fun numberText(number: Int): String = String.format(locale, "%d", number)

/** What to do about it, or why nobody can do anything. */
@Composable
@ReadOnlyComposable
fun TaskError.advice(isNewest: Boolean): String? = advice(isNewest, LocalContext.current)

/** What went wrong, or how much is there if a part of it has worked. */
@Composable @ReadOnlyComposable fun TaskError.headline(): String = headline(LocalContext.current)

/** Which website needs a break. */
@Composable @ReadOnlyComposable fun BreakStatus.title(): String = title(LocalContext.current)

/** When it goes on there. */
@Composable @ReadOnlyComposable fun BreakStatus.message(): String = message(LocalContext.current)

/** For example "40 %". */
@Composable
@ReadOnlyComposable
fun percentText(fraction: Float): String = fraction.toPercentText(LocalContext.current)

/** For example "84 MB". */
@Composable
@ReadOnlyComposable
fun sizeText(bytes: Long): String = bytes.toSizeText(LocalContext.current)

/** The length of a video as players write it, for example "1:12:40". */
@Composable
@ReadOnlyComposable
fun lengthText(seconds: Int): String = seconds.toLengthText(LocalContext.current)

/**
 * A day, for example "December 27, 2026". The language of the app decides about names and order.
 * Android's DateUtils would take that of the phone.
 *
 * @param time in milliseconds since 1970
 * @param parts what is written, see [DateIntervalFormat]
 */
@Composable
@ReadOnlyComposable
fun dateText(time: Long, parts: String = "yMMMMd"): String =
    DateIntervalFormat.getInstance(parts, locale).format(DateInterval(time, time))

/** For example "December 27, 2026, 9:14 PM". */
@Composable
@ReadOnlyComposable
fun momentText(time: Long): String {
    // The clock at the top of the screen is right above it, and that belongs to the phone.
    val hours = if (DateFormat.is24HourFormat(LocalContext.current.applicationContext)) "H" else "h"
    return dateText(time, "yMMMMd${hours}m")
}

/** For example "2 min" or "1 hr, 20 min". Nobody needs the seconds if there are minutes. */
@Composable
@ReadOnlyComposable
fun timeText(
    seconds: Int,
    width: MeasureFormat.FormatWidth = MeasureFormat.FormatWidth.SHORT,
): String {
    val minutes = (seconds + 30) / 60
    val parts =
        when {
            seconds < 60 -> listOf(Measure(seconds, MeasureUnit.SECOND))
            minutes < 60 -> listOf(Measure(minutes, MeasureUnit.MINUTE))
            minutes % 60 == 0 -> listOf(Measure(minutes / 60, MeasureUnit.HOUR))
            else ->
                listOf(
                    Measure(minutes / 60, MeasureUnit.HOUR),
                    Measure(minutes % 60, MeasureUnit.MINUTE),
                )
        }
    return MeasureFormat.getInstance(locale, width)
        .formatMeasures(*parts.toTypedArray())
        .replace(BEFORE_UNIT, "\u00A0")
}

/** For example "2 min left". Null from one day on, because then it is only a guess. */
@Composable
@ReadOnlyComposable
fun timeLeftText(seconds: Int): String? =
    if (seconds < ONE_DAY) stringResource(R.string.time_left, timeText(seconds)) else null

private const val ONE_DAY = 24 * 60 * 60

/** A line must not end between a number and its unit. */
private val BEFORE_UNIT = Regex("(?<=\\p{Nd}) (?=\\p{L})")

@Composable
@ReadOnlyComposable
fun addImagesText(count: Int): String =
    if (count == 1) stringResource(R.string.add_image)
    else pluralStringResource(R.plurals.add_images, count, count)

/** What a download is and how large, for example "Video, 84 MB". */
@Composable @ReadOnlyComposable fun HistoryEntry.summary(): String = summary(types, size, missing)

/** What there is to say about a task that is not running. */
@Composable
@ReadOnlyComposable
fun Task.status(): String =
    when (val state = state) {
        // The heading above them says already that they wait.
        TaskState.Queued -> info.uploader.ifEmpty { url.host }
        is TaskState.WaitingForSpace -> state.missingText() ?: info.uploader.ifEmpty { url.host }
        TaskState.LookingUp -> stringResource(R.string.status_fetching_video_info)
        TaskState.Downloading -> stringResource(downloadingText)
        is TaskState.Updating -> stringResource(updateText(state.error, state.isWaiting))
        is TaskState.WaitingForNetwork -> stringResource(state.reason.message)
        is TaskState.Canceled -> state.status()
        is TaskState.Failed -> state.error.headline()
        is TaskState.Completed -> summary(types, size, state.missing)
    }

/** For example "Needs 1.2 GB more", or null if nobody knows how much it is. */
@Composable
@ReadOnlyComposable
fun TaskState.WaitingForSpace.missingText(): String? {
    val text = if (isOnCard) R.string.space_missing_on_card else R.string.space_missing
    return missing?.let { stringResource(text, sizeText(it)) }
}

/** For example "This needs about 8.4 GB until it is done. Only 1.1 GB are free." */
@Composable
@ReadOnlyComposable
fun Shortage.text(): String {
    val text = if (isOnCard) R.string.too_little_space_on_card else R.string.too_little_space
    return stringResource(text, sizeText(needed), sizeText(free))
}

@Composable
@ReadOnlyComposable
private fun TaskState.Canceled.status(): String {
    val fraction = fraction
    return when {
        fraction == null && isInterrupted -> stringResource(R.string.state_interrupted)
        fraction == null -> stringResource(R.string.status_canceled)
        isInterrupted -> stringResource(R.string.state_interrupted_at, percentText(fraction))
        else -> stringResource(R.string.state_canceled_at, percentText(fraction))
    }
}

@Composable
@ReadOnlyComposable
private fun summary(types: Set<MediaType>, size: Long?, missing: Int): String {
    val names = MediaType.entries.filter { it in types }.map { stringResource(it.label) }
    val numbers =
        listOfNotNull(
            size?.let { sizeText(it) },
            pluralStringResource(R.plurals.missing_count, missing, missing).takeIf { missing > 0 },
        )
    return (names + numbers).joined().ifEmpty { stringResource(R.string.status_completed) }
}

/** Why downloads wait, as a sentence for where nothing else shows that they do. */
@get:StringRes
val TaskState.Reason.announcement: Int
    get() =
        when (this) {
            TaskState.Reason.WifiLogin,
            TaskState.Reason.WifiLoginOrMobileData -> R.string.downloads_wait_for_wifi_login
            TaskState.Reason.MobileData -> R.string.downloads_wait_for_wifi
            TaskState.Reason.MeteredWifi -> R.string.downloads_wait_in_metered_wifi
            TaskState.Reason.MeteredVpn -> R.string.downloads_wait_behind_metered_vpn
            TaskState.Reason.Offline,
            TaskState.Reason.NoAnswer -> message
        }
