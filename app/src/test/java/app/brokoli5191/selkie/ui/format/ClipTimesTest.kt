package app.brokoli5191.selkie.ui.format

import app.brokoli5191.selkie.download.VideoClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipTimesTest {
    @Test
    fun `digits come in from the right as on a stopwatch`() {
        assertEquals("0:00", timeInput(""))
        assertEquals("0:01", timeInput("1"))
        assertEquals("0:13", timeInput("0:013"))
        assertEquals("1:30", timeInput("0:130"))
        assertEquals("1:02:03", timeInput("10203"))
        assertEquals("12:34:56", timeInput("123456"))
    }

    @Test
    fun `takes away the last digit when somebody deletes`() {
        assertEquals("0:13", timeInput("1:3"))
        assertEquals("0:01", timeInput("0:1"))
        assertEquals("0:00", timeInput("0:0"))
    }

    @Test
    fun `takes times from elsewhere as they are`() {
        assertEquals("1:05:09", timeInput("01:05:09"))
        assertEquals("1:05", timeInput(" 1:05 min"))
        assertEquals("0:00", timeInput("half past"))
    }

    @Test
    fun `leaves out digits that make no sense`() {
        assertEquals("999:59:59", timeInput("99959591234"))
    }

    @Test
    fun `writes seconds and reads them again`() {
        val times =
            mapOf(0 to "0:00", 9 to "0:09", 90 to "1:30", 3600 to "1:00:00", 3909 to "1:05:09")

        times.forEach { (seconds, time) ->
            assertEquals(time, timeInput(seconds))
            assertEquals(seconds, secondsOf(time))
        }
        assertEquals(90, secondsOf("0:90"))
        assertEquals(359_999, secondsOf(timeInput(359_999)))
    }

    @Test
    fun `says what is wrong with a clip`() {
        assertNull(VideoClip(0, 100).problemIn(100))
        assertNull(VideoClip(99, 100).problemIn(100))
        assertEquals(ClipProblem.EndsAfterVideo, VideoClip(0, 101).problemIn(100))
        assertEquals(ClipProblem.StartsAfterVideo, VideoClip(100, 101).problemIn(100))
        assertEquals(ClipProblem.EndsBeforeStart, VideoClip(50, 50).problemIn(100))
        assertEquals(ClipProblem.EndsBeforeStart, VideoClip(50, 20).problemIn(100))
    }

    @Test
    fun `a slider never makes a clip without anything in it`() {
        assertEquals(VideoClip(10, 20), clipBetween(10.4f, 19.6f, 100))
        assertEquals(VideoClip(10, 11), clipBetween(10.1f, 10.2f, 100))
        assertEquals(VideoClip(99, 100), clipBetween(100f, 100f, 100))
        assertEquals(VideoClip(0, 1), clipBetween(0f, 0f, 100))
    }
}
