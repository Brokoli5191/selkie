package app.brokoli5191.selkie.crash

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import app.brokoli5191.selkie.download.withoutSecrets
import java.io.File
import kotlin.system.exitProcess

/**
 * Shows a page with the details when Selkie crashes, instead of just disappearing. If nobody is
 * looking at Selkie, the page comes at the next start.
 *
 * @param end ends this process, the page has one of its own
 * @param describe writes the report, or returns null if there is no way to do that yet
 */
internal fun Application.reportCrashes(
    end: () -> Unit = ::endProcess,
    describe: (Throwable) -> String?,
) {
    val android = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, e ->
        val isReported = runCatching { describe(e)?.let(::showOrKeep) != null }.getOrDefault(false)
        if (isReported) {
            log("Crashed in ${thread.name}\n${e.stackTraceToString()}")
            // Nothing in here can be trusted any more.
            end()
        } else {
            android?.uncaughtException(thread, e)
        }
    }
}

private fun endProcess() {
    Process.killProcess(Process.myPid())
    exitProcess(CRASHED)
}

/** Android cuts off what is too long, so every line gets its own entry. */
private fun log(text: String) = text.withoutSecrets().lineSequence().forEach { Log.e("Selkie", it) }

private fun Application.showOrKeep(report: String) =
    if (isInView()) show(report) else keptReport.writeText(report)

/** Tells about a crash that nobody has seen. Returns false if there was none. */
fun Context.showKeptReport(): Boolean {
    val file = keptReport
    if (!file.exists()) return false
    val report = runCatching { file.readText() }.getOrDefault("")
    // One that stays would come at every start, and nobody could get to Selkie any more.
    if (!file.delete() || report.isEmpty()) return false
    show(report)
    return true
}

private fun Context.show(report: String) = startActivity(CrashReportActivity.intent(this, report))

private val Context.keptReport: File
    get() = File(noBackupFilesDir, "crash.txt")

/**
 * Android does not let an app open a page while the user is doing something else, and does not say
 * so either. That is also the case for an app that downloads something in the background, although
 * Android ranks it above one that can only be seen.
 */
private fun isInView(): Boolean {
    val state = RunningAppProcessInfo()
    ActivityManager.getMyMemoryState(state)
    return state.importance == RunningAppProcessInfo.IMPORTANCE_FOREGROUND ||
        state.importance == RunningAppProcessInfo.IMPORTANCE_VISIBLE
}

/** Whether there was a crash that nobody has seen. */
internal fun Context.hasKeptReport(): Boolean = keptReport.exists()

/** Whether this is the process that has nothing to do but to show the page. */
internal fun Application.isForCrashReport(): Boolean = isProcess(CrashReportActivity.PROCESS)

/** @param ending what the manifest puts behind the name of the app for this process */
internal fun Application.isProcess(ending: String): Boolean {
    val name =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Application.getProcessName()
        else runCatching { File("/proc/self/cmdline").readText().trim('\u0000') }.getOrDefault("")
    return name == packageName + ending
}

private const val CRASHED = 10
