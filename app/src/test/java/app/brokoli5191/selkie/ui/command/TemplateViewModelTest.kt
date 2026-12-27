package app.brokoli5191.selkie.ui.command

import app.brokoli5191.selkie.database.FakeCommandDao
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TemplateViewModelTest {
    private val songs = CommandTemplate(1, "Songs", "-x")
    private val covers = CommandTemplate(2, "Covers", "--write-thumbnail")
    private val commands = FakeCommandDao(songs, covers)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun runTemplateTest(test: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        test()
    }

    private suspend fun templates() = commands.templates().first()

    @Test
    fun `reads the template first`() = runTemplateTest {
        val viewModel = TemplateViewModel(2, commands)
        assertNull(viewModel.saved.value)

        runCurrent()

        assertEquals(covers, viewModel.saved.value)
    }

    @Test
    fun `changes the template that it has read`() = runTemplateTest {
        val viewModel = TemplateViewModel(2, commands)
        runCurrent()

        viewModel.save(" Pictures ", "yt-dlp --write-thumbnail \\\n--skip-download\n")
        runCurrent()

        assertEquals(
            listOf(songs, CommandTemplate(2, "Pictures", "--write-thumbnail \n--skip-download")),
            templates(),
        )
        assertTrue(viewModel.isDone.value)
    }

    @Test
    fun `saves a new template once`() = runTemplateTest {
        val viewModel = TemplateViewModel(0, commands)
        assertFalse(viewModel.isDone.value)

        repeat(2) { viewModel.save("New", "-F") }
        runCurrent()

        assertEquals(listOf(songs, covers, CommandTemplate(3, "New", "-F")), templates())
    }

    @Test
    fun `what somebody writes survives the end of the template`() = runTemplateTest {
        commands.deleteTemplates(listOf(2))
        val viewModel = TemplateViewModel(2, commands)
        runCurrent()

        viewModel.save("Covers", "--write-thumbnail")
        runCurrent()

        assertEquals(listOf("Songs", "Covers"), templates().map { it.name })
    }

    @Test
    fun `deletes only this one`() = runTemplateTest {
        val viewModel = TemplateViewModel(2, commands)
        runCurrent()

        viewModel.delete()
        runCurrent()

        assertEquals(listOf(songs), templates())
        assertTrue(viewModel.isDone.value)
    }

    @Test
    fun `offers every shortcut once`() = runTemplateTest {
        listOf("-k", "-F", "-k").forEach { commands.add(OptionShortcut(option = it)) }
        val viewModel = TemplateViewModel(0, commands)

        assertEquals(listOf("-k", "-F"), viewModel.shortcuts.first { it.isNotEmpty() })
    }
}
