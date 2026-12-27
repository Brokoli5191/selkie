package app.brokoli5191.selkie.download

import kotlinx.coroutines.CompletableDeferred

/** An update goes on until the test ends it with [finish]. */
class FakeYtDlpRepair : YtDlpRepair {
    override var version = "1"

    /** Whether the user and the clock allow an update that nobody has asked for. */
    var isAllowed = false

    /** How many updates have begun. */
    var updates = 0
        private set

    private var update: CompletableDeferred<String?>? = null

    override suspend fun repair(failedVersion: String, onUpdate: () -> Unit): YtDlpRepair.Result {
        if (version != failedVersion) return YtDlpRepair.Result.Repaired
        if (!isAllowed) return YtDlpRepair.Result.NotUpdated
        onUpdate()
        return when {
            !update() -> YtDlpRepair.Result.NotUpdated
            version == failedVersion -> YtDlpRepair.Result.NothingNewer
            else -> YtDlpRepair.Result.Repaired
        }
    }

    override suspend fun update(): Boolean {
        val update = update ?: CompletableDeferred<String?>().also { updates++ }
        this.update = update
        version = update.await() ?: return false
        return true
    }

    /** @param version what is in use afterwards, null if the update fails */
    fun finish(version: String?) {
        checkNotNull(update).complete(version)
        update = null
    }
}
