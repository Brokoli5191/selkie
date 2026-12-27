package app.brokoli5191.selkie.storage

import app.brokoli5191.selkie.media.MediaType
import java.io.File

/**
 * A finished file that is about to be saved.
 *
 * @param path relative to the target folder, with `/` between the parts
 * @param type decides about the target folder
 * @param isMedium false for a file that only accompanies another one, such as subtitles
 */
data class StagedFile(
    val file: File,
    val path: String,
    val type: MediaType,
    val isMedium: Boolean,
) {
    companion object {
        /** @param audioOnly there are no pictures in the files, whatever their names say */
        fun listOf(staging: Staging, audioOnly: Boolean): List<StagedFile> {
            val media = staging.media.files()

            fun typeOf(file: File): MediaType? {
                val type = MediaType.ofFile(file.name)
                return if (type == MediaType.Video && audioOnly) MediaType.Audio else type
            }

            // Nothing accompanies a picture, and Android keeps other files out of its folder.
            val leading = media.filter {
                typeOf(it) == MediaType.Video || typeOf(it) == MediaType.Audio
            }

            // Subtitles have the name of their video and belong into the same folder.
            fun typeOfCompanion(file: File): MediaType? =
                leading
                    .filter { file.path.startsWith(it.path.removeSuffix(it.extension)) }
                    .maxByOrNull { it.path.length - it.extension.length }
                    ?.let(::typeOf)

            val usual = leading.firstNotNullOfOrNull(::typeOf) ?: MediaType.Video
            return media.map { file ->
                val type = typeOf(file)
                StagedFile(
                    file = file,
                    path = file.pathIn(staging.media),
                    type = type ?: typeOfCompanion(file) ?: usual,
                    isMedium = type != null,
                )
            } +
                staging.images.files().map { file ->
                    // A saved thumbnail. The history is about the video that it belongs to.
                    StagedFile(file, file.pathIn(staging.images), MediaType.Image, isMedium = false)
                }
        }

        private fun File.files(): List<File> =
            walkTopDown().filter(File::isFile).sortedBy(File::getPath).toList()

        private fun File.pathIn(folder: File): String = relativeTo(folder).invariantSeparatorsPath
    }
}
