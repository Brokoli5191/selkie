package app.brokoli5191.selkie.ui.scene

import android.content.res.Resources
import androidx.annotation.RawRes
import app.brokoli5191.selkie.R
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * All pictures of the app. There are few of them on purpose: they stand where a page would be empty
 * otherwise, or where they show something. Each one is an SVG file, and `docs/DRAWINGS.md` says how
 * to draw one.
 */
enum class Picture(@param:RawRes internal val file: Int) {
    Welcome(R.raw.scene_welcome),
    Home(R.raw.scene_home),
    History(R.raw.scene_history),
    Appearance(R.raw.scene_appearance),
    About(R.raw.scene_about),
}

/** The drawings that have been read. All of them together need less memory than one thumbnail. */
internal object Drawings {
    private val drawings = ConcurrentHashMap<Picture, Drawing>()

    fun get(picture: Picture, resources: Resources): Drawing =
        drawings.getOrPut(picture) {
            resources.openRawResource(picture.file).use(::readDrawing)
        }
}

/** Reads all pictures before somebody opens a page with one, so the page does not have to wait. */
suspend fun preparePictures(resources: Resources) =
    withContext(Dispatchers.Default) { Picture.entries.forEach { Drawings.get(it, resources) } }
