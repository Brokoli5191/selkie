package app.brokoli5191.selkie.settings

import java.io.File

/**
 * Android's own backup also brings what was only true for the phone before, for example when yt-dlp
 * was updated there. This forgets it.
 *
 * @param mark a file that no backup takes along
 */
fun Settings.forgetOtherPhone(mark: File) {
    if (!mark.createNewFile()) return
    val ofTheUser = setOf(Memory.LastType, Memory.WasWelcomed, Memory.SavedLinks, Memory.SkippedApp)
    replace(Memory.all - ofTheUser, texts = emptyMap())
}
