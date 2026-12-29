package app.brokoli5191.selkie.download

/**
 * Gets a newer version of a program when the one in use does not understand a website any more.
 *
 * Websites change all the time, and a new version is mostly there within a day or two.
 */
interface ToolRepair {
    /**
     * The version that runs from now on. Whoever starts the program notes it before, for [repair].
     * Waits until the program is there, because the one that came with an update of the app takes
     * the place of an older one only when somebody needs it.
     */
    suspend fun version(): String

    /**
     * Updates the program if the user allows that without being asked, and if nobody has tried it
     * lately.
     *
     * @param failedVersion the version that did not understand the website
     * @param onUpdate called when it takes a while, because an update has begun
     */
    suspend fun repair(failedVersion: String, onUpdate: () -> Unit): Result

    /**
     * Updates the program because the user wants it, or installs it if it is not there yet.
     *
     * @return what went wrong, for example without a connection, or null
     */
    suspend fun update(): TaskError?

    /**
     * Has to come before another try if Android could not load Python for the program. Then
     * everything that came with the app is unpacked once more, which Selkie does only one time
     * without being asked.
     */
    fun allowUnpacking()

    enum class Result {
        /** Another version is in use now, so it is worth trying again. */
        Repaired,
        /** It was the newest version that failed. */
        NothingNewer,
        /** It may not be updated now, or the update has failed. */
        NotUpdated,
    }
}
