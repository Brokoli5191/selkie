package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.YtDlp

/** Plays yt-dlp. [answer] gets the arguments and can print lines before it returns. */
class FakeYtDlp(
    private val answer:
        suspend (arguments: List<String>, onLine: (String) -> Boolean) -> ProcessOutput,
) : YtDlp {
    val calls = mutableListOf<List<String>>()

    override suspend fun run(
        arguments: List<String>,
        onLine: (String) -> Boolean,
    ): ProcessOutput {
        calls += arguments
        return answer(arguments, onLine)
    }
}
