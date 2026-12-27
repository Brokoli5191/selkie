package app.brokoli5191.selkie.ui.playlist

import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.state.ToggleableState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PositionsTest {
    private val videos = PlaylistVideos(PlaylistSamples.playlist(48), pictureWidth = 300)
    /** Of its seven places 2, 4 and 5 are empty. */
    private val withLosses = PlaylistVideos(PlaylistSamples.withLosses, pictureWidth = 300)

    @Test
    fun `a second tap takes a video away again`() {
        assertEquals(setOf(1, 3), setOf(1).toggle(3))
        assertEquals(setOf(1), setOf(1, 3).toggle(3))
    }

    @Test
    fun `select all adds what is missing and takes everything away afterwards`() {
        val all = setOf(1, 2, 3)

        assertEquals(all, emptySet<Int>().toggleAll(all))
        assertEquals(all, setOf(2).toggleAll(all))
        assertEquals(emptySet<Int>(), all.toggleAll(all))
    }

    @Test
    fun `select all leaves videos alone that were not found`() {
        val found = setOf(2, 3)

        assertEquals(setOf(9, 2, 3), setOf(9, 2).toggleAll(found))
        assertEquals(setOf(9), setOf(9, 2, 3).toggleAll(found))
    }

    @Test
    fun `the state says whether all are chosen, some or none`() {
        val all = setOf(1, 2, 3)

        assertEquals(ToggleableState.Off, setOf(9).stateOf(all))
        assertEquals(ToggleableState.Indeterminate, setOf(9, 1).stateOf(all))
        assertEquals(ToggleableState.On, setOf(9, 1, 2, 3).stateOf(all))
        assertEquals(ToggleableState.Off, setOf(9).stateOf(emptySet()))
    }

    @Test
    fun `a range includes both of its ends`() {
        assertEquals((5..20).toSet(), videos.positionsBetween(5, 20))
        assertEquals(setOf(7), videos.positionsBetween(7, 7))
        assertEquals(setOf(3, 6), withLosses.positionsBetween(2, 6))
    }

    @Test
    fun `says what is wrong with a range`() {
        assertNull(videos.problemWith(1, 48))
        assertNull(videos.problemWith(48, 48))
        assertEquals(RangeProblem.StartsAtZero, videos.problemWith(0, 5))
        assertEquals(RangeProblem.StartsAfterLast, videos.problemWith(49, 60))
        assertEquals(RangeProblem.EndsAfterLast, videos.problemWith(5, 49))
        assertEquals(RangeProblem.EndsBeforeStart, videos.problemWith(20, 5))
        assertEquals(RangeProblem.EndsBeforeStart, videos.problemWith(20, 0))
        assertEquals(RangeProblem.NothingThere, withLosses.problemWith(4, 5))
        assertNull(withLosses.problemWith(4, 6))
    }

    @Test
    fun `says nothing about a number that is not written yet`() {
        assertNull(videos.problemWith(null, null))
        assertNull(videos.problemWith(5, null))
        assertNull(videos.problemWith(null, 5))
        assertEquals(RangeProblem.EndsAfterLast, videos.problemWith(null, 480))
    }

    @Test
    fun `the choice can be saved and read again`() {
        fun save(positions: Set<Int>) =
            with(PositionsSaver) { SaverScope { true }.save(positions) }.orEmpty()

        for (positions in listOf(emptySet(), setOf(7), setOf(9, 1, 2, 3, 11), (1..2000).toSet())) {
            assertEquals(positions, PositionsSaver.restore(save(positions)))
        }
        assertEquals("1-3,9-9,11-11", save(setOf(9, 1, 2, 3, 11)))
        // Android keeps no more than a megabyte for the whole app.
        assertTrue(save((1..4000 step 2).toSet()).length < 25_000)
    }
}
