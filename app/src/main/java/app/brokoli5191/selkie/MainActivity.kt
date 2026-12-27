package app.brokoli5191.selkie

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import app.brokoli5191.selkie.crash.showKeptReport
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.ToolUpdates
import app.brokoli5191.selkie.ui.navigation.SelkieApp
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import app.brokoli5191.selkie.ui.theme.setSelkieContent
import app.brokoli5191.selkie.update.AppUpdates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.koin.core.qualifier.named

class MainActivity : AppCompatActivity() {
    private val sheet: SheetViewModel by viewModel()
    private val settings: Settings by inject()
    private val queueObserver: QueueObserver by inject()
    private val appScope: CoroutineScope by inject()
    private val appUpdates: AppUpdates by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (showKeptReport()) return finish()
        // Otherwise somebody has only turned the phone or comes back.
        if (savedInstanceState == null) {
            // One after the other. Each of them needs the phone's whole power for a moment.
            appScope.launch {
                Tool.entries.forEach { get<ToolUpdates>(named(it)).updateIfDue() }
            }
            appScope.launch { appUpdates.checkIfDue() }
        }
        sheet.forgetIfDone()
        // What was written into the sheet comes back if it is there from the start.
        savedInstanceState?.getBundle(SHEET)?.let(sheet::restore)
        setSelkieContent(settings) { SelkieApp(settings, sheet) }
    }

    override fun onStart() {
        super.onStart()
        queueObserver.onAppVisible()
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
