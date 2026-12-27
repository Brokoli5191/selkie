package app.brokoli5191.selkie.ui.settings

import android.app.Application
import android.os.Environment
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.storage.Volume
import java.io.File

/** Robolectric has the folder for downloads in a place of its own, below another storage. */
internal fun samplePhone(): Volume {
    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    return Volume(downloads.parentFile!!, "Internal storage", isPhone = true)
}

internal val sampleCard = Volume(File("/storage/1A2B-3C4D"), "SD card", isPhone = false)

internal fun sampleDownloadSettings(settings: Settings): DownloadSettings {
    val context = ApplicationProvider.getApplicationContext<Application>()
    return DownloadSettings(settings, CookieStore(context), File("archive"))
}

/** A tap would leave a glow behind that looks different in every picture. */
internal fun SemanticsNodeInteraction.clickForPicture() {
    performSemanticsAction(SemanticsActions.OnClick)
}
