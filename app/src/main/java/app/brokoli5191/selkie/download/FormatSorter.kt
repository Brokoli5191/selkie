package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType

/**
 * The order of formats for yt-dlp's `-S`, or an empty string to leave it all to yt-dlp.
 *
 * These fields count more than those of yt-dlp and of the website. `lang` has to be the first one,
 * otherwise a dubbed version wins over the original because of its codec or its resolution. It is
 * also needed if there is nothing else to say: on YouTube the codec counts more by default.
 */
fun DownloadPreferences.formatSorter(decodesAv1: Boolean): String {
    if (customSorting.isNotEmpty()) return customSorting
    val language = if (preferOriginalAudio) listOf("lang") else emptyList()
    val fields =
        if (type == MediaType.Audio) audioFields() else videoFields(decodesAv1) + audioFields()
    return (language + fields).joinToString(",")
}

/**
 * Which formats to combine, for yt-dlp's `-f`, or an empty string to leave that to yt-dlp.
 *
 * With `lang` in front, small files that hold picture and original sound together would win over
 * the large picture without any sound, because that one has no language. So if a website tells
 * which sound is the original one, take a picture without sound and add it. Everything after the
 * first slash is what yt-dlp does by itself.
 */
fun DownloadPreferences.formatSelector(): String =
    if (type == MediaType.Audio || !preferOriginalAudio || customSorting.isNotEmpty()) ""
    else "bv+ba[language_preference>0]/bv*+ba/b"

/** Whether yt-dlp takes the same formats for both. */
fun DownloadPreferences.choosesLike(other: DownloadPreferences): Boolean =
    type == other.type &&
        formatId == other.formatId &&
        formatSelector() == other.formatSelector() &&
        formatSorter(decodesAv1 = true) == other.formatSorter(decodesAv1 = true)

private fun DownloadPreferences.videoFields(decodesAv1: Boolean): List<String> =
    when (videoFormat) {
        VideoFormat.Compatible -> listOfNotNull("proto", "vcodec:h264", "ext", resolution.sorting)
        VideoFormat.Quality ->
            listOfNotNull(resolution.sorting, if (decodesAv1) "vcodec:av01" else "vcodec:vp9.2")
    }

private fun DownloadPreferences.audioFields(): List<String> =
    listOfNotNull(audioFormat.sorting, audioQuality.sorting)
