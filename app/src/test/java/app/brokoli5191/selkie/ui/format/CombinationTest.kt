package app.brokoli5191.selkie.ui.format

import app.brokoli5191.selkie.ui.format.FormatSamples.both
import app.brokoli5191.selkie.ui.format.FormatSamples.picture
import app.brokoli5191.selkie.ui.format.FormatSamples.sound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CombinationTest {
    private val small = picture("small", 720, "avc1", 40.0).toOption()!!
    private val large = picture("large", 1080, "avc1", 80.0).toOption()!!
    private val english = sound("english", 128.0, "opus", 5.0).toOption()!!
    private val german = sound("german", 128.0, "opus", 6.0).toOption()!!
    private val complete = both("complete", 360, 20.0).toOption()!!

    /** What is chosen after a tap on each of [options], one after the other. */
    private fun Combination.after(vararg options: FormatOption) =
        options.fold(this) { chosen, option -> chosen.choose(option, usualSound = english) }.ids

    private val nothing = Combination()

    @Test
    fun `a video brings the usual sound with it`() {
        assertEquals(listOf("large", "english"), nothing.after(large))
        assertEquals(listOf("large", "english"), Combination(complete).after(large))
    }

    @Test
    fun `a video keeps the sound that was chosen before`() {
        assertEquals(listOf("large", "german"), nothing.after(german, large))
        assertEquals(listOf("small", "german"), nothing.after(german, large, small))
    }

    @Test
    fun `a video can have several sounds`() {
        assertEquals(listOf("large", "english", "german"), nothing.after(large, german))
        assertEquals(listOf("large", "german"), nothing.after(large, german, english))
    }

    @Test
    fun `without a video there is only one sound`() {
        assertEquals(listOf("german"), nothing.after(english, german))
        assertEquals(listOf("german"), Combination(complete).after(german))
        assertFalse(Combination(german).takesSeveralSounds)
    }

    @Test
    fun `a second tap on a video changes nothing`() {
        assertEquals(listOf("large", "german"), nothing.after(german, large, large))
        assertEquals(listOf("large"), nothing.after(large, english, large))
    }

    @Test
    fun `the video can be left out`() {
        assertEquals(
            listOf("german"),
            Combination(large, german, english).withoutVideo(english).ids,
        )
        assertEquals(listOf("english"), Combination(large).withoutVideo(english).ids)
        assertEquals(listOf("english"), Combination(complete).withoutVideo(english).ids)
        assertEquals(listOf("german"), Combination(german).withoutVideo(english).ids)

        assertTrue(Combination(german).isOnlySound)
        assertFalse(Combination(large, german).isOnlySound)
        assertFalse(Combination(complete).isOnlySound)
        assertFalse(nothing.isOnlySound)
    }

    @Test
    fun `a video can be silent and stays so`() {
        assertEquals(listOf("large"), nothing.after(large, english))
        assertEquals(listOf("small"), nothing.after(large, english, small))
        assertTrue(Combination(large).isSilent)
        assertFalse(Combination(large, english).isSilent)
        assertFalse(Combination(complete).isSilent)
        assertFalse(nothing.isSilent)
    }

    @Test
    fun `a format with both stands alone`() {
        assertEquals(listOf("complete"), nothing.after(large, german, complete))
    }

    @Test
    fun `a format that is alone cannot be taken away`() {
        assertEquals(listOf("complete"), Combination(complete).after(complete))
        assertEquals(listOf("german"), Combination(german).after(german))
    }

    @Test
    fun `a video without any sound on the website is chosen alone`() {
        assertEquals(listOf("large"), nothing.choose(large, usualSound = null).ids)
    }

    @Test
    fun `adds up the sizes if all of them are known`() {
        assertEquals(91_000_000L, Combination(large, english, german).size)
        assertNull(Combination(large, sound("unknown", 128.0, "opus").toOption()!!).size)
        assertNull(nothing.size)
    }
}
