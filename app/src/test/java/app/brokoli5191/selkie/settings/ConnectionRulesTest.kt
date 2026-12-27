package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.ui.fakeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionRulesTest {
    private val settings = fakeSettings()

    @Test
    fun `aria2c is not used together with a SOCKS proxy`() {
        settings[Connection.Aria2c] = true
        settings[Connection.Proxy] = " SOCKS5h://localhost:9050"
        assertTrue(settings.usesAria2c)

        settings[Connection.UseProxy] = true
        assertFalse(settings.canUseAria2c)
        assertFalse(settings.usesAria2c)

        settings[Connection.Proxy] = "http://localhost:3128"
        assertTrue(settings.usesAria2c)

        settings[Connection.Aria2c] = false
        assertFalse(settings.usesAria2c)
        assertTrue(settings.canUseAria2c)
    }

    @Test
    fun `a speed limit counts for the whole download`() {
        settings[Connection.Fragments] = 12
        settings[Connection.MaxRate] = 500
        assertEquals(12, settings.parallelParts)

        settings[Connection.LimitRate] = true

        assertEquals(1, settings.parallelParts)
        assertEquals(12, settings[Connection.Fragments])
    }
}
