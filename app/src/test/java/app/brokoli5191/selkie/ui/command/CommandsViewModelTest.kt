package app.brokoli5191.selkie.ui.command

import app.brokoli5191.selkie.backup.SealBackup
import app.brokoli5191.selkie.database.FakeCommandDao
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CommandsViewModelTest {
    private val songs = CommandTemplate(1, "Songs", "-x")
    private val covers = CommandTemplate(2, "Covers", "--write-thumbnail")
    private val commands = FakeCommandDao(songs, covers)
    private val viewModel by lazy { CommandsViewModel(commands) }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun runCommandTest(test: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        test()
    }

    private val templates: List<CommandTemplate>
        get() = viewModel.state.value!!.templates

    private val options: List<String>
        get() = viewModel.state.value!!.shortcuts.map(OptionShortcut::option)

    private fun TestScope.addShortcut(option: String) {
        viewModel.add(OptionShortcut(option = option))
        runCurrent()
    }

    @Test
    fun `has nothing to show until everything is read`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))

        assertNull(viewModel.state.value)
    }

    @Test
    fun `adds and deletes templates`() = runCommandTest {
        // Somebody taps twice.
        repeat(2) { viewModel.add(CommandTemplate(0, "Best sound", "-f ba")) }
        runCurrent()
        assertEquals(listOf(1, 2, 3), templates.map { it.id })

        viewModel.delete(setOf(1, 3))
        runCurrent()
        assertEquals(listOf(covers), templates)
    }

    @Test
    fun `adds a shortcut once and never an empty one`() = runCommandTest {
        addShortcut(" --no-mtime ")
        addShortcut("--no-mtime")
        addShortcut(" ")

        assertEquals(listOf("--no-mtime"), options)
    }

    // An import of Seal could bring the same one several times.
    @Test
    fun `shows a shortcut once and removes all of them`() = runCommandTest {
        repeat(2) { commands.add(OptionShortcut(it + 1L, "-k")) }
        runCurrent()
        assertEquals(listOf("-k"), options)

        viewModel.remove(viewModel.state.value!!.shortcuts.single())
        runCurrent()
        assertEquals(emptyList<String>(), options)
    }

    @Test
    fun `exports everything`() = runCommandTest {
        addShortcut("-k")

        val backup = SealBackup.read(viewModel.export())!!

        assertEquals(listOf(songs, covers), backup.templates)
        assertEquals(listOf("-k"), backup.shortcuts?.map(OptionShortcut::option))
    }

    @Test
    fun `exports only what is selected`() = runCommandTest {
        addShortcut("-k")

        val backup = SealBackup.read(viewModel.export(setOf(2)))!!

        assertEquals(SealBackup(listOf(covers), shortcuts = emptyList()), backup)
    }

    // Seal compared the templates that it had with themselves, and imported none.
    @Test
    fun `imports what is not there yet`() = runCommandTest {
        addShortcut("-k")
        val export =
            SealBackup(
                templates = listOf(songs, songs.copy(template = "-x -k"), covers.copy(id = 9)),
                shortcuts = listOf(OptionShortcut(1, "-k"), OptionShortcut(2, "-F")),
            )

        val imported = viewModel.import(export.write())
        runCurrent()

        assertEquals(Imported(templates = 1, shortcuts = 1), imported)
        assertEquals(listOf(songs, covers, CommandTemplate(3, "Songs", "-x -k")), templates)
        assertEquals(listOf("-k", "-F"), options)
    }

    @Test
    fun `an export can be imported twice without a difference`() = runCommandTest {
        val export = SealBackup(listOf(CommandTemplate(7, "New", "-F")), emptyList()).write()

        val imported = List(2) { async { viewModel.import(export) } }.awaitAll()
        runCurrent()

        assertEquals(setOf(Imported(1, 0), Imported(0, 0)), imported.toSet())
        assertEquals(listOf("Songs", "Covers", "New"), templates.map { it.name })
    }

    @Test
    fun `imports nothing from something else`() = runCommandTest {
        assertNull(viewModel.import(""))
        assertNull(viewModel.import("https://example.com/watch?v=1"))
        assertNull(viewModel.import("""{"downloadHistory": [{"videoTitle": "Otters"}]}"""))
        runCurrent()

        assertEquals(listOf(songs, covers), templates)
    }
}
