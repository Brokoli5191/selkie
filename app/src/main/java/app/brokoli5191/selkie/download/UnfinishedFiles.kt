package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.Staging

/** The folder where a task collects its files. */
internal fun MediaLibrary.stagingOf(task: Task): Staging =
    staging(task.id, task.preferences?.hiddenFolder == true)

/** What there is already of tasks that are not done, in bytes. */
internal fun MediaLibrary.sizeSoFar(tasks: List<Task>): Long = tasks.sumOf { stagingOf(it).size }
