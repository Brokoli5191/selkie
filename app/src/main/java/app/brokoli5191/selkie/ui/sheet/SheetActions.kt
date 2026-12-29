package app.brokoli5191.selkie.ui.sheet

import app.brokoli5191.selkie.download.Consent
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.settings.DownloadKind

/** What can be done on the sheet for new downloads. */
interface SheetActions {
    /** The links in the clipboard. */
    fun paste(): List<String>

    /** Goes on with these links. */
    fun take(links: List<String>)

    /** Takes a link out of the saved ones. */
    fun forget(link: String)

    fun editLinks()

    fun remove(link: String)

    fun choose(kind: DownloadKind)

    /** Does what helps if nobody could find out what is behind the link. */
    fun fix(remedy: Remedy)

    /** Chooses a part of a post, or not. */
    fun toggle(part: PostPart)

    /** Chooses all parts of a post, or none. */
    fun toggleAll()

    /** Shows the images next to the videos of a post. */
    fun showImages()

    fun showFormats()

    fun showPlaylist()

    /** Lets the downloads use the network that is there, but only those of this sheet. */
    fun allow(consent: Consent)

    fun download()

    /** Shows a file from an earlier download in another app. */
    fun open(file: String)

    fun saveForLater()

    /** Lets Android ask again about saving files, or shows its settings if it does not. */
    fun allowStorage()

    /** Shows what takes up the space on the phone. */
    fun openStorageSettings()
}
