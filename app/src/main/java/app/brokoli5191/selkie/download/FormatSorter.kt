package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType

/**
 * The order of formats for yt-dlp's `-S`, or an empty string to leave it all to yt-dlp.
 *
 * These fields count more than yt-dlp's own, where the language stands in front of the resolution.
 * Without `lang` at the beginning, a dubbed version would win over the original because of its
 * codec or its resolution.
 */
fun DownloadPreferences.formatSorter(decodesAv1: Boolean): String {
    if (customSorting.isNotEmpty()) return customSorting
    val fields =
        if (type == MediaType.Audio) audioFields() else videoFields(decodesAv1) + audioFields()
    val language = if (preferOriginalAudio && fields.isNotEmpty()) listOf("lang") else emptyList()
    return (language + fields).joinToString(",")
}

private fun DownloadPreferences.videoFields(decodesAv1: Boolean): List<String> =
    when (videoFormat) {
        VideoFormat.Compatible -> listOfNotNull("proto", "vcodec:h264", "ext", resolution.sorting)
        VideoFormat.Quality ->
            listOfNotNull(resolution.sorting, if (decodesAv1) "vcodec:av01" else "vcodec:vp9.2")
    }

private fun DownloadPreferences.audioFields(): List<String> =
    listOfNotNull(audioFormat.sorting, audioQuality.sorting)
