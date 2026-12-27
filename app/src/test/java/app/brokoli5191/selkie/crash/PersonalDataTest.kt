package app.brokoli5191.selkie.crash

import org.junit.Assert.assertEquals
import org.junit.Test

/** The messages are written the way Android, OkHttp and kotlinx.serialization write them. */
class PersonalDataTest {
    private fun assertBecomes(expected: String, message: String) =
        assertEquals(expected, message.withoutPersonalData())

    @Test
    fun `leaves out files, but not what is wrong with them`() {
        assertBecomes(
            "java.io.FileNotFoundException: [file]: open failed: EACCES (Permission denied)",
            "java.io.FileNotFoundException: /storage/emulated/0/Download/Selkie/" +
                "Holiday with Anna.mp4: open failed: EACCES (Permission denied)",
        )
        assertBecomes(
            "java.io.IOException: Could not write [file]",
            "java.io.IOException: Could not write /data/user/0/app.brokoli5191.selkie/files/a.json",
        )
        assertBecomes("[file]", "/storage/1A2B-3C4D/Music/Marta Holub/Lanterns.mp3")
        assertBecomes("[file]", "/sdcard/Download/a.mp4")
    }

    @Test
    fun `a colon or a quotation mark does not end the name of a file`() {
        assertBecomes(
            "[file]: open failed: ENOENT (No such file or directory)",
            "/storage/emulated/0/Pictures/Anna: \"best\" of.jpg: " +
                "open failed: ENOENT (No such file or directory)",
        )
    }

    @Test
    fun `leaves out the file but not the calls below it`() {
        assertBecomes(
            "java.nio.file.NoSuchFileException: [file]\n\tat libcore.io.Linux.open(Native Method)",
            "java.nio.file.NoSuchFileException: /storage/emulated/0/Movies/a b.mp4\n" +
                "\tat libcore.io.Linux.open(Native Method)",
        )
    }

    @Test
    fun `leaves out links of any kind`() {
        assertBecomes("Not found: [link].", "Not found: https://example.com/watch?v=a&t=1.")
        assertBecomes("([link])", "(www.example.com/@anna)")
        assertBecomes(
            "No Activity found to handle Intent { act=android.intent.action.VIEW dat=[link]... }",
            "No Activity found to handle Intent { act=android.intent.action.VIEW " +
                "dat=HTTPS://example.com/... }",
        )
        assertBecomes(
            "Permission Denial: opening provider from uri [link] requires a grant",
            "Permission Denial: opening provider from uri " +
                "content://com.android.externalstorage.documents/tree/primary%3AAnna requires a grant",
        )
        assertBecomes("[file]", "file:///storage/emulated/0/Movies/Anna and me.mp4")
    }

    @Test
    fun `leaves out where a connection goes to`() {
        assertBecomes(
            "Unable to resolve host \"[host]\": No address associated with hostname",
            "Unable to resolve host \"video.example.com\": No address associated with hostname",
        )
        assertBecomes(
            "failed to connect to [host] (port 443) from [host] (port 41222) after 10000ms",
            "failed to connect to video.example.com/93.184.216.34 (port 443) " +
                "from /192.168.0.17 (port 41222) after 10000ms",
        )
    }

    @Test
    fun `leaves out a text that could not be read`() {
        assertBecomes(
            "Unexpected JSON token at offset 9: Expected a quotation mark at path: $.title\n" +
                "JSON input: [text]\n\tat app.Json.decode(Json.kt:7)",
            "Unexpected JSON token at offset 9: Expected a quotation mark at path: $.title\n" +
                "JSON input: {\"title\":Holiday with Anna}\n\tat app.Json.decode(Json.kt:7)",
        )
    }

    @Test
    fun `leaves everything else as it is`() {
        val lines =
            listOf(
                "Unable to start activity ComponentInfo{app.brokoli5191.selkie/" +
                    "app.brokoli5191.selkie.MainActivity}: java.lang.NullPointerException",
                "Cannot run program \"/data/app/~~kQ==/app-x==/lib/arm64/libpython.so\": error=13",
                "\tat kotlinx.coroutines.scheduling.CoroutineScheduler\$Worker.run(" +
                    "CoroutineScheduler.kt:1/2)",
                "The type text/plain and/or image/* cannot be sent",
                "Read /proc/self/cmdline and /system/lib64/libc.so",
                "near \"from\": syntax error (code 1 SQLITE_ERROR): , while compiling: SELECT 1",
            )

        assertEquals(lines, lines.map(String::withoutPersonalData))
    }
}
