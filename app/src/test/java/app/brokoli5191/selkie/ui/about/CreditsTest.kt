package app.brokoli5191.selkie.ui.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CreditsTest {
    private val all = Credits.run {
        listOf(origin, galleryDl) + programs + libraries + colorsAndIcons + insidePrograms
    }

    @Test
    fun `everybody has a name, a license and an address with encryption`() {
        for (credit in all) {
            assertTrue("$credit", credit.name.isNotBlank() && credit.license.isNotBlank())
            assertTrue("$credit", credit.url.startsWith("https://"))
        }
    }

    @Test
    fun `nobody is named twice`() =
        assertEquals(
            emptyMap<String, Int>(),
            all.groupingBy { it.name }.eachCount().filterValues { it > 1 },
        )

    @Test
    fun `the long list is in the order of the names`() =
        assertEquals(
            Credits.insidePrograms.map { it.name }.sortedWith(String.CASE_INSENSITIVE_ORDER),
            Credits.insidePrograms.map { it.name },
        )
}
