package app.brokoli5191.selkie.download

/** Passes every task on to the runner that knows how to do its job. */
class JobRunner(private val media: TaskRunner, private val commands: TaskRunner) : TaskRunner {

    override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result =
        runnerFor(task).run(task, updates)

    override suspend fun cleanUp(task: Task) = runnerFor(task).cleanUp(task)

    private fun runnerFor(task: Task) =
        when (task.job) {
            is Task.Job.Media -> media
            is Task.Job.Command -> commands
        }
}
