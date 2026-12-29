package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.download.TaskState.Queued
import app.brokoli5191.selkie.download.TaskState.WaitingForSpace
import app.brokoli5191.selkie.storage.FreeSpace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedSpaceTest {
    /** @param size of the file. Until that is done, it needs twice as much. */
    private fun film(number: Int, state: TaskState = Queued, size: Long? = 1_000 * MB): Task {
        val stream = MediaStream("18", "mp4", "avc1.42001E", "mp4a.40.2", size = size)
        return task(number, state).copy(info = MediaInfo(streams = listOf(stream)))
    }

    private fun song(number: Int) = film(number, size = 10 * MB)

    private fun space(phone: Long, card: Long? = null, vararg kept: Pair<Int, Kept>) =
        Space(FreeSpace(phone, card), kept.associate { (number, kept) -> "$number" to kept })

    private fun List<Task>.statesIn(space: Space) = sharing(space).map(Task::state)

    // What a download waits for that has run out of space

    @Test
    fun `it says how much is missing for the rest`() {
        val film = film(1, TaskState.Downloading)

        // Everything is there but the file in which video and sound are together.
        assertEquals(
            WaitingForSpace(needed = 1_050 * MB, missing = 750 * MB),
            film.waitingAfterFullStorage(space(300 * MB, null, 1 to Kept(unfinished = 1_000 * MB))),
        )
        assertEquals(
            WaitingForSpace(needed = 1_650 * MB, missing = 1_650 * MB),
            film.waitingAfterFullStorage(space(0, null, 1 to Kept(unfinished = 400 * MB))),
        )
    }

    @Test
    fun `the website may have said too little`() {
        val space = space(0, null, 1 to Kept(unfinished = 1_500 * MB))

        assertEquals(
            WaitingForSpace(needed = 1_550 * MB, missing = 1_550 * MB),
            film(1, TaskState.Downloading).waitingAfterFullStorage(space),
        )
    }

    @Test
    fun `what has not worked needs more than there was`() {
        // It should have been enough, but it was not.
        val space = space(1_020 * MB, null, 1 to Kept(unfinished = 1_000 * MB))

        assertEquals(
            WaitingForSpace(needed = 1_070 * MB, missing = 50 * MB),
            film(1, TaskState.Downloading).waitingAfterFullStorage(space),
        )
    }

    @Test
    fun `nobody hears a number that nobody knows`() {
        val waiting = film(1, TaskState.Downloading, size = null).waitingAfterFullStorage(space(0))

        assertEquals(WaitingForSpace(needed = 1_000 * MB, missing = null), waiting)
    }

    @Test
    fun `with a lot of room it is something else`() {
        val space = space(5_000 * MB, null, 1 to Kept(unfinished = 1_000 * MB))

        assertNull(film(1).waitingAfterFullStorage(space))
        assertNull(film(1, size = null).waitingAfterFullStorage(space))
        assertNull(film(1).waitingAfterFullStorage(Space(FreeSpace.Unknown)))
    }

    @Test
    fun `a finished file waits for the card`() {
        val done = 1 to Kept(finished = 1_000 * MB)

        assertEquals(
            WaitingForSpace(needed = 1_050 * MB, missing = 850 * MB, isOnCard = true),
            film(1).waitingAfterFullStorage(space(0, card = 200 * MB, done)),
        )
        // The way to its folder on the phone needs almost nothing.
        assertEquals(
            WaitingForSpace(needed = 60 * MB, missing = 50 * MB),
            film(1).waitingAfterFullStorage(space(10 * MB, null, done)),
        )
    }

    // Who can go on

    @Test
    fun `as long as nobody has run out of space everybody may try`() {
        val tasks = listOf(film(1), film(2, size = null))

        assertEquals(tasks, tasks.sharing(space(0)))
    }

    @Test
    fun `a song passes a film that does not fit`() {
        val tasks = listOf(film(1, WaitingForSpace(2_000 * MB)), song(2), film(3))

        assertEquals(
            listOf(
                WaitingForSpace(2_000 * MB, missing = 1_500 * MB),
                Queued,
                WaitingForSpace(2_000 * MB, missing = 1_510 * MB),
            ),
            tasks.statesIn(space(500 * MB)),
        )
    }

    @Test
    fun `with room again the first one goes on and the others follow`() {
        val tasks = List(3) { film(it + 1, WaitingForSpace(2_000 * MB)) }

        assertEquals(
            listOf(
                Queued,
                WaitingForSpace(2_000 * MB, missing = 900 * MB),
                WaitingForSpace(2_000 * MB, missing = 900 * MB),
            ),
            tasks.statesIn(space(2_000 * MB)),
        )
        assertEquals(List(3) { Queued }, tasks.statesIn(space(10_000 * MB)))
    }

    @Test
    fun `nobody has to make room if it is enough to wait for the others`() {
        val tasks =
            listOf(film(1, TaskState.Downloading), film(2, WaitingForSpace(2_000 * MB, 1_000 * MB)))

        assertEquals(
            listOf(TaskState.Downloading, WaitingForSpace(2_000 * MB, missing = null)),
            tasks.statesIn(space(3_000 * MB)),
        )
    }

    @Test
    fun `what is there of a running one is not counted again`() {
        val tasks = listOf(film(1, TaskState.Downloading), film(2, WaitingForSpace(2_000 * MB)))
        val space = space(3_000 * MB, null, 1 to Kept(unfinished = 1_000 * MB))

        assertEquals(listOf(TaskState.Downloading, Queued), tasks.statesIn(space))
    }

    @Test
    fun `the turn counts and not the place in the list`() {
        val late = film(1, WaitingForSpace(2_000 * MB)).copy(queuedAt = 5)

        assertEquals(
            listOf(WaitingForSpace(2_000 * MB, missing = 900 * MB), Queued),
            listOf(late, film(2)).statesIn(space(2_000 * MB)),
        )
    }

    @Test
    fun `without a size it needs what is usual`() {
        val waiting = WaitingForSpace(1_000 * MB)
        val tasks = listOf(film(1, waiting, size = null), film(2, size = null))

        assertEquals(
            listOf(waiting, WaitingForSpace(500 * MB)),
            tasks.statesIn(space(400 * MB)),
        )
        assertEquals(listOf(waiting, Queued), tasks.statesIn(space(500 * MB)))
        assertEquals(listOf(Queued, Queued), tasks.statesIn(space(1_000 * MB)))
    }

    @Test
    fun `whoever waits for a website leaves the room to the others`() {
        val rest = WebsiteBreak("example.org", until = 1_000)
        val tasks =
            listOf(
                film(1, WaitingForSpace(5_000 * MB)),
                film(2).copy(websiteBreak = rest),
                film(3),
            )

        assertEquals(
            listOf(WaitingForSpace(5_000 * MB, missing = 3_000 * MB), Queued, Queued),
            tasks.statesIn(space(2_000 * MB)),
        )
    }

    @Test
    fun `somebody who wants to try it anyway may do that`() {
        val brave = film(2).copy(ignoresSpace = true)
        val stream = film(3, size = null).copy(recording = Task.Recording.Stopped)
        val tasks = listOf(film(1, WaitingForSpace(2_000 * MB)), brave, stream)

        assertEquals(listOf(Queued, Queued), tasks.statesIn(space(0)).drop(1))
    }

    @Test
    fun `everything else stays the way it is`() {
        val others =
            listOf(
                TaskState.WaitingForNetwork(TaskState.Reason.Offline),
                TaskState.Canceled(0.5f),
                TaskState.Completed(emptyList()),
            )
        val tasks =
            others.mapIndexed { index, state -> film(index + 2, state) } +
                film(1, WaitingForSpace(2_000 * MB))

        assertEquals(others, tasks.statesIn(space(0)).dropLast(1))
    }

    @Test
    fun `a full card does not stop what is still on its way to the phone`() {
        val done = film(1, WaitingForSpace(1_050 * MB, isOnCard = true))
        val tasks = listOf(done, song(2))
        val kept = 1 to Kept(finished = 1_000 * MB)

        assertEquals(
            listOf(WaitingForSpace(1_050 * MB, missing = 950 * MB, isOnCard = true), Queued),
            tasks.statesIn(space(5_000 * MB, card = 100 * MB, kept)),
        )
        assertEquals(
            listOf(Queued, Queued),
            tasks.statesIn(space(5_000 * MB, card = 2_000 * MB, kept)),
        )
    }

    @Test
    fun `whoever takes the card out saves on the phone or hears what is wrong`() {
        val done = film(1, WaitingForSpace(1_050 * MB, isOnCard = true))
        val kept = 1 to Kept(finished = 1_000 * MB)

        assertEquals(listOf(Queued), listOf(done).statesIn(space(0, card = null, kept)))
        assertEquals(
            listOf(Queued),
            listOf(done).statesIn(space(0, card = FreeSpace.UNKNOWN, kept)),
        )
    }

    @Test
    fun `a second look at the same numbers changes nothing`() {
        val tasks =
            listOf(
                film(1, WaitingForSpace(2_000 * MB)),
                song(2),
                film(3, TaskState.Downloading),
                film(4, size = null),
                film(5),
            )
        for (free in listOf(0L, 300 * MB, 600 * MB, 2_500 * MB, 4_000 * MB, 9_000 * MB)) {
            val once = tasks.sharing(space(free))
            assertEquals(once, once.sharing(space(free)))
        }
    }

    @Test
    fun `Android only has to make room for the smallest one`() {
        val tasks =
            listOf(
                film(1, WaitingForSpace(2_000 * MB)),
                film(2, WaitingForSpace(700 * MB)),
                film(3, WaitingForSpace(100 * MB, isOnCard = true)),
                film(4),
            )

        assertEquals(700 * MB, tasks.leastSpaceToGoOn())
        assertEquals(0, listOf(film(4)).leastSpaceToGoOn())
    }

    private companion object {
        const val MB = 1_000_000L
    }
}
