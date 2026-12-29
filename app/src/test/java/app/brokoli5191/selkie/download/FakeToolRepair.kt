package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import kotlinx.coroutines.CompletableDeferred

/** An update goes on until the test ends it with [finish]. */
class FakeToolRepair(tool: Tool = Tool.YtDlp) : ToolRepair {
    var version = "1"

    /** The version that is unpacked when somebody needs the program for the first time. */
    var unpacks: String? = null

    /** Whether the user and the clock allow an update that nobody has asked for. */
    var isAllowed = false

    /** How many updates have begun. */
    var updates = 0
        private set

    /** Whether somebody has asked for another try after Python did not start. */
    var mayUnpack = false
        private set

    /** Why an update fails, if it does. */
    val problem =
        TaskError.of(ErrorCategory.Network, "No route to host", TaskError.Step.Install, tool)

    private var update: CompletableDeferred<String?>? = null

    override suspend fun version(): String {
        unpacks?.let { version = it }
        return version
    }

    override suspend fun repair(failedVersion: String, onUpdate: () -> Unit): ToolRepair.Result {
        if (version != failedVersion) return ToolRepair.Result.Repaired
        if (!isAllowed) return ToolRepair.Result.NotUpdated
        onUpdate()
        return when {
            update() != null -> ToolRepair.Result.NotUpdated
            version == failedVersion -> ToolRepair.Result.NothingNewer
            else -> ToolRepair.Result.Repaired
        }
    }

    override suspend fun update(): TaskError? {
        val update = update ?: CompletableDeferred<String?>().also { updates++ }
        this.update = update
        version = update.await() ?: return problem
        return null
    }

    override fun allowUnpacking() {
        mayUnpack = true
    }

    /** @param version what is in use afterwards, null if the update fails */
    fun finish(version: String?) {
        checkNotNull(update).complete(version)
        update = null
    }
}
