package app.brokoli5191.selkie.storage

import android.content.Context
import android.media.MediaScannerConnection
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.Resetter

/** Takes the place of the media scanner. The one of Robolectric never answers. */
@Implements(MediaScannerConnection::class)
class FakeGallery {
    companion object {
        val files = CopyOnWriteArrayList<String>()
        var answers = true
        var asked = CompletableDeferred<Unit>()

        @JvmStatic
        @Implementation
        fun scanFile(
            context: Context?,
            paths: Array<String>,
            mimeTypes: Array<String>?,
            callback: MediaScannerConnection.OnScanCompletedListener?,
        ) {
            files += paths
            if (answers) paths.forEach { callback?.onScanCompleted(it, null) }
            asked.complete(Unit)
        }

        @JvmStatic
        @Resetter
        fun reset() {
            files.clear()
            answers = true
            asked = CompletableDeferred()
        }
    }
}
