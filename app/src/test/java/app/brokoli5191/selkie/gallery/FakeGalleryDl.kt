package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.engine.ProcessOutput
import kotlin.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow

/** Plays gallery-dl. [play] gets a [Run] and does what the real one would do. */
class FakeGalleryDl(private val play: suspend Run.() -> ProcessOutput) : GalleryDl {
    override val version = MutableStateFlow<String?>("1.32.23")
    val calls = mutableListOf<List<String>>()

    class Run(
        val arguments: List<String>,
        private val answer: ((String) -> Unit)?,
        private val onLine: (String) -> Boolean,
    ) {
        private val log = mutableListOf<String>()

        fun valueOf(option: String): String = arguments[arguments.indexOf(option) + 1]

        /** Prints JSON to stdout. */
        fun answer(json: String) = json.lines().forEach { checkNotNull(answer)(it) }

        fun print(line: String) {
            if (onLine(line)) log += line
        }

        fun end(exitCode: Int = 0) = ProcessOutput(exitCode, stderr = log.joinToString("\n"))
    }

    override suspend fun run(
        arguments: List<String>,
        limit: Duration,
        answer: ((String) -> Unit)?,
        onLine: (String) -> Boolean,
    ): ProcessOutput {
        if (version.value == null) throw GalleryDlMissingException()
        calls += arguments
        return Run(arguments, answer, onLine).play()
    }
}

/** What gallery-dl says about a post with these files. */
fun postJson(vararg extensions: String, page: String = "https://site.test/post/7"): String {
    val files = extensions.map {
        """[3, "https://cdn.test/$it", {"extension": "$it", "selkie_page": "$page"}]"""
    }
    val post = """[2, {"category": "tiktok", "id": "7", "title": "Garden", "author": "Mira"}]"""
    return (listOf(post) + files).joinToString(",\n", "[\n", "\n]")
}
