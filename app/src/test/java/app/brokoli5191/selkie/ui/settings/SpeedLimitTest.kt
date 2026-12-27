package app.brokoli5191.selkie.ui.settings

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedLimitTest {
    private fun kilobytes(text: String, unit: SpeedUnit = SpeedUnit.Kilobytes): Int? =
        (SpeedEntry.of(text, unit) as? SpeedEntry.Limit)?.kilobytes

    @Test
    fun `reads numbers in both units`() {
        assertEquals(500, kilobytes("500"))
        assertEquals(5_000, kilobytes(" 5 ", SpeedUnit.Megabytes))
        assertEquals(2_500, kilobytes("2.5", SpeedUnit.Megabytes))
        assertEquals(500, kilobytes(".5", SpeedUnit.Megabytes))
        assertEquals(2_000, kilobytes("2.", SpeedUnit.Megabytes))
    }

    @Test
    fun `reads numbers in the way of other languages`() {
        assertEquals(2_500, kilobytes("2,5", SpeedUnit.Megabytes))
        assertEquals(2_500, kilobytes("٢٫٥", SpeedUnit.Megabytes))
        assertEquals(12, kilobytes("१२"))
    }

    @Test
    fun `nothing means no limit`() {
        assertEquals(SpeedEntry.Unlimited, SpeedEntry.of("", SpeedUnit.Megabytes))
        assertEquals(SpeedEntry.Unlimited, SpeedEntry.of("  ", SpeedUnit.Kilobytes))
    }

    @Test
    fun `says what is wrong`() {
        for (text in listOf("fast", "2.5.1", "-3", "1e3", "5M", ".", "1 000")) {
            assertEquals(
                text,
                SpeedEntry.Problem.NotANumber,
                SpeedEntry.of(text, SpeedUnit.Megabytes),
            )
        }
        assertEquals(SpeedEntry.Problem.TooLow, SpeedEntry.of("0", SpeedUnit.Megabytes))
        assertEquals(SpeedEntry.Problem.TooLow, SpeedEntry.of("0.4", SpeedUnit.Kilobytes))
        assertEquals(SpeedEntry.Problem.TooHigh, SpeedEntry.of("1000.1", SpeedUnit.Megabytes))
        assertEquals(SpeedEntry.Problem.TooHigh, SpeedEntry.of("999999999999", SpeedUnit.Megabytes))
        assertEquals(1_000_000, kilobytes("1000", SpeedUnit.Megabytes))
    }

    @Test
    fun `writes a speed so that it can be read again`() {
        for (locale in listOf(Locale.ENGLISH, Locale.GERMAN, Locale.forLanguageTag("ar-EG"))) {
            for (speed in listOf(1, 999, 1_000, 2_500, 12_345, 1_000_000)) {
                val unit = SpeedUnit.fitting(speed)
                val text = unit.format(speed, locale)
                assertEquals("$text in $locale", speed, kilobytes(text, unit))
            }
        }
        assertEquals("2,5", SpeedUnit.Megabytes.format(2_500, Locale.GERMAN))
        assertEquals("999", SpeedUnit.fitting(999).format(999, Locale.ENGLISH))
        assertEquals("1", SpeedUnit.fitting(1_000).format(1_000, Locale.ENGLISH))
    }
}
