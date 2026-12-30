package app.brokoli5191.selkie.util

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo

/**
 * Whether somebody can see Selkie. An app that downloads something in the background cannot be
 * seen, although Android ranks it above one that can only be seen.
 */
internal fun isInView(): Boolean {
    val state = RunningAppProcessInfo()
    ActivityManager.getMyMemoryState(state)
    return state.importance == RunningAppProcessInfo.IMPORTANCE_FOREGROUND ||
        state.importance == RunningAppProcessInfo.IMPORTANCE_VISIBLE
}
