package app.brokoli5191.selkie

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import app.brokoli5191.selkie.crash.showKeptReport
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.YtDlpUpdates
import app.brokoli5191.selkie.ui.navigation.SelkieApp
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import app.brokoli5191.selkie.ui.theme.setSelkieContent
import app.brokoli5191.selkie.update.AppUpdates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : AppCompatActivity() {
    private val sheet: SheetViewModel by viewModel()
    private val settings: Settings by inject()
    private val queueObserver: QueueObserver by inject()
    private val appScope: CoroutineScope by inject()
    private val ytDlpUpdates: YtDlpUpdates by inject()
    private val appUpdates: AppUpdates by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (showKeptReport()) return finish()
        // Otherwise somebody has only turned the phone or comes back.
        if (savedInstanceState == null) {
            appScope.launch { ytDlpUpdates.updateIfDue() }
            appScope.launch { appUpdates.checkIfDue() }
        }
        sheet.forgetIfDone()
        setSelkieContent(settings) { SelkieApp(settings, sheet) }
    }

    override fun onStart() {
        super.onStart()
        queueObserver.onAppVisible()
    }
}
