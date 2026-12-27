package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.update.AppVersion
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

object Updates : SettingGroup() {
    /** Whether Selkie looks for new versions of itself. It never installs them without asking. */
    val App = switch("app_updates", true)
    /** Whoever runs a pre-release wants to hear about the next one as well. */
    val AppPreReleases =
        switch(
            "app_pre_releases",
            AppVersion.parse(BuildConfig.VERSION_NAME)?.isPreRelease == true,
        )

    /** Whether the programs that do the work are updated by themselves. */
    val Automatic = switch("tool_updates", true)
    val Interval = choice("tool_update_interval", UpdateInterval.Week)
    /** Updates a program when a website has changed, and then tries once more. */
    val SelfHealing = switch("self_healing", true)

    val Channel = choice("yt_dlp_channel", YtDlpChannel.Nightly)
}

enum class UpdateInterval(val duration: Duration) {
    Day(1.days),
    Week(7.days),
    Month(30.days),
}
