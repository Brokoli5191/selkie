package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.media.MediaType

/**
 * What Selkie remembers by itself. Nothing here is a wish of the user, except [SavedLinks]. Most of
 * it is only true for one phone, see [forgetOtherPhone].
 */
object Memory : SettingGroup() {
    val LastType = choice("last_type", DownloadKind.Video)
    val WasWelcomed = switch("was_welcomed", false)
    val AskedForNotifications = switch("asked_for_notifications", false)

    /** After the second no, Android neither asks again nor says that there was one. */
    val RefusedLocalNetwork = switch("refused_local_network", false)

    val AppCheck = time("last_app_check")

    /** Links for later. */
    val SavedLinks = list("saved_links")

    private val YtDlpUpdate = time("last_yt_dlp_update")
    private val YtDlpTry = time("last_yt_dlp_try")
    private val GalleryDlUpdate = time("last_gallery_dl_update")
    private val GalleryDlTry = time("last_gallery_dl_try")

    /** When [tool] was updated, or found to be the newest version, for the last time. */
    fun lastUpdate(tool: Tool): Setting<Long> =
        when (tool) {
            Tool.YtDlp -> YtDlpUpdate
            Tool.GalleryDl -> GalleryDlUpdate
        }

    /** When somebody tried that for the last time, whether it worked or not. */
    fun lastTry(tool: Tool): Setting<Long> =
        when (tool) {
            Tool.YtDlp -> YtDlpTry
            Tool.GalleryDl -> GalleryDlTry
        }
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
