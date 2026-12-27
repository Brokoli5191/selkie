package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.ui.fakeSettings
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {
    private object Sample : SettingGroup() {
        val Switch = switch("switch", true)
        val Number = number("number", 8)
        val Text = text("text", "default")
        val Choice = choice("choice", ThemeMode.Dark)
    }

    private val stored = mutableMapOf<String, String>()
    private val settings = fakeSettings(stored)

    @Test
    fun `a setting has its default until somebody changes it`() {
        assertTrue(settings[Sample.Switch])
        assertEquals(8, settings[Sample.Number])
        assertEquals("default", settings[Sample.Text])
        assertEquals(ThemeMode.Dark, settings[Sample.Choice])
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `a setting stays as it was chosen`() {
        settings[Sample.Switch] = false
        settings[Sample.Number] = 3
        settings[Sample.Text] = ""
        settings[Sample.Choice] = ThemeMode.Light

        val next = fakeSettings(stored)

        assertFalse(next[Sample.Switch])
        assertEquals(3, next[Sample.Number])
        assertEquals("", next[Sample.Text])
        assertEquals(ThemeMode.Light, next[Sample.Choice])
    }

    @Test
    fun `text that makes no sense counts as the default`() {
        stored += mapOf("switch" to "maybe", "number" to "many", "choice" to "Neon")

        assertTrue(settings[Sample.Switch])
        assertEquals(8, settings[Sample.Number])
        assertEquals(ThemeMode.Dark, settings[Sample.Choice])
        assertFalse(Sample.Switch.accepts("maybe"))
        assertFalse(Sample.Number.accepts("many"))
        assertFalse(Sample.Choice.accepts("Neon"))
        assertTrue(Sample.Choice.accepts("Light"))
    }

    @Test
    fun `whoever listens hears of a change once`() = runTest {
        val heard = mutableListOf<Int>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            settings.flow(Sample.Number).toList(heard)
        }

        settings[Sample.Number] = 4
        settings[Sample.Switch] = false
        settings[Sample.Number] = 4
        settings[Sample.Number] = 5

        assertEquals(listOf(8, 4, 5), heard)
    }

    @Test
    fun `settings can move to another phone`() {
        val there = mutableMapOf("number" to "3", "choice" to "Dark", "else" to "1")
        val other = fakeSettings(there)
        settings[Sample.Switch] = false
        settings[Sample.Choice] = ThemeMode.Light

        val texts = settings.textsOf(Sample.all)
        other.replace(Sample.all, texts)

        assertEquals(mapOf("switch" to "false", "choice" to "Light"), texts)
        // A setting that nobody has changed follows the default, whatever that will be.
        assertEquals(mapOf("switch" to "false", "choice" to "Light", "else" to "1"), there.toMap())
    }

    @Test
    fun `nonsense from another phone counts as the default`() {
        settings[Sample.Number] = 3

        settings.replace(Sample.all, mapOf("number" to "many", "text" to "new", "switch" to "7"))

        assertEquals(mapOf("text" to "new"), stored.toMap())
    }

    @Test
    fun `whoever listens hears of many changes once`() = runTest {
        val heard = mutableListOf<Pair<Int, String>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            combine(settings.flow(Sample.Number), settings.flow(Sample.Text), ::Pair).toList(heard)
        }

        settings.replace(Sample.all, mapOf("number" to "4", "text" to "new"))

        assertEquals(8 to "default", heard.first())
        assertEquals(4 to "new", heard.last())
        assertEquals(4, settings[Sample.Number])
    }

    @Test
    fun `every setting of a group is in the list`() {
        assertEquals(listOf("switch", "number", "text", "choice"), Sample.all.map { it.key })
        assertNull(Appearance.all.groupBy { it.key }.values.find { it.size > 1 })
    }

    @Test
    fun `every default can be stored`() {
        Appearance.all.forEach { setting -> assertTrue(setting.key, setting.canKeepDefault()) }
    }

    private fun <T> Setting<T>.canKeepDefault() =
        accepts(write(default)) && read(write(default)) == default
}
