package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.YtDlp
import java.io.File

/** Plays yt-dlp. [answer] gets the arguments and can print lines before it returns. */
class FakeYtDlp(
    private val answer:
        suspend (arguments: List<String>, onLine: (String) -> Boolean) -> ProcessOutput,
) : YtDlp {
    val calls = mutableListOf<List<String>>()
    val directories = mutableListOf<File?>()

    override suspend fun run(
        arguments: List<String>,
        directory: File?,
        onLine: (String) -> Boolean,
    ): ProcessOutput {
        calls += arguments
        directories += directory
        return answer(arguments, onLine)
    }
}
