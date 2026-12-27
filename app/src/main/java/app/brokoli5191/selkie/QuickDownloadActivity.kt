package app.brokoli5191.selkie

import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.common.LocalWindowWidthState
import app.brokoli5191.selkie.ui.page.download.DownloadSheets
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel.Action
import app.brokoli5191.selkie.ui.theme.setSelkieContent
import app.brokoli5191.selkie.util.PreferenceUtil
import app.brokoli5191.selkie.util.setLanguage
import kotlinx.coroutines.runBlocking
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

/** Takes a link that was shared from another app and shows only the sheet on top of that app. */
class QuickDownloadActivity : ComponentActivity() {
    private val viewModel: DownloadDialogViewModel by viewModel()
    private val settings: Settings by inject()
    private val queueObserver: QueueObserver by inject()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent.sharedLink()
        if (link == null) {
            finish()
            return
        }

        window.setBackgroundDrawable(ColorDrawable(0))
        window.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
        )
        if (Build.VERSION.SDK_INT < 33) {
            runBlocking { setLanguage(PreferenceUtil.getLocaleFromPreference()) }
        }

        // After a rotation the sheet is there already.
        if (viewModel.isIdle) viewModel.postAction(Action.ShowSheet(listOf(link)))
        setSelkieContent(settings) {
            val width = calculateWindowSizeClass(this).widthSizeClass
            CompositionLocalProvider(LocalWindowWidthState provides width) {
                DownloadSheets(viewModel, onClosed = ::finish)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        queueObserver.onAppVisible()
    }

    /** The sheet for another link is still open behind the app that sends this one. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.sharedLink()?.let { viewModel.postAction(Action.ShowSheet(listOf(it))) }
    }
}
