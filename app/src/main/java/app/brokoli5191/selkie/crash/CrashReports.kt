package app.brokoli5191.selkie.crash

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.Application
import android.os.Build
import android.os.Process
import android.util.Log
import java.io.File
import kotlin.system.exitProcess

/**
 * Shows a page with the details when Selkie crashes, instead of just disappearing.
 *
 * @param describe writes the report, or returns null if there is no way to do that yet
 */
internal fun Application.reportCrashes(describe: (Throwable) -> String?) {
    val android = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, e ->
        val isReported = runCatching { isInView() && show(describe(e)) }.getOrDefault(false)
        if (!isReported) {
            android?.uncaughtException(thread, e)
        } else {
            Log.e("Selkie", "Crashed in ${thread.name}", e)
            // Nothing in here can be trusted any more. The page has a process of its own.
            Process.killProcess(Process.myPid())
            exitProcess(CRASHED)
        }
    }
}

private fun Application.show(report: String?): Boolean {
    startActivity(CrashReportActivity.intent(this, report ?: return false))
    return true
}

/** Android does not let an app open a page while the user is doing something else. */
private fun isInView(): Boolean {
    val state = RunningAppProcessInfo()
    ActivityManager.getMyMemoryState(state)
    return state.importance <= RunningAppProcessInfo.IMPORTANCE_VISIBLE
}

/** Whether this is the process that has nothing to do but to show the page. */
internal fun Application.isForCrashReport(): Boolean {
    val name =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Application.getProcessName()
        else runCatching { File("/proc/self/cmdline").readText().trim('\u0000') }.getOrDefault("")
    return name == packageName + CrashReportActivity.PROCESS
}

private const val CRASHED = 10
