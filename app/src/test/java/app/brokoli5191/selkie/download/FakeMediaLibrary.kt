package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.Staging
import java.io.File

/** Moves finished files to [target] without looking at their types. */
class FakeMediaLibrary(private val temporary: File, val target: File) : MediaLibrary {
    /** Thrown the next time that files shall be moved. */
    var problem: Exception? = null
    var saysAudioOnly: Boolean? = null
        private set

    val announced = mutableListOf<File>()

    override fun staging(taskId: String, hidden: Boolean) = Staging(File(temporary, taskId))

    override fun deleteStagingAllBut(taskIds: () -> Set<String>): Long = error("not needed here")

    override fun sizeOfStagingAllBut(taskIds: () -> Set<String>): Long = error("not needed here")

    override suspend fun publish(
        staging: Staging,
        audioOnly: Boolean,
        hidden: Boolean,
    ): List<String> {
        saysAudioOnly = audioOnly
        problem?.let {
            problem = null
            throw it
        }
        target.mkdirs()
        return staging.media.listFiles().orEmpty().sorted().map { file ->
            File(target, file.name).also { check(file.renameTo(it)) }.path
        }
    }

    override suspend fun announce(files: List<File>) {
        announced += files
    }
}
