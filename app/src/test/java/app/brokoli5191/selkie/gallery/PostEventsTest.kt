package app.brokoli5191.selkie.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PostEventsTest {
    @Test
    fun `reads what gallery-dl prints`() {
        assertEquals(PostEvent.Begins, PostEvents.parse("@selkie@ begins"))
        assertEquals(PostEvent.Failed, PostEvents.parse("@selkie@ failed"))
        assertEquals(
            PostEvent.Finished("/staging/parts/001_a picture.png"),
            PostEvents.parse("@selkie@ finished /staging/parts/001_a picture.png"),
        )
        assertEquals(
            PostEvent.Progress(52, 627_690),
            PostEvents.parse("@selkie@ progress 52 627.69K"),
        )
        assertEquals(
            PostEvent.Progress(100, 1_040_000),
            PostEvents.parse("@selkie@ progress 100 1.04M"),
        )
        assertEquals(PostEvent.Progress(7, 980), PostEvents.parse("@selkie@ progress 7 980"))
        assertEquals(PostEvent.Progress(-1, 0), PostEvents.parse("@selkie@ progress -1 0"))
        assertEquals(PostEvent.Progress(3, null), PostEvents.parse("@selkie@ progress 3"))
    }

    @Test
    fun `everything else belongs to the log`() {
        listOf(
                "",
                "[download][error] Failed to download a.png",
                "/staging/parts/001_a.png",
                "@selkie@ something new",
                " @selkie@ begins",
            )
            .forEach { assertNull(it, PostEvents.parse(it)) }
    }

    @Test
    fun `gallery-dl does not take the lines for names of fields`() {
        val formats =
            PostEvents.arguments
                .windowed(2)
                .filter { it[0] == "--Print" }
                .map {
                    it[1].substringAfter(':')
                }

        assertEquals(3, formats.size)
        // That is how it decides, see PrintAction in its option.py.
        assertTrue(formats.all { ' ' in it || '{' in it })
    }
}
