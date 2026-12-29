package app.brokoli5191.selkie.database

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteFullException
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.ui.command.TemplateViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DatabaseWritesTest {
    private var said = 0
    private val writes = DatabaseWrites { said++ }

    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `says that the phone is full and goes on`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))

        assertNull(writes.unlessFull { throw SQLiteFullException("database or disk is full") })
        assertNull(writes.unlessFull { throw SQLiteDiskIOException("disk I/O error") })
        assertEquals(2, said)
        assertEquals("written", writes.unlessFull { "written" })

        val other = runCatching { writes.unlessFull { throw SQLiteConstraintException() } }
        assertTrue("$other", other.exceptionOrNull() is SQLiteConstraintException)
        assertEquals(2, said)
    }

    @Test
    fun `a command can be saved as soon as there is space for it`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val saved = FakeCommandDao()
        var isFull = true
        val commands =
            object : CommandDao by saved {
                override suspend fun save(template: CommandTemplate): Long {
                    if (isFull) throw SQLiteFullException("database or disk is full")
                    return saved.save(template)
                }
            }
        val viewModel = TemplateViewModel(0, commands, writes)

        viewModel.save("New", "-F")
        runCurrent()
        assertEquals(1, said)
        assertFalse("The page stays", viewModel.isDone.value)

        isFull = false
        viewModel.save("New", "-F")
        runCurrent()
        assertTrue(viewModel.isDone.value)
        assertEquals(listOf("New"), saved.templates().first().map { it.name })
    }
}
