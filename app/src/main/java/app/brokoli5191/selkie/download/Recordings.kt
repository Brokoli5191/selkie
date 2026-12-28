package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessRunner
import app.brokoli5191.selkie.engine.PythonRuntime
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.media.changesSound
import app.brokoli5191.selkie.storage.Staging
import app.brokoli5191.selkie.storage.files
import app.brokoli5191.selkie.storage.pathIn
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Makes videos out of what there is of a live stream. yt-dlp does that when a stream is over, but
 * not if somebody stops it or if the connection breaks.
 *
 * @param prepare returns when everything is there that came with the app
 */
class Recordings(
    private val processes: ProcessRunner,
    private val runtime: PythonRuntime,
    private val prepare: suspend () -> Unit,
) {
    /**
     * Puts everything aside that is there, so the next part of the stream does not replace it.
     *
     * @param type what somebody wants. Many live streams do not have the sound without the picture.
     */
    suspend fun keep(staging: Staging, type: MediaType) =
        withContext(Dispatchers.IO) {
            val folder = staging.nextRecording()
            for (file in staging.media.files()) {
                file.moveTo(File(folder, file.pathIn(staging.media)))
            }
            for (part in staging.parts.files()) {
                val video = File(part.path.removeSuffix(".part"))
                val isMedium = MediaType.ofFile(video.name) in PLAYABLE
                if (!isMedium || video.nameWithoutExtension.endsWith(HALF)) continue
                val goal = File(folder, video.pathIn(staging.parts))
                finish(part, video, goal, type)
            }
        }

    private suspend fun finish(part: File, video: File, goal: File, type: MediaType) {
        val hasTooMuch = type == MediaType.Audio && MediaType.ofFile(video.name) == MediaType.Video
        val ending = if (hasTooMuch) "m4a" else video.extension
        // If the app is closed now, nobody takes half a copy for a whole one.
        val copy = video.resolveSibling("${video.nameWithoutExtension}$HALF.$ending")
        val command =
            listOf(runtime.ffmpeg, "-nostdin", "-y", "-loglevel", "error", "-i", part.path) +
                (if (hasTooMuch) listOf("-f", "mp4") else listOf("-map", "0:v?")) +
                listOf("-map", "0:a?", "-c:v", "copy", "-bsf:v", SANE_TIMES) +
                listOf("-c:a") +
                (if (part.changesSound()) listOf("aac", "-b:a", "192k") else listOf("copy")) +
                copy.path
        prepare()
        if (processes.run(command, runtime.environment).succeeded) {
            copy.moveTo(goal.withEnding(ending))
            part.delete()
            return
        }
        copy.delete()
        // The phone may be full. Good players know what to do with it as it is.
        if (part.length() > NEXT_TO_NOTHING && part.isTransportStream()) {
            part.moveTo(goal.withEnding("ts"))
        }
    }

    private fun File.withEnding(ending: String): File =
        resolveSibling("$nameWithoutExtension.$ending")

    /** What ffmpeg uses for most live streams. It needs no end. */
    private fun File.isTransportStream(): Boolean = inputStream().use { it.read() } == 'G'.code

    private fun File.moveTo(target: File) {
        target.parentFile?.mkdirs()
        if (!renameTo(target)) throw IOException("Cannot move $this to $target")
    }

    private companion object {
        val PLAYABLE = setOf(MediaType.Video, MediaType.Audio)

        /** At the end of a name. yt-dlp has the same for what it writes after a download. */
        const val HALF = ".temp"

        /**
         * For ffmpeg. Where the time of a stream begins anew, for example after an advertisement on
         * Twitch, it can write that a picture is only shown hours later. No MP4 can hold that.
         */
        const val SANE_TIMES = "setts=pts=if(gt((PTS-DTS)*TB\\,10)\\,DTS\\,PTS)"

        /** What ffmpeg says about an MP4 that lacks its end. Nobody can play that. */
        const val NO_INDEX = "moov atom not found"

        /** In bytes. A stream with less than that does not even have a picture. */
        const val NEXT_TO_NOTHING = 20_000
    }
}
