package app.brokoli5191.selkie.engine

import app.brokoli5191.selkie.download.YT_DLP
import app.brokoli5191.selkie.download.need
import app.brokoli5191.selkie.download.start
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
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
                        listOf(STARTER, ytDlp.path) +
                        arguments,
                )
                .lines()
        return lines.first() to lines.drop(1).map { it.removePrefix(ytDlp.path) }.sorted()
    }

    /**
     * A yt-dlp of two modules, which only says something.
     *
     * @param first what it does before it needs the second one
     */
    private fun ytDlp(words: String, folder: String = "engine", first: String = "") =
        File(temporary.root, "$folder/yt-dlp").apply {
            parentFile!!.mkdirs()
            ZipOutputStream(outputStream()).use { archive ->
                fun add(name: String, text: String) {
                    archive.putNextEntry(ZipEntry(name))
                    archive.write(text.toByteArray())
                }
                add(
                    "yt_dlp/__init__.py",
                    """
                    $first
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
        assertEquals(NAMES, kept().map { it.name })
    }

    // Downloads can go on with the old one for hours while the update waits for them.
    @Test
    fun `an update that is tried out leaves alone what belongs to the yt-dlp in use`() {
        val old = ytDlp("Hello")
        val update = ytDlp("Good evening", folder = "update")
        startAndWatch(old)

        assertEquals("Good evening" to MODULES, startAndWatch(update))

        assertEquals("Hello" to emptyList<String>(), startAndWatch(old))
        assertEquals("Good evening" to emptyList<String>(), startAndWatch(update))
    }

    @Test
    fun `an update that was tried out starts quickly in its place as well`() {
        val update = ytDlp("Good evening", folder = "update")
        startAndWatch(update)

        val installed = ytDlp("Hello")
        assertTrue(update.renameTo(installed))

        assertEquals("Good evening" to emptyList<String>(), startAndWatch(installed))
    }

    @Test
    fun `what belongs to older ones does not pile up`() {
        val versions = List(4) { ytDlp("Hello", folder = "$it") }
        versions.forEach { startAndWatch(it) }

        assertEquals(2, compiled.list()!!.size)
        for (version in versions.takeLast(2)) {
            assertEquals("Hello" to emptyList<String>(), startAndWatch(version))
        }
    }

    // Somebody can resume all downloads at once.
    @Test
    fun `several starts at the same moment do not disturb each other`() = runBlocking {
        val ytDlp = ytDlp("Hello")

        val words = List(6) { async(Dispatchers.IO) { startAndWatch(ytDlp).first } }.awaitAll()

        assertEquals(List(6) { "Hello" }, words)
        assertEquals("Nothing unfinished is left", NAMES, kept().map { it.name })
    }

    // Android also does that by itself when the phone is nearly full.
    @Test
    fun `goes on if somebody clears the cache in the meantime`() {
        val clear = "import os, shutil; shutil.rmtree(os.environ['COMPILED_YT_DLP'])"
        val ytDlp = ytDlp("Hello", first = clear)

        assertEquals("Hello" to MODULES, startAndWatch(ytDlp))
        assertEquals("Hello" to MODULES, startAndWatch(ytDlp))
    }

    @Test
    fun `a phone without any space keeps nothing by halves`() {
        val fillPhone = "import resource; resource.setrlimit(resource.RLIMIT_FSIZE, (0, 0))"
        val ytDlp = ytDlp("Hello", first = fillPhone)

        assertEquals("Hello" to MODULES, startAndWatch(ytDlp))
        assertEquals("What was there before", NAMES.take(1), kept().map { it.name })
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

    // The script repairs only what it knows, and Python remembers where it has compiled something.
    @Test
    fun `knows the functions of an update that was tried out in another folder`() {
        val update = File(temporary.newFolder("update"), "yt-dlp")
        val installed = File(temporary.newFolder("engine"), "yt-dlp")
        File(System.getProperty("ytDlp")!!).copyTo(update)
        fun isKnown(ytDlp: File): String {
            val script =
                """
                import runpy, sys
                starter, yt_dlp, compiled = sys.argv[1:]
                functions = runpy.run_path(starter)
                functions['keep_compiled'](yt_dlp, compiled)
                sys.path[0] = yt_dlp
                from yt_dlp.downloader.fragment import FragmentFD
                print(functions['is_known'](FragmentFD))
                """
                    .trimIndent()
            return start(listOf("python3", "-c", script, STARTER, ytDlp.path, compiled.path))
        }

        val before = isKnown(update)
        assertTrue(update.renameTo(installed))

        assertEquals(before, isKnown(installed))
    }

    companion object {
        private val STARTER = File("src/main/res/raw/start_yt_dlp.py").path

        /** The files in the archive, and what the script calls them after they are compiled. */
        private val MODULES = listOf("/yt_dlp/__init__.py", "/yt_dlp/words.py")
        private val NAMES = listOf("yt_dlp", "yt_dlp.words")

        @BeforeClass @JvmStatic fun needPython() = need("Python", listOf("python3", "--version"))
    }
}
