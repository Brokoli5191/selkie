package app.brokoli5191.selkie

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import app.brokoli5191.selkie.links.isFromRecentApps
import app.brokoli5191.selkie.links.linksInClipboard
import app.brokoli5191.selkie.links.sharedLinks
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.sheet.DownloadFlow
import app.brokoli5191.selkie.ui.sheet.SheetState
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import app.brokoli5191.selkie.ui.sheet.canSaveFiles
import app.brokoli5191.selkie.ui.text.announcement
import app.brokoli5191.selkie.ui.theme.setSelkieContent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * Shows only the sheet, on top of whatever app is open. The links are what that app has shared, or
 * what is in the clipboard if somebody has tapped the tile in the quick settings.
 */
class QuickDownloadActivity : AppCompatActivity() {
    private val sheet: SheetViewModel by viewModel()
    private val settings: Settings by inject()
    private val queueObserver: QueueObserver by inject()

    /** Empty if nothing is left to do, null as long as somebody has to look into the clipboard. */
    private var links: List<String>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        links = savedInstanceState?.getStringArrayList(LINKS)
        val state = sheet.state.value
        // Somebody has turned the phone while the sheet was sliding out, or while Android was
        // asking about notifications.
        if (state.isDone || links?.isEmpty() == true) return finish()
        // After any other rotation the sheet is there already.
        if (state.step == SheetState.Step.Closed) links?.let { take(it) } ?: take(intent)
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && links == null) takeFromClipboard()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // What the sheet has taken care of must not be offered again.
        val left = if (sheet.state.value.isDone) emptyList() else links
        outState.putStringArrayList(LINKS, left?.let { ArrayList(it) })
    }

    private fun take(intent: Intent) {
        when {
            // The links in there were taken some time ago.
            intent.isFromRecentApps -> finish()
            // Android had sent it before it heard that this window closes.
            isFinishing -> startActivity(forNextWindow(intent))
            intent.action != ACTION_CLIPBOARD -> take(intent.sharedLinks())
            hasWindowFocus() -> takeFromClipboard()
            else -> {
                links = null
                // If a sheet for other links is still open, it has the focus.
                sheet.close()
            }
        }
    }

    /** Other apps also send pictures, and only the window that got them may pass them on. */
    private fun forNextWindow(intent: Intent) =
        Intent(this, QuickDownloadActivity::class.java)
            .setAction(intent.action)
            .setDataAndType(intent.data, intent.type)
            .putExtra(Intent.EXTRA_TEXT, intent.getCharSequenceExtra(Intent.EXTRA_TEXT))

    /** Whoever does not have the focus gets nothing but an empty clipboard from Android. */
    private fun takeFromClipboard() = take(linksInClipboard(), R.string.no_link_in_clipboard)

    /** @param nothing what to say if there is no link */
    private fun take(links: List<String>, @StringRes nothing: Int = R.string.no_link_in_text) {
        this.links = links
        when {
            links.isEmpty() -> {
                say(nothing)
                finish()
            }

            settings[Behavior.AskFirst] || !canSaveFiles() -> sheet.open(links)
            else ->
                lifecycleScope.launch {
                    if (sheet.downloadAtOnce(links)) {
                        // DownloadFlow closes the window. It may have a question before that.
                        this@QuickDownloadActivity.links = emptyList()
                        say(sheet.obstacle.first()?.announcement ?: R.string.download_started)
                    }
                }
        }
    }

    private fun say(@StringRes text: Int) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    companion object {
        private const val ACTION_CLIPBOARD = "app.brokoli5191.selkie.action.CLIPBOARD"
        private const val LINKS = "links"

        /** For the links that are in the clipboard. */
        fun forClipboard(context: Context): Intent =
            Intent(context, QuickDownloadActivity::class.java).setAction(ACTION_CLIPBOARD)
    }
}
