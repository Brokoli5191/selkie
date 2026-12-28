package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.gallery.PostPart
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred

/** Keeps what a runner reports, and tells it when somebody stops a recording. */
class RecordedUpdates : TaskRunner.Updates {
    private val stopped = CompletableDeferred<Unit>()
    val found = CopyOnWriteArrayList<MediaInfo>()
    /** What the task shall keep of the last post. */
    var images: List<PostPart>? = null
        private set

    val progress = CopyOnWriteArrayList<Progress>()

    override fun found(info: MediaInfo, images: List<PostPart>?) {
        found += info
        this.images = images
    }

    override fun progress(progress: Progress) {
        this.progress += progress
    }

    fun stop() {
        stopped.complete(Unit)
    }

    override suspend fun awaitStop() = stopped.await()
}
