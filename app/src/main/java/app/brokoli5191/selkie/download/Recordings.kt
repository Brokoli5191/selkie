package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessRunner
import app.brokoli5191.selkie.engine.PythonRuntime
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.media.changesSound
import app.brokoli5191.selkie.media.extensionByContent
import app.brokoli5191.selkie.storage.Staging
import app.brokoli5191.selkie.storage.files
import app.brokoli5191.selkie.storage.pathIn
import java.io.DataInputStream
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
     * Puts everything aside that is there, so the next part of the stream does not replace it. The
     * stream goes on meanwhile, so this must not take any time. [finish] does the rest.
     *
     * @return whether there was anything that is not in the part before
     */
    suspend fun keep(staging: Staging): Boolean =
        withContext(Dispatchers.IO) {
            val last = staging.recordings.lastOrNull()
            val folder = staging.nextRecording()
            for (file in staging.media.files()) {
                file.moveTo(File(folder, file.pathIn(staging.media)))
            }
            for (part in staging.parts.files().filter { it.isPartOfMedium() }) {
                val path = part.pathIn(staging.parts).removeSuffix(UNFINISHED)
                part.moveTo(File(folder, path + UNFINISHED))
            }
            if (last != null) {
                if (folder.isBeginningOf(last)) folder.deleteRecursively()
                else if (last.isBeginningOf(folder)) last.deleteRecursively()
            }
            folder.exists()
        }

    /**
     * Forgets the last part if the program has all of it in what it has just finished. A file whose
     * size nobody knows looks like a stream, but if the connection breaks, it begins anew.
     */
    fun forgetBeginning(staging: Staging) {
        staging.recordings
            .lastOrNull()
            ?.takeIf { it.isBeginningOf(staging.parts) }
            ?.deleteRecursively()
    }

    private fun File.isBeginningOf(folder: File): Boolean {
        val others = folder.files()
        return files().all { file -> others.any { it.beginsWith(file) } }
    }

    /** Two parts of a stream differ from the first bytes on, so this only takes time for files. */
    private fun File.beginsWith(beginning: File): Boolean {
        var left = beginning.length()
        if (left > length()) return false
        val mine = ByteArray(PIECE)
        val other = ByteArray(PIECE)
        DataInputStream(inputStream()).use { file ->
            DataInputStream(beginning.inputStream()).use {
                while (left > 0) {
                    val size = minOf(left, PIECE.toLong()).toInt()
                    file.readFully(mine, 0, size)
                    it.readFully(other, 0, size)
                    // Behind the last piece is still the same as in the one before.
                    if (!mine.contentEquals(other)) return false
                    left -= size
                }
            }
        }
        return true
    }

    private fun File.isPartOfMedium(): Boolean {
        val medium = File(path.removeSuffix(UNFINISHED))
        val isHalf = medium.nameWithoutExtension.endsWith(HALF)
        return MediaType.ofFile(medium.name) in PLAYABLE && !isHalf && length() > 0
    }

    /**
     * Makes a video of everything that has been put aside.
     *
     * @param preferences what somebody wants. Many live streams do not have the sound without the
     *   picture.
     * @param log gets what ffmpeg says if it fails
     */
    suspend fun finish(staging: Staging, preferences: DownloadPreferences, log: TaskLogs.Log) =
        withContext(Dispatchers.IO) {
            for (folder in staging.recordings) {
                val parts = folder.files().filter { it.path.endsWith(UNFINISHED) }
                for (part in parts) finish(part, preferences, log)
                if (folder.files().isEmpty()) folder.deleteRecursively()
            }
        }

    private suspend fun finish(part: File, preferences: DownloadPreferences, log: TaskLogs.Log) {
        val video = File(part.path.removeSuffix(UNFINISHED))
        val wantsSound = preferences.type == MediaType.Audio
        val hasTooMuch = wantsSound && MediaType.ofFile(video.name) == MediaType.Video
        val ending =
            when {
                wantsSound && preferences.conversion == AudioConversion.Mp3 -> "mp3"
                hasTooMuch -> "m4a"
                !wantsSound && preferences.mergeToMkv -> "mkv"
                else -> video.extension
            }
        // If the app is closed now, nobody takes half a copy for a whole one.
        val copy = video.resolveSibling("${video.nameWithoutExtension}$HALF.$ending")
        val streams =
            when {
                !hasTooMuch -> listOf("-map", "0:v?")
                ending == "m4a" -> listOf("-f", "mp4")
                else -> emptyList()
            }
        val sound =
            when {
                ending == "mp3" && video.extension != "mp3" ->
                    listOf("libmp3lame") + preferences.audioQuality.forMp3()

                part.changesSound() -> listOf("aac", "-b:a", "192k")
                else -> listOf("copy")
            }
        val command =
            listOf(runtime.ffmpeg, "-nostdin", "-y", "-loglevel", "error", "-i", part.path) +
                streams +
                listOf("-map", "0:a?", "-c:v", "copy", "-bsf:v", SANE_TIMES, "-c:a") +
                sound +
                copy.path
        prepare()
        val output = processes.run(command, runtime.environment)
        if (output.succeeded) {
            copy.moveTo(video.withEnding(ending))
            part.delete()
            return
        }
        copy.delete()
        log.add("[selkie] ffmpeg cannot make a video of a recording")
        output.stderr.trim().lines().takeLast(LAST_LINES).forEach(log::add)
        // The phone may be full. Good players know what to do with most streams as they are.
        val isPlayable = part.length() > NEXT_TO_NOTHING && NO_INDEX !in output.stderr
        val container = if (isPlayable) part.container() else null
        if (container == null) part.delete() else part.moveTo(video.withEnding(container))
    }

    /** The same that yt-dlp makes of it. */
    private fun AudioQuality.forMp3(): List<String> =
        if (conversion.endsWith("K")) listOf("-b:a", conversion) else listOf("-q:a", conversion)

    private fun File.withEnding(ending: String): File =
        resolveSibling("$nameWithoutExtension.$ending")

    /** ffmpeg writes most live streams as MPEG-TS, whatever the ending says. */
    private fun File.container(): String? =
        if (inputStream().use { it.read() } == 'G'.code) "ts" else extensionByContent()

    private fun File.moveTo(target: File) {
        target.parentFile?.mkdirs()
        if (!renameTo(target)) throw IOException("Cannot move $this to $target")
    }

    private companion object {
        val PLAYABLE = setOf(MediaType.Video, MediaType.Audio)

        /** At the end of a path, as yt-dlp has it. */
        const val UNFINISHED = ".part"

        /** At the end of a name. yt-dlp has the same for what it writes after a download. */
        const val HALF = ".temp"

        /**
         * For ffmpeg. Where the time of a stream begins anew, for example after an advertisement on
         * Twitch, it can write that a picture is only shown hours later. No MP4 can hold that. Ten
         * seconds are more than any codec needs.
         */
        const val SANE_TIMES = "setts=pts=if(gt((PTS-DTS)*TB\\,10)\\,DTS\\,PTS)"

        /** What ffmpeg says about an MP4 that lacks its end. Nobody can play that. */
        const val NO_INDEX = "moov atom not found"

        /** In bytes. A stream with less than that does not even have a picture. */
        const val NEXT_TO_NOTHING = 20_000

        /** A broken stream has thousands of them, and the last ones say why ffmpeg gave up. */
        const val LAST_LINES = 10

        /** In bytes, what is compared at once. */
        const val PIECE = 1 shl 16
    }
}
