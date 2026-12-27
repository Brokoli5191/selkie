package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.download.OutputTemplate

/** Where files go and what they are called. */
object Storage : SettingGroup() {
    // Paths, empty for the usual place.
    val VideoFolder = text("video_folder")
    val AudioFolder = text("audio_folder")
    val ImageFolder = text("image_folder")
    val CommandFolder = text("command_folder")

    /** Whether everything goes to [SdCardFolder] instead. */
    val UseSdCard = switch("use_sd_card", false)
    /** The link that the file picker of Android gave. */
    val SdCardFolder = text("sd_card_folder")

    val FolderPerWebsite = switch("folder_per_website", false)
    val FolderPerPlaylist = switch("folder_per_playlist", false)
    /** A place that no gallery shows. */
    val HiddenFolder = switch("hidden_folder", false)

    /** For yt-dlp's `-o`. */
    val NameTemplate = text("name_template", OutputTemplate.TITLE_AND_ID)
    /** The one that the user wrote, also while another one is in use. */
    val OwnNameTemplate = text("own_name_template", OutputTemplate.TITLE_AND_ID)
    /** Only letters, digits and a few signs that every system understands. */
    val PlainNames = switch("plain_names", false)
}
