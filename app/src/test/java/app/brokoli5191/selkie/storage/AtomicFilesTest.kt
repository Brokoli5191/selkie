package app.brokoli5191.selkie.storage

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AtomicFilesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `replaces the content and leaves nothing else behind`() {
        val file = File(folder.root, "new folder/list.json")

        file.writeAtomically("a longer first version")
        file.writeAtomically("Süß 🎵")

        assertEquals("Süß 🎵", file.readText())
        assertEquals(listOf("list.json"), file.parentFile!!.list()!!.asList())
    }

    @Test
    fun `keeps the old content if the new one cannot be written`() {
        val file = File(folder.root, "list.json")
        file.writeAtomically("old")
        // Something is in the way, so the new file cannot even be created.
        File(folder.root, "list.json.new/child").mkdirs()

        assertThrows(IOException::class.java) { file.writeAtomically("new") }

        assertEquals("old", file.readText())
    }
}
