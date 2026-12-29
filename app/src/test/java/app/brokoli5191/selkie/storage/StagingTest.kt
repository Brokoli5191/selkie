package app.brokoli5191.selkie.storage

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StagingTest {
    @get:Rule val folder = TemporaryFolder()

    private fun leftOf(vararg paths: String): Set<String> {
        val staging = Staging(folder.newFolder()).apply(Staging::create)
        for (path in paths) {
            File(staging.parts, path).apply { parentFile!!.mkdirs() }.writeText(path)
        }

        staging.clearHalfFiles()

        return staging.parts.files().mapTo(mutableSetOf()) { it.pathIn(staging.parts) }
    }

    @Test
    fun `what ffmpeg has only begun makes room for others`() {
        assertEquals(
            setOf("Otters.f137.mp4", "Otters.f140.m4a", "Mix/Song.webm"),
            leftOf(
                "Otters.f137.mp4",
                "Otters.f140.m4a",
                "Otters.temp.mp4",
                "Mix/Song.webm",
                "Mix/Song.temp.opus",
            ),
        )
    }

    @Test
    fun `a title may look like half a file`() {
        val videos = setOf("Room.temp.mp4", "Oven.temp.mp4.part", "Oven.temp.webp")

        assertEquals(videos, leftOf(*videos.toTypedArray()))
        assertEquals(
            setOf("Room.temp.f137.mp4", "Room.temp.f140.m4a"),
            leftOf("Room.temp.f137.mp4", "Room.temp.f140.m4a", "Room.temp.temp.mp4"),
        )
    }
}
