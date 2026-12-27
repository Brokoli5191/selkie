package app.brokoli5191.selkie

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import app.brokoli5191.selkie.App.Companion.context
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.YtDlpUpdates
import app.brokoli5191.selkie.ui.common.LocalWindowWidthState
import app.brokoli5191.selkie.ui.page.AppEntry
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel
import app.brokoli5191.selkie.ui.theme.setSelkieContent
import app.brokoli5191.selkie.util.PreferenceUtil
import app.brokoli5191.selkie.util.setLanguage
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : AppCompatActivity() {
    private val dialogViewModel: DownloadDialogViewModel by viewModel()
    private val settings: Settings by inject()
    private val ytDlpUpdates: YtDlpUpdates by inject()
    private val queueObserver: QueueObserver by inject()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT < 33) {
            runBlocking { setLanguage(PreferenceUtil.getLocaleFromPreference()) }
        }
        // Otherwise the app was here before, and the link is on the sheet or done.
        if (savedInstanceState == null) {
            App.applicationScope.launch { ytDlpUpdates.updateIfDue() }
            offerLinkOf(intent)
        }

        context = this.baseContext
        setSelkieContent(settings) {
            val width = calculateWindowSizeClass(this).widthSizeClass
            CompositionLocalProvider(LocalWindowWidthState provides width) {
                AppEntry(dialogViewModel = dialogViewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        queueObserver.onAppVisible()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        offerLinkOf(intent)
    }

    private fun offerLinkOf(intent: Intent) {
        intent.sharedLink()?.let {
            dialogViewModel.postAction(DownloadDialogViewModel.Action.ShowSheet(listOf(it)))
        }
    }
}
