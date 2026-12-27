package app.brokoli5191.selkie.service

import android.content.Context
import android.os.PowerManager
import androidx.core.content.getSystemService
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/** Keeps the processor awake while the screen is off. */
interface WakeLock {
    /** Holds the lock for at most [timeout] from now on, also if it is held already. */
    fun acquire(timeout: Duration)

    fun release()
}

/**
 * Holds the lock whenever [isNeeded] is true, and never when it is false or this function is
 * canceled. It asks only for a few minutes at a time and renews that, so that the battery is not
 * drained if something here gets stuck.
 */
suspend fun WakeLock.holdWhile(isNeeded: Flow<Boolean>): Nothing {
    isNeeded.distinctUntilChanged().collectLatest { needed ->
        if (!needed) return@collectLatest
        try {
            while (true) {
                acquire(TIMEOUT)
                delay(TIMEOUT / 2)
            }
        } finally {
            release()
        }
    }
    awaitCancellation()
}

private val TIMEOUT = 10.minutes

class DeviceWakeLock(context: Context) : WakeLock {
    private val lock =
        context
            .getSystemService<PowerManager>()!!
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "selkie:download")
            .apply { setReferenceCounted(false) }

    override fun acquire(timeout: Duration) = lock.acquire(timeout.inWholeMilliseconds)

    override fun release() {
        if (lock.isHeld) lock.release()
    }
}
