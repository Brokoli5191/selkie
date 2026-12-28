package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType

/**
 * The order of formats for yt-dlp's `-S`, or an empty string to leave it all to yt-dlp.
 *
 * These fields count more than those of yt-dlp and of the website. `lang` has to be the first one,
 * otherwise a dubbed version wins over the original because of its codec or its resolution. It is
 * also needed if there is nothing else to say: on YouTube the codec counts more by default.
 *
 * The resolution comes before the codec, because many videos have the best codec only in small.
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

/**
 * Takes the formats that somebody has picked by hand, for yt-dlp's `-f`.
 *
 * If a download has to wait, the website is asked again when it begins. Its formats can have other
 * IDs by then, and YouTube numbers the languages of a sound anew each time. So an ID only counts if
 * the language is right, and after it comes what the format was like: one that is not larger, or
 * else any.
 */
fun List<Format>.toSelector(): String = joinToString("+", transform = Format::toSelector)

private fun Format.toSelector(): String {
    val id = formatId.orEmpty()
    val spoken = language?.ifEmpty { null }
    val itself = id + spoken?.let { """[language=?"$it"]""" }.orEmpty()
    val kind =
        when {
            vcodec == "none" -> "ba"
            // Nobody knows how good the picture is.
            height == null -> return itself
            acodec == "none" -> "bv"
            else -> "b"
        }
    val traits =
        listOfNotNull(
            height?.let { "[height=${it.toInt()}]" },
            vcodec.family?.let { "[vcodec^=$it]" },
            acodec.family?.let { "[acodec^=$it]" },
            when {
                spoken != null -> """[language="$spoken"]"""
                kind == "bv" -> null
                // Some websites only have it there: "audio-German" is not "audio-English".
                else -> """[format_id~="^${id.withAnyNumbers()}$"]"""
            },
        )
    val similar = kind + traits.joinToString("")
    val notLarger = tbr?.let { "$similar[tbr<=$it]" }
    return listOfNotNull(itself, notLarger, similar).joinToString("/", "(", ")")
}

/** What all versions of a codec have in common, `avc1` for `avc1.640028`. */
private val String?.family: String?
    get() = FAMILY.find(orEmpty())?.value

/** YouTube has VP9 as `vp9` and as `vp09.00.40.08`. */
private val FAMILY = Regex("""^(vp|(?!none$)[\w-]{2,})""")

/** A pattern for all IDs that differ from this one only in their numbers. */
private fun String.withAnyNumbers(): String =
    replace(Regex("""\d+|\W""")) { if (it.value.first().isDigit()) """\d+""" else "." }

/**
 * Whether yt-dlp takes the same formats for both.
 *
 * @param isSoundOnly whether the website has no picture. Then somebody who asks for a video gets
 *   the same sound as somebody who asks for a song.
 */
fun DownloadPreferences.choosesLike(
    other: DownloadPreferences,
    isSoundOnly: Boolean = false,
): Boolean =
    if (isSoundOnly) withoutPicture().choosesLike(other.withoutPicture())
    else
        type == other.type &&
            formatId == other.formatId &&
            formatSelector() == other.formatSelector() &&
            formatSorter(decodesAv1 = true) == other.formatSorter(decodesAv1 = true)

/** What is good for old players also changes the order of sounds, the resolution does not. */
private fun DownloadPreferences.withoutPicture(): DownloadPreferences =
    if (videoFormat == VideoFormat.Quality) copy(type = MediaType.Audio) else this

private fun DownloadPreferences.videoFields(decodesAv1: Boolean): List<String> =
    when (videoFormat) {
        VideoFormat.Compatible -> listOf("proto", "vcodec:h264", "ext", resolution.sorting)
        VideoFormat.Quality ->
            listOf(resolution.sorting, if (decodesAv1) "vcodec:av01" else "vcodec:vp9.2")
    }

private fun DownloadPreferences.audioFields(): List<String> =
    listOfNotNull(audioFormat.sorting, audioQuality.sorting)
