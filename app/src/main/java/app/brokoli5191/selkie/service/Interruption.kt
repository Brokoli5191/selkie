package app.brokoli5191.selkie.service

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.getSystemService
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.crash.hasKeptReport
import app.brokoli5191.selkie.ui.settings.allowedByAndroid

/** Why the app has ended in the middle of a download, as far as Android tells. */
enum class Interruption(@StringRes val message: Int) {
    Memory(R.string.interrupted_by_memory),
    /** This is a guess. But if it is right, there is a switch that helps. */
    Power(R.string.interrupted_by_power),
    Update(R.string.interrupted_by_update),
    Crash(R.string.interrupted_by_crash),
    Unknown(R.string.interrupted_by_android);

    companion object {
        /**
         * @param reason one of those in [ApplicationExitInfo], or null if Android does not tell
         * @param hasCrashed whether there is a report that nobody has seen yet
         * @param maySavePower whether Android may end the app to save power
         * @return null if it was the user, who then knows it already
         */
        @SuppressLint("InlinedApi") // Older versions only know fewer reasons.
        fun of(reason: Int?, hasCrashed: Boolean, maySavePower: Boolean): Interruption? =
            when (reason) {
                // Before version 14, that can also have been an update.
                ApplicationExitInfo.REASON_USER_REQUESTED -> null
                ApplicationExitInfo.REASON_PACKAGE_UPDATED -> Update
                ApplicationExitInfo.REASON_LOW_MEMORY -> Memory
                ApplicationExitInfo.REASON_ANR,
                ApplicationExitInfo.REASON_CRASH,
                ApplicationExitInfo.REASON_CRASH_NATIVE,
                ApplicationExitInfo.REASON_EXIT_SELF,
                ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> Crash

                ApplicationExitInfo.REASON_DEPENDENCY_DIED,
                ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE,
                ApplicationExitInfo.REASON_PERMISSION_CHANGE,
                ApplicationExitInfo.REASON_USER_STOPPED -> Unknown

                // What is left says little. Selkie ends itself after a crash, and that looks the
                // same as if somebody else had done it.
                else ->
                    when {
                        hasCrashed -> Crash
                        maySavePower -> Power
                        else -> Unknown
                    }
            }
    }
}

/** What has ended the app the last time, or null if it was the user. */
fun Context.lastInterruption(): Interruption? =
    Interruption.of(lastExitReason(), hasKeptReport(), !allowedByAndroid().background)

/** Android tells it since version 11. */
private fun Context.lastExitReason(): Int? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    // The latest comes first, also of the other processes of the app.
    return getSystemService<ActivityManager>()!!
        .getHistoricalProcessExitReasons(null, 0, 0)
        .firstOrNull { it.processName == packageName }
        ?.reason
}
