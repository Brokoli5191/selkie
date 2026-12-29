package app.brokoli5191.selkie.engine

import app.brokoli5191.selkie.download.YT_DLP
import app.brokoli5191.selkie.download.need
import app.brokoli5191.selkie.download.start
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** `start_yt_dlp.py` keeps what Python makes of yt-dlp, so that yt-dlp starts sooner. */
class CompiledYtDlpTest {
    @get:Rule val temporary = TemporaryFolder()

    private val compiled by lazy { File(temporary.root, "cache/compiled") }

    /** Starts yt-dlp and returns what it says and the modules that Python has compiled for that. */
    private fun startAndWatch(
        ytDlp: File,
        vararg arguments: String,
    ): Pair<String, List<String>> {
        val script =
            """
            import atexit, runpy, sys
            sys.argv = sys.argv[1:]
            starter, yt_dlp = sys.argv[:2]
            files = []
            sys.addaudithook(lambda event, args: event == 'compile' and files.append(str(args[1])))
            atexit.register(lambda: print(*(f for f in files if f.startswith(yt_dlp)), sep='\n'))
            runpy.run_path(starter, run_name='__main__')
            """
                .trimIndent()
        val lines =
            start(
                    listOf("env", "COMPILED_YT_DLP=${compiled.path}", "python3", "-c", script) +
                        listOf(File("src/main/res/raw/start_yt_dlp.py").path, ytDlp.path) +
                        arguments,
                )
                .lines()
        return lines.first() to lines.drop(1).map { it.removePrefix(ytDlp.path) }.sorted()
    }

    /** A yt-dlp of two modules, which only says something. */
    private fun ytDlp(words: String) =
        File(temporary.root, "yt-dlp").apply {
            ZipOutputStream(outputStream()).use { archive ->
                fun add(name: String, text: String) {
                    archive.putNextEntry(ZipEntry(name))
                    archive.write(text.toByteArray())
                }
                add(
                    "yt_dlp/__init__.py",
                    """
                    from .words import words
                    def main():
                        assert __file__.endswith('/yt-dlp/yt_dlp/__init__.py')
                        print(words())
                    """
                        .trimIndent(),
                )
                add("yt_dlp/words.py", "def words():\n    return '$words'\n")
            }
        }

    private fun kept() = compiled.walk().filter(File::isFile).sorted().toList()

    @Test
    fun `is compiled only once`() {
        val ytDlp = ytDlp("Hello")

        assertEquals("Hello" to MODULES, startAndWatch(ytDlp))
        assertEquals("Hello" to emptyList<String>(), startAndWatch(ytDlp))
        assertEquals(listOf("yt_dlp", "yt_dlp.words"), kept().map { it.name })
    }

    @Test
    fun `a new yt-dlp takes the place of the old one`() {
        startAndWatch(ytDlp("Hello"))
        val old = kept()

        val (words, files) = startAndWatch(ytDlp("Good evening"))

        assertEquals("Good evening", words)
        assertEquals(MODULES, files)
        assertEquals(2, kept().size)
        assertTrue("Nothing is left of the old one", old.none(File::exists))
    }

    // Python itself would crash or do something else.
    @Test
    fun `what is damaged is compiled again`() {
        val ytDlp = ytDlp("Hello")
        startAndWatch(ytDlp)
        val file = kept().last()
        val whole = file.readBytes()
        val damages =
            mapOf(
                "cut off" to whole.copyOf(whole.size / 2),
                "empty" to ByteArray(0),
                "never written" to ByteArray(whole.size),
                "other bytes" to whole.copyOf().also { it[whole.size / 2]++ },
            )

        for ((damage, content) in damages) {
            file.writeBytes(content)

            assertEquals(damage, "Hello" to listOf("/yt_dlp/words.py"), startAndWatch(ytDlp))
            assertEquals(damage, "Hello" to emptyList<String>(), startAndWatch(ytDlp))
        }
    }

    @Test
    fun `starts without a place to keep it`() {
        compiled.parentFile!!.writeText("Not a folder")

        assertEquals("Hello", startAndWatch(ytDlp("Hello")).first)
    }

    @Test
    fun `the real one is the same afterwards`() {
        val ytDlp = File(System.getProperty("ytDlp")!!)

        val (version, files) = startAndWatch(ytDlp, "--version")
        assertTrue("$files", files.size > 50 && files.size == files.distinct().size)
        assertEquals(version to emptyList<String>(), startAndWatch(ytDlp, "--version"))
        assertEquals(start(YT_DLP + "--version"), version)
    }

    companion object {
        private val MODULES = listOf("/yt_dlp/__init__.py", "/yt_dlp/words.py")

        @BeforeClass @JvmStatic fun needPython() = need("Python", listOf("python3", "--version"))
    }
}
