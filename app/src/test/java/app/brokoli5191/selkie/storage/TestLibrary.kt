package app.brokoli5191.selkie.storage

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.io.File

/** A real library with all its folders in [root]. The one for unfinished files is `.tmp`. */
fun libraryIn(root: File): MediaLibrary {
    val folders =
        Folders(
            video = root,
            audio = root,
            images = root,
            hidden = File(root, ".Selkie"),
            temporary = File(root, ".tmp"),
        )
    return DeviceMediaLibrary(ApplicationProvider.getApplicationContext<Application>()) { folders }
}
