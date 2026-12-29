package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.Remedy
import org.junit.Assert.assertEquals
import org.junit.Test

class CommandRemedyTest {
    @Test
    fun `a command that the archive blocks can be run anyway`() {
        val error = TaskError.of(ErrorCategory.AlreadyInArchive, "archive", TaskError.Step.Download)
        val task =
            Task(
                "https://odd.test/x1",
                Task.Job.Command(CommandTemplate(1, "Song", "-x")),
                state = TaskState.Failed(error),
            )

        assertEquals(Remedy.DownloadAnyway, task.remedy)
    }
}
