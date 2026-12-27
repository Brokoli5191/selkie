package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.errors.remedy
import app.brokoli5191.selkie.media.MediaType
import java.util.UUID
import kotlinx.serialization.Serializable

/** One entry in the queue, with everything that is needed to go on with it after a restart. */
@Serializable
data class Task(
    /** One link, or several separated by line breaks for a command. */
    val url: String,
    val job: Job,
    val state: TaskState = TaskState.Queued,
    /** Known from the beginning if the link was looked up before, otherwise a little later. */
    val info: MediaInfo = MediaInfo(),
    /** The user allowed mobile data for this task only. */
    val allowMobileData: Boolean = false,
    val id: String = UUID.randomUUID().toString(),
    val createdAt: Long = System.currentTimeMillis(),
    /** Decides whose turn it is. Later than [createdAt] if the task was started again. */
    val queuedAt: Long = createdAt,
    /** It has had its second chance with the newest yt-dlp, see [YtDlpRepair]. */
    val wasRepaired: Boolean = false,
) {
    /** Empty if [url] leads to a playlist and not to this one part of it. */
    val ownUrl: String
        get() = if ((job as? Job.Media)?.item?.isPicked == true) "" else url

    /** The page that shows this in a browser, as far as anybody knows. */
    val pageUrl: String
        get() = info.webpageUrl.ifEmpty { url.lineSequence().first() }

    /** What helps if it has failed. A command can only be changed where it was written. */
    val remedy: Remedy?
        get() {
            val remedy = (state as? TaskState.Failed)?.error?.category?.remedy
            val isPossible =
                when (remedy) {
                    Remedy.DownloadAnyway -> job is Job.Media
                    Remedy.ChooseFormat,
                    Remedy.ChooseVideos -> job is Job.Media && ownUrl.isNotEmpty()

                    else -> true
                }
            return if (isPossible) remedy else Remedy.ShowDetails
        }

    /** What came of it, or else what will probably come of it. Nobody can tell for a command. */
    val types: Set<MediaType>
        get() {
            val files = (state as? TaskState.Completed)?.files
            return when {
                files != null -> files.mapNotNull(MediaType::ofFile).toSet()
                job is Job.Command -> emptySet()
                info.isAudioOnly -> setOf(MediaType.Audio)
                else -> setOf((job as Job.Media).preferences.type)
            }
        }

    @Serializable
    sealed interface Job {
        /** @param item the place in the playlist, if there is one */
        @Serializable
        data class Media(
            val preferences: DownloadPreferences,
            val item: PlaylistItem? = null,
        ) : Job

        @Serializable data class Command(val template: CommandTemplate) : Job
    }
}

@Serializable
sealed interface TaskState {
    /** Waits for a free place. */
    @Serializable data object Queued : TaskState

    /** Asks the website what there is to download. */
    @Serializable data object LookingUp : TaskState

    /** How far it is stands in [Downloader.progress]. */
    @Serializable data object Downloading : TaskState

    /**
     * Gets a newer yt-dlp and then tries again.
     *
     * @param error what the old one could not do
     * @param isWaiting other downloads still use the old one
     */
    @Serializable
    data class UpdatingYtDlp(val error: TaskError, val isWaiting: Boolean = false) : TaskState

    /** Goes on by itself. */
    @Serializable data class WaitingForNetwork(val reason: Reason) : TaskState

    /** @param isInterrupted nobody canceled it, the app was closed */
    @Serializable
    data class Canceled(val fraction: Float? = null, val isInterrupted: Boolean = false) : TaskState

    @Serializable data class Failed(val error: TaskError) : TaskState

    /** @param files paths or content URIs */
    @Serializable data class Completed(val files: List<String>) : TaskState

    enum class Reason {
        Offline,
        /** There is only mobile data, and the settings do not allow it. */
        MobileData,
    }

    /** yt-dlp is working on it. */
    val usesYtDlp: Boolean
        get() = this == LookingUp || this == Downloading

    /** Something is being done for it right now. */
    val isRunning: Boolean
        get() = usesYtDlp || this is UpdatingYtDlp

    /** It is running or will be without any help. */
    val isActive: Boolean
        get() = isRunning || this == Queued || this is WaitingForNetwork

    /** It cannot go on while the phone sleeps. Waiting for a network can take days. */
    val keepsAwake: Boolean
        get() = isActive && this !is WaitingForNetwork

    /** It can be started again. */
    val isStopped: Boolean
        get() = this is Canceled || this is Failed
}

@Serializable
data class TaskError(
    val category: ErrorCategory = ErrorCategory.Unknown,
    /** The original message, shortened. The complete output is in [TaskLogs]. */
    val message: String,
    val step: Step,
) {
    enum class Step {
        LookUp,
        Download,
    }

    companion object {
        private const val MAX_LENGTH = 1000

        fun of(category: ErrorCategory, message: String, step: Step) =
            TaskError(category, message.withoutSecrets().trim().shorten(), step)

        // The end tells more than the beginning, there may be many warnings before the error.
        private fun String.shorten() =
            if (length <= MAX_LENGTH) this else "…" + takeLast(MAX_LENGTH - 1)
    }
}
