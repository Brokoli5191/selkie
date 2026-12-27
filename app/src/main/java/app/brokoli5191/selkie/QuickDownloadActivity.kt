package app.brokoli5191.selkie

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import app.brokoli5191.selkie.links.sharedLinks
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.sheet.DownloadFlow
import app.brokoli5191.selkie.ui.sheet.SheetState
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import app.brokoli5191.selkie.ui.sheet.canSaveFiles
import app.brokoli5191.selkie.ui.theme.setSelkieContent
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

/** Takes what was shared from another app and shows only the sheet on top of that app. */
class QuickDownloadActivity : AppCompatActivity() {
    private val sheet: SheetViewModel by viewModel()
    private val settings: Settings by inject()
    private val queueObserver: QueueObserver by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = sheet.state.value
        // Somebody has turned the phone while the sheet was sliding out.
        if (state.isDone) return finish()
        // After any other rotation the sheet is there already.
        if (state.step == SheetState.Step.Closed) take(intent)
        setSelkieContent(settings) { DownloadFlow(sheet, settings, onClosed = ::finish) }
    }

    override fun onStart() {
        super.onStart()
        queueObserver.onAppVisible()
    }

    /** The sheet for other links is still open behind the app that sends these. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent) {
        val links = intent.sharedLinks()
        when {
            links.isEmpty() -> say(R.string.no_link_in_text)
            settings[Behavior.AskFirst] || !canSaveFiles() -> sheet.open(links)
            else ->
                lifecycleScope.launch {
                    if (sheet.downloadAtOnce(links)) say(R.string.download_started)
                }
        }
    }

    /** Says something and disappears. */
    private fun say(text: Int) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
        finish()
    }
}
