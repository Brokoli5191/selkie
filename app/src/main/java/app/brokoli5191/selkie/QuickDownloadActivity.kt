package app.brokoli5191.selkie

import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import app.brokoli5191.selkie.ui.common.LocalDarkTheme
import app.brokoli5191.selkie.ui.common.SettingsProvider
import app.brokoli5191.selkie.ui.page.download.DownloadSheets
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel.Action
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.util.PreferenceUtil
import app.brokoli5191.selkie.util.matchUrlFromSharedText
import app.brokoli5191.selkie.util.setLanguage
import kotlinx.coroutines.runBlocking
import org.koin.androidx.viewmodel.ext.android.viewModel

/** Takes a link that was shared from another app and shows only the sheet on top of that app. */
class QuickDownloadActivity : ComponentActivity() {
    private val viewModel: DownloadDialogViewModel by viewModel()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent.sharedLink()
        if (link.isNullOrEmpty()) {
            finish()
            return
        }

        enableEdgeToEdge()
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
        setContent {
            SettingsProvider(calculateWindowSizeClass(this).widthSizeClass) {
                SelkieTheme(
                    darkTheme = LocalDarkTheme.current.isDarkTheme(),
                    isHighContrastModeEnabled = LocalDarkTheme.current.isHighContrastModeEnabled,
                ) {
                    DownloadSheets(viewModel, onClosed = ::finish)
                }
            }
        }
    }

    private fun Intent.sharedLink(): String? =
        when (action) {
            Intent.ACTION_VIEW -> dataString
            Intent.ACTION_SEND -> getStringExtra(Intent.EXTRA_TEXT)?.let(::matchUrlFromSharedText)
            else -> null
        }
}
