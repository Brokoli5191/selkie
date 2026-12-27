package app.brokoli5191.selkie.ui.format

import app.brokoli5191.selkie.download.VideoClip
import kotlin.math.roundToInt

/**
 * Turns what somebody types into a time. The digits come in from the right as on a stopwatch, so
 * nobody has to look for a colon: "130" becomes "1:30".
 */
fun timeInput(typed: CharSequence): String {
    val digits = typed.mapNotNull { it.digitToIntOrNull() }.dropWhile { it == 0 }.take(MAX_DIGITS)
    val padded = digits.joinToString("").padStart(MIN_DIGITS, '0')
    val seconds = padded.takeLast(2)
    val hoursAndMinutes = padded.dropLast(2)
    return listOf(hoursAndMinutes.dropLast(2), hoursAndMinutes.takeLast(2), seconds)
        .filter { it.isNotEmpty() }
        .joinToString(":")
}

/** Writes a time in the same way, for example "1:05:09". */
fun timeInput(seconds: Int): String {
    fun twoDigits(number: Int) = number.toString().padStart(2, '0')
    return timeInput(
        "${seconds / 3600}${twoDigits(seconds / 60 % 60)}${twoDigits(seconds % 60)}",
    )
}

/** @param time as [timeInput] writes it. "0:90" is fine and the same as "1:30". */
fun secondsOf(time: CharSequence): Int =
    time.split(':').fold(0) { seconds, part -> seconds * 60 + part.toInt() }

/** What is wrong with a clip. */
enum class ClipProblem {
    StartsAfterVideo,
    EndsAfterVideo,
    EndsBeforeStart,
}

/** @param length of the whole video in seconds */
fun VideoClip.problemIn(length: Int): ClipProblem? =
    when {
        start >= length -> ClipProblem.StartsAfterVideo
        end > length -> ClipProblem.EndsAfterVideo
        end <= start -> ClipProblem.EndsBeforeStart
        else -> null
    }

/** The clip between the two ends of a slider. It is at least one second long. */
fun clipBetween(start: Float, end: Float, length: Int): VideoClip {
    val first = start.roundToInt().coerceIn(0, length - 1)
    return VideoClip(first, end.roundToInt().coerceIn(first + 1, length))
}

private const val MIN_DIGITS = 3
/** Enough for 999 hours. */
private const val MAX_DIGITS = 7
