package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class JobRunnerTest {
    private class NamedRunner(private val name: String, private val calls: MutableList<String>) :
        TaskRunner {
        override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
            calls += "$name runs ${task.id}"
            return DONE
        }

        override suspend fun cleanUp(task: Task) {
            calls += "$name cleans up ${task.id}"
        }
    }

    private object NoUpdates : TaskRunner.Updates {
        override fun found(info: MediaInfo) = Unit

        override fun progress(progress: Progress) = Unit
    }

    @Test
    fun `every task gets to the runner for its job`() = runTest {
        val calls = mutableListOf<String>()
        val runner = JobRunner(NamedRunner("media", calls), NamedRunner("command", calls))
        val command = task(2).copy(job = Task.Job.Command(CommandTemplate(1, "Audio", "-x")))

        for (task in listOf(task(1), command)) {
            runner.run(task, NoUpdates)
            runner.cleanUp(task)
        }

        assertEquals(
            listOf("media runs 1", "media cleans up 1", "command runs 2", "command cleans up 2"),
            calls,
        )
    }
}
