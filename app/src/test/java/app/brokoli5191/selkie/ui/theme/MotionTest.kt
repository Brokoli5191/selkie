package app.brokoli5191.selkie.ui.theme

import app.brokoli5191.selkie.settings.AnimationLevel
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.ui.fakeSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class MotionTest {
    private val settings = fakeSettings()

    @Test
    fun `motion follows the setting and the one of Android`() {
        assertEquals(Motion.Full, motion(AnimationLevel.System, systemScale = 1f))
        assertEquals(Motion.None, motion(AnimationLevel.System, systemScale = 0f))
        assertEquals(Motion.Full, motion(AnimationLevel.Full, systemScale = 0f))
        assertEquals(Motion.Reduced, motion(AnimationLevel.Reduced, systemScale = 1f))
        assertEquals(Motion.None, motion(AnimationLevel.Reduced, systemScale = 0f))
        assertEquals(Motion.None, motion(AnimationLevel.Off, systemScale = 1f))
    }

    @Test
    fun `components of other libraries follow as well`() {
        assertEquals(1f, speed(AnimationLevel.System, systemScale = 1f))
        assertEquals(0.5f, speed(AnimationLevel.System, systemScale = 0.5f))
        assertEquals(0f, speed(AnimationLevel.System, systemScale = 0f))
        assertEquals(1f, speed(AnimationLevel.Full, systemScale = 0f))
        assertEquals(0.5f, speed(AnimationLevel.Full, systemScale = 0.5f))
        assertEquals(1f, speed(AnimationLevel.Reduced, systemScale = 1f))
        assertEquals(0f, speed(AnimationLevel.Off, systemScale = 1f))
    }

    private fun speed(level: AnimationLevel, systemScale: Float): Float {
        settings[Appearance.Animations] = level
        return MotionSpeed(settings) { systemScale }.scaleFactor
    }
}
