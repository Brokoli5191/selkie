package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.media.changesSound
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.files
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
    private val isOnline: suspend () -> Boolean,
    private val remember: Remember,
    private val time: TimeSource = TimeSource.Monotonic,
) : TaskRunner by media {

    override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
        val stream = Stream(task, updates)
        if (task.recording != Task.Recording.Stopped) {
            untilStopped(updates) { record(stream) }
                ?.let {
                    return it
                }
        }
        updates.progress(Progress(Progress.Stage.Processing))
        stream.keep()
        return stream.save() ?: TaskRunner.Result.Nothing
    }

    private suspend fun record(stream: Stream): TaskRunner.Result {
        // It has waited for the network, or somebody has closed the app in the meantime.
        if (stream.isLive) stream.keep()
        var inVain = 0
        while (true) {
            stream.begin = null
            val result =
                try {
                    media.run(stream.task, stream)
                } catch (_: SoundHasChanged) {
                    stream.keep()
                    return stream.save() ?: TaskRunner.Result.Nothing
                }
            if (!stream.isLive || result !is TaskRunner.Result.Failed) return result
            inVain = if (stream.wasWorthIt) 0 else inVain + 1
            stream.keep()
            val isBroken = result.error.category == ErrorCategory.Network
            // The queue goes on as soon as the phone is online again.
            if (isBroken && !isOnline()) return result
            // Most of the time, the stream is simply over.
            if (!isBroken || inVain == ATTEMPTS) return stream.save() ?: result
            delay(PAUSE)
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
        var begin: TimeMark? = null

        val wasWorthIt: Boolean
            get() = begin?.let { it.elapsedNow() >= WORTH_IT } == true

        private val preferences = (task.job as Task.Job.Media).preferences
        private val staging = library.staging(task.id, preferences.hiddenFolder)

        override fun found(info: MediaInfo, images: List<PostPart>?) {
            begin = time.markNow()
            val recording = if (info.isLive) Task.Recording.Running else null
            task = task.copy(info = info, recording = recording)
            updates.found(info, images)
        }

        /**
         * When a stream is over, yt-dlp makes the video, and that is better than [recordings]: it
         * has tags and everything else that somebody wants. But it does not care about the sound.
         */
        override fun progress(progress: Progress) {
            updates.progress(progress)
            val isOver = isLive && progress.stage == Progress.Stage.Processing
            if (isOver && staging.parts.files().any { it.changesSound() }) throw SoundHasChanged()
        }

        suspend fun keep() {
            val type = if (task.info.isSound) MediaType.Audio else preferences.type
            recordings.keep(staging, type)
        }

        /** Returns null if there is nothing. */
        suspend fun save(): TaskRunner.Result? =
            library.deliver(staging, task.info.isSound, preferences) { files ->
                remember(task, task.info, files, 0)
            }
    }

    /** Ends yt-dlp before it makes a video that plays too fast. */
    private class SoundHasChanged : Exception()

    private companion object {
        /** So many times in a row, a stream may break off right after its beginning. */
        const val ATTEMPTS = 5
        val WORTH_IT = 30.seconds
        val PAUSE = 3.seconds
    }
}
