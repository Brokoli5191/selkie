package app.brokoli5191.selkie.ui.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/** @param kilobytes how many kilobytes per second are one of it */
enum class SpeedUnit(val kilobytes: Int, @get:StringRes val label: Int) {
    Kilobytes(1, R.string.speed_kilobytes),
    Megabytes(1000, R.string.speed_megabytes);

    /** Writes a speed in this unit, for example "2.5". */
    fun format(kilobytes: Int, locale: Locale): String =
        NumberFormat.getNumberInstance(locale)
            .apply {
                isGroupingUsed = false
                maximumFractionDigits = 3
            }
            .format(BigDecimal(kilobytes).divide(BigDecimal(this.kilobytes)))

    companion object {
        fun fitting(kilobytes: Int): SpeedUnit =
            if (kilobytes < Megabytes.kilobytes) Kilobytes else Megabytes
    }
}

/** What somebody has written as a speed limit. */
sealed interface SpeedEntry {
    /** Nothing was written, so there is no limit. */
    data object Unlimited : SpeedEntry

    /** @param kilobytes per second */
    data class Limit(val kilobytes: Int) : SpeedEntry

    enum class Problem(@get:StringRes val message: Int) : SpeedEntry {
        NotANumber(R.string.speed_not_a_number),
        TooLow(R.string.speed_too_low),
        TooHigh(R.string.speed_too_high),
    }

    companion object {
        /** The highest speed that can be set, in kilobytes per second. */
        private const val HIGHEST = 1_000_000

        fun of(text: String, unit: SpeedUnit): SpeedEntry {
            if (text.isBlank()) return Unlimited
            val number = text.toNumber() ?: return Problem.NotANumber
            val kilobytes = (number * BigDecimal(unit.kilobytes)).setScale(0, RoundingMode.HALF_UP)
            return when {
                kilobytes < BigDecimal.ONE -> Problem.TooLow
                kilobytes > BigDecimal(HIGHEST) -> Problem.TooHigh
                else -> Limit(kilobytes.toInt())
            }
        }

        /** Keyboards write digits and the decimal point in the way of their language. */
        private fun String.toNumber(): BigDecimal? {
            val plain =
                trim()
                    .map {
                        when {
                            it.isDigit() -> it.digitToInt().digitToChar()
                            it == ',' || it == '٫' -> '.'
                            else -> it
                        }
                    }
                    .joinToString("")
            return if (NUMBER.matches(plain)) plain.toBigDecimalOrNull() else null
        }

        private val NUMBER = Regex("""\d{1,12}(?:\.\d{0,12})?|\.\d{1,12}""")
    }
}

/** For example "2.5 MB/s". */
@Composable
@ReadOnlyComposable
fun speedLimitText(kilobytes: Int, locale: Locale): String {
    val unit = SpeedUnit.fitting(kilobytes)
    return "${unit.format(kilobytes, locale)}\u00A0${stringResource(unit.label)}"
}
