package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.engine.NotUnpackedException
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.FileErrors
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.errors.remedy
import app.brokoli5191.selkie.errors.withCauses
import app.brokoli5191.selkie.gallery.PhotoSites
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.net.NetworkState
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
    /** The same for a Wi-Fi that counts as mobile data, see [Consent.MeteredWifi]. */
    val allowMeteredWifi: Boolean = false,
    val id: String = UUID.randomUUID().toString(),
    val createdAt: Long = System.currentTimeMillis(),
    /** Decides whose turn it is. Later than [createdAt] if the task was started again. */
    val queuedAt: Long = createdAt,
    /** It has had its second chance with the newest version of a program, see [ToolRepair]. */
    val wasRepaired: Boolean = false,
    /** Null until something of a live stream is there, and for everything else. */
    val recording: Recording? = null,
    /** How many pauses it has had because of a website that did not answer. */
    val pauses: Int = 0,
    /** Somebody wants to try it although there seems to be no room for it. */
    val ignoresSpace: Boolean = false,
    /** The website has asked for fewer requests. The same for all tasks that need it. */
    val websiteBreak: WebsiteBreak? = null,
    /** It goes first and finds out whether the break is over. */
    val isTrying: Boolean = false,
    /** How often it went first and was turned away again. */
    val refusals: Int = 0,
    val finishedAt: Long? = null,
) {
    /** Null for a command, which says everything itself. */
    val preferences: DownloadPreferences?
        get() =
            when (job) {
                is Job.Media -> job.preferences
                is Job.Post -> job.preferences
                is Job.Command -> null
            }

    /** Empty if [url] leads to more than this, to a playlist or to a post with other files. */
    val ownUrl: String
        get() {
            val isAll =
                when (job) {
                    is Job.Media -> job.item?.isPicked != true && job.hasAllImages
                    is Job.Post -> job.isComplete
                    is Job.Command -> true
                }
            return if (isAll) url else ""
        }

    /** The page that shows this in a browser, as far as anybody knows. */
    val pageUrl: String
        get() = info.webpageUrl.ifEmpty { url.lineSequence().first() }

    /**
     * What helps if it has failed. A command can only be changed where it was written, and runs the
     * new way with the next try.
     */
    val remedy: Remedy?
        get() {
            val remedy = (state as? TaskState.Failed)?.error?.remedyWith(isNewest = wasRepaired)
            val isPossible =
                when (remedy) {
                    Remedy.DownloadAnyway -> job !is Job.Post
                    Remedy.ChooseFormat,
                    Remedy.ChooseVideos -> job is Job.Media && ownUrl.isNotEmpty()

                    else -> true
                }
            return if (isPossible) remedy else Remedy.Retry
        }

    /** What came of it, or else what will probably come of it. Nobody can tell for a command. */
    val types: Set<MediaType>
        get() {
            val files = (state as? TaskState.Completed)?.files
            return when {
                files != null -> files.mapNotNull(MediaType::ofFile).toSet()
                info.parts.isNotEmpty() -> info.parts.toSet()
                info.isAudioOnly -> setOf(MediaType.Audio)
                preferences?.type != MediaType.Video -> setOfNotNull(preferences?.type)
                PhotoSites.isPhotoLink(url) -> setOf(MediaType.Image)
                else -> setOf(MediaType.Video)
            }
        }

    /** In bytes: what came of it, or else what will probably come of it. Null if nobody knows. */
    val size: Long?
        get() = if (state is TaskState.Completed) state.size else info.size

    /** Whether it can also become another [size]. */
    val isSizeEstimate: Boolean
        get() = state !is TaskState.Completed && info.streams.any(MediaStream::isEstimate)

    /** Whether this goes on until somebody stops it. */
    val isRecording: Boolean
        get() = recording == Recording.Running && state.isActive

    /** The live stream is over for us, and what there is of it waits until there is room. */
    val waitsToBeSaved: Boolean
        get() = recording == Recording.Stopped && state is TaskState.WaitingForSpace

    /** Not while the recording of a live stream is being saved. */
    val canBeStopped: Boolean
        get() = recording != Recording.Stopped || waitsToBeSaved

    /** Whether there is something of a live stream that has not been saved yet. */
    val hasUnsavedRecording: Boolean
        get() = recording != null && state !is TaskState.Completed

    /** It could begin, but its website needs a break. */
    val isHeldBack: Boolean
        get() = state == TaskState.Queued && !isTrying && websiteBreak?.isOver == false

    fun allowing(consent: Consent): Task =
        when (consent) {
            Consent.MobileData -> copy(allowMobileData = true)
            Consent.MeteredWifi -> copy(allowMeteredWifi = true)
        }

    /** Whether it shall leave no trace. */
    val isPrivate: Boolean
        get() =
            when (job) {
                is Job.Media -> job.preferences.incognito
                is Job.Post -> job.preferences.incognito
                is Job.Command -> job.incognito
            }

    /**
     * Whether what there is of it can go, because it can be downloaded once more. Nobody gets a
     * live stream a second time, and a command does not leave its files to Selkie.
     */
    val canStartOver: Boolean
        get() = state.isStopped && !hasUnsavedRecording && job !is Job.Command

    enum class Recording {
        Running,

        /** What there is of it gets saved. */
        Stopped,
    }

    @Serializable
    sealed interface Job {
        /**
         * @param item the place in the playlist, if there is one
         * @param images the pictures next to a video, which yt-dlp does not mention. Empty if there
         *   are none or nobody wants them, null if nobody has looked for any yet.
         */
        @Serializable
        data class Media(
            val preferences: DownloadPreferences,
            val item: PlaylistItem? = null,
            val images: List<PostPart>? = null,
        ) : Job {
            /** False if somebody has chosen only some of them. */
            val hasAllImages: Boolean
                get() = images.isNullOrEmpty() || images.size >= images.first().siblings
        }

        /**
         * Pictures and whatever else is in the same post.
         *
         * @param parts those that the user has chosen
         */
        @Serializable
        data class Post(val preferences: DownloadPreferences, val parts: List<PostPart>) : Job {
            /** Whether nothing is left in the post of any type that is in here. */
            val isComplete: Boolean
                get() = parts.groupBy(PostPart::type).values.all { it.size >= it.first().siblings }
        }

        /**
         * @param incognito whether it shall leave no trace, as of when it was queued
         * @param again downloads also what the archive knows already
         */
        @Serializable
        data class Command(
            val template: CommandTemplate,
            val incognito: Boolean = false,
            val again: Boolean = false,
        ) : Job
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
     * Gets a program, or a newer version of it, and then tries again.
     *
     * @param error what was not possible without it
     * @param isWaiting other downloads still use the old version
     * @param isWanted somebody has asked for it. Otherwise Selkie found out by itself that it needs
     *   a newer version.
     */
    @Serializable
    data class Updating(
        val error: TaskError,
        val isWaiting: Boolean = false,
        val isWanted: Boolean = false,
    ) : TaskState

    /**
     * Goes on by itself.
     *
     * @param update what somebody wants to have an update against before that
     */
    @Serializable
    data class WaitingForNetwork(val reason: Reason, val update: TaskError? = null) : TaskState

    /**
     * The phone or its SD card is full. It goes on by itself as soon as there is room.
     *
     * @param needed so much has to be free before that, in bytes
     * @param missing how much of it is not. Null if nobody knows, or if the downloads that are
     *   running only have to be done first.
     */
    @Serializable
    data class WaitingForSpace(
        val needed: Long,
        val missing: Long? = null,
        val isOnCard: Boolean = false,
    ) : TaskState

    /**
     * @param isInterrupted nobody canceled it. The app was closed, or nothing has come from the
     *   website for hours.
     */
    @Serializable
    data class Canceled(val fraction: Float? = null, val isInterrupted: Boolean = false) : TaskState

    @Serializable data class Failed(val error: TaskError) : TaskState

    /**
     * @param files paths or content URIs
     * @param missing how many parts of a post could not be downloaded
     * @param size of all [files] in bytes, or null if nobody knows
     */
    @Serializable
    data class Completed(
        val files: List<String>,
        val missing: Int = 0,
        val size: Long? = null,
    ) : TaskState

    /** @param consent what lets it begin right away, or null if nobody can do that */
    enum class Reason(val consent: Consent? = null) {
        Offline,
        /** The Wi-Fi lets nothing through before somebody has signed in, as in many hotels. */
        WifiLogin,
        /** The same, but there is also mobile data, and the settings do not allow it. */
        WifiLoginOrMobileData(Consent.MobileData),
        /** There is only mobile data, and the settings do not allow it. */
        MobileData(Consent.MobileData),
        /** There is a Wi-Fi, but it counts as mobile data, like the hotspot of another phone. */
        MeteredWifi(Consent.MeteredWifi),
        /** Only the VPN counts as mobile data, and not what is below it. */
        MeteredVpn(Consent.MeteredWifi),
        /**
         * The phone is online, but the website or the router does not answer. It gets some time.
         */
        NoAnswer;

        /** Nothing gets through at all. */
        val isOffline: Boolean
            get() = this == Offline || this == WifiLogin
    }

    /** yt-dlp is working on it, or gallery-dl, which can ask yt-dlp for help at any time. */
    val usesYtDlp: Boolean
        get() = this == LookingUp || this == Downloading

    /** Something is being done for it right now. */
    val isRunning: Boolean
        get() = usesYtDlp || this is Updating

    /** It is running or will be without any help. */
    val isActive: Boolean
        get() = isRunning || this == Queued || this is WaitingForNetwork || this is WaitingForSpace

    /** It could begin right away if somebody allowed the network that is there. */
    val isWaitingForWifi: Boolean
        get() = this is WaitingForNetwork && reason.consent != null

    /** The network is there. It just takes a while until the next attempt. */
    val isPausing: Boolean
        get() = this is WaitingForNetwork && reason == Reason.NoAnswer

    /**
     * It cannot go on while the phone sleeps, and neither does a pause. Waiting for a network or
     * for space can take days.
     */
    val keepsAwake: Boolean
        get() = isRunning || this == Queued || isPausing

    /** It can be started again. */
    val isStopped: Boolean
        get() = this is Canceled || this is Failed

    /** It has stopped, but nobody has canceled it. */
    val wasInterrupted: Boolean
        get() = this is Canceled && isInterrupted
}

/** What somebody can allow for single downloads if the settings do not allow mobile data. */
enum class Consent {
    /** Counts for everything else that costs money as well. */
    MobileData,

    /**
     * Not one's own mobile data, but something that only counts as such. Android changes to mobile
     * data as soon as the hotspot is gone, and whoever has allowed the hotspot has not meant that.
     */
    MeteredWifi,
}

/**
 * What a download waits for in this network, or null if it can begin.
 *
 * @param allowsMobileData in the settings, or for this download alone
 * @param allowsMeteredWifi for this download alone
 */
fun NetworkState.obstacle(
    allowsMobileData: Boolean,
    allowsMeteredWifi: Boolean,
): TaskState.Reason? {
    val isOwnMobileData = !isWifi && !hasMeteredVpn
    return when {
        !isConnected && wantsLogin -> TaskState.Reason.WifiLogin
        !isConnected -> TaskState.Reason.Offline
        !isMetered || allowsMobileData -> null
        isOwnMobileData && wantsLogin -> TaskState.Reason.WifiLoginOrMobileData
        isOwnMobileData -> TaskState.Reason.MobileData
        allowsMeteredWifi -> null
        hasMeteredVpn -> TaskState.Reason.MeteredVpn
        else -> TaskState.Reason.MeteredWifi
    }
}

@Serializable
data class TaskError(
    val category: ErrorCategory = ErrorCategory.Unknown,
    /** The original message, shortened. The complete output is in [TaskLogs]. */
    val message: String,
    val step: Step,
    /** The program that could not do it. */
    val tool: Tool = Tool.YtDlp,
    /** Only for a command that has saved some of its videos and not the others. */
    val partial: Partial? = null,
    /** Whether a newer version of the program may get further, whatever else the reason can be. */
    val mayBeOutdated: Boolean = category == ErrorCategory.ExtractorBroken,
    /** Whether the website gets too many requests and has said so. One that is down does not. */
    val asksForBreak: Boolean = false,
) {
    /**
     * @param saved how many files the command has saved
     * @param failed how many videos it could not download
     */
    @Serializable data class Partial(val saved: Int, val failed: Int)

    enum class Step {
        LookUp,
        Download,
        /** Fetching the program that is needed for it. */
        Install,
    }

    /** What helps, or null if nobody can do anything about it. */
    val remedy: Remedy?
        get() {
            val remedy = category.remedy
            return when (step) {
                Step.LookUp,
                Step.Download -> remedy

                // Trying again means to install it, not to start the download without it.
                Step.Install ->
                    when (remedy) {
                        null,
                        Remedy.FreeSpace,
                        Remedy.DownloadSelkie -> remedy

                        else -> Remedy.InstallComponent
                    }
            }
        }

    /**
     * The same as [remedy], but nobody can update what is the newest already. The next try looks
     * for something newer by itself.
     */
    fun remedyWith(isNewest: Boolean): Remedy? =
        if (isNewest && remedy == Remedy.UpdateAndRetry) Remedy.Retry else remedy

    /**
     * The same, or that the proxy is the reason. Without an answer, the programs blame the website,
     * or they say something odd because of what is missing.
     */
    suspend fun orOfProxy(isProxyOut: suspend () -> Boolean): TaskError =
        if (category in WITHOUT_ANSWER && isProxyOut()) {
            copy(category = ErrorCategory.ProxyUnreachable, mayBeOutdated = false)
        } else this

    companion object {
        private const val MAX_LENGTH = 1000
        private val WITHOUT_ANSWER =
            setOf(ErrorCategory.Network, ErrorCategory.ExtractorBroken, ErrorCategory.Unknown)

        fun of(
            category: ErrorCategory,
            message: String,
            step: Step,
            tool: Tool = Tool.YtDlp,
            mayBeOutdated: Boolean = category == ErrorCategory.ExtractorBroken,
            asksForBreak: Boolean = false,
        ) =
            TaskError(
                category,
                message.withoutSecrets().trim().shorten(),
                step,
                tool,
                mayBeOutdated = mayBeOutdated,
                // If the phone is full as well, that counts.
                asksForBreak = asksForBreak && category == ErrorCategory.Network,
            )

        /** For a link or a proxy in the network at home. */
        fun ofLocalNetwork() =
            TaskError(
                category = ErrorCategory.LocalNetwork,
                message =
                    "Android blocks devices in the same network, because the permission " +
                        "ACCESS_LOCAL_NETWORK is missing.",
                step = Step.LookUp,
            )

        /**
         * For something that nobody has expected. A full phone can be the reason everywhere. The
         * other problems with files that Selkie knows are about the folder of the user, and nobody
         * can tell whether this one is.
         */
        fun of(exception: Exception, step: Step, tool: Tool = Tool.YtDlp): TaskError {
            val isFull = FileErrors.categoryOf(exception) == ErrorCategory.StorageFull
            val category =
                when {
                    exception is NotUnpackedException -> exception.category
                    isFull -> ErrorCategory.StorageFull
                    else -> ErrorCategory.Unknown
                }
            return of(category, exception.withCauses(), step, tool)
        }

        // The end tells more than the beginning, there may be many warnings before the error.
        private fun String.shorten() =
            if (length <= MAX_LENGTH) this else "…" + takeLast(MAX_LENGTH - 1)
    }
}
