package app.brokoli5191.selkie.ui.settings

import app.brokoli5191.selkie.settings.Extras
import org.junit.Assert.assertEquals
import org.junit.Test

class SponsorCategoriesTest {
    private val everything = SponsorCategory.entries.toSet()

    private fun read(text: String) = SponsorChoice.of(text).categories

    @Test
    fun `the default cuts out everything but digressions`() {
        assertEquals(everything - SponsorCategory.Filler, read("default"))
        assertEquals(read("default"), read(Extras.SponsorCategories.default))
        assertEquals(everything, read("all"))
        assertEquals(everything, read("default,filler"))
    }

    @Test
    fun `reads from left to right as yt-dlp does`() {
        assertEquals(everything - SponsorCategory.Preview, read("all,-preview"))
        assertEquals(everything, read("-preview,all"))
        assertEquals(setOf(SponsorCategory.Filler), read("all,-default"))
        assertEquals(setOf(SponsorCategory.Sponsor), read("all,-all,sponsor"))
        assertEquals(
            setOf(SponsorCategory.Sponsor, SponsorCategory.NoMusic),
            read(" Sponsor , music_offtopic,,"),
        )
        assertEquals(emptySet<SponsorCategory>(), read(""))
    }

    @Test
    fun `writes the shortest text`() {
        assertEquals("all", SponsorChoice(everything).toText())
        assertEquals("default", SponsorChoice(everything - SponsorCategory.Filler).toText())
        assertEquals(
            "sponsor,intro",
            SponsorChoice(setOf(SponsorCategory.Intro, SponsorCategory.Sponsor)).toText(),
        )
        assertEquals("", SponsorChoice(emptySet()).toText())
    }

    @Test
    fun `what is written means the same`() {
        for (category in SponsorCategory.entries) {
            for (choice in listOf(setOf(category), everything - category)) {
                assertEquals(choice, read(SponsorChoice(choice).toText()))
            }
        }
    }

    @Test
    fun `names that Selkie does not know are kept`() {
        val choice = SponsorChoice.of("sponsor,something_new,-other,another")

        assertEquals(setOf(SponsorCategory.Sponsor), choice.categories)
        assertEquals("sponsor,something_new,another", choice.toText())
    }
}
