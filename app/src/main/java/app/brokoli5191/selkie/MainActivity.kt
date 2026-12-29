package app.brokoli5191.selkie

import android.os.Bundle
import app.brokoli5191.selkie.crash.showKeptReport
import app.brokoli5191.selkie.service.DownloadNotifications
import app.brokoli5191.selkie.service.InterruptionWatch
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.UpdateChecks
import app.brokoli5191.selkie.ui.navigation.SelkieApp
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import app.brokoli5191.selkie.ui.theme.StartingWindow
import app.brokoli5191.selkie.ui.theme.setSelkieContent
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : SelkieActivity() {
    private val sheet: SheetViewModel by viewModel()
    private val settings: Settings by inject()
    private val queueObserver: QueueObserver by inject()
    private val interruptions: InterruptionWatch by inject()
    private val updateChecks: UpdateChecks by inject()
    private val notifications: DownloadNotifications by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (showKeptReport()) return finish()
        sheet.forgetIfDone()
        // Choosing a language opens the window anew. Before Android 13, only windows are told.
        notifications.createChannels(this)
        // What was written into the sheet comes back if it is there from the start.
        savedInstanceState?.getBundle(SHEET)?.let(sheet::restore)
        setSelkieContent(settings) {
            StartingWindow(settings)
            SelkieApp(settings, sheet)
        }
    }

    override fun onStart() {
        super.onStart()
        queueObserver.onAppVisible()
        interruptions.onAppOpened()
        updateChecks.onAppVisible()
    }

    /** Whoever collects links in other apps comes back, and Android may have ended this one. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBundle(SHEET, sheet.save())
    }

    private companion object {
        const val SHEET = "sheet"
    }
}
