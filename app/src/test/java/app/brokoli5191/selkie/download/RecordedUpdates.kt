package app.brokoli5191.selkie.download

/** Keeps what a runner reports. */
class RecordedUpdates : TaskRunner.Updates {
    val found = mutableListOf<MediaInfo>()
    val progress = mutableListOf<Progress>()

    override fun found(info: MediaInfo) {
        found += info
    }

    override fun progress(progress: Progress) {
        this.progress += progress
    }
}
