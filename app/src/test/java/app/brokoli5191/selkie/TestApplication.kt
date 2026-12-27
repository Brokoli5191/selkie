package app.brokoli5191.selkie

import android.app.Application
import android.os.Looper
import org.robolectric.Shadows.shadowOf

/** Takes the place of [App], which loads native libraries that do not exist for the JVM. */
class TestApplication : Application() {
    /**
     * Robolectric calls this after each test and then throws away what the main thread has not done
     * yet. Compose has one queue for all tests and waits forever for a message that is lost, so no
     * activity of the app would be drawn again in the tests that follow.
     */
    override fun onTerminate() {
        super.onTerminate()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
