package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.media.MediaType

/** What Selkie remembers by itself. Nothing here is a wish of the user, except [SavedLinks]. */
object Memory : SettingGroup() {
    val LastType = choice("last_type", DownloadKind.Video)
    val WasWelcomed = switch("was_welcomed", false)
    val AskedForNotifications = switch("asked_for_notifications", false)
    /** When yt-dlp was updated, or found to be the newest version, for the last time. */
    val YtDlpUpdate = time("last_yt_dlp_update")
    /** When somebody tried that for the last time, whether it worked or not. */
    val YtDlpTry = time("last_yt_dlp_try")
    val AppCheck = time("last_app_check")

    /** Links for later. */
    val SavedLinks = list("saved_links")
}

/**
 * What the sheet for a new download makes of a link.
 *
 * @param type nobody can tell what comes out of a command
 */
enum class DownloadKind(val type: MediaType?) {
    Video(MediaType.Video),
    Audio(MediaType.Audio),
    Command(null),
}
