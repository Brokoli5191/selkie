package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.media.changesSound
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.files
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Records live streams. They are unlike other downloads: nobody knows how long they go on, and what
 * is missed does not come back. So whoever stops one gets what there is, and if the connection
 * breaks, the recording goes on in another file.
 *
 * @param media does the work, and everything that is not a live stream
 * @param isOnline whether the phone itself has a connection
 */
class LiveRunner(
    private val media: TaskRunner,
    private val recordings: Recordings,
    private val library: MediaLibrary,
    private val logs: TaskLogs,
    private val isOnline: suspend () -> Boolean,
    private val remember: Remember,
    private val time: TimeSource = TimeSource.Monotonic,
) : TaskRunner by media {
    /**
     * How long the recording of each task is so far, in seconds. The programs say that while they
     * write, and nobody asks the files for it, so it begins anew after the app was closed.
     */
    private val lengths = ConcurrentHashMap<String, Int>()

    override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
        val stream = Stream(task, updates)
        if (task.recording != Task.Recording.Stopped) {
            untilStopped(updates) { record(stream) }
                ?.let {
                    return it
                }
        }
        stream.keep()
        return stream.save() ?: TaskRunner.Result.Nothing
    }

    private suspend fun record(stream: Stream): TaskRunner.Result {
        // It has waited for the network, or somebody has closed the app in the meantime.
        if (stream.isLive) stream.keep()
        var lastSeen = time.markNow()
        var pause = PAUSE
        while (true) {
            stream.beginPart()
            val result =
                try {
                    media.run(stream.task, stream)
                } catch (_: SoundHasChanged) {
                    stream.keep()
                    return stream.save() ?: TaskRunner.Result.Nothing
                }
            if (!stream.isLive || result !is TaskRunner.Result.Failed) return result
            if (stream.keep() && stream.wasWorthIt) {
                lastSeen = time.markNow()
                pause = PAUSE
            }
            when (result.error.category) {
                // The website says that the stream is over.
                ErrorCategory.Unavailable,
                ErrorCategory.NotYetBegun,
                ErrorCategory.NoVideoInPost -> return stream.save() ?: result

                // Nobody but the user can help, and nothing gets lost until then.
                ErrorCategory.StorageFull,
                ErrorCategory.FolderProblem -> return result

                // The queue goes on as soon as the phone is online again.
                ErrorCategory.Network -> if (!isOnline()) return result

                // Without anything to lose, this is an error like any other. And if the stream has
                // come to its end, it would only be the same once more.
                else -> if (stream.isEmpty || stream.isOver) return stream.save() ?: result
            }
            val patience = if (stream.isEmpty) PATIENCE_AT_THE_BEGINNING else PATIENCE
            if (lastSeen.elapsedNow() >= patience) return stream.save() ?: result
            stream.progress(Progress(Progress.Stage.Waiting))
            delay(pause)
            pause = minOf(pause * 2, LONGEST_PAUSE)
        }
    }

    /** Returns null if somebody has stopped the stream and what there is has not been saved yet. */
    private suspend fun untilStopped(
        updates: TaskRunner.Updates,
        work: suspend () -> TaskRunner.Result,
    ): TaskRunner.Result? {
        var end: Result<TaskRunner.Result>? = null
        var isStopped = false
        // Whatever happens in the last moment: what is in the folder of the user is there.
        fun saved() = end?.getOrNull() as? TaskRunner.Result.Completed
        try {
            coroutineScope {
                val recording = launch { end = runCatching { work() } }
                val watcher = launch {
                    updates.awaitStop()
                    isStopped = true
                    recording.cancel()
                }
                recording.join()
                watcher.cancelAndJoin()
            }
        } catch (e: CancellationException) {
            // This is about the whole task, for example because the phone has lost the network.
            return saved() ?: throw e
        }
        return if (isStopped) saved() else end?.getOrThrow()
    }

    /** Knows the stream even when the website does not know it any more. */
    private inner class Stream(task: Task, private val updates: TaskRunner.Updates) :
        TaskRunner.Updates by updates {
        var task = task
            private set

        val isLive: Boolean
            get() = task.recording != null

        /** When yt-dlp has begun with the latest part. */
        private var begin: TimeMark? = null

        /** What there was before that. */
        private var secondsBefore = 0

        val wasWorthIt: Boolean
            get() = begin?.let { it.elapsedNow() >= WORTH_IT } == true

        /** Whether the latest part has ended by itself. Something around it can fail even then. */
        var isOver = false
            private set

        /** What somebody wants, even if this website has only sound. */
        private val preferences: DownloadPreferences
            get() {
                val preferences = (task.job as Task.Job.Media).preferences
                return if (task.info.isSound) preferences.copy(type = MediaType.Audio)
                else preferences
            }

        private val staging = library.staging(task.id, preferences.hiddenFolder)

        /** Whether nothing has been recorded so far. */
        val isEmpty: Boolean
            get() = staging.recordings.isEmpty()

        fun beginPart() {
            begin = null
            if (isEmpty) lengths -= task.id
            secondsBefore = lengths[task.id] ?: 0
        }

        override fun found(info: MediaInfo, images: List<PostPart>?) {
            begin = time.markNow()
            val recording = if (info.isLive) Task.Recording.Running else null
            task = task.copy(info = info, recording = recording)
            updates.found(info, images)
            // It is not waiting any more.
            if (info.isLive) progress(Progress())
        }

        /**
         * When a stream is over, yt-dlp makes the video, and that is better than [recordings]: it
         * has tags and everything else that somebody wants. But it does not care about the sound.
         */
        override fun progress(progress: Progress) {
            val isRecording = isLive && progress.stage == Progress.Stage.Downloading
            updates.progress(if (isRecording) progress.ofAllParts() else progress)
            val isComplete = isRecording && progress.fraction == 1f
            val isProcessing = isLive && progress.stage == Progress.Stage.Processing
            isOver = isComplete || isProcessing
            if (isComplete) recordings.forgetBeginning(staging)
            if (isProcessing && staging.parts.files().any { it.changesSound() }) {
                throw SoundHasChanged()
            }
        }

        /** The programs only know their own part, and only that is complete when they say so. */
        private fun Progress.ofAllParts(): Progress {
            secondsRecorded?.let { lengths[task.id] = secondsBefore + it }
            return copy(
                fraction = null,
                secondsRecorded = lengths[task.id]?.takeIf { it > 0 },
                bytesRecorded = staging.size.takeIf { it > 0 },
            )
        }

        /** Returns whether there is something new. */
        suspend fun keep(): Boolean = recordings.keep(staging)

        override suspend fun beforeSaving(log: TaskLogs.Log) {
            if (isEmpty) return
            // From now on, nobody needs the network.
            updates.progress(Progress(Progress.Stage.Processing))
            recordings.finish(staging, preferences, log)
        }

        /** Returns null if there is nothing. */
        suspend fun save(): TaskRunner.Result? =
            logs.open(task.id).use { log ->
                beforeSaving(log)
                library.deliver(staging, task.info.isSound, preferences, log) { files ->
                    remember(task, task.info, files, 0)
                }
            }
    }

    /** Ends yt-dlp before it makes a video that plays too fast. */
    private class SoundHasChanged : Exception()

    private companion object {
        /** Whatever breaks off sooner than that can break off again and again. */
        val WORTH_IT = 30.seconds

        /** So long, a stream may be gone. After that it is over, whatever the website says. */
        val PATIENCE = 10.minutes
        val PATIENCE_AT_THE_BEGINNING = 1.minutes

        /** Before the first attempt. Each of the next ones waits twice as long. */
        val PAUSE = 3.seconds
        val LONGEST_PAUSE = 30.seconds
    }
}
