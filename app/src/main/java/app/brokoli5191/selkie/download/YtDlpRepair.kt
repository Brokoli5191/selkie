package app.brokoli5191.selkie.download

/**
 * Gets a newer yt-dlp when the one in use does not understand a website any more.
 *
 * Websites change all the time, and a new version of yt-dlp is mostly there within a day or two.
 */
interface YtDlpRepair {
    /** The version in use. Whoever runs yt-dlp notes it before, for [repair]. */
    val version: String

    /**
     * Updates yt-dlp if the user allows that without being asked, and if nobody has tried it
     * lately.
     *
     * @param failedVersion the version that did not understand the website
     * @param onUpdate called when it takes a while, because an update has begun
     */
    suspend fun repair(failedVersion: String, onUpdate: () -> Unit): Result

    /**
     * Updates yt-dlp because the user wants it.
     *
     * @return false if that did not work, for example without a connection
     */
    suspend fun update(): Boolean

    enum class Result {
        /** Another version is in use now, so it is worth trying again. */
        Repaired,
        /** It was the newest version that failed. */
        NothingNewer,
        /** It may not be updated now, or the update has failed. */
        NotUpdated,
    }
}
