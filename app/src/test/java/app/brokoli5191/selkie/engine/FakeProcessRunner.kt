package app.brokoli5191.selkie.engine

import java.io.File

/** Plays a program. [answer] gets the command and can print lines before it returns. */
class FakeProcessRunner(
    private val answer:
        suspend (command: List<String>, onLine: (String) -> Boolean) -> ProcessOutput,
) : ProcessRunner {
    val commands = mutableListOf<List<String>>()
    val environments = mutableListOf<Map<String, String>>()
    val directories = mutableListOf<File?>()

    override suspend fun run(
        command: List<String>,
        environment: Map<String, String>,
        answer: ((String) -> Unit)?,
        directory: File?,
        onLine: (String) -> Boolean,
    ): ProcessOutput {
        commands += command
        environments += environment
        directories += directory
        val output = this.answer(command, onLine)
        if (answer == null) return output
        output.stdout.lines().forEach(answer)
        return output.copy(stdout = "")
    }
}
