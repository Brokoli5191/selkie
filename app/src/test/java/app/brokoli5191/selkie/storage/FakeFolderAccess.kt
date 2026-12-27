package app.brokoli5191.selkie.storage

import android.net.Uri
import app.brokoli5191.selkie.ui.settings.samplePhone
import java.io.File

/** A phone on which every folder works that is not among the [problems]. */
class FakeFolderAccess : FolderAccess {
    override val phone = samplePhone()
    var cards = emptyList<Volume>()
    val problems = mutableMapOf<File, FolderProblem>()
    var sdCardProblem: SdCardProblem? = null

    /** The subtitles that were tried at last. */
    val subtitles = mutableMapOf<FolderUse, String?>()
    val kept = mutableListOf<Uri>()

    override fun volumes(): List<Volume> = listOf(phone) + cards

    override fun problemOf(
        folder: File,
        use: FolderUse,
        subtitles: String?,
    ): FolderProblem? {
        this.subtitles[use] = subtitles
        return problems[folder]
    }

    override fun problemOf(sdCard: Uri): SdCardProblem? = sdCardProblem

    override fun keep(tree: Uri) {
        kept += tree
    }

    override fun giveBack(tree: Uri) {
        kept -= tree
    }
}
