package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.FreeSpace

/**
 * How much room a download takes, in bytes. All of it is on the phone, also if the file goes to the
 * SD card in the end.
 *
 * @param download what comes from the website
 * @param copy what is written next to that before it can go: a file with video and sound in it, one
 *   with a title and a cover, a part of it or an MP3
 * @param result what stays
 * @param isEstimate there may be a lot less of it, see [MediaStream.isEstimate]
 */
data class SpaceNeed(
    val download: Long,
    val copy: Long,
    val result: Long,
    val isEstimate: Boolean = false,
) {
    /** The most that there is of it at any moment. */
    val atWork: Long
        get() = download + copy

    /** What it needs at the very least. Nobody shall hear that something does not fit if it may. */
    val atLeast: SpaceNeed
        get() {
            val share = if (isEstimate) LEAST_OF_ESTIMATE else LEAST_OF_SIZE
            fun Long.cut() = (this * share).toLong()
            return copy(download = download.cut(), copy = copy.cut(), result = result.cut())
        }

    private companion object {
        /** A new file can be a little smaller than what it is made of. */
        const val LEAST_OF_SIZE = 0.9
        const val LEAST_OF_ESTIMATE = 0.6
    }
}

/**
 * What a download needs, or null if nobody can tell. No website says how large pictures are, a live
 * stream goes on until somebody stops it, and a command does whatever it wants.
 */
val Task.spaceNeed: SpaceNeed?
    get() {
        val preferences = (job as? Task.Job.Media)?.preferences ?: return null
        if (info.isLive || info.streams.isEmpty()) return null
        val size = info.streams.sumOf { it.size ?: return null }
        val isSound = info.isSound || preferences.type == MediaType.Audio
        val file = if (isSound) info.sizeOfSong(size, preferences) else size
        // Only a song without a cover and tags stays the file that the website has.
        val isUntouched =
            info.isSound &&
                file == size &&
                !preferences.embedMetadata &&
                info.streams.all { MediaType.ofFile(".${it.extension}") == MediaType.Audio }
        return SpaceNeed(
            download = size,
            copy =
                when {
                    preferences.splitByChapter -> file
                    isUntouched -> 0
                    // One of them is done before the next one begins.
                    else -> file / preferences.clips.size.coerceAtLeast(1)
                },
            // The whole file stays next to its chapters.
            result = if (preferences.splitByChapter) 2 * file else file,
            isEstimate = info.streams.any(MediaStream::isEstimate),
        )
    }

/**
 * How large the song is that comes out of a download, or 0 if nobody can tell.
 *
 * @param size of what the website has, which can be a whole video
 */
private fun MediaInfo.sizeOfSong(size: Long, preferences: DownloadPreferences): Long {
    val codec = streams.singleOrNull()?.audioCodec.orEmpty()
    val isKept =
        when (preferences.conversion) {
            AudioConversion.None -> true
            AudioConversion.Mp3 -> codec.startsWith("mp3")
            AudioConversion.M4a -> codec.startsWith("mp4a")
        }
    return when {
        isKept -> if (isSound) size else 0
        else -> (duration ?: 0) * preferences.audioQuality.bytesPerSecond
    }
}

/** Of a song that is converted. The best quality has no fixed number, but seldom less than this. */
private val AudioQuality.bytesPerSecond: Long
    get() =
        when (this) {
            AudioQuality.Highest -> 24_000
            AudioQuality.Kbps192 -> 24_000
            AudioQuality.Kbps128 -> 16_000
            AudioQuality.Kbps64 -> 8_000
            AudioQuality.Kbps32 -> 4_000
        }

/**
 * Something for which there is not enough room.
 *
 * @param needed in bytes, at the moment when there is the most of it
 * @param free in bytes
 * @param isOnCard on the SD card, not on the phone
 */
data class Shortage(val needed: Long, val free: Long, val isOnCard: Boolean = false)

/**
 * What does not fit if these downloads begin now, one after the other. Null if all of it fits, or
 * if nobody can tell. The phone comes first: without room there, nothing gets to the SD card.
 */
fun List<Task>.shortage(free: FreeSpace): Shortage? {
    val needs = mapNotNull { task -> task.spaceNeed?.let { task to it } }
    fun Task.leavesPhone() = free.card != null && canGoToCard
    val onPhone = needs.map { (task, need) ->
        if (task.leavesPhone()) need.copy(result = 0) else need
    }
    // Only what is finished gets there.
    val onCard =
        needs
            .filter { (task, _) -> task.leavesPhone() }
            .map { (_, need) -> need.copy(download = need.result, copy = 0) }
    return onPhone.shortageOf(free.phone)
        ?: free.card?.let(onCard::shortageOf)?.copy(isOnCard = true)
}

private fun List<SpaceNeed>.shortageOf(free: Long): Shortage? =
    if (map(SpaceNeed::atLeast).mostAtOnce() <= free) null
    else Shortage(needed = mostAtOnce(), free = free)

/** Whatever is done takes room as well while the next one is at work. */
private fun List<SpaceNeed>.mostAtOnce(): Long {
    var done = 0L
    return maxOfOrNull { need -> (done + need.atWork).also { done += need.result } } ?: 0
}

/** Whether its files go to the SD card if there is a folder for them. */
internal val Task.canGoToCard: Boolean
    get() = preferences?.hiddenFolder == false
