package app.brokoli5191.selkie.crash

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import app.brokoli5191.selkie.MainActivity
import app.brokoli5191.selkie.SelkieActivity
import app.brokoli5191.selkie.service.DownloadNotifications
import app.brokoli5191.selkie.service.InterruptionService
import app.brokoli5191.selkie.settings.SettingStore
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.crash.CrashReportScreen
import app.brokoli5191.selkie.ui.theme.setSelkieContent

/**
 * Tells about a crash. It runs in a process of its own and uses nothing of the rest of the app, not
 * even the settings, because any of it could be the reason for the crash.
 */
class CrashReportActivity : SelkieActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Whoever sees this page knows that nothing goes on any more.
        InterruptionService.cancel(this)
        DownloadNotifications(this) { true }.hideInterrupted()
        val report = intent.getStringExtra(REPORT).orEmpty()
        setSelkieContent(Settings(NothingStored)) {
            CrashReportScreen(report, onStartAgain = ::startAgain)
        }
    }

    /**
     * This page goes away with its task, otherwise Android would open it again from the recents.
     */
    private fun startAgain() =
        startActivity(
            Intent.makeRestartActivityTask(ComponentName(this, MainActivity::class.java)),
        )

    private object NothingStored : SettingStore {
        override fun read(key: String): String? = null

        override fun write(key: String, value: String?) = Unit
    }

    companion object {
        /** The end of the name that the manifest gives to the process. */
        const val PROCESS = ":crash"
        private const val REPORT = "error_report"

        fun intent(context: Context, report: String): Intent =
            Intent(context, CrashReportActivity::class.java)
                .setAction("${context.packageName}.error_report")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(REPORT, report)
    }
}
