package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.ui.fakeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ThisPhoneTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `what was only true for the phone before is gone after the move`() {
        val mark = folder.root.resolve("mark")
        val settings = fakeSettings()
        settings[Memory.WasWelcomed] = true
        settings[Memory.SavedLinks] = listOf("https://example.com/1")
        settings[Memory.SkippedApp] = "1.1.0"
        settings[Appearance.Theme] = ThemeMode.Dark
        settings[Memory.AskedForNotifications] = true
        Tool.entries.forEach { settings[Memory.lastUpdate(it)] = 5 }

        settings.forgetOtherPhone(mark)

        assertTrue(settings[Memory.WasWelcomed])
        assertEquals(listOf("https://example.com/1"), settings[Memory.SavedLinks])
        assertEquals("1.1.0", settings[Memory.SkippedApp])
        assertEquals(ThemeMode.Dark, settings[Appearance.Theme])
        assertEquals(false, settings[Memory.AskedForNotifications])
        Tool.entries.forEach { assertEquals(0L, settings[Memory.lastUpdate(it)]) }
    }

    @Test
    fun `nothing is forgotten when Selkie starts again`() {
        val mark = folder.root.resolve("mark")
        val settings = fakeSettings()
        settings.forgetOtherPhone(mark)
        settings[Memory.AppCheck] = 7

        settings.forgetOtherPhone(mark)

        assertEquals(7L, settings[Memory.AppCheck])
    }
}
