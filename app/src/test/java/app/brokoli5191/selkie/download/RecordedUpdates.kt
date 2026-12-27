package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.gallery.PostPart

/** Keeps what a runner reports. */
class RecordedUpdates : TaskRunner.Updates {
    val found = mutableListOf<MediaInfo>()
    /** What the task shall keep of the last post. */
    var images: List<PostPart>? = null
        private set

    val progress = mutableListOf<Progress>()

    override fun found(info: MediaInfo, images: List<PostPart>?) {
        found += info
        this.images = images
    }

    override fun progress(progress: Progress) {
        this.progress += progress
    }
}
